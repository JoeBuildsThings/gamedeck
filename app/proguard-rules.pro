# Keep application entry points and overlay service
-keep class com.joebuildsthings.gamedeck.GameDeckApplication { *; }
-keep class com.joebuildsthings.gamedeck.MainActivity { *; }
-keep class com.joebuildsthings.gamedeck.OverlayService { *; }

# Keep stack trace line numbers for crash diagnostics
-keepattributes SourceFile,LineNumberTable
