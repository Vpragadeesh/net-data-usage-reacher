# Settings Page + UI Refresh Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add a Settings tab with persisted preferences and refresh Run/History UI to a deliberate Swiss/minimal design.

**Architecture:** `Preferences` singleton over SharedPreferences exposes `StateFlow<Prefs>`; Compose screens observe it; `DownloadService` reads it at session start. No engine rewrite beyond source/thread/passive inputs.

**Tech Stack:** Kotlin, Compose Material3, SharedPreferences, existing Room-like `SQLiteOpenHelper`.

**Spec:** `docs/superpowers/specs/2026-12-04-settings-ui-refresh-design.md`

## Global Constraints

- minSdk 26, target 35, Java 17, no new permissions.
- No emoji; Material Symbols; 48dp touch targets; 8dp spacing; light/dark parity; reduced motion.
- Changes apply on next session start, not mid-run.

## Review Focus

- Theme override survives app restart. Test: write pref, force-stop, relaunch, observe theme.
- Disabled source excluded from validation. Test: disable one URL, start, check log list.
- 10-second run still recorded after history clear/export. Test: export CSV contains row.
- Battery-opt request fails gracefully on OEM. Test: catch ActivityNotFound.

---

### Task 1: Preferences singleton + theme override

**Files:** Create `data/Preferences.kt`; modify `ui/Theme.kt`, `MainActivity.kt`.
- [ ] `Prefs` data class + `Preferences` singleton with `StateFlow<Prefs>`.
- [ ] Theme mode System/Light/Dark observed by `NetTheme`.
- [ ] Verify: `assembleDebug`.

### Task 2: Settings screen

**Files:** Create `ui/SettingsScreen.kt`; modify `ui/AppScreen.kt` (third nav tab).
- [ ] Appearance, Session defaults, Sources, Notifications, History, About sections.
- [ ] Battery-opt request, CSV export, clear history.
- [ ] Verify: build + device screenshot.

### Task 3: Wire prefs into service

**Files:** Modify `service/DownloadService.kt`, `engine/DownloadEngine.kt`, `data/SessionRepository.kt`.
- [ ] Read target/mode/threads/passive/disabled/custom sources at START.
- [ ] `clearAll()` in repository.
- [ ] Verify: start session with changed threads/source; logcat shows list.

### Task 4: UI refresh

**Files:** Modify `ui/AppScreen.kt`, `ui/HistoryScreen.kt`, `ui/Theme.kt`.
- [ ] Circular progress hero, section headers, segmented mode control, compact stats, source cards.
- [ ] Verify: build, install, screenshot light + dark.

## Execution

Native execution (user said "go").
