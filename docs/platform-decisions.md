# Momentum — Platform Decisions & Policy Audit

**Recorded:** 2026-12-25  
**Workspace:** `Momentum/` (`dev.momentum.daily`)  
**Principle:** Choose current Google Play policy compliance, informed user control, and the least privileged working API. Keep sensitive capabilities isolated by build flavor so lower-privilege builds cannot merge unused permissions or services.

## 1. SDK, Toolchain & Library Decisions

| Component | Chosen Version | Source / Evidence | Rationale |
|---|---|---|---|
| `compileSdk` | `37` (Android 17 SDK installed) | Local SDK `platforms/android-37.0`; Glance 1.2.0 KB doc recommends `compileSdk = 37` | Supports Glance 1.2.0 and latest API checks while compiling cleanly |
| `targetSdk` | `36` (Android 16) | Official KB `kb://android/google/play/requirements/target-sdk` (effective Aug 31, 2026: new apps & updates must target API 36+) | Meets current Google Play requirement without opting into beta OS behavior changes |
| `minSdk` | `26` (Android 8.0) | Master brief §14; Glance & AppWidget pinning require API 26+ | Covers `requestPinGlanceAppWidget`, `java.time`, notification channels, adaptive icons |
| AGP | `9.5.3` | Cached in `~/.gradle/caches`; built-in Kotlin support enabled | Avoids redundant `kotlin-android` plugin conflicts and saves disk space |
| Gradle Wrapper | `9.6.0-bin` | Cached in `~/.gradle/wrapper/dists` (`sha256: bbaeb2fef8710818cf0e261201dab964c572f92b942812df0c3620d62a529a01`) | Reuses unpacked distribution (~150 MB saved) |
| Kotlin | `2.4.0` | Cached compiler; AGP 9 built-in Kotlin + Compose compiler plugin | Single consistent Kotlin version across `:core-domain` and `:app` |
| KSP | `2.3.16` | Maven Central `maven-metadata.xml` (standalone KSP2) | Required for Room 2.8.5 code generation without KAPT |
| Compose BOM | `2026.02.01` | Cached in `~/.gradle/caches` | Stable Compose UI/Foundation/Animation/Material 3 alignment |
| Navigation 3 | `1.2.2` | Google Maven `maven-metadata.xml` (`navigation3-runtime`, `navigation3-ui`) | Type-safe `@Serializable` `NavKey` routing with state restoration |
| Room | `2.8.5` | Google Maven `maven-metadata.xml` | Stable AndroidX SQLite persistence with schema export and migration testing |
| DataStore Preferences | `1.3.0` | Google Maven `maven-metadata.xml` | Typed lightweight UI/widget metadata; never a duplicate streak store |
| Glance | `1.2.0` | Official KB & Google Maven (`glance-appwidget`, `glance-material3`) | Modern `provideGlance` session architecture + `SizeMode.Responsive` + pin API |
| WorkManager | `2.10.5` | Cached in `~/.gradle/caches` | Deferrable best-effort widget rollover/day-part refresh & repair |
| Core SplashScreen | `1.2.0` | Google Maven `maven-metadata.xml` | Consistent Android 8–16 splash handoff with original Kite mark |
| Coroutines / Serialization | `1.11.0` | Cached in `~/.gradle/caches` | Structured concurrency, Flow, JSON export/import & NavKey serialization |

*Verification note (2026-12-25):* AGP `9.5.3` + Gradle `9.6.0` + Kotlin `2.4.0` + KSP `2.3.16` + Room `2.8.5` + Glance `1.2.0` + Nav3 `1.2.2` **verified compatible** (`:core-domain:test` 33/33 passed, `:app:assembleManualDebug` and `:app:assembleAssistedDebug` `BUILD SUCCESSFUL`, 15.1 MB each, exported Room schema `1.json` 44,272 bytes).

