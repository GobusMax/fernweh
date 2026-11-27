# 0007 Offline areas: shared tiles, reference counts, user-started downloads

Status: accepted (2026-11-27, M1 step 3)

## Context
**What step 3 needed:**
- Areas the user downloads ("Download area") and trails made available offline ("Make available offline").
- Overlapping areas store shared tiles once.
- Deleting an area frees exactly what no other area uses.
- Each download respects OpenFreeMap's terms (ADR 0004): user-started, at most 3,000 tiles and 50 MB, at most 4 parallel requests.
- Progress, stop and storage use are visible.

The tile store (ADR 0006) already keyed tiles by set and z/x/y; areas come on top of it.

## Decision
- **Where areas live:** in the tile store's SQLite file (`files/tiles/tiles.db`), not in the library database.
  - They are a device-local cache of public data, not user content, so they are never synced or exported.
  - Area ids are local integers.
- **Reference counts as membership:**
  - `area_tile` lists each area's tiles; a tile's reference count is the number of areas listing it.
  - Deleting an area deletes the tiles no other area lists, then its rows, in one transaction.
  - Counts are derived, never stored, so they cannot drift.
  - `auto_vacuum = INCREMENTAL` plus `PRAGMA incremental_vacuum` after a delete returns the space to the system.
- **An area lists all its tiles up front:** they are written before the download starts, including tiles already stored. A stopped or interrupted area therefore knows exactly what is missing, and its shared tiles are protected from other deletes.
- **Missing tiles:**
  - A tile the provider does not have (404) is stored with empty data and served to MapLibre as "no content".
  - A complete area never asks for it again.
- **Limits count what is fetched:**
  - Planning lists the area's tiles and checks only the ones not yet stored against the limits (≤ 3,000 OpenFreeMap tiles, ≤ 45 MB estimated with the per-zoom sizes of ADR 0006, keeping a margin below 50 MB).
  - A second area next to a first is cheaper, because shared low zooms are already there.
  - Far beyond the limits (a zoomed-out map), tiles are only counted, never listed, so planning stays cheap.
- **Downloads:**
  - One area at a time, in a queue run in the app's scope (not a screen's), through the gateway: the offline switch, the User-Agent and 4 parallel requests per host apply.
  - The vector tile URL template is taken from a freshly fetched TileJSON when online, because OpenFreeMap's version path changes weekly.
  - **Stop:** keeps what is stored, and the area can be resumed.
  - **Interrupted:** an area stopped by an app kill shows as incomplete, with "Resume".
  - **Never automatic:** nothing resumes by itself, so every download stays started by the user.
- **Trail corridors:**
  - "Make available offline" keeps the base map and terrain within 2 km of the trail, at every zoom the map uses.
  - The planner walks each track segment and route (not joined across gaps) in steps of half the radius and takes the tiles under a square of the radius around each step. Waypoints count as single points.
  - Terrain plugins add `CorridorLayer`s (tile set, zooms, radius), such as Ridge Light's z10 within 46 km and z12 within 3.6 km. The plugin host supplies them from step 6; until then the list is empty.
  - The user confirms each trail download with its size. A corridor over the limits is refused with its size.
  - Deleting or renaming the trail deletes or renames its corridor.
- **"Download area":**
  - A full-screen map with a frame; the area is the map rectangle under the frame.
  - The size updates when the map comes to rest, and above the limit the user is asked to zoom in. Zoom buttons are the non-drag way to change it.
  - Areas already downloaded are outlined.
  - The area is named after the largest place labelled inside the frame (city, then town, then village, nearest the middle), read from the rendered map, so it works offline and sends nothing.
- **Storage view:** Settings → Offline maps shows:
  - what offline maps use and what is free;
  - each area's size, state (with percentages) and date;
  - for each delete, how much it frees.
- **Earlier downloads:** tiles from before areas existed (schema 1, and the step-1 file `files/tiles.db`) become one unnamed area, so nothing the user downloaded disappears silently.

## Consequences
- **Background work:** downloads run while the app process lives. Android may stop a long download in the background; the area then waits for "Resume". The later option is a user-initiated data transfer job (Android 14+) with a notification. This is for a later milestone, with recording's foreground service in step 5 as a model.
- **Updates:** OpenFreeMap tiles change weekly, but stored tiles are final. "Update area" (re-fetch, as one more user-started download) is a later feature; areas show their date meanwhile.
- **Map facade growth:** `:maps` exposes a few more `MapState` helpers (`boundsOf`, `placeName`, `zoomBy`, `show`, `view`) and an outline layer. MapLibre types still stay in `:maps`, apart from `MapState`.
- **One-time messages:** view models send snackbar messages through a buffered channel, so a message emitted while no screen collects is kept, not lost.

## Found while testing on the emulator
- **Cached ETag without its data:** MapLibre sometimes passes the ETag of a cached tile without the tile. Asking the server "not modified?" then left nothing to answer with, and a second map (the area selector) stayed grey. `MapResources` now uses an ETag only together with its data.
- **Unnamed buttons:** Material3 1.12.0-alpha03's `ExtendedFloatingActionButton` leaves its label out of the accessibility tree. `LabeledFab` names the button explicitly.
- **Long tab labels:** at large text sizes, tab labels hyphenate ("Einstellun-gen") instead of breaking mid-word.
