# Net Data Usage Reacher Android Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Android Kotlin app that burns cellular data toward a target, logs every session including short ones, and exposes live progress plus history.

**Architecture:** Single-module Kotlin/Compose app. Pure-Kotlin engine owns HTTP workers and byte counter; Android foreground service owns wake lock, cellular binding, notification, and checkpoint writes; ViewModel/UI observe a shared `StateFlow`; SQLite via `SQLiteOpenHelper` stores sessions.

**Tech Stack:** Kotlin 2.0.21, AGP 8.10.1, Gradle 8.14, Jetpack Compose + Material3, `java.net.HttpURLConnection`, `ConnectivityManager`, `SQLiteOpenHelper`.

**Spec:** `docs/superpowers/specs/2026-12-04-net-data-usage-reacher-design.md` plus user additions: short runs must be recorded; history in app only; single/default SIM; target = app-measured bytes (device delta shown as approximate).

## Global Constraints

- minSdk 26, targetSdk 35, compileSdk 35, Java 17.
- Permissions: `INTERNET`, `ACCESS_NETWORK_STATE`, `WAKE_LOCK`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC`, `POST_NOTIFICATIONS`.
- `android:foregroundServiceType="dataSync"`, notification channel required.
- Cellular transport only; no Wi-Fi fallback.
- No disk writes for downloaded bytes; only session metadata in SQLite.
- No emoji icons; Material Symbols vector icons; 48dp targets; 8dp spacing; light/dark parity; reduced motion and scaled fonts.
- No secrets in repo.

## Review Focus

- User stops after 10s: final row and notification must show real bytes, not zero. Test: stop path writes final checkpoint.
- App killed mid-run: last checkpoint must survive. Test: 5s checkpoint wrote row before kill.
- All sources dead: service stops with `NO_SOURCES`, no infinite idle battery drain. Test: empty live source list triggers terminal state.
- Cellular absent: clear error, no Wi-Fi download. Test: gate failure path.
- `TrafficStats` reset/inaccuracy: labeled "approximate", never used as stop condition. Test: UI copy assertion.

---

### Task 1: Gradle scaffold and theme

**Files:** Create `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`, `local.properties`, `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml`, `app/src/main/res/values/strings.xml`, `app/src/main/java/com/example/netdatausage/ui/Theme.kt`.

- [ ] Create Gradle files with versions above; generate wrapper via extracted Gradle 8.14.
- [ ] Create manifest with permissions, `android:usesCleartextTraffic="true"`, `MainActivity` and `DownloadService`.
- [ ] Create Material3 theme using navy `#1E3A5F`, blue `#2563EB`, green `#059669`, error `#DC2626`; light/dark schemes.
- [ ] Verify: `gradle :app:assembleDebug` succeeds with empty Activity skeleton.

### Task 2: Models, formatters, source catalog, engine

**Files:** Create `engine/Models.kt`, `engine/Formatters.kt`, `engine/SourceCatalog.kt`, `engine/DownloadEngine.kt`; test `app/src/test/.../FormattersTest.kt`.

- [ ] `data class SessionSnapshot(state, transferredBytes, targetBytes, speedBps, elapsedMs, etaMs, activeSources, sourceStatuses, stopReason, deviceDeltaBytes, mode)`.
- [ ] `formatBytes`, `formatSpeed`, `formatEta`, `backoffDelayMs(attempt)` with deterministic pure functions.
- [ ] `SourceCatalog.DEFAULT_URLS` = 8 URLs from `net.c`; `validate()` returns reachable list with HEAD→GET fallback.
- [ ] `DownloadEngine(start)` spawns 4 workers per live source, reused byte buffer, `AtomicLong` counter, pause/stop flags, 3-failure offline rule, backoff cap 60s, target stop.
- [ ] Verify unit tests pass; no real network in tests.

### Task 3: SQLite session log

**Files:** Create `data/SessionDbHelper.kt`, `data/SessionRepository.kt`; test `app/src/test/.../SessionRepositoryTest.kt` with Robolectric or instrumentation if available.

- [ ] Table `sessions` with columns from Review Focus.
- [ ] `begin(targetBytes, mode): Long`, `checkpoint(id, snapshot)`, `finish(id, snapshot, stopReason)`, `all(): List<SessionSummary>`, `totals(): Pair<Int, Long>`.
- [ ] Verify: insert → checkpoint → finish → read back exact values, including 10s run.

### Task 4: Foreground service + cellular gate + notifications

**Files:** Create `service/CellularGate.kt`, `service/Notifications.kt`, `service/DownloadService.kt`, `SessionStore.kt`.

- [ ] `SessionStore.state: MutableStateFlow<SessionSnapshot>` shared by service and UI.
- [ ] `CellularGate.acquire(onReady, onFailure)` binds process to cellular; `release()` unbinds.
- [ ] Notification with progress and START/PAUSE/STOP actions; channel; ongoing while running; final state on stop.
- [ ] Service handles actions START/PAUSE/STOP; holds partial wake lock only while RUNNING; ticker emits snapshots every 250ms and checkpoints every 5s; passive mode 60s/15s.
- [ ] Terminal on `NO_SOURCES`, target, user stop, error; always `finish()` row and release wake lock in `finally`.
- [ ] Verify: `assembleDebug` + install on connected device; start → 10s → stop produces history row.

### Task 5: Compose UI

**Files:** Create `MainActivity.kt`, `ui/AppScreen.kt`, `ui/HistoryScreen.kt`, `ui/RunViewModel.kt`.

- [ ] Run screen: target field, ACTIVE/PASSIVE toggle, big progress + GB readout, speed/ETA/device delta, controls, warning banner, source status list.
- [ ] History screen: total sessions/bytes, session list, detail dialog, empty state.
- [ ] Request `POST_NOTIFICATIONS` on Start; show error state when denied or no cellular.
- [ ] Accessibility: labels, 48dp targets, icon + text status, dark mode, scaled fonts, reduced motion.
- [ ] Verify: build, install on `adb` device, smoke test start/pause/stop/history.

## Execution

Use native execution (user requested build fast, no subagent review loop). Commit only if asked.