### Verified Merged-Manifest Findings (2026-12-25)
- `manualDebug`: ZERO `INTERNET`, ZERO `QUERY_ALL_PACKAGES`, ZERO `PACKAGE_USAGE_STATS`, ZERO `AccessibilityService`, ZERO `SYSTEM_ALERT_WINDOW`, ZERO `SCHEDULE_EXACT_ALARM`, `allowBackup="false"`, scoped `<queries>` (`LAUNCHER`, `HOME`) only.
- `assistedDebug`: Adds `PACKAGE_USAGE_STATS` and `MomentumAccessibilityService` (`exported="false"`, `isAccessibilityTool="false"`, `canRetrieveWindowContent="false"`, `typeWindowStateChanged` only).
- Transitive library permissions from `androidx.work:work-runtime-ktx`: `WAKE_LOCK`, `ACCESS_NETWORK_STATE`, `RECEIVE_BOOT_COMPLETED`, `FOREGROUND_SERVICE` (Momentum itself never runs a polling FGS or makes network calls).
- Release manifests (`manualRelease`, `assistedRelease`) verified (2026-12-25): `debuggable`, `PreviewActivity`, and test `ComponentActivity` are **absent**; `manualRelease` (`10.85 MB` unsigned) has zero sensitive permissions and `assistedRelease` (`10.85 MB` unsigned) isolates `PACKAGE_USAGE_STATS` + `MomentumAccessibilityService`. `insightsDebug` (`15.10 MB`) has `PACKAGE_USAGE_STATS` only and no `AccessibilityService`.

## 2. Sensitive API & Google Play Policy Audit

| Capability | Policy Source Checked (2026-12-25) | Decision in Momentum | Flavor Isolation | Fallback |
|---|---|---|---|---|
| **Package visibility** (`QUERY_ALL_PACKAGES`) | Google Play sensitive permissions policy: requires core functionality proof & Play Console declaration; `<queries>` preferred | **NOT used.** Scoped `<queries>` for `ACTION_MAIN` + `CATEGORY_LAUNCHER` (app picker) and `CATEGORY_HOME` (launcher discovery) only | All flavors use scoped `<queries>` | Manual group labels if an app is invisible |
| **Usage Access** (`PACKAGE_USAGE_STATS`) | Google Play UsageStats policy: digital wellbeing core use, prominent disclosure, Play declaration | **Optional, explicit consent.** Read-only `UsageStatsManager.queryEvents` for bounded summaries & reconciliation; unrelated package names discarded immediately | Absent from `manual`; present in `insights` and `assisted` | Pure manual timers & voluntary session tracking |
| **AccessibilityService** | Google Play AccessibilityService policy: `isAccessibilityTool=true` ONLY for disability assistance; non-tools MUST omit/`false`, show prominent in-app disclosure + consent, cannot bypass `accessibilityDataSensitive`, cannot do autonomous AI actions | **Optional, isolated, strictly deterministic.** `isAccessibilityTool="false"` (omitted/false), `canRetrieveWindowContent="false"`, `accessibilityEventTypes="typeWindowStateChanged"`, `accessibilityFeedbackType="feedbackGeneric"`, NO UI tree/text/password/coordinate/notification reading, NO gesture injection, NO autonomous AI control | Absent from `manual` and `insights`; present ONLY in `assisted` behind `BuildConfig.ALLOW_ASSISTED_PROTECTION` + explicit disclosure consent | Manual mode or Usage Insights summaries only |
| **Overlay / Intervention UI** | Android overlay restrictions & fraud prevention; `SYSTEM_ALERT_WINDOW` vs `TYPE_ACCESSIBILITY_OVERLAY` | **NOT requesting `SYSTEM_ALERT_WINDOW`.** `assisted` flavor uses a strictly scoped `TYPE_ACCESSIBILITY_OVERLAY` only while the user's AccessibilityService is enabled, consent is recorded, and the target app is confidently identified as an active selected app. Immediately removed on screen off, excluded app, call, lock, permission dialog, multi-window ambiguity, or revocation | Only in `assisted` source set | Notification action / in-app Finish Break / Focus screen |
| **Background Activity Launches** | Android 10–16 BAL restrictions | Never launch Activities unexpectedly from background services. Use `TYPE_ACCESSIBILITY_OVERLAY` (in `assisted` when explicitly active) or normal notifications with direct `PendingIntent`s | All flavors | Notification-based prompt + in-app screen |
| **Foreground Services (FGS)** | Google Play FGS type declarations; no catch-all or fake `specialUse` | **No persistent FGS.** No polling service, no fake `specialUse` justification. Visible Focus/Rest timers run inside lifecycle-aware UI backed by persisted monotonic + wall-clock anchors; background completion alerts use best-effort inexact alarms/notifications | All flavors | Honest "reminder-only coverage when backgrounded" copy |
| **Exact Alarms** (`SCHEDULE_EXACT_ALARM`, `USE_EXACT_ALARM`) | Android alarm scheduling guidance | **NOT used** for streaks or reminders. Use WorkManager periodic/one-shot inexact work and `AlarmManager.setAndAllowWhileIdle` (inexact) where appropriate | All flavors | Reconcile on foreground resume, boot, date/time-zone change |
| **Notifications** (`POST_NOTIFICATIONS`) | Android 13+ runtime permission | Requested ONLY in context after user opts into reminders or alerts; generic lock-screen text; separate channels for daily reminder vs session alert | All flavors | In-app status & widget remain fully functional |
| **Network** (`INTERNET`) | Offline-first brief requirement (§15) | **NOT requested in any flavor.** Core product is 100% offline; Watch-to-Build stores shared URLs/text locally without fetching | Absent from all flavors | N/A (manual title/notes entry) |
| **Backup / Cloud Transfer** | Brief §15 privacy defaults | `android:allowBackup="false"` plus explicit `backup_rules.xml` & `data_extraction_rules.xml` excluding app DB, DataStore, and files | All flavors | Explicit user-initiated SAF JSON/CSV export |
| **Restricted Privileges** | Brief §08.7 | NEVER request device-owner, root, ADB, Shizuku, VPN, notification listener, device admin, battery exemption, or settings manipulation | Absent from all flavors | N/A |

