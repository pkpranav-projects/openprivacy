# Momentum — Build Status & Requirement Tracker

Last updated: 2026-12-25  
Legend: `verified` (executed with evidence) · `implemented_unverified_device` (code compiled in APK, pending emulator/physical phone run) · `pending_external` (requires device/account/Play review)

## Gate Summary

| Gate | Status | Summary / Evidence | Remaining Gap |
|---|---|---|---|
| **Gate A** — Foundation & risk checks | `verified` | `:core-domain:test` (33/33 passed), Room schema `1.json` (44,272 B), 3-flavor isolation verified in merged manifests | Emulator widget-pin & denial-path runtime capture (1.77 GB disk free on host) |
| **Gate B** — First complete experience | `implemented_unverified_device` | Onboarding (4 stories + 8 setup steps + Skip), Kite Canvas + vector stills, Today screen, atomic Day 1 save, Glance widgets compiled in `manualDebug` (15.10 MB) | Live emulator/phone walkthrough & dark-mode screenshot capture |
| **Gate C** — Session protection | `implemented_unverified_device` | All 6 `SessionReducer` traces + 250-step property test passed; `manual`/`insights`/`assisted` isolated builds green; `MomentumAccessibilityService` compiled (`isAccessibilityTool="false"`, `canRetrieveWindowContent="false"`) | Live 3+2 min IG/YT & two-harmless-app device timing trace |
| **Gate D** — Daily ritual & widget polish | `implemented_unverified_device` | All 10 streak fixtures, DST (23h/25h), zone migration, IDL collision, clock jump tests passed; 3 responsive Glance layouts + config Activity + WorkManager refresh compiled | Multi-launcher resize/pin visual QA & Nothing Phone (3a) verification |
| **Gate E** — Projects & rewards | `implemented_unverified_device` | 8 starter paths, Watch-to-Build safe parser (A26), deterministic scorer + exclusions (A28), XP ledger (A25), earned entertainment A22–A24 tests passed; UI screens compiled | Live SAF/UI restart check on device |
| **Gate F** — Optional AI & hardening | `verified` (static/build) | `TaskDraftValidator` (A27), CSV formula escape (A31), `IntentValidator` (A35), `manualRelease` & `assistedRelease` (`10.85 MB` unsigned) + `lintVital` passed; zero `INTERNET`, zero `QUERY_ALL_PACKAGES`, zero `PreviewActivity` in release | Physical TalkBack / 200% font / battery profiling & Play Console policy review for `insights`/`assisted` |

## Verified Build & Test Evidence (2026-12-25)

| Command / Artifact | Result |
|---|---|
| `.\gradlew.bat :core-domain:test` | `BUILD SUCCESSFUL` — `33/33` passed (`RewardsPlannerAndExportTest`: 10, `SessionReducerTest`: 11, `StreakAndDayPolicyTest`: 12; 0 failures, 0 errors, 0 skipped) |
| `.\gradlew.bat :app:assembleManualDebug` | `BUILD SUCCESSFUL` — `15.20 MB` (`f6e4fbb3...`) — `v0.2.0-alpha` Living Sky UI |
| `.\gradlew.bat :app:assembleInsightsDebug` | `BUILD SUCCESSFUL` — `15.20 MB` (`9ddbce52...`) — `v0.2.0-alpha` Living Sky UI |
| `.\gradlew.bat :app:assembleAssistedDebug` | `BUILD SUCCESSFUL` — `15.32 MB` (`72513fdc...`) — `v0.2.0-alpha` Living Sky UI |
| `.\gradlew.bat :app:assembleManualRelease` | `BUILD SUCCESSFUL` (incl. `lintVitalManualRelease`) — `10.90 MB` unsigned (`5a6ae3ad...`) |
| `.\gradlew.bat :app:assembleInsightsRelease` | `BUILD SUCCESSFUL` (incl. `lintVitalInsightsRelease`) — `10.90 MB` unsigned (`38a3143f...`) |
| `.\gradlew.bat :app:assembleAssistedRelease` | `BUILD SUCCESSFUL` (incl. `lintVitalAssistedRelease`) — `10.91 MB` unsigned (`43d84e77...`) |
| Room exported schema | `app/schemas/dev.momentum.daily.core.data.MomentumDatabase/1.json` (`44,272` bytes) |
| Merged manifests (`manualRelease`, `insightsRelease`, `assistedRelease`) | Verified: `versionName="0.2.0-alpha"`, `versionCode="2"`, `targetSdk=36`, `minSdk=26`, `allowBackup="false"`, zero `INTERNET`, zero `QUERY_ALL_PACKAGES` permission, zero `SYSTEM_ALERT_WINDOW`, zero exact-alarm permissions; `insightsRelease` adds `PACKAGE_USAGE_STATS` only (`MomentumAccessibilityService=false`) |

