package com.joebuildsthings.gamedeck.shell;

// Runs inside a process started by Shizuku with shell (adb) privileges. There is no generic
// command entry point: every method maps to fixed commands, and ShellService validates every
// argument against ShellPolicy before anything runs.
interface IShellService {
    // Transaction code reserved by Shizuku for tearing the service down.
    void destroy() = 16777114;

    // Lets GameDeck itself read frame times. Survives reboots.
    boolean grantFrameAccess() = 20;

    // Android 14 and newer. Returns what Android now reports for the game.
    String setGameTune(String packageName, int resolution, int frameCap) = 21;

    // The three below only undo what versions up to 0.7.1 changed.
    boolean putSystemSetting(String key, String value) = 3;

    boolean deleteSystemSetting(String key) = 4;

    boolean resetGameMode(String packageName) = 22;
}
