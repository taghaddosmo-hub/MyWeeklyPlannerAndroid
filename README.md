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
