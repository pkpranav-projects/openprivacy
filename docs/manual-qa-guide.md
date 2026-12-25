# Momentum — Manual QA Guide

## Pre-Flight Checks

1. Enable **Airplane Mode** for offline tests (A01).
2. Use two harmless sample apps (e.g., Calculator and Clock) for live group tests — never test by interfering with live calls, banking apps, or emergency surfaces.

## Walkthrough Checklist

- **A01 Fresh Install Offline:** Install `manualDebug` with Airplane Mode on, decline all optional permissions. Tap **Skip to setup** → pick a starter goal → write a real first step → tap **Save first win**. Confirm Day 1 lights up on Today and no error or network prompt appears.
- **A02 Interruption & Rotation:** Start onboarding, rotate device on Story 2, force-close and reopen → resumes cleanly without losing progress or awarding tutorial credit.
- **A03 Practice Mode:** Tap all 3 choices on Story 3 ("I need rest", "I’m curious", "I have a reason to open it"). Verify Streak = 0, XP = 0.
- **A04 Double Save & Validation:** Open task save sheet with blank text → verify error blocks save. Enter text and double-tap Save quickly → exactly one event & one day credit.
- **A10 / A11 Widgets:** Pin both **Momentum Daily Step** (wide/large) and **Momentum Compact** (2×2). Configure one as **Numbers only + Private** and the other as **Kite + Short label**. Resize the wide widget taller to trigger Large layout (`Focus` + `Take a break` buttons). Verify tapping opens the live resolved destination.
- **A14 Shared 3 + 2 Min Break (`assisted` build):** Add two harmless sample apps to one group with a 5-min break. Enable optional Pause Assistance after reading disclosure. Spend 3 min in app A, switch immediately to app B → pause fires at 5 min total, breakdown shows `3 min on A and 2 min on B`.
- **A17 Permission Loss:** Revoke Pause Assistance in Android Settings while a group is configured → return to Momentum → protection badge switches to **Needs attention**, all projects and daily steps remain usable.
- **A26 Watch-to-Build:** Share `javascript:alert(1) fine-tuning classifier notes` via Android share sheet → opens Watch to build dialog, flags untrusted content, blocks dangerous scheme, never fetches anything online.
- **A29 Accessibility:** Enable TalkBack, set font size to 200%, enable dark mode and Reduce motion. Verify seven-day strip speaks full summary, no clipped buttons, Kite win snaps to final state politely.
- **A30 Erase All:** Trigger **Settings → Data and privacy → Erase all Momentum data** → verify projects, history, rewards, widgets, and reminders reset cleanly.
