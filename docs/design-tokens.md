# Momentum — Design Tokens & Kite Motion Storyboard

## Color Tokens & Contrast Check

| Role | Light | Dark | Contrast Pairing Notes |
|---|---|---|---|
| Surface | `#F6F8FD` | `#0E192A` | Primary screen canvas |
| Elevated surface | `#FFFFFF` | `#192B42` | Cards, panels, widgets |
| Primary ink | `#152942` | `#EFF5FF` | Light: >13:1 on `#FFFFFF`; Dark: >13:1 on `#192B42` |
| Secondary ink | `#485D77` | `#B7C8DF` | Light: >6.4:1 on `#FFFFFF`; Dark: >8.2:1 on `#192B42` |
| Primary accent | `#2457C5` | `#A9C8FF` | Light: white text on `#2457C5` (>6.2:1); Dark: `#0E192A` on `#A9C8FF` (>9.5:1) |
| Warm accent (Star gold) | `#FFBD55` | `#FFBD55` | Decorative or paired ONLY with `#152942` dark ink (>9.8:1). Never small white text. |
| Rest accent | `#22696A` | `#7ED1D0` | Calm recovery accents |

## Typography & Spacing

- Android humanist sans (`FontFamily.SansSerif`), tabular digits (`fontFeatureSettings = "tnum"`) on timers & streak numerals.
- Leading heading: `32 sp` / `38 sp` · Section title: `22 sp` / `28 sp` · Body: `16 sp` / `24 sp` · Secondary: `14 sp` / `20 sp`.
- 8 dp spacing increments, `20–24 dp` outer margins, `16–22 dp` panel corner radii, `54 dp` minimum primary button height, zero fixed-height text clipping (scales cleanly to 200% font size).

## Motion Storyboard (`KiteCompanion.kt`)

| Moment | Behavior | Timing | Reduced Motion |
|---|---|---|---|
| First entry | Kite glides in along shallow arc | `420 ms` once | Snaps to final position |
| Choosing a need | Animated selection transition | `150 ms` | Immediate switch |
| First daily win | Articulated fin lift, banking arc, ribbon tail sway, gold star lifts upward | `1,050 ms` once per event ID | Final proud pose + polite TalkBack announcement |
| Returning / grace | Cloud layer rendered cleanly behind/around Kite | Smooth spring | Final calm pose |
| Resting | Closed curved eyes, softened wings | Calm settle | Still |
| Milestone (7/30/100/365) | Five-star constellation fades/resolves around Kite | `1,050–1,800 ms` skippable | Final constellation |

Audio is **silent by default**. One optional system haptic fires on a newly earned day (toggleable in Settings).
