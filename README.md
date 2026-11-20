# GameDeck

Lightweight floating telemetry HUD and game launcher for Android (API 30 through 35).

## Features

* **Floating Overlay HUD**: Draggable, bounds clamped overlay pill displaying active display refresh rate, battery temperature, battery charge, system memory usage, and sysfs CPU frequency when permitted by the kernel.
* **Screen Off Power Guard**: Telemetry polling runs on background I/O coroutines and automatically pauses when the screen turns off.
* **Tactical Reticle**: Optional centered screen reticle with zero touch interception.
* **Dynamic Game Launcher**: Queries installed apps marked as `CATEGORY_GAME` and launches them alongside the floating HUD.
* **Private Crash Capture**: Stores uncaught traces inside private app storage for rapid debugging.

## Architecture

* `core/telemetry`: Asynchronous hardware metric polling and bounds math.
* `core/games`: PackageManager game discovery on `Dispatchers.IO`.
* `core/state`: Reactive HUD state backed by `SharedPreferences`.
* `data/prefs`: Persistent overlay coordinates and preferences.
* `ui/components`: Shared HUD frame and load bar composables.

## Build

```bash
gradle testDebugUnitTest lintDebug assembleDebug --no-daemon
```
