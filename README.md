# Flag Atlas for Android

Flag Atlas includes 195 country flags, search by country, capital, or code, and regional filters. The catalog is installed with the app and works offline. The **Online site** button opens the hosted version in the default browser. The hosted site uses its existing account access.

## Build in Android Studio

1. Extract the project and open the extracted folder in Android Studio.
2. Install Android SDK Platform 35 and SDK Build-Tools 35.0.0 when Android Studio prompts. Use JDK 17 or 21 for Gradle.
3. Sync the project, then run it on a device or emulator with Android 8.0 or newer and an up-to-date Android System WebView.

To build the debug APK at a terminal, run `gradlew.bat assembleDebug` on Windows or `./gradlew assembleDebug` on macOS or Linux. The APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

The catalog page and its bundled flag images are in `app/src/main/assets`. Sources and licenses are available in the app under **Sources & credits**.
