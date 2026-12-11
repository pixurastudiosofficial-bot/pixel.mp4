# Pixel.mp4 Android

Native Android wrapper for the existing Pixel.mp4 Media Studio UI. The HTML interface, search cards, card/list switch, metadata panels and dark neutral theme are bundled in `app/src/main/assets/index.html`.

## Native capabilities
- Android DownloadManager handles direct HTTPS media URLs and archive file links, so downloads are saved in the device's Downloads folder and continue outside the WebView.
- Search JSON requests are proxied by the native app for the configured YouTube search relay hosts and Internet Archive. Requests have connection/read timeouts and a host allowlist.
- The app intentionally does not extract or download YouTube's protected media streams. YouTube search results remain discoverable and open in YouTube; only direct downloadable media and openly downloadable archive files use the native downloader.

## Build
Open this folder in Android Studio (Giraffe or newer), allow Gradle sync, then choose **Build > Build Bundle(s) / APK(s) > Build APK(s)**. The debug APK will be under `app/build/outputs/apk/debug/app-debug.apk`.

Requirements: JDK 17, Android SDK Platform 35, Android Gradle Plugin 8.7.3, Kotlin 2.0.21.
