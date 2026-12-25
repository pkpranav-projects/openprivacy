# Momentum

**Choose where the next five minutes go.**

Momentum is a **100% offline, privacy-first native Android digital wellbeing app** with an original animated sky-manta companion (**Kite**). It helps adults pause scrolling intentionally, start tiny real project steps, take guilt-free rest breaks, and keep a trustworthy daily streak — wrapped in a **living, mood-reactive sky UI** with **zero account, zero tracking, zero ads, and zero `INTERNET` permission.**

[![Release](https://img.shields.io/badge/release-v0.2.0--alpha-blue)](https://github.com/pkpranav-projects/openprivacy/releases/tag/v0.2.0-alpha)
[![Android](https://img.shields.io/badge/Android-8.0%2B%20(API%2026--36)-3DDC84?logo=android&logoColor=white)](https://github.com/pkpranav-projects/openprivacy/releases)
[![Offline](https://img.shields.io/badge/permissions-zero%20INTERNET-0F766E)](#privacy--permission-isolation)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)

> **Download latest alpha builds & demo video:** [Releases → v0.2.0-alpha](https://github.com/pkpranav-projects/openprivacy/releases/tag/v0.2.0-alpha)  
> **Watch the 49.6-second demo:** [demo/momentum_demo.mp4](demo/momentum_demo.mp4) (`1280×720`, 30 fps, H.264, `892 KB` — recorded on Android 14 emulator)

---

## Screenshots (`v0.2.0-alpha` Living Sky UI)

| Today (Celebration Sky) | Active Focus Ring | Sea-Teal Rest Mode | Dark Sky Onboarding | Dark Sky Progress |
| :---: | :---: | :---: | :---: | :---: |
| ![Today celebration sky](docs/screenshots/today_celebration_light.png) | ![Active Focus gradient ring](docs/screenshots/focus_ring_light.png) | ![Sea-teal break choices](docs/screenshots/break_teal.png) | ![Dark sky mode story 1](docs/screenshots/story1_dark_sky.png) | ![Dark sky mode progress](docs/screenshots/progress_dark_sky.png) |

| Living Sky Story 1 | Shared Break Story 2 |
| :---: | :---: |
| ![Story 1 animated mini-feed](docs/screenshots/story1_living_sky.png) | ![Story 2 gradient shared break](docs/screenshots/story2_shared_break.png) |

---

## What's New in `v0.2.0-alpha`

- **Living atmospheric sky backdrop (`SkyBackdrop.kt`):** mood-reactive multi-stop sky gradients (`MORNING`, `DAYLIGHT`, `FOCUS`, `REST`, `CELEBRATION`) with drifting radial aurora orbs, parallax cloud ribbons, twinkling 4-point Kite stars (Dark Sky Mode), sunlit drifting motes (Light Mode), and a rolling horizon silhouette.
- **Breathing, interactive Kite (`KiteCompanion.kt`):** continuous gentle float, soft wing-flap breathing, traveling ribbon-tail sway, natural periodic eye blinks, twinkling tail star, glowing halo, and tap-to-flutter interaction.
- **Dimensional frosted UI & motion (`Components.kt`, `MotionPrimitives.kt`):** frosted glass cards with specular rim highlights, gradient pill CTAs with spring press bounce, pulsing protection status dot, glowing `SevenDayStatusStrip`, gradient `MomentumProgressBar`, floating frosted pill bottom dock, staggered spring entrances, and one-shot `StarBurstOverlay` on wins.
- **Showstopper Focus & Rest screens:** sapphire-to-gold gradient sweep countdown ring with ambient outer glow, orbiting white tip orb, soft center halo, and concentric `BreathingRippleHalo` waves — smoothly cross-fading to sea-teal mist when tapping *"I need a break"*.
- **Smooth navigation & zero-flash cold start:** fade + slide `NavDisplay` transitions and `SplashScreen.setKeepOnScreenCondition` so returning users never see an onboarding flash.
- **Zero-recomposition ambient animation:** every infinite animation state is read strictly in draw/layer phase (`Canvas`, `drawBehind`, `graphicsLayer`) so idle animations trigger **0 full-tree Compose recompositions per frame**.
- **Strict `reduceMotion` honoring:** both the in-app toggle and Android's system animation scale cleanly pause motion and fall back to serene static layers.
- **Fixed Dark Sky Mode text contrast:** explicitly provided `LocalContentColor` inside `SkyBackdrop`, `MomentumPanel`, and transparent `Scaffold`.

---

## Why Momentum?

- **One shared break timer across app groups** — spend 3 minutes in a photo app and switch to a video app; the same 5-minute timer continues instead of resetting.
- **Calm 4-story + 8-step onboarding** — interactive demos show the shared break and guilt-free rest choices before asking for any setup; skip straight in with zero permissions.
- **Trustworthy daily streak & grace days** — monotonic + day-policy engine tested across DST transitions (23h/25h days), timezone migration gaps, International Date Line repeats, clock jumps, and reboots.
- **Tiny steps & starter projects** — 8 complete finite starter paths, reorder/archive/delete, plus safe **Watch-to-Build** URL/text parsing (blocks `javascript:` and strips markup).
- **Accessible, non-guilt rest choices** — rank calm alternatives by expressed need with pinned/excluded items, optional feedback, and a free quiet pause.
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
`INTERNET`, `QUERY_ALL_PACKAGES` (scoped `<queries>` for `LAUNCHER`/`HOME` only), `SYSTEM_ALERT_WINDOW`, `SCHEDULE_EXACT_ALARM` / `USE_EXACT_ALARM`, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, `BIND_NOTIFICATION_LISTENER_SERVICE`, or `USE_FULL_SCREEN_INTENT`.

Enforces `allowBackup="false"` and excludes sensitive data in `backup_rules.xml` / `data_extraction_rules.xml`. Transitive permissions merged by `androidx.work:work-runtime-ktx` (`WAKE_LOCK`, `ACCESS_NETWORK_STATE`, `RECEIVE_BOOT_COMPLETED`, `FOREGROUND_SERVICE`) are documented in [docs/privacy-data-inventory.md](docs/privacy-data-inventory.md).

---

## Installing Alpha APKs

1. Grab an APK from [Releases (`v0.2.0-alpha`)](https://github.com/pkpranav-projects/openprivacy/releases/tag/v0.2.0-alpha):
   - **`app-manual-debug.apk`** — easiest side-load install with zero sensitive permissions.
   - **`app-insights-debug.apk`** — adds optional read-only Usage Access summaries.
   - **`app-assisted-debug.apk`** — adds optional pause assistance (`AccessibilityService` off by default until you read the disclosure and enable it in Android Settings).
   - `*-release-unsigned.apk` builds are included for static/manifest inspection and local signing (they are **unsigned** and cannot be installed directly without signing with your own keystore).
2. Side-load via `adb`:
   ```bash
   adb install -r app-manual-debug.apk
   ```
3. Verify checksums against `SHA256SUMS.txt` in the release notes.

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
│       ├── main/         # core/design (SkyBackdrop, MotionPrimitives, KiteCompanion,
│       │                 # Components, Theme), features, Room DB, widgets, res/
│       ├── manual/       # Isolated zero-permission manifest & factory
│       ├── insights/     # Isolated UsageStats manifest & factory
│       ├── assisted/     # Isolated optional AccessibilityService manifest & config
│       └── androidTest/  # Room concurrency & erase-all instrumentation tests
├── assets/               # Kite model sheet SVG & 11 pose SVGs
├── demo/                 # Verified 49.6s H.264 Android 14 demo video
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
# Pure Kotlin domain unit tests (33/33 passing)
.\gradlew.bat :core-domain:test

# Assemble debug APKs (run sequentially on low-RAM machines)
.\gradlew.bat :app:assembleManualDebug --max-workers=1
.\gradlew.bat :app:assembleInsightsDebug --max-workers=1
.\gradlew.bat :app:assembleAssistedDebug --max-workers=1

# Assemble unsigned release APKs (runs lintVital)
.\gradlew.bat :app:assembleManualRelease --max-workers=1
.\gradlew.bat :app:assembleInsightsRelease --max-workers=1
.\gradlew.bat :app:assembleAssistedRelease --max-workers=1
```

---

## Verification Status & Honest Gaps

**Verified:**
- `:core-domain:test`: **33 / 33 passed** (unchanged pure domain engine).
- All 6 `v0.2.0-alpha` APKs built cleanly with `lintVital` enabled on all 3 release flavors.
- Live Android 14 (API 34) visual QA verified: Living Sky Stories 1 & 2, Today golden celebration sky + floating frosted dock, Focus gradient sweep ring + glowing tip orb + Kite, Sea-Teal Rest mode, **`ProjectDao` `@Upsert` fix** (both milestones and all 3 tasks intact after saving output!), **`1 saved output`** singular grammar, and **Dark Sky Mode** crisp contrast (`Progress` + `Story 1` with twinkling 4-point stars).
- Zero-recomposition animation refactor completed (all infinite transitions read strictly in draw/layer phase).
- Merged release manifests audited: `targetSdk=36`, `minSdk=26`, `allowBackup="false"`, zero forbidden `<uses-permission>` entries (`INTERNET`, `QUERY_ALL_PACKAGES`, `SYSTEM_ALERT_WINDOW`, exact alarms).

**Not yet verified / alpha limitations:**
- Release APKs are **unsigned** (`*-release-unsigned.apk`); no Google Play submission or approval is claimed.
- On-device **cold-start zero-flash** check after adding `splashScreen.setKeepOnScreenCondition` and steady-frame rate / battery profiling on physical hardware remain open.
- Instrumented `MomentumDatabaseTest` (`connected*AndroidTest`), physical device matrix (Nothing Phone (3a), Android 12/13/16, second launcher widget resize/pin QA), TalkBack / 200% font visual audit, and live two-app 3+2 min cross-app pause testing remain open.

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
