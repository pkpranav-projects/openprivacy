# Momentum — Developer Extension Guide

Business logic is isolated strictly in `:core-domain` so you never have to scatter rules across Compose screens or widgets.

## 1. Adjust Break, Resume Gap, Extension, or Escalation Rules

Edit defaults in `core-domain/src/main/kotlin/dev/momentum/daily/domain/SessionEngine.kt`:
- `AppGroupRule`: `defaultBreakSeconds` (300 s), `resumeGapSeconds` (90 s), `extensionSeconds` (120 s), `maxExtensionsPerBreak` (1).
- `RapidReturnTracker.shouldSuggestStrongerPause()`: currently 3 returns in 10 min (`600_000L`) OR 3 distinct apps in 5 min (`300_000L`).
- `InsightsMetricsCalculator.INTENTION_TOLERANCE_SECONDS`: currently `15`.
- Re-run `.\gradlew.bat :core-domain:test --tests "*SessionReducerTest*"`.

## 2. Add a New Project Starter Template

Edit `core-domain/src/main/kotlin/dev/momentum/daily/domain/PlannerAndTemplates.kt`:
- Append a `StarterTemplate` entry to `StarterTemplates.requiredPaths` (or `additionalInterestTemplates`).
- Include finite `milestones` with observable `finishCondition`s and tasks spanning `2`, `5–10`, and `20–60` minutes with `expectedOutput`, `smallerOption`, and `nextStep`.
- Optionally add keyword matching inside `StarterTemplates.suggestForDream()`.

## 3. Add a New Kite Mascot Pose

1. Add the enum value to `KitePose` in `app/src/main/kotlin/dev/momentum/daily/core/design/KiteCompanion.kt`.
2. Add its wing/tilt/eye/prop branch inside `KiteCompanion(...)` (keep left-fin notch, eye spacing, and gold tail star consistent with `assets/svg/kite_model_sheet.svg`).
3. Create a matching static Android Vector Drawable `app/src/main/res/drawable/kite_<pose>.xml` and map it in `drawableForState()` inside `MomentumGlanceWidget.kt`.

## 4. Change Streak, Grace, or XP Policy

- **Streak / Grace:** Edit `StreakPolicy` defaults (`graceEnabled`, `maxGraceBalance`, `replenishEarnedDaysRequired`, `minQualifyingActiveSeconds`) in `StreakEngine.kt` and update fixtures in `StreakAndDayPolicyTest.kt`.
- **XP / Levels:** Edit `XpRates` and `BenefitLedger.xpForActivity()` in `RewardLedger.kt`.
- **Earned Entertainment:** Edit `EarnedEntertainmentPolicy` defaults (must remain `enabled = false` by default per product policy) in `RewardLedger.kt`.
- Always export a new Room schema version + write an explicit `Migration` in `MomentumMigrations.kt` if any entity column changes — never enable destructive migration fallback.
