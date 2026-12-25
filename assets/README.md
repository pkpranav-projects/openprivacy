# Momentum Visual Assets — Kite Companion & Brand Identity

## Authorship & Provenance

- **Author:** Generated procedurally in this repository as original geometric Bézier vector paths and Android Vector Drawables (no external downloads, no competitor assets, no generative image uploads, no third-party trademarks).
- **License:** Project-original artwork created for Momentum (`dev.momentum.daily`).
- **Companion Name:** **Kite** — a tiny sky manta.

## Silhouette & Anatomy (must read clearly at 36 dp)

1. **Body / Mantle:** Soft rounded kite-like teardrop diamond tilted in front three-quarter view.
2. **Left Wing-Fin (viewer's left):** Broad swept curved fin featuring a distinctive small **asymmetrical notch** near the outer trailing edge — Kite's signature silhouette cue.
3. **Right Wing-Fin (viewer's right):** Broad curved swept fin, articulated independently during wing lifts and banking.
4. **Pale Crescent Belly:** Icy-blue crescent underside (`#DCE8FF` light / `#2D4566` dark) providing gentle two-tone shading without thin outlines.
5. **Face & Eyes:** Two expressive dark oval eyes (`#152942` light / `#0A1424` dark with tiny crisp glint), calm smile curve where appropriate; never angry, injured, or panicked.
6. **Ribbon Tail:** Flowing tapered curved ribbon with delayed spring follow-through in Compose motion.
7. **Four-Point Gold Star:** Warm gold `#FFBD55` four-point star carried at the tip of the ribbon tail. Decorative or paired with dark ink (`#152942`), never behind small white text.
8. **Shadow / Cloud:** Soft translucent shadow ellipse or protective rounded cloud for grace/uninitialized states.

## Palette Tokens

| Token | Light | Dark | Role |
|---|---|---|---|
| Sky Surface | `#F6F8FD` | `#0E192A` | Primary screen canvas |
| Elevated Surface | `#FFFFFF` | `#192B42` | Cards, bottom sheets, widget panels |
| Ink | `#152942` | `#EFF5FF` | Primary text, Kite eyes |
| Secondary Ink | `#485D77` | `#B7C8DF` | Captions, reasons, metadata |
| Primary Cobalt | `#2457C5` | `#A9C8FF` | Kite dorsal wings, primary actions |
| Primary Wing Shade | `#1A4196` | `#74A2F0` | Subtle two-tone fin shading |
| Crescent Belly | `#DCE8FF` | `#2B4366` | Kite pale underside |
| Warm Star Accent | `#FFBD55` | `#FFBD55` | Four-point tail star, earned day sparkle |
| Soft Cloud | `#E6EEF9` | `#243852` | Grace/protected cloud & before-unlock mark |
| Rest Mint/Teal | `#2C7A7B` | `#7ED1D0` | Recovery & calm accents |

## Editable Source Assets

- `assets/svg/kite_model_sheet.svg` — Master model sheet showing front, three-quarter, silhouette at 36 dp, palette swatches, and named SVG `<g>` layers (`shadow`, `tail`, `star`, `left_fin`, `right_fin`, `body`, `belly`, `face`, `eyes`).
- `assets/svg/kite_poses/` — Individual editable SVG pose files:
  - `neutral.svg`
  - `curious_morning.svg`
  - `plan_afternoon.svg`
  - `star_evening.svg`
  - `resting.svg`
  - `proud_earned.svg`
  - `gliding_active.svg`
  - `grace_cloud.svg`
  - `returning_cloud.svg`
  - `milestone_constellation.svg`
  - `peeking_new.svg`
- Runtime Compose articulated renderer: `app/src/main/kotlin/dev/momentum/daily/core/design/KiteCompanion.kt` (separate animated layers for `leftFin`, `rightFin`, `body`, `belly`, `eyes`, `tail`, `star`, `cloud`, `shadow` — never bitmap-stretching!).
- Runtime Android Vector Drawables for widgets & adaptive launcher: `app/src/main/res/drawable/kite_*.xml`, `ic_launcher_foreground.xml`, `ic_launcher_background.xml`, `ic_launcher_monochrome.xml`.
- Character-free minimal alternative: numeric constellation badge & dot arc used automatically when the user toggles off mascot display.

## Export & Maintenance Process

1. Adjust geometry/proportions in `kite_model_sheet.svg` first so eye spacing, left-fin notch ratio, and star size stay consistent across all poses.
2. Mirror parametric changes in `KiteGeometry` inside `KiteCompanion.kt` and regenerate `res/drawable/kite_*.xml` vector paths.
3. Verify silhouette legibility at 36 dp and contrast on both `#F6F8FD` / `#FFFFFF` and `#0E192A` / `#192B42`.
4. Never commit personal screenshots, third-party assets, or unattributed generated rasters here.
