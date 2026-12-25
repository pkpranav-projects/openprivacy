# Momentum — Architecture & State Transitions

## High-Level Data Flow

```mermaid
flowchart LR
    UI["Compose UI / Glance Widget"] --> Action["User Action or Safe Route"]
    Action --> Repo["MomentumRepository (Single Source of Truth)"]
    Action --> Coord["SessionCoordinator (Mutex Actor)"]
    Platform["ForegroundSignalSource (manual / insights / assisted)"] --> Coord
    Coord --> Reducer["SessionReducer (Pure Kotlin)"]
    Reducer --> Repo
    Repo --> Domain["StreakCalculator / DayPolicy / BenefitLedger"]
    Domain --> DB["Room SQLite (withTransaction + Outbox)"]
    DB --> Flow["Flow / StateFlow"]
    Flow --> UI
    DB --> Outbox["Post-Commit Outbox"]
    Outbox --> Widget["Glance updateAll()"]
    Outbox --> Rem["ReminderCoordinator"]
```

## Single-Source-of-Truth Invariants

1. **One Streak Store:** Never stored separately in widgets, Activities, or DataStore. Derived strictly from immutable `activity_events` + `earning_days` + `UserPreferences` inside `MomentumRepository`.
2. **Atomic Completion:** `completeAction()` runs inside a single Room `withTransaction`: duplicate check → `DayPolicy.assignDay` → `task_occurrences` (`UNIQUE occurrenceId`) → `activity_events` (`UNIQUE occurrenceId`) → task/milestone/project updates → `StreakCalculator.compute` → idempotent `reward_ledger` (`UNIQUE sourceKey`) → optional earned entertainment accrual → real-world reward progress → `effect_outbox`.
3. **Serialized Session Transitions:** `SessionCoordinator` protects `SessionReducer.handle()` with a `Mutex`. Every event carries `eventId`, `wallEpochMs`, `monotonicMs`, and `bootId`. Duplicate IDs and stale session revisions are rejected deterministically.
4. **Separate Clock Domains:** Same-boot elapsed intervals use `SystemClock.elapsedRealtime()`; calendar attribution uses UTC `Instant` + persisted `homeZoneId` + DST-safe `LocalDate.atStartOfDay(zoneId)`. Cross-boot deltas are never computed.
5. **Post-Commit Side Effects:** Widget updates, reminder cancellations, and one-time celebrations fire strictly after Room commits. A failure in Glance rendering never rolls back a saved task or streak day.

## Session State Machine

```mermaid
stateDiagram-v2
    [*] --> IDLE
    IDLE --> CHOOSING: EnterSelected (prompt on)
    IDLE --> ACTIVE: EnterSelected (prompt off) / BeginBreak / BeginFocus
    CHOOSING --> ACTIVE: BeginBreak
    CHOOSING --> IDLE: Stop / EnterExcluded / LeaveSelected
    ACTIVE --> ACTIVE: EnterSelected (same group preserves remaining time)
    ACTIVE --> SUSPENDED: LeaveSelected / EnterExcluded / ScreenOff / PermissionLost / Reboot
    SUSPENDED --> ACTIVE: EnterSelected (within 90s gap & not exhausted) / ResumeFocus
    ACTIVE --> AT_LIMIT: DeadlineReached / remaining == 0
    AT_LIMIT --> ACTIVE: Extend (max 1 per break)
    AT_LIMIT --> OVERRIDDEN: Override (owner choice w/ expiry)
    AT_LIMIT --> IDLE: Stop / StartAlternative
    OVERRIDDEN --> IDLE: Stop / expiry
    SUSPENDED --> IDLE: Stop
```

## Room Database Schema (Version 1, Exported)

Schema JSON is exported by KSP to `app/schemas/dev.momentum.daily.core.data.MomentumDatabase/1.json`. Destructive migration fallback is **never** enabled.

| Table | Purpose & Unique Constraints |
|---|---|
| `preferences` | Single-row serialized `UserPreferences` (zone policy, toggles, consent versions, pilot flag) |
| `projects`, `milestones`, `tasks`, `linked_resources` | Cascading FK hierarchy with ordering & status indices |
| `task_occurrences` | Unique `occurrenceId`, saved artifact text or offline confirmation |
| `activity_events` | Immutable event log, unique `occurrenceId`, `dateLabel` & `daySequenceId` indices, reversal links |
| `earning_days` | Monotonic `sequenceId` PK, unique `dateLabel`, DST-safe UTC bounds, migration-gap flag |
| `streak_projection` | Derived single-row cache (recomputed atomically on every event/reconcile) |
| `app_groups` | User-configured timed break groups & schedules (JSON rule payload) |
| `active_session` | Single-row serialized `SessionRecord`, processed IDs, rapid-return tracker, daily group usage |
| `session_slices` | Short-lived raw slices (auto-pruned after 24 hours on reconciliation) |
| `observed_session_metrics` | Per-session aggregates (planned vs observed, extension, known ending) for Progress |
| `reward_ledger` | Append-only reversible ledger, unique `sourceKey`, strict integer XP / seconds |
| `real_world_rewards` | Personal treats shelf (target, progress, enjoyed timestamp) |
| `alternative_feedback` | Voluntary ratings (`YES`, `A_LITTLE`, `NO`, `SKIP`) |
| `widget_configs` | Per-`appWidgetId` style, privacy mode, rendered date, snapshot revision |
| `effect_outbox` | Durable post-commit work queue (`UNIQUE effectKey`, acknowledged flag) |
| `bandit_state` | Optional opt-in local contextual bandit arm statistics (separate from safety/blocking) |
