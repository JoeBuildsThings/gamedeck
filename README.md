# GameDeck

**A performance overlay and game launcher for Android.** A slim tab on the edge of the screen shows live device stats over any game. Tap it for thermal headroom, memory and in game tools.

[![Build](https://github.com/JoeBuildsThings/gamedeck/actions/workflows/build.yml/badge.svg)](https://github.com/JoeBuildsThings/gamedeck/actions/workflows/build.yml)
&nbsp;Android 11 and newer &nbsp;·&nbsp; Kotlin &nbsp;·&nbsp; Jetpack Compose &nbsp;·&nbsp; No internet permission

**[Download the latest APK](https://github.com/JoeBuildsThings/gamedeck/releases/latest)**

## What it does

* **Edge HUD.** Refresh rate, battery temperature and CPU clock in a tab that snaps to either screen edge. Tap to open the full panel.
* **Thermal headroom.** Reads Android's own throttling forecast, so the bar warns you before the phone slows down, not after.
* **Game launcher.** Lists your installed games with their icons and opens them with the overlay already running.
* **Reticle.** A center crosshair that never blocks your taps.
* **Sampling profiles.** Eco, Balanced and Fast trade update speed for battery.

## Engineering highlights

**An overlay that survives Android 12 through 15.**
* Android 12 drops touches that pass through another app's opaque overlay. The reticle window's alpha is bound to `InputManager.getMaximumObscuringOpacityForTouch()`, so taps under it still reach the game.
* The HUD runs in a `specialUse` foreground service with the Android 14 subtype property. It only starts from the visible activity, which satisfies the Android 15 rule for apps that hold the overlay permission.
* Compose renders inside a raw `WindowManager` window with its own lifecycle, ViewModel store and saved state owner.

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

**A small design system.** One accent, one easing curve, monospaced numerals so live values never jitter, and a single chamfered corner as the signature. See [docs/DESIGN.md](docs/DESIGN.md).

## Architecture

```mermaid
flowchart LR
    subgraph UI
        A[MainActivity<br/>Home · Games · Settings]
        H[OverlayHud<br/>Compose in a WindowManager window]
    end
    subgraph Service
        S[OverlayService<br/>foreground service]
    end
    subgraph Core
        T[TelemetryRepository]
        G[InstalledGamesRepository]
        ST[GameDeckState]
    end
    P[(GameDeckPrefs)]
    OS[[Android APIs<br/>PowerManager · ActivityManager<br/>DisplayManager · sysfs]]

    A -->|start / stop| S
    S --> H
    S -->|sampling loop| T
    A --> G
    T --> OS
    H & A -->|observe StateFlow| T & ST
    ST --> P
```

| Layer | Package | Responsibility |
|---|---|---|
| Theme | `ui/theme` | Color tokens, type scale, motion spec |
| Components | `ui/components` | Panels, readouts, segmented control, glyph icons |
| Screens | `screens` | Home, Games and Settings |
| Overlay | `OverlayService`, `OverlayHud`, `TouchInterceptor` | Window lifecycle, drag and edge snap, HUD UI |
| Telemetry | `core/telemetry` | Sampling plus pure math helpers covered by unit tests |
| Games | `core/games` | Launcher query filtered to apps that declare the game category |
| State | `core/state`, `data/prefs` | `StateFlow` app state backed by `SharedPreferences` |
| Diagnostics | `CrashLog` | Private crash capture and display |

## Permissions

| Permission | Why | When it is asked |
|---|---|---|
| Display over other apps | Draws the HUD and the reticle | First time you start the overlay |
| Foreground service (special use) | Keeps the HUD alive while a game is in front | Granted at install |
| Notifications | Shows the "overlay running" notification | First time you start the overlay. The HUD works without it. |
| Battery optimization (optional) | Stops aggressive OEM battery savers from killing the HUD | Only if you open it in Settings |

**Deliberately not requested:** internet access, accessibility services, `QUERY_ALL_PACKAGES`, usage stats, root.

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
* Do Not Disturb while playing
* Open the HUD automatically when a game starts (opt in usage access)
* Target API 36

## Credits

* Fonts: [Barlow Semi Condensed](https://github.com/jpt/barlow) by Jeremy Tribby and [JetBrains Mono](https://github.com/JetBrains/JetBrainsMono) by JetBrains, both under the SIL Open Font License 1.1. Licenses are in [docs/licenses](docs/licenses).
* UI audit method: [unslop](https://github.com/heydamir/unslop) by Damir Sokolovsky (@heydamir), CC BY 4.0.

## Author

Built by **Adebiyi Joseph Ayomide** · [GitHub](https://github.com/JoeBuildsThings) · [Portfolio](https://joebuildsthings.vercel.app)