### Bugs Found & Fixed During Verification
1. `PersonalizationEngine.kt`: `Double until` range replaced with explicit `exploreRoll >= 0.0 && exploreRoll < epsilon`.
2. `SessionEngine.kt`: `Set.takeLast` replaced with `.toList().takeLast(MAX_PROCESSED_IDS).toSet()`; added same-package `remainingSeconds <= 0` transition check to `EnterSelected`.
3. `RewardLedger.kt`: **A24 double-deduction bug caught by unit test** — `earnedBalanceForDay()` subtracted `reservedSeconds` alongside `spentSeconds + refundedSeconds`. Fixed to track `openReservedSeconds` (unsettled reservations only).
4. `StreakAndDayPolicyTest.kt`: Updated IDL repeated-label test from 1969 epoch `50ms` to a real `2026-12-10` UTC instant spanning Auckland/Honolulu.
5. `SessionCoordinator.kt` / `TodayScreen.kt`: Fixed cross-module smart cast on `groupId` and moved `MomentumTheme.reduceMotion` read outside `LaunchedEffect`.
6. `gradle.properties`: Lowered daemon heap (`-Xmx1280m`, `org.gradle.workers.max=1`) after parallel dexing exited on constrained host RAM.

## Requirement Matrix (A01–A36)

| ID | Status | Evidence / Remaining Gap |
|---|---|---|
| A01 | `implemented_unverified_device` | Offline-first code & zero `INTERNET` manifest verified; run airplane-mode install on device |
| A02 | `implemented_unverified_device` | Step persistence + Nav3 `rememberNavBackStack` compiled; test process kill on device |
| A03 | `implemented_unverified_device` | Story 3 practice uses local UI state only (zero DB writes) |
| A04 | `implemented_unverified_device` | Validation + `savingInFlight` + Room `UNIQUE occurrenceId`; `MomentumDatabaseTest` written, pending device run |
| A05 | `implemented_unverified_device` | `MomentumDatabase.withTransaction` preserves draft on error |
| A06 | `implemented_unverified_device` | `concurrentCompletionsProduceOneDailyCredit` written in `MomentumDatabaseTest`, pending device run |
| A07 | `verified` (domain) | `StreakAndDayPolicyTest` (Mon–Sat + grace off + replenish tests passed) |
| A08 | `verified` (domain) | DST 23h/25h, pending zone change, migration gap, IDL reuse, clock-jump tests passed |
| A09 | `verified` (domain) | `SessionReducerTest` reboot changed-`bootId` test passed; live reboot pending |
| A10 | `implemented_unverified_device` | `IntentValidator` + `WidgetStateResolver` read live repo on launch |
| A11 | `implemented_unverified_device` | `WidgetConfigEntity` per-`appWidgetId` style/privacy compiled |
| A12 | `implemented_unverified_device` | Complete static vector drawables (`kite_*.xml`) + periodic WorkManager refresh |
| A13 | `implemented_unverified_device` | Post-commit outbox `cancel_today_reminder` wired to `ReminderCoordinator` |
| A14 | `verified` (domain) | `SessionReducerTest` trace 1 (`180s + 120s = 300s`, 1 limit screen) passed |
| A15 | `verified` (domain) | `SessionReducerTest` traces 2 & 3 (excluded Maps, 45s screen lock) passed |
| A16 | `implemented_unverified_device` | In-process `SessionCoordinator` deadline + honest manual fallback label; live background test pending |
| A17 | `verified` (domain) | `SessionReducerTest` trace 6 (`PermissionLost` removes intervention & downgrades coverage) |
| A18 | `verified` (domain) | `SessionReducerTest` split-screen ambiguous target fails open |
| A19 | `verified` (domain) | `SessionReducerTest` overnight Friday 22:00 → Saturday 07:00 schedule test passed |
| A20 | `implemented_unverified_device` | `LauncherAppCatalog.isInstalled()` & `MY_PACKAGE_REPLACED` handler compiled |
| A21 | `verified` (domain) | `SessionReducerTest` trace 5 (duplicated 2-min extend + stale deadline rejected) |
| A22 | `verified` (domain) | `RewardsPlannerAndExportTest` (`14m -> 0, +1m -> 5, +60m -> 25`) passed |
| A23 | `verified` (domain) | `RewardsPlannerAndExportTest` (`120m -> capped at 30m`) passed |
| A24 | `verified` (domain) | Fixed open-reservation bug; partial settle, duplicate settle, midnight expiry passed |
| A25 | `verified` (domain) | `RewardsPlannerAndExportTest` (shared activity ID awards single highest XP rate) passed |
| A26 | `verified` (domain) | `RewardsPlannerAndExportTest` (`javascript:` + `<script>` blocked/sanitized) passed |
| A27 | `verified` (domain) | `RewardsPlannerAndExportTest` (`TaskDraftValidator` rejects bad JSON/duration) passed |
| A28 | `verified` (domain) | `RewardsPlannerAndExportTest` (excluded item absent even if pinned or bandit-favored) passed |
| A29 | `implemented_unverified_device` | `LocalReduceMotion`, tabular digits, non-color strip, 48dp+ controls, TalkBack semantics; manual audit pending |
| A30 | `implemented_unverified_device` | `eraseEverything()` clears DB/DataStore/workers/reminders/widgets; `eraseAllClearsAllTables` written |
| A31 | `verified` (domain) | `RewardsPlannerAndExportTest` (`=`, `+`, `-`, `@`, `\t` prefixed with `'`) passed |
| A32 | `implemented_unverified_device` | `InsightsMetricsCalculator` returns honest coverage note when off/no baseline |
| A33 | `implemented_unverified_device` | Independent toggles for mascot, streak, XP, earned entertainment compiled |
| A34 | `verified` (domain) | `StreakAndDayPolicyTest` gap reset & `DailyReminderWorker` non-backlog scheduling |
| A35 | `verified` (domain) | `RewardsPlannerAndExportTest` (`IntentValidator` rejects `mint`/`award_xp`/`grant_pass`) passed |
| A36 | `verified` (manifest) | `manualRelease` & `assistedRelease` merged manifests audited directly |

