# M1 step 4, feedback round 1: a glanceable trail sheet

Status: approved by the user (2026-12-01). Amends `m1-step4-design.md` and ADR 0008.

## Why
First use of the step-4 build on the phone: the sheet told the same numbers three times, in
sentences, and its buttons and info rows took the space a person wants for the map and the
profile. The app is for people looking at a map outdoors: what they need must be readable at a
glance, each fact once.

## Decisions (user-approved)
1. **Markers move with the map.** The profile cursor is a map layer (a GeoJSON point updated in
   place), and the position is MapLibre's `LocationIndicatorLayer` (dot and direction), not
   Compose markers drawn over the map, which trail behind while the camera moves.
2. **Dragging below the low height closes the sheet and clears the selection.** The ✕ button and
   Back do the same. A selected trail never sits on the map without its sheet.
3. **"Show map" becomes ⤢ "Show whole trail"**: it fits the trail into the visible map; from full
   height the sheet drops to the middle first.
4. **"Show details" is gone.** Tapping the handle cycles low → middle → full → low: the non-drag
   way to every height (WCAG 2.5.7), next to the handle's expand/collapse actions for screen
   readers. (First built as "full → middle"; the review found the low height then needed a drag.)
5. **Each fact once.**
   - Header: name, ⤢, ✕; one row of numbers: distance, ↑, ↓ and the walking time.
   - Middle: plus the profile, whose top and bottom labels are the highest and lowest point.
   - Full: plus the description, waypoints, recorded time (if the file has timestamps) and the
     actions.
   - Removed: the summary paragraph, the sections list, the "Walking time" and "Elevations from
     the file" rows. Screen readers keep the numbers row and the spoken profile (which still
     steps through the sections).
6. **The middle height fits the header and the profile** instead of a fixed 45 %, so nothing is
   cut off at any text size (at most 75 % of the screen).
7. **Pace per trail.** Tapping the walking time opens a dialog: "Default (<pace>)" plus each
   pace with this trail's time; the rule behind the times is one short line there. Stored per
   trail (database version 3, `trail.pace`, null = default). Settings' pace becomes "Default
   walking pace".
8. **Turning the map with two fingers** (Settings): Off / Only with a clear twist / Easy.
   - Default: Easy (MapLibre's 3° start angle). Clear twist: 25°. Off: rotation gestures off,
     north always up, and the location button skips the "your direction" mode.
   - Uses maplibre-compose's own switches (`camera.rotate.enabled`, the transform binding's
     `startAngle`); no workaround.

## Tasks (test first where there is logic)
1. `:data` — `trail.pace` (schema 3, auto-migration, migration test), `Library.setPace(id, pace?)`,
   `TrailSummary.pace`; `Settings.mapTurning` (default EASY).
2. `:ui` view model — estimate at the trail's pace or the default; `MapAction.SetPace(pace?)`;
   `TrailView` carries both paces.
3. `:designsystem` — `MapSheet`: tap on the handle steps up; middle height from measured content;
   `ElevationProfile` top/bottom labels.
4. `:maps` — cursor and position as layers; `FernwehMap(turning)`; `LocationControl` skips
   heading when turning is off.
5. `:ui` sheet — new header and numbers row, pace dialog, full page; ✕, ⤢; closing deselects;
   rotation setting row; strings en/de; removed text and its tests.
6. ADR 0008 amended; emulator pass (light/dark, 1×/2×, German); code review; commit; APK.
