# Momentum — Widget State Sheet & Device Matrix

## Responsive Breakpoints (`SizeMode.Responsive`)

| Variant | Dp Breakpoint | Shows | Never Shows |
|---|---|---|---|
| Compact (~2×2) | `width < 200dp` (min `110×110dp`) | Kite still (or star mark in minimal mode), large count, `day`/`days`, short status headline. Full surface opens next action. | Secondary buttons, distracting app names, private notes |
| Wide (~4×2) | `width >= 200dp, height < 180dp` | Kite still left; count + earned badge + headline + short task/private label + 7-day strip middle; `Break` chip right. | Distracting app names, private notes |
| Large (~4×3/4×4) | `width >= 200dp, height >= 180dp` | Full hierarchy + project progress (`1/3 steps`, hidden in Private mode) + `Focus` & `Take a break` buttons. | Extra vanity metrics, distracting app names |

## Priority Resolution Order (`WidgetStateResolver`)

1. `BEFORE_UNLOCK_OR_EMPTY` — Cloud mark, `"Open Momentum"` → safe entry
2. `ACTIVE_SESSION` — `kite_active`, `"Session in progress"` (retains `★ Today` badge if already earned) → resume `focus`
3. `MILESTONE_ACHIEVED` — `kite_milestone`, `"N days together"` (until acknowledged) → `milestone`
4. `EARNED_TODAY` — `kite_earned`, `"Done today"` → `today_win`
5. `RETURNING_AFTER_GAP` — `kite_cloud`, `"Ready when you are"` → `next_action`
6. `GRACE_USED_YESTERDAY` — `kite_cloud`, `"Your streak is safe"` → `grace_info`
7. `NO_HISTORY` — `kite_peeking`, `"Start day one"` → `next_action`
8. `INCOMPLETE_MORNING` — `kite_neutral`, `"One small step"` → `next_action`
9. `INCOMPLETE_AFTERNOON` — `kite_neutral`, `"2 min to start"` (if 2-min task) else `"Next small step"` → `next_action`
10. `INCOMPLETE_EVENING` — `kite_resting`, `"A quiet break counts too"` → `break_choice`

## In-Widget Animation Policy

Every state ships a complete static Android Vector Drawable (`kite_*.xml`, sharp at all densities, minimal `RemoteViews` memory). No polling loops, no fake animation clocks, and no fragile host-dependent Lottie/Canvas tricks. The articulated wing/tail/star animation plays natively inside the Momentum app; returning home shows the committed earned still even if the launcher skipped transitions.

---

# Device Verification Matrix

| Target | API | Status | Notes |
|---|---|---|---|
| Pure JVM domain harness | JDK 17 | Verified / Running | All unit tests in `:core-domain` |
| Emulator `antigravity_bugbounty` (`Medium_Phone_2.avd`) | API 34 | Pending run | Existing host AVD (check before starting; do not mutate user data) |
| Minimum API emulator | API 26 | Pending hardware/image | Host has 3.76 GB free — do not download extra SDK image here |
| Android 12 widget behavior | API 31/32 | Pending | Needs dedicated test device/AVD |
| Android 13 notification permission | API 33 | Pending | `POST_NOTIFICATIONS` gated cleanly behind `Build.VERSION_CODES.TIRAMISU` |
| Nothing Phone (3a) physical device | Android 15/16 | Not attached | Requires physical phone QA for launcher grid, Nothing OS battery behavior, and live 3+2 min IG/YT session |
| Second launcher comparison | Any | Not attached | Test Nova/Lawnchair/Pixel Launcher widget pinning & resize |
