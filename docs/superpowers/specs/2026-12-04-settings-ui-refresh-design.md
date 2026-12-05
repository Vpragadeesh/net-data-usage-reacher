# Settings Page + UI Refresh — Design

Date: 2026-12-04
Status: draft — awaiting approval

## Intent

Add a Settings tab and make the app look deliberate instead of utilitarian. Keep the data-burn engine unchanged except where settings feed it.

## Goals

- Theme override: System / Light / Dark, persisted.
- Persist default target, default mode, passive durations, thread count, source toggles.
- Battery-optimization exemption request for MIUI/OEM.
- Notification preferences: alert at target reached / session stopped.
- History maintenance: export CSV, clear history.
- Visual refresh: circular progress hero, grouped cards, segmented controls, 48dp targets, vector icons, semantic tokens, dark/light parity.

## Non-goals

- iOS, account/sync, cloud backup.
- Changing cellular-only policy (would defeat the app's purpose).
- Live edit of a running session's settings — changes apply next start.

## Approaches

1. **Settings as third bottom-nav tab (chosen)** — one tap from anywhere, consistent with existing Run/History nav.
2. Settings icon in top bar — fewer tabs, but hidden and cramped on small phones.
3. Separate Activity — unnecessary for one screen.

Chosen: 1. Theme override is a call by the builder; user asked for "theme and many more thing" without naming the rest.

## Constraints

- Jetpack Compose Material3, existing Kotlin app.
- `minSdk 26`, target 35.
- No new permissions beyond existing ones; battery-opt request uses `ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`.
- Store prefs in `SharedPreferences` (small key-value set; Room stays for history).
- No emoji icons; Material Symbols vector; 8dp rhythm; reduced motion; scaled fonts.

## Design

- `ui/SettingsScreen.kt` — grouped sections: Appearance, Session defaults, Network & sources, Notifications, History, About.
- `data/Preferences.kt` — typed getters/setters over `SharedPreferences`; expose `StateFlow<Prefs>`.
- `ui/Theme.kt` — theme mode override from `Prefs`; keep current navy palette as dark, add verified blue `#2563EB` primary / orange `#EA580C` accent for light.
- `ui/AppScreen.kt` — 3 nav destinations; Run screen refreshed with circular progress, section headers, segmented ACTIVE/PASSIVE control, compact stat grid.
- `service/DownloadService.kt` — read target/mode/threads/source toggles from `Prefs` at START; emit notification based on alert prefs.
- `data/SessionRepository.kt` — `clearAll()`; `ui/HistoryScreen.kt` — export CSV via `ACTION_CREATE_DOCUMENT`.

## Left to builder

- Exact toggle labels and section order.
- CSV column order (suggest: started, ended, target_bytes, transferred_bytes, mode, stop_reason, device_delta).
- Whether to keep legacy dark navy or fully adopt blue/orange in dark mode.
