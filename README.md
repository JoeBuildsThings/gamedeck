# GameDeck

**A game space for any Android phone.** A landscape game lobby for your games, and an in game sidebar that appears by itself when a game opens. Swipe the lit edge handle and two panels slide out: live FPS and device stats on one side, game tools on the other.

[![Build](https://github.com/JoeBuildsThings/gamedeck/actions/workflows/build.yml/badge.svg)](https://github.com/JoeBuildsThings/gamedeck/actions/workflows/build.yml)
&nbsp;Android 11 and newer &nbsp;·&nbsp; Kotlin &nbsp;·&nbsp; Jetpack Compose &nbsp;·&nbsp; No internet permission

**[Download the latest APK](https://github.com/JoeBuildsThings/gamedeck/releases/latest)**

## What it does

* **Game Lobby.** Your games in a list on the left, the GameDeck emblem in the centre, and the selected game's title, play time, last session and Start control on the right.
* **Auto detection.** Open a game from anywhere and the edge handle lights up. Leave it and every change is undone.
* **Real FPS.** Through Shizuku, the sidebar reads the game's actual frame times from the system compositor: live FPS, 1% lows and a graph.
* **Boost.** Through Shizuku: maximum refresh rate, Android performance game mode and background cleanup, all restored when the game closes.
* **Per game profiles.** Each game remembers Boost, Focus (Do Not Disturb), brightness lock and reticle, and applies them on launch.
* **Session reports.** Every session is recorded: duration, average and peak temperature, throttling time, battery drain per hour and FPS, with a temperature chart.
* **Home screen widget.** Your last game and its last session, one tap to play.

## Engineering highlights

**Honest performance tools.** A normal app cannot change CPU or GPU clocks, so GameDeck does not pretend to. Boost only uses what Android exposes to shell level access through Shizuku, records every value it changes, and puts each one back when the game closes. FPS is counted from present timestamps in `dumpsys SurfaceFlinger --latency`, with the parser covered by unit tests.

**A narrow privileged bridge.**
* The Shizuku service has no generic command entry point. It exposes seven typed calls (read, write or delete one of two refresh rate settings, set a game mode, clear cached apps, list layers, read one layer's frame times) and nothing else.
* Every argument is treated as untrusted: setting keys and game modes are allowlisted, refresh rates must be finite and between 30 and 240 Hz, package names are restricted to Java package form, and layer names reject control characters.
* Commands run as fixed argument arrays against native binaries (`cmd`, `dumpsys`), never through a shell, so quoting tricks have nothing to attack. Only GameDeck's own uid may call the service, and replies are capped at 256 KB to stay far below the Binder transaction limit.
* The privileged process runs only while it is needed and is stopped when the game closes.

**Settings always come back.** Before Focus, the brightness lock or Boost changes a system setting, the user's original value is committed to storage. It is cleared only after the original is back. If the process is killed mid game, the next start restores Do Not Disturb and brightness at once, and the refresh rate and game mode as soon as Shizuku is ready. One mutex orders every Boost apply, restore and recovery, so fast game switching cannot interleave them.

**Light by design.** No blur filters or looping animations in the lobby; icons are cached per package version; live stats run only while the app is on screen; the detector costs one usage events query a second.

**Game detection without root or accessibility.**
* A foreground service replays `UsageEvents.ACTIVITY_RESUMED` once a second through usage access, with a small overlapping window so late events are never missed.
* Accessibility services were ruled out: Android 13 and 15 lock them behind restricted settings for apps installed outside a store.
* Leaving a game, opening recents or turning the screen off hides the sidebar and pauses sampling, so the service costs almost nothing between games.

**An overlay that survives Android 12 through 15.**
* Android 12 drops touches that pass through another app's opaque overlay. The reticle window's alpha is bound to `InputManager.getMaximumObscuringOpacityForTouch()`, so taps under it still reach the game.
* The HUD runs in a `specialUse` foreground service with the Android 14 subtype property. It starts from the visible activity, or after a reboot through `BOOT_COMPLETED`, which Android 15 still allows for this service type. If a phone refuses the boot start, GameDeck posts a quiet notification that resumes detection with one tap. App updates do not restart it; detection resumes the next time GameDeck opens.
* Compose renders inside a raw `WindowManager` window with its own lifecycle, ViewModel store and saved state owner.
* The sidebar window is a small handle until opened, then grows to full screen with a scrim so taps cannot leak into the game. It shrinks back only after the slide out animation finishes.

**Crash containment.**
* The telemetry loop runs under a `CoroutineExceptionHandler`, so one bad sensor read cannot take the process down.
* HUD teardown is posted out of Compose's touch dispatch instead of disposing the composition mid event.
* Uncaught exceptions are written to private storage and shown on next launch with a one tap copy.

**Honest telemetry.** The app shows only what Android actually exposes.
* CPU load has been unreadable to apps since Android 8, so GameDeck shows clock speed and labels it as clock speed.
* The display rate is labeled Hz, not FPS. True game FPS needs privileged access and is on the roadmap.
* Thermal status comes from `PowerManager`, not a guess from battery temperature. Battery temperature is the fallback only when the device reports no headroom.

**A release pipeline that cannot ship the wrong key.**
* Every push runs unit tests, lint and a debug build.
* Every push to `main` also builds a signed release and fails unless the certificate SHA1 matches the pinned fingerprint.
* Version tags publish the signed APK to GitHub Releases. The workflow token is read only everywhere except the release job, and the keystore only ever exists in the runner's temp directory.

**A small design system.** Navy panels, one blue accent with cyan lit edges, cut corner cards, monospaced numerals so live values never jitter, and one easing curve. See [docs/DESIGN.md](docs/DESIGN.md).

## Architecture

```mermaid
flowchart LR
    subgraph UI
        A[MainActivity<br/>Game Lobby · Toolbox]
        SB[GameSidebar<br/>Compose in a WindowManager window]
    end
    subgraph Service
        S[OverlayService<br/>foreground service]
        D[ForegroundTracker<br/>usage events]
    end
    subgraph Core
        L[GameLibrary]
        T[TelemetryRepository]
        F[FocusMode]
        ST[GameDeckState]
    end
    P[(GameDeckPrefs)]

    A -->|start / stop| S
    S --> D
    D -->|game in front| S
    S --> SB
    S -->|sampling loop| T
    A & S --> L
    SB --> F
    L & ST --> P
```

| Layer | Package | Responsibility |
|---|---|---|
| Theme | `ui/theme` | Color tokens, type scale, motion spec |
| Components | `ui/components` | Lit edges, ring gauges, HUD rings, cut corner cards, glyph icons |
| Screens | `screens` | Game Lobby, Toolbox, Add games picker |
| Overlay | `OverlayService`, `GameSidebar` | Detection loop, sidebar window, reticle, session lifecycle |
| Detection | `core/detect` | Usage access check, foreground tracking, play time |
| Library | `core/games` | Detected plus added games, icon colors for the featured card |
| Tools | `core/focus`, `core/state` | Do Not Disturb with restore, stopwatch, app state |
| Telemetry | `core/telemetry` | Sampling plus pure math helpers covered by unit tests |

## Permissions

| Permission | Why | When it is asked |
|---|---|---|
| Display over other apps | Draws the sidebar and reticle over games | Turning on game detection |
| Usage access | Knows which app is in front, and shows play time | Turning on game detection |
| Foreground service (special use) | Keeps detection alive while you play | Granted at install |
| Shizuku (optional) | Real FPS and Boost, with adb level access and no root | Tapping Boost or the Shizuku row |
| Do Not Disturb access (optional) | Lets Focus silence notifications in game | First tap on Focus |
| Modify system settings (optional) | Lets the brightness lock turn adaptive brightness off | First tap on Brightness |
| Notifications | Shows the "watching for games" notification | First game start. Everything works without it. |
| Run at startup | Restarts detection after a reboot, or offers a one tap resume if the phone refuses | Granted at install |

**Deliberately not requested:** internet access, accessibility services, `QUERY_ALL_PACKAGES`, root.

## Privacy

GameDeck has no network permission, so nothing can leave the device. Preferences and crash reports stay in app private storage and are deleted when you uninstall.

## Build

Requirements: JDK 17, Android SDK 35, Gradle 8.7.

```bash
gradle testDebugUnitTest lintDebug assembleDebug
```

Release builds read signing details from `KEYSTORE_FILE`, `KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD`, or from an untracked `keystore.properties`. Pass `-Pgamedeck.requireSigning=true` to make a missing key a build failure.

## Roadmap

* Custom game covers through the Photo Picker
* Screenshot tests with Paparazzi, generated README screenshots
* Kotlin 2 and target API 36

## Credits

* Fonts: [Barlow Semi Condensed](https://github.com/jpt/barlow) by Jeremy Tribby and [JetBrains Mono](https://github.com/JetBrains/JetBrainsMono) by JetBrains, both under the SIL Open Font License 1.1. Licenses are in [docs/licenses](docs/licenses).
* UI audit method: [unslop](https://github.com/heydamir/unslop) by Damir Sokolovsky (@heydamir), CC BY 4.0.

## Author

Built by **Adebiyi Joseph Ayomide** · [GitHub](https://github.com/JoeBuildsThings) · [Portfolio](https://joebuildsthings.vercel.app)
