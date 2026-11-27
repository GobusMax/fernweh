# M1 step 4: map screen and trail page (design)

Status: draft for approval (2026-11-27). Builds on `docs/plans/m1.md` ("Map screen and trail page", step 4) and the research in `docs/research/notes/local-first-outdoor-app-foundations/map_interaction.md`, `app_ux_design.md` and `track_editors_planners.md`.

## Intent
- **What it is:** the map tab becomes the app's main screen. Your trails are on the map; selecting one shows it in a sheet that grows from its key numbers through the elevation profile to the full trail page.
- **Why:** viewing trails on a map is the core of a Komoot/wanderer-like app. The trail page is also where Ridge Light's sun and shade analysis will appear in step 6, coloured along the track while the map stays in view.
- **For whom:** the user on the phone, outdoors and offline, including with large text and a screen reader.

## Goals
1. **All trails on the map.** Tapping one selects it. If several lie under the finger, a short "What's here" list asks which.
2. **One sheet, three heights:**
   - **Peek:** the trail's name, distance, ascent and time estimate.
   - **Half:** the elevation profile and the main numbers.
   - **Full:** the trail page.

   A new selection replaces the sheet's content and never stacks a second sheet. The camera keeps the trail clear of the sheet. Back steps down: Full → Half → Peek → nothing selected.
3. **Profile and map linked both ways.** Sliding along the profile moves a marker on the track. Tapping the selected track moves the profile cursor there.
4. **Controls:**
   - a locate/follow button with three states (off; follow, north up; follow with heading), left as soon as the user pans;
   - a compass only while the map is rotated; tapping it turns north up;
   - attribution as an "(i)";
   - "Download area" stays reachable.
5. **The trail page shows:**
   - **Numbers:** distance, ascent and descent, highest and lowest point, recorded duration if any, and the time estimate.
   - **Profile:** the elevation profile.
   - **Content:** description and waypoints.
   - **Actions:** make available offline, share, share safely, rename, delete.
6. **Statistics are explained.**
   - Ascent comes with an info popup on how it is smoothed (the existing 5 m hysteresis).
   - A label says where the elevations come from. Until step 6 that is "from the file (GPS or barometer)".
