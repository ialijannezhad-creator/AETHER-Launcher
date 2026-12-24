# AETHER Launcher 1.0

A spatial Android home launcher designed for compact screens and devices such as the Samsung Galaxy A12.

## Features
- Android HOME launcher activity
- Installed app discovery, search, and launching
- Compact app grid and favorites
- Built-in categories plus custom categories and manual app assignment
- Create, rename, edit, and delete spatial folders
- Per-app custom icons selected from image files, with reset support
- Adaptive day/night appearance and animated Compose transitions

## Build
The GitHub Actions workflow builds a debug APK on every push to `main`.

Open the **Actions** tab, select **Build AETHER Launcher**, and download the `AETHER-Launcher-debug-apk` artifact after the run succeeds.

Local build requirements: JDK 17, Android SDK Platform 35, and Gradle 8.9+.

```bash
gradle assembleDebug
```

## Compatibility
- Minimum Android: 6.0 (API 23)
- Target Android: 15 (API 35)
- Package: `com.aether.launcher`

Custom app icons affect the display inside AETHER only; Android does not allow an ordinary launcher to replace another app's system-wide icon. Automatic category assignment is heuristic and can be overridden manually.