## Unverified External Gaps (Honest Handoff)

- **Demo video & live Android 14 verification completed (2026-12-25):** Booted an API 34 Google APIs emulator (hardware GPU mode), verified onboarding Stories 1–4, Dream starter creation, saving real Day 1 win (`Start a 5-min quiz` → `1 day ★`), Focus circular countdown ring (Light & Dark), Break choices, Progress (`1d`, `1` grace left, `Level 1 · 10 XP`), and Settings Dark Sky Mode.
- **Critical live QA bugs found & fixed:**
  1. `ProjectDao` used `@Insert(onConflict = REPLACE)`, which triggered SQLite `DELETE` + `ON DELETE CASCADE` on child `milestones`/`tasks` whenever `projects.lastContextSummary` or notes updated. Fixed via Room `@Upsert`.
  2. `OnboardingScreen.kt`: centered progress dots via `Box`, tightened Story 2 buttons + legend dots, added Story 1 warning pill & Story 4 mini 7-day strip.
  3. `FocusScreen.kt`: added calm circular countdown arc around tabular `MM:SS`.
  4. `Theme.kt`: dynamic light/dark status & navigation bar icon coloring; `Components.kt`: active ring on today's open circle; `ProgressScreen.kt`: singular/plural `"1 saved output"`.
  5. Built all 6 `v0.2.0-alpha` APKs sequentially (`manual`, `insights`, `assisted` × `debug` + unsigned `release`, including `lintVital`) with the new Living Sky UI (`SkyBackdrop.kt`, `MotionPrimitives.kt`, breathing/interactive `KiteCompanion`, frosted glass `MomentumPanel`, floating `MomentumBottomDock`, gradient Focus ring + halo + orbiting orb, sea-teal Rest mode), Dark Sky `LocalContentColor` fix, zero-recomposition draw-phase animation refactor, and zero-flash splash (`splashScreen.setKeepOnScreenCondition`). Live Android 14 QA verified `ProjectDao` `@Upsert` (both milestones + all 3 tasks intact after saving), singular `"1 saved output"`, Living Sky Stories 1 & 2, Today celebration sky, Focus ring, Sea-Teal Rest, and Dark Sky Mode (`Progress` + `Story 1` twinkling stars).
- **Final demo video:** `demo/momentum_demo.mp4` (`49.60s`, `1280×720`, 30 fps, H.264 `yuv420p`, `892 KB`, `+faststart`, SHA-256 `dc4285d07b2ea39f959cf0cd202605f1ebd672dbe5c7b391d347a2b6ff65de56`).
- **Remaining external gaps:** Instrumented Room tests (`MomentumDatabaseTest`), live Glance widget launcher resize/pin QA, TalkBack/200% font audit, Nothing Phone (3a) physical testing, second launcher, Android 12/13/16 multi-OS matrix, battery profiling, and Google Play Console policy review for `insights`/`assisted`.
