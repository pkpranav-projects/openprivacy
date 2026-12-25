# Momentum — Privacy & Data Inventory

## Core Privacy Commitments

- **Zero network access:** `INTERNET` permission is absent from all build flavors (`manual`, `insights`, `assisted`).
- **Zero third-party SDKs:** No analytics, crash reporters, advertising, or social login SDKs.
- **Zero automatic cloud backup:** `android:allowBackup="false"`, plus explicit exclusions in `backup_rules.xml` and `data_extraction_rules.xml`.
- **Zero sensitive logging:** No `Log.*` statements print task text, moods, URLs, package names, passwords, or raw accessibility events.
- **Not full-DB encrypted:** Data lives in Android app-private internal storage protected by OS sandboxing; we do not falsely claim SQLCipher full-database encryption.

## Stored Data Inventory

| Data Category | Storage Location | Retention | Included in JSON/CSV Export | Cleared by Erase All |
|---|---|---|---|---|
| Preferences, interests, triggers, rest pins/exclusions, consent versions | `momentum.db` (`preferences`) | Until edited or erased | Home zone & settings metadata | Yes |
| Projects, milestones, tasks, saved outputs, notes, Watch-to-Build links | `momentum.db` (`projects`–`linked_resources`) | Until deleted or erased | Yes | Yes |
| Qualifying events & earning-day streak ledger | `momentum.db` (`activity_events`, `earning_days`, `streak_projection`) | Until reversed or erased | Yes (CSV formula-neutralized) | Yes |
| Raw foreground session slices | `momentum.db` (`session_slices`) | **Auto-pruned after 24 hours** | No | Yes |
| Session metrics aggregates | `momentum.db` (`observed_session_metrics`) | Until Clear Behavior History or erased | Summary counts only (pilot) | Yes |
| Reward ledger & personal treats | `momentum.db` (`reward_ledger`, `real_world_rewards`) | Until erased | Yes | Yes |
| Alternative feedback & optional bandit stats | `momentum.db` (`alternative_feedback`, `bandit_state`) | Until Reset Suggestions or erased | No | Yes |
| Last celebrated event ID | DataStore (`momentum_meta`) | Until erased | No | Yes |
| Widget instance prefs | `momentum.db` (`widget_configs`) | Until widget removed or erased | No | Yes |

## Exact User Disclosures (Matching Binary)

- **Usage insights (`insights`, `assisted`):** *“Momentum uses app activity times to estimate minutes in the apps you choose. It keeps those summaries on this phone. You can continue with manual timers.”*
- **Assisted pause (`assisted` only):** *“This optional service receives app-window changes so it can recognize when a chosen app is active and show your pause screen. It checks app identifiers, discards unrelated identifiers and does not read screen text. You can turn it off in Android settings.”*
- **Reminders (all flavors, Android 13+ runtime):** *“Get an optional daily reminder and session alerts. You can turn either off.”*

## User Data Rights

1. **Export JSON (v1 schema):** User-chosen Storage Access Framework (SAF) destination via `CreateDocument`.
2. **Export CSV:** RFC 4180 escaping with spreadsheet formula neutralization (`=`, `+`, `-`, `@`, `\t`, `\r`, `\n` prefixed with `'`).
3. **Clear behavior history:** Clears `session_slices`, `observed_session_metrics`, and `active_session` while keeping projects & earned days.
4. **Reset suggestions:** Clears `alternative_feedback` and `bandit_state`, reverts to deterministic baseline.
5. **Erase all Momentum data:** Stops active sessions, dismisses overlays, cancels WorkManager jobs & notifications, wipes all Room tables & DataStore, resets widgets to safe empty state, and explains how to revoke optional Android OS permissions manually. External SAF exports are never touched.
