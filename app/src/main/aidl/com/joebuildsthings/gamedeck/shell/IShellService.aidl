package com.joebuildsthings.gamedeck.shell;

// Runs inside a process started by Shizuku with shell (adb) privileges. There is no generic
// command entry point: every method maps to one fixed command, and ShellService validates
// every argument against ShellPolicy before anything runs.
interface IShellService {
    // Transaction code reserved by Shizuku for tearing the service down.
    void destroy() = 16777114;

    // Null when the setting is unset.
    String getSystemSetting(String key) = 2;

    boolean putSystemSetting(String key, String value) = 3;

    boolean deleteSystemSetting(String key) = 4;

    boolean setGameMode(String mode, String packageName) = 5;

    boolean killCachedApps() = 6;

    String listSurfaceFlingerLayers() = 7;

    String getSurfaceFlingerLatency(String layer) = 8;
}
