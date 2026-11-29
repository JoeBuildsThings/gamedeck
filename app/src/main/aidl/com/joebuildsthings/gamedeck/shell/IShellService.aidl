package com.joebuildsthings.gamedeck.shell;

// Runs inside a process started by Shizuku with shell (adb) privileges.
interface IShellService {
    // Transaction code reserved by Shizuku for tearing the service down.
    void destroy() = 16777114;

    String exec(String command) = 1;
}