7. **Time estimate (user's choice A):**
   - One time per trail: DIN 33466 signpost time × a pace factor, as moving time without breaks.
   - The pace is one of five presets (Fast ×0.75, Brisk ×0.9, Signposts ×1.0 as default, Relaxed ×1.2, Leisurely ×1.4), chosen once in Settings.
   - An info popup lists the assumptions: 4 km/h, 300 m/h up, 500 m/h down, the larger plus half the smaller, the pace, no breaks.
8. **States:**
   - Empty states offer the next action. With no trails, the map says so with "Import GPX".
   - "No data" is never shown while something is still loading.
   - A trail without elevations says so in place of the profile.
9. **No connection:** when the map cannot load because the network is unavailable or blocked, a banner names the likely cause and says that downloaded areas and the trails still work. The causes:
   - "Work offline" is on;
   - no network is visible to the app (no connection, or the app's network access is turned off, as on GrapheneOS);
   - a network is up but requests fail (a firewall may block Fernweh, or the server is down).
10. **Accessible equivalents of the map and profile:**
    - a summary paragraph for the trail;
    - a list of sections (climbs, descents and flat stretches) with "Show on map" actions;
    - the profile as an adjustable element: swipe up or down to move the cursor, with "next section" actions. Every drag has a non-drag way.

## Non-goals (later steps)
- **Not in step 4:**
  - planning or editing trails (M2);
  - plugin overlays and legends (step 6);
  - terrain-based elevations (step 6);
  - recording (step 5);
  - search, layer picker, 3D or tilt, side panel on large screens;
  - remembering "Work offline" across restarts (step 7).
- **Time estimate:** no personal calibration from recordings yet.

## Anti-goals (would make it a failure even if it works)
- The sheet hides the selected trail, or a second sheet stacks on the first.
- Gestures fight: scrolling the page or sliding the profile moves the sheet, or the other way round.
- Meaning carried by colour alone, or anything that only works by dragging.
- "No data" flashing before data arrives.
- Any request beyond the declared hosts; the location never leaves the phone.

## Constraints
- **MapLibre stays in `:maps`.** maplibre-compose types stay there; the facade grows by trail layers, hit testing, camera padding, the location puck and bearing.
- **Rules from CLAUDE.md:**
  - strings in English and German;
  - `tnum` for numbers, and non-breaking spaces between value and unit;
  - touch targets of 48 dp or more;
  - WCAG 2.2 AA;
  - one-time messages through channels;
  - `LabeledFab` for text FABs.
- **Location:** permission is asked only when the user taps locate, with the reason in words. If refused, the map works on and says how to allow it later.
- **Performance:** a library of a few hundred trails must stay smooth on the map. Library lines are simplified for drawing; the selected trail is drawn in full.

## Approaches considered
1. **One sheet on the map with three heights; Full is the trail page.** Chosen by the user. It keeps the map in view, which matters for step 6's sun and shade colouring. It costs custom gesture work.
2. **Sheet for peek and half; a separate full-screen trail page.** Simpler, and a normal screen for large text and screen readers. But the map disappears, and trail information lives in two places.
3. **No sheet; a trail page with a small map on top** (wanderer, AllTrails). Simplest, but the map becomes secondary.

## Decided by the user
- Time estimate: option A (one time, pace preset in Settings, "Signposts" by default).
- Layout: approach 1.

## My calls (open to correction)
- **Library → map:** tapping a trail in the library switches to the map tab with that trail selected and the sheet at Half. The selection is part of the map route (`Route.Map(trailId)`), so Back and process restore work.
- **The sheet:**
  - It is our own composable, built on `AnchoredDraggable`; Material's standard sheet has only two heights.
  - Nested scrolling hands over between the page and the sheet at the top of the page.
  - The profile handles horizontal drags only, so they don't move the sheet.
  - Buttons "Show details" / "Show map" change the height without dragging.
  - With nothing selected, the sheet is hidden.
- **Controls on the map:**
  - A vertical stack at the right edge above the sheet: "Download area" (an icon button now, named for screen readers), then locate/follow.
  - The compass top right, only while the map is rotated.
  - Tilt is off; rotation is on and snaps to north.
- **Drawing:**
  - Three sources: library (simplified lines), selected trail (full detail), cursor (a point).
  - Library trails get one colour with a light casing; the selected trail is wider with a contrasting casing (a filtered layer, never `feature-state`).
  - The colours are fixed tokens in `:designsystem`, contrast-tested against the base map's colours in light and dark. Ridge Light's sun and shade colours must stay distinguishable from them in step 6.
- **Hit testing:** 14 dp `hitPadding` on trail lines. Several distinct trails under the finger give a "What's here" list in the sheet (name, distance).
- **Location:**
  - maplibre-compose's `LocationState` with its default provider (Android location services, no Google Play services), used only while the map is shown. It brings permission handling, location and heading, and `mostAccurateBearing()` (compass when slow, GPS bearing when moving).
  - The dot with its heading cone is our own layer, because maplibre-compose's ready-made dot lives in its Material add-on, which we don't use.
- **A trail without elevations:** the time estimate counts distance only and says so in its assumptions.
- **Sections for the accessible list:**
  - Climbs, descents and flat stretches come from the smoothed profile: a turning point at 5 m (the same hysteresis as ascent), merged into sections of at least about 200 m.
  - Each section has distance, height change, average gradient and its distance range.
- **Settings storage:**
  - A small key-value table in the library database (Room migration 1 → 2, with a migration test) holds the pace.
  - Step 7 adds the other settings, such as "Work offline", to it.
- **Pace code:** the pace presets and the DIN 33466 calculation move into `:core` (ported from Ridge Light's engine, not depending on it), with tests against hand-computed times.
- **No-connection banner:**
  - **Data:** the gateway reports why requests fail (offline switch, connection failure) and a platform check says whether any network is visible. These are combined into one of the three causes.
  - **Behaviour:** it appears only while the map is waiting for tiles it cannot get, and goes away when requests succeed again.
- **Map view:** kept across restarts too (last centre and zoom, in the settings table).
- **Profile chart:** our own Canvas in `:designsystem` with semantics (adjustable value, custom actions). Elevation on y, distance on x, the cursor with its values above the chart.

## Left to the builder
- How the sheet is implemented in detail, the animation specs and the exact heights. Peek fits name plus one line of numbers; Half is about 45 % of the screen.
- Line widths and the exact colour values, within the contrast tests.
- The simplification tolerance for library lines (target: under 2 px error at the zooms where whole trails are visible).
- How the platform network check is wired (an interface implemented in `:androidApp`).
- Test split: pure logic (sections, pace, stats, hit grouping, connection-cause rules) in JVM tests; the sheet and profile semantics in instrumented Compose tests with `enableAccessibilityChecks()` on the emulator.
