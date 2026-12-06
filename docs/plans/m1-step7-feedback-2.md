# M1 step 7, feedback round 2: a sheet that leaves the map, less text

## Intent
Round 1 brought Ridge Light onto the trail sheet as in its own app. Using it showed the half
height covers almost the whole map, the sheet's heights cut through elements, and the ⓘ popups
still read like documentation. The point of mirroring Ridge Light was its way of presenting the
light, not its flaws (the Clouds label that floats apart from its switch, Refresh hidden in an ⓘ).

## What the user asked (2026-12-06)
1. The "Clouds" label looks separate from its switch.
2. ⓘ texts: concise, quick to grasp; only what is relevant for using the app in the moment and
   not obvious. Detailed feature descriptions come later, as docs.
3. Refresh does not belong in an ⓘ.
4. The "Sun and shade" ⓘ (terrain note, estimate, inputs with the return time): remove it.
5. The bottom of the section is cut off; the heights don't line up with the elements; at half
   height the map is barely visible. (The sheet approach may be replaced later; keep it for now.)
6. While a trail is selected, the sheet never goes away completely: dragged down, its handle stays,
   so it can be opened again. This replaces "dragging below Peek clears the selection".

## Decisions
- **Half height shows the profile only** (the user's pick of three): header, Ridge Light's profile
  with its bars, and the reading at the cursor. Full adds, in this order: the time in sun (and its
  status line), the plan row, the Clouds row, the Start times / Which day? tiles, then the trail's
  description and the rest. About 375 dp of map stay visible at Half on a 914 dp phone (was ~214).
  Rejected: "time in sun + profile" (~345 dp of map), "same content capped at 50 %" (cuts the
  profile).
- **Clouds row:** "Clouds" sits right before its switch; the label and switch are one toggle
  (role switch), the ⓘ beside them; the status (loading, no forecast for the date, terrain alone…)
  follows on the same row. (My call.)
- **Refresh goes** (my call): the forecast is kept three hours and fetched anew after that; a failed
  fetch still offers "Tap to retry" in the status. The forecast time stays in the Clouds ⓘ.
- **ⓘ texts** (my call on the wording): one or two short lines each; where nothing non-obvious is
  left, the ⓘ goes. The profile's ⓘ keeps its legend (each light in words: the colour rule in
  CLAUDE.md), without sentences. Settings' ⓘs (Work offline, pace, map turning, high-contrast lines)
  and the trail pace dialog's ⓘ are shortened the same way. Open-Meteo is named in the Clouds ⓘ
  (its attribution; About keeps the full one).
- **The plugin section's title has no ⓘ**, for every plugin; its texts (terrain note, estimate,
  inputs) are not shown anywhere.
- **Heights line up:** Peek ends with the header, Half with the profile part; the next element
  starts at the sheet's edge, not 8 dp inside it. At Full the sheet's last part is no longer below
  the screen (the sheet was as tall as the space but started below the status bar).
- **Handle-only height** (`SheetHeight.HANDLE`): with a trail shown, the lowest a drag or fling
  goes; only the handle shows, the trail stays selected and on the map. A tap on the handle (or
  "expand") opens Peek. Back steps down Full → Half → Peek → handle → clears the selection; ✕ clears
  it at once. The "Which trail?" list still closes when dragged away. A trail shown again from
  another tab returns at the handle height if it was left there. (Back's extra step is my call.)

## Non-goals
- Replacing the sheet (later, if at all).
- Feature documentation (later).
