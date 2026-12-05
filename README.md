<div align="center">

<img src="docs/assets/logo.svg" alt="Net Data Reacher logo" width="96" height="96" />

# Net Data Reacher

**Cellular-only Android data-usage burner built with Kotlin and Jetpack Compose**

Cellular-bound foreground service • Live `00.000%` progress ring • Session history & CSV export • True pitch-black AMOLED theme

![Release](https://img.shields.io/badge/Release-v1.0-64748B?style=flat-square)
![Kotlin](https://img.shields.io/badge/Kotlin-2.0.21-7F52FF?style=flat-square&logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Compose-Material%203-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white)
![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white)

</div>

## Download & Build

<a href="#build--install"><img src="https://img.shields.io/badge/BUILD_APK_VIA-Gradle-02303A?style=for-the-badge&logo=gradle&logoColor=white" alt="Build APK via Gradle" /></a>
<a href="https://github.com/bonfiglioalessio/openLauncher.git"><img src="https://img.shields.io/badge/INSPIRED_BY-OpenLauncher-181717?style=for-the-badge&logo=github&logoColor=white" alt="OpenLauncher on GitHub" /></a>

> [!NOTE]
> Downloads are streamed directly to memory and discarded immediately — **zero bytes are written to disk**. `CellularGate` binds traffic strictly to `TRANSPORT_CELLULAR` so runs never silently consume Wi-Fi, while the app tracks its own byte count alongside an approximate device `TrafficStats` delta.

## Screenshots

| Run | History | Settings | Sources |
| :---: | :---: | :---: | :---: |
| <img src="docs/assets/run.png" alt="Run screen" width="210" /> | <img src="docs/assets/history.png" alt="History screen" width="210" /> | <img src="docs/assets/settings.png" alt="Settings screen" width="210" /> | <img src="docs/assets/sources.png" alt="Sources settings" width="210" /> |

## Features

- **Cellular-Only Engine (`CellularGate` & `DownloadEngine`):** Binds to mobile data via `ConnectivityManager`, streams multi-connection CDN/speedtest endpoints, and tracks sustained speed over a 3-second sliding window.
- **Live Progress & Controls:** `00.000%` circular progress ring with cumulative history continuation, centered `START` button, live `MB/s` speed, recent speed chart, ETA, and `PAUSE` / `RESUME` / `STOP` actions in both the UI and foreground notification.
- **Run Modes:** Switch between `ACTIVE` (continuous) and `PASSIVE` (configurable active/sleep seconds), with live target and mode updates synced while running.
- **History & Export:** SQLite-backed session list with per-session detail modal, individual session deletion, CSV export, and clear history.
- **Themes & Navigation:** `System`, `Light`, `Dark`, and pitch-black `AMOLED` themes, plus horizontal swipe navigation (`HorizontalPager`) across **Run**, **History**, and **Settings**.

## Build & Install

```bash
# Build debug APK
./gradlew assembleDebug

# Build release APK
./gradlew assembleRelease

# Install debug APK via ADB
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

- **Package:** `com.example.netdatausage`
- **SDK:** `minSdk = 26` (Android 8.0) • `targetSdk = 35` • `compileSdk = 35` • JVM 17

## Links

- README & UI inspiration: [OpenLauncher](https://github.com/bonfiglioalessio/openLauncher.git)
