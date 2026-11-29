# Keep application entry points and overlay service
-keep class com.joebuildsthings.gamedeck.GameDeckApplication { *; }
-keep class com.joebuildsthings.gamedeck.MainActivity { *; }
-keep class com.joebuildsthings.gamedeck.OverlayService { *; }

# Keep stack trace line numbers for crash diagnostics
-keepattributes SourceFile,LineNumberTable

# Shizuku starts ShellService by class name in its own process; keep it and its AIDL stub.
-keep class com.joebuildsthings.gamedeck.shell.ShellService { *; }
-keep class com.joebuildsthings.gamedeck.shell.IShellService { *; }
-keep class com.joebuildsthings.gamedeck.shell.IShellService$* { *; }
