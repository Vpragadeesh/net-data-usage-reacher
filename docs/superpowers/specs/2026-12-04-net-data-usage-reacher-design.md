# Net Data Usage Reacher — Android Design

Date: 2026-12-04
Status: draft — awaiting approval

## Intent and why

Port the existing desktop data burner (`net.c` / `net.py` in `/home/pragadeesh/extra/net`) to an Android phone app. The app deliberately consumes **mobile data** until a user-set target is reached, showing live progress, speed, ETA, and source health. It must be a real foreground service, not a shortcut that only counts numbers.

The user's exact personal reason for hitting the target was not stated. Assumption used here: they want to make the phone's meter reach a chosen data-usage number. If the real requirement is instead "test the SIM/network" or "hit a carrier billing threshold", the metering section changes — call that out before implementation.

## Goals

- Set a target in GB (default 600GB) and run until the app has transferred that many bytes over cellular.
- Reuse the 8 speedtest sources and 4-connections-per-source pattern from the C/Python versions.
- Stream to memory and discard; never write downloaded bytes to disk.
- Live UI: progress, transferred/target, speed, elapsed, ETA, per-source status.
- Pause/resume and stop from both the UI and the notification.
- ACTIVE mode (continuous) and PASSIVE mode (60s download / 15s sleep), matching the C version.
- Force traffic onto cellular, never silently use Wi-Fi.
- Show app-measured bytes and, where the OS allows, the device-wide mobile-data delta for the session.

## Non-goals

- iOS.
- Root, VPN hooks, or any trick to alter what the carrier records.
- Bypassing carrier throttling, FUP limits, or billing.
- Persisting session statistics across app restarts (V1).
- Editing the source list from the UI (V1), analytics, ads, account/sync.

## Anti-goals (failure even if it "works")

- Presenting the app's own byte counter as the carrier's official usage.
- Downloading over Wi-Fi while claiming mobile data was burned.
- Continuing to hold a wake lock or sockets after the user stops.
- Auto-starting after reboot or killing the service without user intent.

## Constraints

