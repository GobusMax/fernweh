# 0008 Map screen: one sheet, linked profile, explained numbers

Status: accepted (2026-11-27, M1 step 4; design in `docs/plans/m1-step4-design.md`)

## Context
Step 4 turns the map tab into the app's main screen:
- the trails on a map, and a page per trail;
- time estimates;
- follow-me;
- an explanation when the map can't load.

The user chose:
- one sheet on the map whose full height is the trail page;
- one time per trail at a pace set in Settings (DIN 33466).

## Decision
- **Layout:**
  - **The sheet:** one standard, non-modal sheet (`MapSheet` in `:designsystem`) with Hidden, Peek, Half (45 %) and Full.
    - Peek's height follows the header (name, numbers, buttons), so large text fits; Half then rises to stay at least 120 dp above Peek.
    - "Show details" / "Show map" and the handle's expand/collapse actions change the height without dragging.
    - A new selection replaces the content; nothing stacks.
  - **Back:** steps the sheet down, then clears the selection.
- **Selection in the route:**
  - `Route.Map(trailId)` holds the selected trail.
  - The map entry has a constant content key, so selecting another trail updates the route in place without recreating the screen.
  - Library rows open their trail on the map.
  - A restored route whose trail is gone selects nothing.
- **View models per back-stack entry:** `lifecycle-viewmodel-navigation3` (ADR 0001), so a screen's state does not survive into its next visit.
- **Drawing:**
  - Library trails and the selected trail are GeoJSON line layers with casings.
  - Colours are fixed tokens (`TrailColors`), at least 3:1 against Liberty's areas; selection is also wider, not only another colour.
  - Taps reach 14 dp beyond a line. Several distinct trails under the finger give a "Which trail?" list.
  - The profile cursor and the user's position are Compose markers placed over the map (`MapOverlayScope.placedAt`), so moving them doesn't rebuild a map source, and they are hidden from screen readers.
- **Camera and controls:**
  - `viewportInsets` covers the sheet, so fitting a trail keeps it clear of the sheet, and MapLibre's own controls stay above it.
  - Those controls are the compass shown only while rotated, the scale and the attribution.
  - Tilt is off; rotation snaps to the cardinal directions.
- **Location:**
  - maplibre-compose's location state with the platform provider (no Google Play services).
  - Permission is asked only on tapping the location button, with the reason first. A refusal points to the app's settings.
  - Tracking runs only after the user asked for it. "Don't allow" (or dismissing the system dialog) ends follow-me; the answer is read when the app resumes after the dialog.
  - Follow cycles off → north up → heading → off. A pan ends following but keeps the dot; off by the button stops tracking.
  - The heading cone is drawn in screen space, so it is turned by the heading minus the map's bearing.
- **Numbers:**
  - **Sections:** zigzag turning points at 5 m (the ascent threshold), FLAT below 3 %, at least 200 m.
  - **Time:** DIN 33466 per section times the pace, moving time without breaks; distance only when the trail has no elevations.
  - **Explanations:** info popups state the ascent smoothing and the time assumptions, and a label says the elevations come from the file (terrain elevations arrive with the plugin host).
- **No connection:** the banner shows only while the map is missing tiles (a failed tile keeps it up for 10 s; tiles from the store don't clear it, tiles from the network do), naming one of three causes:
  1. "Work offline" is on;
  2. no network visible to the app (no connection, or network access off for the app, as on GrapheneOS);
  3. a network is up but requests fail (firewall, server down).
- **Settings table:**
  - `setting(key, value)` in the library database (schema 2, auto-migration, migration test) holds the pace and the last map view.
  - The map waits for the saved view before it opens; changes are saved by one writer, 2 s after the camera rests.
  - Unknown values fall back to defaults.
- **Accessibility:**
  - The profile is one adjustable element (1 % per swipe, next/previous section actions, the cursor described in words).
  - Sections are a list with "Show on map".
  - The summary paragraph is the trail page's heading content.

## Consequences
- `:maps` exposes `TrailOverlay`, `TrailStyle`, `YouAreHere` and a few camera helpers. MapLibre types still stay in `:maps`, apart from `MapState`.
- Compose UI tests of `:designsystem` run on the desktop JVM (`org.jetbrains.compose.ui:ui-test` 1.12.2, skiko for the build machine).
- The offline switch is still in memory. It moves into the settings table in step 7.
