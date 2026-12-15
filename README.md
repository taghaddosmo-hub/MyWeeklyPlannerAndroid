# My Weekly Planner — Android project

This Android Studio project packages the existing Persian Version 9 planner as an installable Android app using a local WebView with `WebViewAssetLoader`. The planner is bundled locally and does not need a web server.

## Build

1. Open this folder in Android Studio.
2. Install Android SDK 35 and JDK 17 if prompted.
3. Wait for Gradle sync (internet is needed once to download Gradle dependencies).
4. Select **Build → Build Bundle(s) / APK(s) → Build APK(s)**.
5. Install `app/build/outputs/apk/debug/app-debug.apk` on your Android phone.

## Data migration warning

Chrome's existing IndexedDB/localStorage data is separate from this app's WebView storage and will not automatically appear in the installed app. Keep the old HTML file and browser data. Add JSON export/import before switching if existing tasks must be transferred.

## Scope

This is an installable Android project with the Version 9 interface embedded locally. It is not yet a full native UI rewrite, and AzanGoo is not yet integrated internally.


## Updated planner build

The GitHub Actions workflow is `.github/workflows/android.yml`. It installs Gradle 8.7 directly (this source archive does not include `gradlew`) and builds `app/build/outputs/apk/debug/app-debug.apk`.

Prayer times are retrieved from the AlAdhan API using the city and country entered in the in-app prayer screen. The app does not read Azangoo's private application data. Activity reminders use Android notifications and AlarmManager. Android 13+ notification permission and Android 12+ exact-alarm access may need to be enabled by the user.

Before installing over an existing installation, ensure the APK is signed with the same signing key as the installed app; otherwise Android requires uninstalling the old app, which can erase its local WebView data.