- Android only, Kotlin, Jetpack Compose, coroutines + Flow.
- `minSdk 26`, target current stable SDK. Foreground service notification channel required.
- Android 13+: `POST_NOTIFICATIONS` runtime permission. Android 14+: `FOREGROUND_SERVICE_DATA_SYNC` declaration and `dataSync` FGS type.
- Permissions: `INTERNET`, `ACCESS_NETWORK_STATE`, `WAKE_LOCK`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC`, `POST_NOTIFICATIONS`.
- No secrets in repo. No third-party SDK that phones home.
- Must survive hours-long run: reuse buffers, bounded retries, correct wake-lock release.

## Approaches considered

1. **Kotlin Android native (chosen)** — direct `ConnectivityManager`, `TrafficStats`, foreground service, JVM threads. Lowest RAM/CPU overhead of the realistic options and the only one with first-class background-service support. Cost: Android only.
2. **Flutter** — good UI, Dart AOT, isolates; but sustained download lives in plugins/platform channels and background execution is less reliable. Cross-platform UI, weaker systems integration.
3. **Kotlin Multiplatform / Kotlin Native** — on Android compiles to the same JVM path as option 1; the shared layer saves little because the OS-specific code cannot be shared with iOS. Extra build complexity for no functional gain.
4. **React Native (Hermes)** — highest idle RAM and CPU; per-chunk JS/native bridge traffic is actively bad for 20+ MB/s streaming. Would need a native module anyway.

Chosen: option 1. Rationale above; user approved.

## Design

### Packages / components

- `ui` — single Compose Activity, one screen, ViewModel holding `StateFlow<SessionSnapshot>`.
- `engine` — pure Kotlin, no Android framework dependency:
  - `SessionController` — state machine `IDLE → RUNNING ↔ PAUSED → STOPPING → IDLE`; owns target bytes, transferred bytes, start time, smoothed speed, ETA, mode, source statuses. Emits snapshots.
  - `DownloadWorker` — one long-lived worker per (source × 4 parts). Loops: HEAD/validate → optional HTTP `Range` split → read fixed-size chunks into a reused `ByteArray` → discard → add `len` to an `AtomicLong`. Respects pause/stop flags. On error marks source failure, backs off exponentially with jitter, caps at 60s; after 3 consecutive failures marks source offline for the session.
  - `SourceCatalog` — 8 URLs from `net.c`; validates with HEAD at session start, skips unreachable hosts, exposes status list to UI.
  - `PassiveScheduler` — in PASSIVE mode, toggles pause for 15s after every 60s of running; implemented with coroutine `delay`, not thread sleeps in the worker.
  - `Formatters` — bytes, speed, ETA (reuse semantics from `net.py`).
- `service` — Android layer:
  - `DownloadForegroundService` — owns the engine session, `PARTIAL_WAKE_LOCK` only while RUNNING, ongoing notification with progress + START/STOP/PAUSE actions. `onStartCommand` returns `START_NOT_STICKY` so a system kill never silently restarts a data burn.
  - `CellularGate` — `ConnectivityManager.requestNetwork(... TRANSPORT_CELLULAR + NET_CAPABILITY_INTERNET ...)`, then `bindProcessToNetwork(network)` for the session; fail with a clear message if no cellular network. Unbind on stop.
  - `NotificationHelper` — channel + actions.
- `meter` — `DataMeter`: app byte count is authoritative for progress. Separately snapshots `TrafficStats.getMobileRxBytes() + getMobileTxBytes()` at session start and reports the delta as "device mobile (approx)". UI labels it approximate and notes it may include other apps and reset on reboot.

### Screen (text sketch)

```
┌──────────────────────────────────────┐
│ Net Data Usage Reacher               │
│ ⚠ Burns real mobile data. Carrier    │
│   may throttle before target.        │
│                                      │
│ Target [ 600 ] GB                    │
│ Mode  ( ACTIVE | PASSIVE )           │
│                                      │
│        72%  ████████████░░░░         │
│   432.10 / 600.00 GB                 │
│   18.4 MB/s   elapsed 6.5h           │
│   ETA 02:31:10                       │
│   device mobile (approx): +436 GB    │
│                                      │
│   [ Stop ]        [ Pause ]          │
│                                      │
│ Sources                              │
│  tele2 10GB      OK  4/4             │
│  ovh 10Gb        FAIL 3              │
│  ...                                 │
└──────────────────────────────────────┘
```

### Threading and resources

- Workers run on a bounded coroutine dispatcher or JVM threads; 32 is the cap from the original.
- One `ByteArray(CHUNK_SIZE)` per worker, reused. No per-chunk allocation.
- Single `AtomicLong` counter; UI snapshots throttled to ~4 updates/second to avoid Compose churn.
- HTTP (not HTTPS) sources preferred: no TLS handshake/encryption CPU. HTTPS fallback kept for sources that 403 over HTTP; SSL verification handled by platform defaults, no global "disable verification" hack from the Python script.
- Wake lock released in `finally` on every exit path, including exceptions and system stop.

### Source handling

- Default list is the 8 URLs from `net.c`. They are partially dead in 2026 — app must degrade gracefully: HEAD check, skip unreachable, show status, keep going with whatever remains.
- Live HEAD check from this machine on 2026-12-04: `proof.ovh.net/files/1Gb.dat`, `/10Gb.dat`, and `speedtest.belwue.net/100M` return 200; `speedtest.ftp.otenet.gr/files/test10Gb.db` returns 403; both tele2.net URLs and both digitalocean speedtest URLs fail to connect. Dead sources must not be treated as a fatal error.
- Range requests used when server advertises `Accept-Ranges: bytes`; otherwise whole-file streaming repeated, same as `net.py`.
- No disk writes anywhere in the engine.

### Testing

- Unit: byte/speed/ETA formatters, backoff math, state-machine transitions, passive scheduler timing with a test clock.
- Instrumented / Robolectric: foreground service start/stop, notification actions, wake-lock cleanup, cellular-gate failure path.
- Engine integration test against a local fake HTTP server, using 2 sources × 2 threads; assert byte count, pause, stop, and no file writes. Never hit real internet in tests.

## Left to the builder

- Exact package name and whether to split `engine` into its own Gradle module (single module with packages is fine).
- `HttpURLConnection` vs OkHttp; default `HttpURLConnection` to limit RAM, upgrade only if range/retry handling gets ugly.
- Whether to persist target/mode in DataStore (recommended) or keep in memory for V1.
- Concrete notification action layout and Compose implementation details.
- Verification that the 8 URLs still respond before shipping defaults.