## 3. Google Play Distribution Risk Statement

- This repository does **not** claim Google Play approval for `assisted` (`AccessibilityService`) or `insights` (`PACKAGE_USAGE_STATS`).
- Before publishing `assisted` to Play, a legal/policy review must confirm eligibility of a self-directed digital wellbeing pause using `AccessibilityService` with `isAccessibilityTool=false`, complete the Play Console Permissions Declaration Form, and record a prominent disclosure demo video.
- The `manual` flavor requires **zero** sensitive permissions and carries zero Accessibility/UsageStats declaration burden.

## 4. Widget & Animation Platform Constraints

- Glance translates Compose-like trees into `RemoteViews` hosted by external launcher apps. Arbitrary Compose `Canvas`, Lottie, Rive, and frame-by-frame polling are **not** used in widgets.
- Every widget state renders a crisp, complete static vector/drawable still (and optional bounded downsampled bitmap strictly under `6 * width * height` boot-time estimate and `maxWidthDp × maxHeightDp` in `RGB_565` / `ALPHA_8` if dynamically rasterized; our Kite widget art uses tiny Android vector drawables / small pre-sized assets well under 100 KB!).
- Signature win animation runs natively inside the Momentum app using Compose articulated path drawing; returning home displays the updated earned pose on the widget even when a launcher skips transitions.
- WorkManager periodic refresh (minimum 15 min interval; we schedule ~60 min / day-part inexact refresh + immediate `updateAll` on committed state changes) is best-effort, never exact midnight precision under Doze or force-stop.
- All widget `PendingIntent`s are explicit, immutable (`FLAG_IMMUTABLE`), validate route parameters, and can **never** directly mint a streak credit, XP, or pass.

## 5. Clock, Boot & Day Boundary Policy

- **Home ZoneId:** Persisted in Room preferences (`homeZoneId`), initialized once from `ZoneId.systemDefault()`. Changing home zone takes effect **after** the current earning day closes (`pendingHomeZoneId` + `pendingZoneEffectiveAfterDate`). Historical `EarningDay` rows retain their original `zoneId` and local date label.
- **Monotonic Earning-Day Sequence:** Each `EarningDay` has a monotonically increasing `sequenceId: Long`. Across the International Date Line or zone migrations, a repeated calendar label cannot generate a second credit, and a skipped calendar label solely from zone migration does not consume a grace day.
- **DST Handling:** Day length is computed strictly via `LocalDate.atStartOfDay(zoneId)` for consecutive dates (never `86_400` seconds).
- **Session Timing:** Active intervals on the same boot use `SystemClock.elapsedRealtime()` deltas paired with persisted `bootId` (`Settings.Global.BOOT_COUNT` with uptime-boot-epoch fallback). Wall-clock `Instant` is stored solely for calendar attribution and human timestamps; never mixed with monotonic deltas. If `bootId` changes or process dies, active intervals settle only up to last confirmed checkpoint and mark unknown gaps honestly.

## 6. Local Environment Constraints Observed

- Free disk space on `C:\`: **3.76 GB** at session start. Build kept lean (2 modules, no giant downloaded SDK images or extra AVDs, vector icons instead of `material-icons-extended`).
- Existing AVDs on host: `antigravity_bugbounty` (`Medium_Phone_2.avd`, API 34) and `cmdc_bugbounty` (`Medium_Phone.avd`, API 34). No physical Nothing Phone (3a) or second launcher attached.
- No bundled AI model weights (APK stays small, offline, fast). `LocalAiPlanner` interface reports honest unavailable status until an approved runtime & model are explicitly downloaded and verified.
