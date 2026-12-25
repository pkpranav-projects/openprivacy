# Momentum

**Choose where the next five minutes go.**

Momentum is a **100% offline, privacy-first native Android digital wellbeing app** with an original sky-manta companion (**Kite**). It helps adults pause scrolling intentionally, start tiny real project steps, take guilt-free rest breaks, and keep a trustworthy daily streak — with **zero account, zero tracking, zero ads, and zero `INTERNET` permission.**

[![Release](https://img.shields.io/badge/release-v0.1.0--alpha-blue)](https://github.com/pkpranav-projects/openprivacy/releases/tag/v0.1.0-alpha)
[![Android](https://img.shields.io/badge/Android-8.0%2B%20(API%2026--36)-3DDC84?logo=android&logoColor=white)](https://github.com/pkpranav-projects/openprivacy/releases)
[![Offline](https://img.shields.io/badge/permissions-zero%20INTERNET-0F766E)](#privacy--permission-isolation)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)

> **Download latest alpha builds & demo video:** [Releases → v0.1.0-alpha](https://github.com/pkpranav-projects/openprivacy/releases/tag/v0.1.0-alpha)  
> **Watch the 57-second demo:** [demo/momentum_demo.mp4](demo/momentum_demo.mp4) (`1280×720`, 30 fps, H.264, `1.01 MB` — recorded on Android 14 emulator)

---

## Screenshots

| Shared Break Story | Today (Light) | Today (Dark Sky) | Active Focus | Break Choices |
| :---: | :---: | :---: | :---: | :---: |
| ![Shared break demo](docs/screenshots/story2_shared_break.png) | ![Today screen light mode](docs/screenshots/today_light_day1.png) | ![Today screen dark sky mode](docs/screenshots/today_dark_day1.png) | ![Focus countdown ring dark mode](docs/screenshots/focus_dark_ring.png) | ![Accessible break choices](docs/screenshots/break_choices.png) |

---

## Why Momentum?

Most screen-time apps rely on punitive blockers, noisy charts, cloud accounts, or streak guilt. Momentum focuses on the exact transition between drifting and choosing:

- **One shared break timer across app groups** — spend 3 minutes in a photo app and switch to a video app; the same 5-minute timer continues instead of resetting.
- **Calm 4-story + 8-step onboarding** — interactive demos show the shared break and guilt-free rest choices before asking for any setup; you can skip straight in with zero permissions.
- **Kite, your quiet sky manta** — custom vector and Canvas companion with toggleable visibility and reduced-motion support.
- **Trustworthy daily streak & grace days** — monotonic + day-policy engine tested across DST transitions (23h/25h days), timezone migration gaps, International Date Line repeats, clock jumps, and reboots.
- **Tiny steps & starter projects** — 8 complete finite starter paths, reorder/archive/delete, plus safe **Watch-to-Build** URL/text parsing (blocks `javascript:` and strips markup).
- **Accessible, non-guilt rest choices** — rank calm alternatives by expressed need (*I need rest*, *Stressed*, *Lonely*, *Bored*, *Avoiding a task*) with pinned/excluded items, optional feedback, and a free quiet pause.
- **XP, real-world rewards shelf & optional earned entertainment** — integer-second ledger with strict deduplication, daily caps, and open-reservation accounting.
- **3 responsive Jetpack Glance home-screen widgets** — Compact 2×2, Wide 4×2, and Large 4×3/4×4 using static vector Kite stills and per-widget privacy modes.
- **Full local data ownership** — SAF JSON/CSV export (with formula-injection escaping), Diagnostics view, and one-tap **Erase everything**.

---

## Privacy & Permission Isolation

Momentum is built in three **strictly isolated Android product flavors**. You pick the level of access you want — or none at all:

| Flavor | Package ID | Sensitive Permissions | Capabilities |
| --- | --- | --- | --- |
| **`manual`** *(recommended default)* | `dev.momentum.daily.manual` | **None** (`POST_NOTIFICATIONS` optional runtime only) | Full onboarding, projects, Watch-to-Build, manual focus/rest timers, streak, widgets, rewards, export/erase |
| **`insights`** | `dev.momentum.daily.insights` | `PACKAGE_USAGE_STATS` (optional special access) | Everything in `manual` + bounded read-only `UsageStatsManager` summaries |
| **`assisted`** | `dev.momentum.daily` | `PACKAGE_USAGE_STATS` + optional `AccessibilityService` (`isAccessibilityTool="false"`, `canRetrieveWindowContent="false"`) | Everything in `insights` + deterministic opt-in pause screen for user-chosen app groups (`typeWindowStateChanged` only; unrelated packages discarded immediately without reading screen text) |

**Never requested by any flavor:**
- `INTERNET`
- `QUERY_ALL_PACKAGES` (uses scoped `<queries>` for `LAUNCHER` / `HOME` only)
- `SYSTEM_ALERT_WINDOW`
- `SCHEDULE_EXACT_ALARM` / `USE_EXACT_ALARM`
- `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`
- `BIND_NOTIFICATION_LISTENER_SERVICE`
- `USE_FULL_SCREEN_INTENT`

Also enforces `allowBackup="false"` and excludes sensitive data in `backup_rules.xml` / `data_extraction_rules.xml`. Transitive permissions merged by `androidx.work:work-runtime-ktx` (`WAKE_LOCK`, `ACCESS_NETWORK_STATE`, `RECEIVE_BOOT_COMPLETED`, `FOREGROUND_SERVICE`) are documented in [docs/privacy-data-inventory.md](docs/privacy-data-inventory.md).

---

## Installing Alpha APKs

1. Grab an APK from [Releases (`v0.1.0-alpha`)](https://github.com/pkpranav-projects/openprivacy/releases/tag/v0.1.0-alpha):
   - **`app-manual-debug.apk`** — easiest side-load install with zero sensitive permissions.
   - **`app-insights-debug.apk`** — adds optional read-only Usage Access summaries.
   - **`app-assisted-debug.apk`** — adds optional pause assistance (`AccessibilityService` off by default until you read the disclosure and enable it in Android Settings).
   - `*-release-unsigned.apk` builds are included for static/manifest inspection and local signing (they are **unsigned** and cannot be installed directly without signing with your own keystore).
2. Side-load via `adb`:
   ```bash
   adb install -r app-manual-debug.apk
   ```
   Or copy the debug APK to an Android 8.0+ device and allow installation from your file manager/browser.
3. Verify checksums against the SHA-256 hashes published in the release notes.

---

## Architecture & Module Layout

```text
.
├── core-domain/          # Pure Kotlin/JVM domain engine (zero Android deps)
│   └── src/main/kotlin/  # DayPolicy, StreakEngine, SessionEngine, RewardLedger,
│                         # PlannerAndTemplates, PersonalizationEngine,
│                         # WidgetAndExport, CorePreferences
├── app/                  # Native Android app (Compose + Material 3 + Room + Glance)
│   ├── schemas/          # Exported Room schema v1 (1.json, 19 entities)
│   └── src/
│       ├── main/         # UI features, Room DB, platform coordinators, widgets, res/
│       ├── manual/       # Isolated zero-permission manifest & factory
│       ├── insights/     # Isolated UsageStats manifest & factory
│       ├── assisted/     # Isolated optional AccessibilityService manifest & config
│       └── androidTest/  # Room concurrency & erase-all instrumentation tests
├── assets/               # Kite model sheet SVG & 11 pose SVGs
├── demo/                 # Verified 57s H.264 Android 14 demo video
└── docs/                 # Architecture, policy audit, privacy inventory, QA & screenshots
```

### Tech Stack
- **Language / Build:** Kotlin `2.4.0`, Gradle `9.6.0`, AGP `9.5.3`, KSP `2.3.16`
- **SDK Targets:** `compileSdk = 37`, `targetSdk = 36`, `minSdk = 26` (Android 8.0+)
- **UI:** Jetpack Compose BOM `2026.02.01`, Material 3, Navigation 3 `1.2.2`, Core SplashScreen `1.2.0`
- **Data & Background:** Room `2.8.5`, DataStore `1.3.0`, WorkManager `2.10.5`, Kotlinx Serialization `1.11.0`, Coroutines `1.11.0`
- **Widgets:** Jetpack Glance `1.2.0`

---

## Build & Test From Source

Requires JDK 17 and Android SDK (`compileSdk 37`).

```powershell
# Pure Kotlin domain unit tests (33 tests covering A07–A09, A14–A19, A21–A28, A31, A34, A35)
.\gradlew.bat :core-domain:test

# Assemble debug APKs (run sequentially on low-RAM machines)
.\gradlew.bat :app:assembleManualDebug --max-workers=1
.\gradlew.bat :app:assembleInsightsDebug --max-workers=1
.\gradlew.bat :app:assembleAssistedDebug --max-workers=1

# Assemble unsigned release APKs (runs lintVital)
.\gradlew.bat :app:assembleManualRelease --max-workers=1
.\gradlew.bat :app:assembleInsightsRelease --max-workers=1
.\gradlew.bat :app:assembleAssistedRelease --max-workers=1

# Instrumented Room tests (requires connected device/emulator)
.\gradlew.bat :app:connectedManualDebugAndroidTest
```

> **Tip:** `gradle.properties` is tuned conservatively (`-Xmx1280m`, `org.gradle.workers.max=1`) so builds complete reliably on 16 GB Windows laptops without daemon OOMs.

---

## Verification Status & Honest Gaps

**Verified:**
- `:core-domain:test`: **33 / 33 passed** (`RewardsPlannerAndExportTest`: 10, `SessionReducerTest`: 11, `StreakAndDayPolicyTest`: 12; 0 failures).
- All 6 APKs (`manual`, `insights`, `assisted` × `debug` + unsigned `release`) built cleanly with `lintVital` enabled, including the critical Room `ProjectDao` `@Upsert` fix (preventing `ON DELETE CASCADE` from wiping child milestones/tasks on project updates) and live-QA UI polish.
- Merged release manifests audited: `targetSdkVersion="36"`, `minSdkVersion="26"`, `allowBackup="false"`, zero `INTERNET`, zero `QUERY_ALL_PACKAGES`, zero `SYSTEM_ALERT_WINDOW`, zero exact-alarm permissions, zero `debuggable` or `PreviewActivity` entries.
- Live Android 14 (API 34) emulator QA captured and verified onboarding Stories 1–4, Dream starter creation, Day 1 win persistence, Focus circular countdown ring (Light & Dark Sky Mode), Break choices, Progress, and Settings. Demo video: [demo/momentum_demo.mp4](demo/momentum_demo.mp4) (`57.00s`, `1280×720`, H.264, `1.01 MB`).

**Not yet verified / alpha limitations:**
- Release APKs are **unsigned** (`*-release-unsigned.apk`); this is **not** a Google Play submission, and no Play Store approval is claimed for `insights` or `assisted`.
- Post-`@Upsert` on-device project-detail re-capture and singular `"1 saved output"` visual re-capture have not yet been re-run on the emulator.
- Instrumented `MomentumDatabaseTest` (`connected*AndroidTest`) has not yet been executed on a device/emulator.
- Physical device matrix (Nothing Phone (3a), Android 12/13/16, second launcher widget resize/pin QA), TalkBack / 200% font visual audit, and battery profiling remain pending.
- Live 3 min + 2 min cross-app pause testing with two real apps on physical hardware remains pending (covered today by deterministic `SessionReducerTest` trace 1).

See [docs/build-status.md](docs/build-status.md) for the full A01–A36 requirement matrix.

---

## Documentation

- [Product Requirements Map](docs/product.md)
- [Build Status & A01–A36 Tracker](docs/build-status.md)
- [Architecture & State Machine](docs/architecture.md)
- [Platform Decisions & Policy Audit](docs/platform-decisions.md)
- [Privacy & Data Inventory](docs/privacy-data-inventory.md)
- [Design Tokens & Kite Art Guide](docs/design-tokens.md)
- [Widget State Sheet & Device Matrix](docs/widget-state-sheet.md)
- [Manual QA Guide](docs/manual-qa-guide.md)
- [Developer Extension Guide](docs/developer-guide.md)
- [Visual Assets README](assets/README.md)

---

## License

Released under the [MIT License](LICENSE) © 2026 `pkpranav-projects`.
