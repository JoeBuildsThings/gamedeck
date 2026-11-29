# GameDeck

**A game space for any Android phone.** A landscape game lobby for your installed games, and an in game sidebar that appears by itself when a game opens. Swipe the lit edge handle for live stats, Do Not Disturb, a reticle and a stopwatch, the way gaming phones like REDMAGIC and Infinix GT do it.

[![Build](https://github.com/JoeBuildsThings/gamedeck/actions/workflows/build.yml/badge.svg)](https://github.com/JoeBuildsThings/gamedeck/actions/workflows/build.yml)
&nbsp;Android 11 and newer &nbsp;·&nbsp; Kotlin &nbsp;·&nbsp; Jetpack Compose &nbsp;·&nbsp; No internet permission

**[Download the latest APK](https://github.com/JoeBuildsThings/gamedeck/releases/latest)**

## What it does

* **Game Lobby.** Your games in a list on the left, the selected one featured on a lit platform with HUD rings behind it, and a Start game control on the right. Live CPU, memory, temperature and refresh rate rings sit in the top bar.
* **Add any app.** Games that declare themselves are found automatically. Emulators, cloud gaming apps or anything else can be added by hand, and anything can be removed.
* **Auto sidebar.** When a lobby game comes to the front, a slim handle lights up on the screen edge. Swipe it inward and a full height panel slides out.
* **In game tools.** Stat rings, thermal headroom, Focus (Do Not Disturb that restores your own setting afterwards), a center reticle that never blocks taps, a stopwatch, and a handle that moves to either edge.
* **Play time.** Weekly play time per game, read from Android's own usage stats.

## Engineering highlights

**Game detection without root or accessibility.**
* A foreground service replays `UsageEvents.ACTIVITY_RESUMED` once a second through usage access, with a small overlapping window so late events are never missed.
* Accessibility services were ruled out: Android 13 and 15 lock them behind restricted settings for apps installed outside a store.
* Leaving a game, opening recents or turning the screen off hides the sidebar and pauses sampling, so the service costs almost nothing between games.

**An overlay that survives Android 12 through 15.**
* Android 12 drops touches that pass through another app's opaque overlay. The reticle window's alpha is bound to `InputManager.getMaximumObscuringOpacityForTouch()`, so taps under it still reach the game.
* The HUD runs in a `specialUse` foreground service with the Android 14 subtype property. It only starts from the visible activity, which satisfies the Android 15 rule for apps that hold the overlay permission.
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
| Display over other apps | Draws the sidebar and reticle over games | Turning on Auto sidebar, or the first game start |
| Usage access | Knows which app is in front, and shows play time | Turning on Auto sidebar |
| Foreground service (special use) | Keeps detection alive while you play | Granted at install |
| Do Not Disturb access (optional) | Lets Focus silence notifications in game | First tap on Focus |
| Notifications | Shows the "sidebar ready" notification | First game start. Everything works without it. |
| Battery optimization (optional) | Stops aggressive OEM battery savers from killing detection | Only if you open it in Toolbox |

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

* Real in game FPS through Shizuku and SurfaceFlinger frame stats
* Game cover art (needs network access, so it would be opt in)
* Start detection after reboot
* Target API 36

## Credits

* Fonts: [Barlow Semi Condensed](https://github.com/jpt/barlow) by Jeremy Tribby and [JetBrains Mono](https://github.com/JetBrains/JetBrainsMono) by JetBrains, both under the SIL Open Font License 1.1. Licenses are in [docs/licenses](docs/licenses).
* UI audit method: [unslop](https://github.com/heydamir/unslop) by Damir Sokolovsky (@heydamir), CC BY 4.0.

## Author

Built by **Adebiyi Joseph Ayomide** · [GitHub](https://github.com/JoeBuildsThings) · [Portfolio](https://joebuildsthings.vercel.app)
