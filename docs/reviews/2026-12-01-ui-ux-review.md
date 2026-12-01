# UI/UX review, 2026-12-01 (main at b2820bb)

Method: the `ui-ux-behaves` suite (entry skill, table, passive, active, dialog, chart, form and
tabs sub-skills, masters' principles, stutter check). Evidence: the release build on the test AVD
(screens and their rendered text), and the source of every screen.

**Who uses the app** (evidence: the user's messages): a hiker on a phone, outdoors, English or
German; wants the map and the numbers at a glance, no repeated information, no sentences where
numbers do. Assumptions not yet tested: use with gloves, in sunlight, while walking (cheapest
test: the user on a real hike with the release APK).

## 1. First look, as a newcomer

| Screen | Invites a tap | What is visibly different afterwards |
|---|---|---|
| Map | Trail lines, the download arrow, the location crosshair, (i) | Tap a trail: it turns magenta and wider, the map fits it, the sheet rises. Clear. The download arrow does not say what it downloads until tapped. |
| Sheet | ⤢, ✕, the time chip (▾), the profile, the handle | Profile drag: a line on the profile and a dot on the map move, but no number shows where you are. Time chip: a dialog with times per pace; afterwards the chip shows the new time, but not that the trail now has its own pace. |
| Library | Rows, ⋮ per row, sort, ⋮ top, Import GPX | Row: opens the trail on the map. Sort: the order changes, but which sort is active is not shown. |
| Settings | Rows, the switch | Switch flips in place, with its effect explained. Pace and turning open choices; the row shows the choice. |
| Offline maps | Download area, ⋮ per row | Rows themselves do nothing (library rows do). Three rows are all called "Map area". |
| Download area | Map, +/−, Download | Size updates when the map rests; too large is explained and the button is off with the reason shown. |

## 2. Containers and their required states

| Container | loading | empty | ready | error | warning |
|---|---|---|---|---|---|
| Map screen (page) | **missing**: blank area while the style loads | ✓ "Import GPX files…" + button | ✓ | ✓ tiles missing → banner with cause | ✓ "Work offline is on" + Turn off |
| Trail sheet | ✓ progress bar while the trail loads | ✓ gone trail → nothing selected | ✓ | none (details failing to load = silently nothing) | — |
| Elevation profile (chart) | with the sheet | ✓ "This trail has no elevation data." | ✓ | — | — |
| Library (table) | progress bar, not a skeleton | ✓ title, text, Import | ✓ | **missing** `table.loadError` | — |
| Library search | — | ✓ `noResults` names the term | — | — | no "Clear search" button (✕ in the field only) |
| Offline maps (table) | **missing**: list blank until read | ✓ | ✓ | missing | ✓ incomplete → Resume |
| Download area (page) | ✓ "Calculating…" | — | ✓ | — | ✓ too large: reason + "Zoom in" (`action.blocked`) |
| Settings (form) | defaults show until read (brief) | — | ✓ | — | — |
| Dialogs (pace, turning, rename, delete, offline offer, location reason) | — | — | ✓ Cancel everywhere | rename: Save off while empty (allowed: one obvious field) | delete: confirmation names the trail |

## 3. Principles and heuristics

### Interaction (Norman)
- **Signifier:** the map's download arrow is icon only; it could mean "download this trail".
- **Mapping:** profile ↔ map linking works both ways. ✓
- **Feedback:** selecting a trail answers in three places at once. ✓ Deleting a trail answers only by
  its disappearance.
- **Gulf of evaluation:** after choosing a pace for a trail, the sheet does not show that it is the
  trail's own pace.
- **Conceptual model:** "Delete" also deletes the trail's offline map; the dialog doesn't say so.
- **Constraints:** a too-large download can't be started. ✓

### Heuristics
| # | Finding |
|---|---|
| H1 | Finding: blank map while the style loads; the profile cursor's values are not shown; a trail's own pace is not shown. (Works: download chip, banner, sheet progress.) |
| H2 | Finding (low): pace factors "(×0.75)" are internal numbers; the times say it better. |
| H3 | Finding: switching tabs drops the selected trail; deleting has no way back. (Works: ✕, Back, drag to close, Cancel.) |
| H4 | Finding: offline-area rows don't open on tap, library rows do; Delete looks like Rename. Stable frame ✓ (the download flow is full screen with Close, by design). |
| H5 | Finding: the delete dialog omits the offline map; "Delete all" has no export button although its text recommends exporting. |
| H6 | Finding: three rows named "Map area"; active sort not visible; cursor values only spoken. (Works: the pace dialog shows each pace's time.) |
| H7 | Finding (low): library sort is forgotten on restart. (Works: map view, default pace, turning remembered.) |
| H8 | Finding (low): stutter (below); "Import GPX" twice on the empty library. (Works: each fact once in the sheet.) |
| H9 | Finding: "Delete all" names a way out (export) but offers no button. (Works: banner "Turn off", too-large hint, location refusal → "Open settings".) |
| H10 | Finding (low): no help page yet (step 7, About); help in context exists (pace rule, share-safely and offline hints, download hint). |

### Perception (Gestalt)
- **Similarity:** the selected trail is magenta on the map but blue in the profile: one object, two
  colours.
- **Proximity, contrast:** numbers row grouped; the name has the strongest contrast. ✓
- **Figure and ground:** the blank map at start reads as "nothing here".

### Language
Stutter check (a word three times, each fewer than four lines apart), chrome only (per-row screen
reader labels "Options for …" need the name and are exempt; trail names are data):

| Where | Before | After |
|---|---|---|
| Pace dialog | Brisk: "fit hikers, a little quicker than the signs" · Hiking signs: "the times on yellow hiking signs" | Brisk: "fit, a little quicker" · Hiking signs: "the times signposts show" |
| Sort menu | Newest first · Name · Longest first · Most ascent first | Menu label "Show first", then: Newest · Name · Longest · Most ascent |
| Offline maps | Title "Offline maps", line "Offline maps use 33 MB · 4.0 GB free" | Title "Offline maps", line "33 MB used, 4.0 GB free" |
| Sheet (screen reader) | Handle "Trail details" · "Rigi-Panoramaweg (…trail…)" · "Show whole trail" | Handle "Sheet height" · name · "Show whole trail" |
| Offline maps rows | Map area · Map area · Map area | named after the place in view, else "Area near Rigi Kaltbad" style |

Re-check of the rewrites: no word three times within four lines.

### Sound
No finding: the app makes no sounds; feedback is visible.

### Respect
- No deceptive patterns: location is asked once, on tap, with a neutral "Not now"; nothing is pre-ticked.
- Low: "Share GPX" (exact start, end and times) is listed before "Share safely". For recorded tracks (step 5) the private option should come first.

## 4. Findings

Status 2026-12-01: 1–7 fixed (see the commit after this review); 8–19 open.

| # | Severity | Behave / principle | Place | Fix |
|---|---|---|---|---|
| 1 | high | `chart.tooltip`; H1, H6: values only spoken | Sheet, profile | While the cursor is set, show its distance and elevation as a label beside the cursor line (flips side near the edges); the spoken text stays. |
| 2 | medium | Tabs trap "lost when switching"; H3 | Bottom navigation → Map | Keep the map's route (trail, sheet height) when switching tabs; Map returns to it. |
| 3 | medium | `action.success`, `action.confirm` consequence; H5 | Delete (sheet, library row) | Dialog names the offline map and its size; after deleting, a message "Deleted “<name>”" for ≥ 10 s. Undo once deletion is soft (trash). |
| 4 | medium | `action.primary`, `action.danger` | Sheet, full height | One primary action (Make available offline, filled tonal); Delete last, apart from the rest, in the error colour. |
| 5 | medium | H6 recognition; H4 consistency (signifier) | Offline maps rows | Unnamed areas get the nearest place's name; tapping a row shows the area on the map, like library rows. |
| 6 | medium | Gulf of evaluation; basement switch; H1 | Sheet time chip; Settings pace | Chip shows the pace when the trail has its own ("≈ 2 h 25 min, relaxed"); Settings help: "Trails with their own pace keep it." |
| 7 | medium | H9 way out; H5 (catastrophic, irreversible) | Library → Delete all | Add "Export all first" to the dialog (exports, dialog stays open). |
| 8 | low | `page.loading`; figure and ground | Map at start | A loading state (skeleton or "Loading map") instead of an empty area. |
| 9 | low | Similarity (Gestalt) | Profile line | Draw the profile in the selected-trail colour. |
| 10 | low | `table.sorted`; H7 | Library | Show the active sort under the search field; remember it in settings. |
| 11 | low | `table.loading`, `page.loading` | Library, Offline maps | Skeleton rows while reading; Offline maps shows them too. |
| 12 | low | H8 | Empty library | One Import button: hide the floating one while the empty state shows its own. |
| 13 | low | No stuttering (H8) | Pace dialog, sort menu, offline header, handle label | Rewrites in the table above. |
| 14 | low | Respect: private option first | Share actions | "Share safely" first; for recordings it is the default. |
| 15 | low | Signifier | Map download button | Tooltip on long press ("Download area"), as for all icon buttons. |
| 16 | low | H2 | Pace choices | Drop "(×0.75)" in the trail's dialog (times say it); keep it in Settings or say "25 % quicker". |
| 17 | low | `status.success` (≥ 10 s) | Snackbars without action ("Exported…") | Long duration with a close button. |
| 18 | low | `table.noResults` | Library search | "Clear search" button under "Nothing matches …". |
| 19 | low | H10 | App | Help/About in step 7, linked from the flows' context hints. |

## What already works well
- Selecting a trail: highlight, fit and sheet at once (feedback, mapping).
- Profile and map linked both ways; the profile is one adjustable element for screen readers, with its range spoken.
- The banner names the cause and offers "Turn off"; it only appears while tiles are missing.
- Download area: size before downloading, too-large explained with the way out, double taps safe.
- Delete confirmations name the trail; deleting an area says how much space it frees.
- Status as text plus icon ("Available offline"), never colour alone.
- The "Work offline" switch says what it does and where.
- Each fact once in the sheet; numbers spoken with their labels; pace dialog shows consequences.
- Location: asked only on tap, reason first, neutral "Not now"; refusal handled.

## 5. Acceptance criteria
1. Given a trail with elevations at middle height, when the user drags along the profile, then a label beside the cursor shows the distance and elevation at that point, and it stays inside the chart at both ends.
2. A screen reader still announces the cursor as "2.3 km, 1,580 m, climbing" when the profile is adjusted.
3. Given a selected trail at middle height, when the user switches to Library and back to Map, then the same trail is selected and the sheet is at the same height.
4. Given a trail with an offline map, when the user taps Delete, then the dialog names the trail and says its offline map (with size) is removed too.
5. Given the user confirmed a delete, then a message "Deleted “<name>”" stays at least 10 s and can be closed; it does not take focus.
6. At full height, exactly one action is styled as primary, and Delete is the last action, set apart and in the error colour.
7. Given a downloaded area without a place name, then its row shows a name that tells it apart from other areas; tapping the row shows it on the map.
8. Given a trail with its own pace, then the time chip shows that pace; Settings' default pace row says trails with their own pace keep it.
9. Given the user opens "Delete all", then the dialog offers "Export all first"; choosing it exports and leaves the dialog open.
10. When the map screen opens before the style is read, then a loading state is visible instead of an empty area.
11. The profile line has the selected trail's colour, with at least 3:1 contrast against the sheet in light and dark themes.
12. Given the user sorted the library by name, when the app restarts, then the library is still sorted by name and the active sort is visible without opening the menu.
13. The stutter check finds no word three times within four lines on the pace dialog, sort menu, offline maps header and sheet.
14. In every share choice, "Share safely" comes first.
15. With TalkBack, the map's download button is announced as "Download area"; a long press shows the same as a tooltip.
16. At font scale 2.0, criteria 1, 6 and 8 still hold without text cut off.
