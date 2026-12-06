# 0008 Map screen: one glanceable sheet, linked profile

Status: accepted (2026-11-27, M1 step 4; design in `docs/plans/m1-step4-design.md`); amended 2026-12-01 after the user's first use (`docs/plans/m1-step4-feedback-1.md`) and 2026-12-06 (sheet heights and the kept handle, `docs/plans/m1-step7-feedback-2.md`)

## Context
Step 4 turns the map tab into the app's main screen:
- the trails on a map, and a page per trail;
- time estimates;
- follow-me;
- an explanation when the map can't load.

The user chose:
- one sheet on the map whose full height is the trail page;
- one time per trail (DIN 33466), at a pace chosen per trail; Settings holds the default.

First use showed the sheet repeating each number up to three times, in sentences, with buttons
and info rows taking the space the map and the profile need. The amended rule: each fact once,
readable at a glance.

## Decision
- **Layout:**
  - **The sheet:** one standard, non-modal sheet (`MapSheet` in `:designsystem`) with Hidden, Handle, Peek, Half and Full. Each height ends where a part of the content ends; at Full the sheet's end is on screen.
    - Peek is the header: name, ⋮ (Share…, Make available offline or Remove offline map, Rename, Delete last in the error colour) and close; then distance, ↑, ↓ and the walking time. "Share…" opens one dialog with a "Hide start, end and times" switch (on by default for recordings).
    - Half adds the profile and nothing else (Ridge Light's own once the trail has a result, with its bars and the reading at the cursor; its plan, time in sun and Clouds switch are at Full; see ADR 0002), with the highest and lowest point as labels beside the line's own highest and lowest point (a trail with under 10 m of relief is drawn centred, not stretched). Its height is measured from that content (at most 75 % of the screen), so nothing is cut off at any text size and nothing below it shows. The reading at the cursor keeps one height while the cursor moves (each of its lines holds the room of its widest text on the trail, built from the longest clock time, kilometre and height and every light and sky, plus each break's own; "Break here" keeps its place where no break can be added), so the sheet doesn't move while scrubbing.
    - Full adds the plugins' sections, the description, waypoints and recorded time, and is the only height that scrolls; leaving it shows the top again. All parts are laid out at once, so dragging reveals them; screen readers only reach what is shown.
    - "Show whole trail" is a floating button on the map while a trail is selected (fits the trail into the visible map). The map's floating buttons (Record, Show whole trail, location) sit above the sheet, pushed no higher than below the status bar; with the sheet at Full they are hidden, one step down (Half) they are back. The map has no download button: areas are made available offline from a trail's ⋮ or Offline maps.
    - Tapping the handle cycles Peek → Half → Full → Peek (from Handle: Peek): every height without dragging. The handle also has expand/collapse actions for screen readers.
    - While a trail is selected, the sheet never goes away: dragged or flung below Peek it stops at Handle (only the handle shows, the trail stays selected and drawn), so it can be opened again. Close (✕) and Back clear the selection. (Until 2026-12-06 dragging below Peek cleared the selection; the user wanted the trail to stay.) The "Which trail?" list still closes when dragged away. A trail picked while the sheet slides shut stays picked; a trail picked from Handle opens at Half.
    - A new selection replaces the content; nothing stacks.
  - **Back:** steps the sheet down (Full → Half → Peek → Handle), then clears the selection.
- **Selection in the route:**
  - `Route.Map(trailId, sheet)` holds the selected trail and the sheet's height; switching tabs keeps it (`TabMemory`), so the map comes back as it was.
  - The map entry has a constant content key, so selecting another trail updates the route in place without recreating the screen.
  - Library rows open their trail on the map.
  - A restored route whose trail is gone selects nothing.
- **View models per back-stack entry:** `lifecycle-viewmodel-navigation3` (ADR 0001), so a screen's state does not survive into its next visit.
- **Drawing:**
  - Library trails and the selected trail are GeoJSON line layers with casings.
  - Colours are fixed tokens (`TrailColors`), at least 3:1 against Liberty's areas; selection is also wider, not only another colour.
  - Taps reach 14 dp beyond a line. Several distinct trails under the finger give a "Which trail?" list.
  - The profile cursor (a GeoJSON point under a circle layer) and the user's position (MapLibre's `LocationIndicatorLayer`, dot and direction) are map layers above the labels, so they move with the map; Compose markers over the map trailed behind the camera. Screen readers get both from the sheet.
- **Camera and controls:**
  - `viewportInsets` covers the sheet, so fitting a trail keeps it clear of the sheet, and MapLibre's own controls stay above it.
  - Those controls are the compass shown only while rotated, the scale, the MapLibre logo and a small credit line in the corner that goes after 5 s or the first touch (once per session; tapping it opens About → Sources). There is no full-width attribution bar.
  - Tilt is off; rotation snaps to the cardinal directions.
  - "Turn map with two fingers" (Settings): a switch (off: rotation gestures off, north always up) and a slider for how far the fingers must twist before the map turns (MapLibre's 3° by default). Uses `camera.rotate.enabled` and the transform binding's `startAngle`.
- **Location:**
  - maplibre-compose's location state with the platform provider (no Google Play services).
  - Permission is asked only on tapping the location button, with the reason first. A refusal points to the app's settings.
  - Tracking runs only after the user asked for it. "Don't allow" (or dismissing the system dialog) ends follow-me; the answer is read when the app resumes after the dialog.
  - Follow cycles off → north up → heading → off; with turning off it skips heading. A pan ends following but keeps the dot; off by the button stops tracking.
- **Numbers:**
  - **Sections:** zigzag turning points at 5 m (the ascent threshold), FLAT below 3 %, at least 200 m.
  - **Time:** DIN 33466 per section times the pace, moving time without breaks; distance only when the trail has no elevations.
  - **Profile cursor:** its distance and elevation show above the chart, at the cursor, in a row kept free for it.
  - **Deleting** names the trail's offline map and the space it frees; afterwards "Deleted “…”" stays 10 s (no undo until deletion is soft).
  - **Pace per trail:** the time is a button; its dialog lists "Default (<pace>)" and every pace with this trail's time, and states the rule. Stored as `trail.pace` (schema 3, null = default; it bumps `rev` but doesn't mark the trail edited).
  - The info rows about ascent smoothing and the elevation source are gone: not worth the space every day. The source label returns when terrain elevations arrive with the plugin host.
- **No connection:** the banner shows only while the map is missing tiles (a failed tile keeps it up for 10 s; tiles from the store don't clear it, tiles from the network do), naming one of three causes:
  1. "Work offline" is on;
  2. no network visible to the app (no connection, or network access off for the app, as on GrapheneOS);
  3. a network is up but requests fail (firewall, server down).
- **Settings table:**
  - `setting(key, value)` in the library database (schema 2, auto-migration, migration test) holds the default pace, the map's turning and the last map view.
  - The map waits for the saved view before it opens; changes are saved by one writer, 2 s after the camera rests.
  - Unknown values fall back to defaults.
- **Accessibility:**
  - The profile is one adjustable element (1 % per swipe, next/previous section actions, the cursor described in words); its range is spoken ("Elevation from 1,431 m to 1,642 m").
  - The numbers row speaks its labels ("Ascent, 19 m"); the walking-time button says time and pace.
  - The summary paragraph and the sections list are gone: they repeated the numbers and the profile.

## Consequences
- Offline areas without a name are named when first shown on the map: the largest settlement labelled inside (a lake only when there is none), else "Near" the closest one; with nothing labelled (a glacier) the row shows the centre's coordinates.
- Messages with an action wait for the user; others stay 10 s; all can be closed.
- `:maps` exposes `TrailOverlay`, `TrailStyle`, `TurnGesture`, `YouAreHere` and a few camera helpers. MapLibre types still stay in `:maps`, apart from `MapState`.
- Compose UI tests of `:designsystem` run on the desktop JVM (`org.jetbrains.compose.ui:ui-test` 1.12.2, skiko for the build machine).
- The offline switch is still in memory. It moves into the settings table in step 7.
