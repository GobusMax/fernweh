# Offline Maps and Open Map Data for a Local-First Hiking App

Research date: 2026-11-25. Scope: offline packaging, vector tile schemas, hiking map styles, data sources and terms, offline search, on-device processing in Kotlin Multiplatform (KMP). Context: GPL-3.0 KMP + Compose Multiplatform app, MapLibre Native via maplibre-compose, no own server, M1 = OpenFreeMap base map + Mapterhorn terrain.

Method note: WebSearch/WebFetch hit a rate limit midway, so many facts were checked by reading primary sources directly with curl: GitHub raw changelogs, the GitHub API, provider pages, and live tile endpoints. File sizes and tile sizes below were read from live download listings and endpoints on 2026-11-25.

---

## 1. Offline packaging approaches, update strategies, storage sizes, region catalogues, and MapLibre Native support for local PMTiles/MBTiles

### Takeaway
MapLibre Native (Android and iOS) reads local PMTiles directly (`pmtiles://file://...`) and has had an `mbtiles://` file source since 2021. Both work, but the open bugs are mostly about updating or corrupted files, and PMTiles sources cannot be used in MapLibre offline packs. The app has two workable offline paths. (a) MapLibre offline packs against OpenFreeMap, within its 3,000-tile / 50 MB per-download limit. (b) App-managed PMTiles files, which the app downloads itself and opens via `pmtiles://file://`. Dedicated app formats (.obf, .mwm, Mapsforge .map) are tied to their own renderers and are not usable with MapLibre.

### Cited Findings

**MapLibre Native: PMTiles**
- Android docs: "Starting MapLibre Android 11.7.0, PMTiles archives are supported as tile sources." Supported URL forms: `pmtiles://https://...`, `pmtiles://file://<absolute path>` (e.g., built from `getExternalFilesDir`/`filesDir`), and for bundled assets `pmtiles://asset://<name>.pmtiles` or `pmtiles://file:///android_asset/<name>.pmtiles`. The prefix works for `vector`, `raster` and `raster-dem` sources. Relative paths do not work (unlike GL JS). The docs say: "PMTiles sources do not support offline pack downloads or caching." — [MapLibre Android PMTiles example](https://maplibre.org/maplibre-native/android/examples/data/PMTiles/)
- Version conflict: the docs say 11.7.0, but the Android CHANGELOG lists "Add PMTiles support (#2882)" under **11.8.0**, and the MapLibre January 2025 newsletter also credits 11.8.0. — [Android CHANGELOG](https://github.com/maplibre/maplibre-native/blob/main/platform/android/CHANGELOG.md); [MapLibre Newsletter Jan 2025](https://maplibre.org/news/2025-02-03-maplibre-newsletter-january-2025/)
- iOS: "Add support for PMTiles with `pmtiles://` URL scheme (#2882)" in iOS **6.10.0**. — [iOS CHANGELOG](https://github.com/maplibre/maplibre-native/blob/main/platform/ios/CHANGELOG.md)
- Later PMTiles changes in Native:
  - "Force PMTiles metadata to always have XYZ tile scheme" (Android 11.8.8 / iOS 6.14.0).
  - "better handle tile compression in PMTiles sources" (#4159, Android 13.0.x / iOS 6.25.0).
  - "Implement ambient cache for PMTiles sources" (#4290, Android 13.3.0 / iOS 6.27.0).
  - Metadata decompression failure now returns an error instead of crashing (#4399).
  - "Load PMTiles archives bundled in the APK `assets/` directory with `pmtiles://asset://...` URLs. Asset requests now read only the requested byte range" (#4602, Android 13.7.1).
  - Sources: [Android CHANGELOG](https://github.com/maplibre/maplibre-native/blob/main/platform/android/CHANGELOG.md); [iOS CHANGELOG](https://github.com/maplibre/maplibre-native/blob/main/platform/ios/CHANGELOG.md)
- Known open PMTiles issues:
  - Replacing a local archive at the same path: "`PMTilesFileSource` caches each archive's header, TileJSON and directories by URL for the life of the process... When an app updates its offline data by replacing `file:///.../region.pmtiles` at the same path, the new file is then read through the old header and directories... until the process restarts. Reloading the style doesn't help." The fix PR is open (2026-10-30). — [PR #4891](https://github.com/maplibre/maplibre-native/pull/4891)
  - SIGSEGV (null deref) in the `PMTilesFileSource` thread during normal interaction (Android 13.2.0, open). — [Issue #4459](https://github.com/maplibre/maplibre-native/issues/4459)
  - Hard crash "incorrect header check" when a hosted PMTiles file is replaced while the app runs (open). — [Issue #3658](https://github.com/maplibre/maplibre-native/issues/3658)
  - A directory-cache eviction fix is open. — [PR #4629](https://github.com/maplibre/maplibre-native/pull/4629)
  - Feature request for a PMTiles area download mechanism (open since 2024). — [Issue #2352](https://github.com/maplibre/maplibre-native/issues/2352)
- `raster-dem` caveat on Android: sources added programmatically cannot set `encoding` through the current Android API, so a terrarium-encoded `raster-dem` source must be defined in the style JSON. — [MapLibre Android PMTiles example](https://maplibre.org/maplibre-native/android/examples/data/PMTiles/)
- Recent `raster-dem` fixes:
  - `raster-dem` sources from a `url` now respect inline `minzoom`/`maxzoom`. Invalid `encoding` is now rejected; previously such a source was "decoded as Mapbox whatever its encoding" (#4557, Android main).
  - "Load `raster-dem` tiles at the rounded zoom level, like raster sources and MapLibre GL JS" (#4650).
  - Source: [Android CHANGELOG](https://github.com/maplibre/maplibre-native/blob/main/platform/android/CHANGELOG.md)

**MapLibre Native: MBTiles**
- "Added the mbtiles file source for rendering vector tiles from file stored locally on the device" — Android 9.3.0 (January 6, 2021) and iOS 5.10.0. `MaptilerFileSource` was later renamed `MBTilesFileSource` (#198). — [Android CHANGELOG](https://github.com/maplibre/maplibre-native/blob/main/platform/android/CHANGELOG.md); [iOS CHANGELOG](https://github.com/maplibre/maplibre-native/blob/main/platform/ios/CHANGELOG.md)
- MBTiles is still maintained in 2026:
  - iOS 7.1.0: "each tile of an `mbtiles://` source is read and decoded once instead of twice (#4985)".
  - `file://` and `mbtiles://` URL percent-handling fix (#4926).
  - Source: [iOS CHANGELOG](https://github.com/maplibre/maplibre-native/blob/main/platform/ios/CHANGELOG.md)
- Known MBTiles issues:
  - Opening an invalid/corrupt MBTiles file "terminates the process" because SQLite throws on the file source thread uncaught. Fix PR open (2026-11-08). — [PR #4921](https://github.com/maplibre/maplibre-native/pull/4921); [Issue #2558](https://github.com/maplibre/maplibre-native/issues/2558) ("database disk image is malformed" → SIGABRT)
  - "Updating local mbtiles file causes crash" (open since 2021). — [Issue #100](https://github.com/maplibre/maplibre-native/issues/100)
  - "Load mbtiles from apk assets on Android" (open). — [Issue #3559](https://github.com/maplibre/maplibre-native/issues/3559)
  - "Proposal: improvements to local MBTiles FileSource" (open since 2021). — [Issue #32](https://github.com/maplibre/maplibre-native/issues/32)
- The official Android PMTiles docs page does not mention MBTiles, and no current Android how-to page for `mbtiles://` was found. An issue asking for a tutorial is open. — [Issue #739](https://github.com/maplibre/maplibre-native/issues/739)
- Native has no GL-JS-style `addProtocol` (custom URL schemes). The feature request lists the existing schemes as "https, file, asset, mbtiles, and pmtiles" (open). — [Issue #3562](https://github.com/maplibre/maplibre-native/issues/3562)

**maplibre-compose (KMP wrapper)**
- Offline packs work on Android, iOS and Desktop ("The browser has no offline API").
  - Packs are defined with `OfflinePackDefinition.TilePyramid(styleUrl, bounds, pixelRatio, minZoom, maxZoom)` or `OfflinePackDefinition.Shape` (GeoJSON geometry).
  - `offlineStorage.create(...)` registers a pack paused; `resume` starts it.
  - Progress states: `Healthy`, `Error`, `TileLimitExceeded`, `NotReported`.
  - `invalidate` "rechecks tiles against the server and updates the ones that changed".
  - Packs hold "map tiles, the style, and other assets".
  - The doc's own example uses `https://tiles.openfreemap.org/styles/liberty` with minZoom 10 / maxZoom 14.
  - Source: [maplibre-compose: Download maps for offline use](https://maplibre.org/maplibre-compose/offline/)
- `MapRequestInterceptor` rewrites URLs or adds HTTP headers. `MapResourceProvider(scheme = "app")` "supplies bytes for rewritten URLs it accepts", returning `MapResourceLoad.Bytes`, `NoContent` (empty tile) or `Failed`. Hooks are set once via `DefaultMapRuntime.configure` and apply to maps, snapshotters and offline operations. — [maplibre-compose: Rewrite or serve map requests](https://maplibre.org/maplibre-compose/requests/)
- v0.20.0 (2026-10-10):
  - "`MapResourceProvider` and custom tile providers run on `Dispatchers.IO`, so a provider can do blocking reads, for example from MBTiles, SQLite, or app assets."
  - Android/iOS/macOS/desktop "now use MapLibre Native FFI 0.202610.0".
  - The release "contains many small breaking API changes" (pre-1.0).
  - Source: [maplibre-compose releases](https://github.com/maplibre/maplibre-compose/releases)
- Since PR #1710, a throwing interceptor fails the request rather than sending it unmodified. — [maplibre-compose PR #1710](https://github.com/maplibre/maplibre-compose/pull/1710)
- Android 13.0.0 made Vulkan the default backend of `org.maplibre.gl:android-sdk`; OpenGL ES remains available as `android-sdk-opengl`. Recent fixes target GPU-specific Vulkan issues: an Adreno 600 `VK_ERROR_DEVICE_LOST` workaround (#4666) and an open PowerVR banding bug. — [Android CHANGELOG](https://github.com/maplibre/maplibre-native/blob/main/platform/android/CHANGELOG.md); [Issue #4506](https://github.com/maplibre/maplibre-native/issues/4506)
- Open rendering discrepancy: some low-zoom Protomaps fill polygons render as "large wedges" on Android 13.7.1 (also 12.3.1, 11.8.0) but correctly in GL JS. — [Issue #5017](https://github.com/maplibre/maplibre-native/issues/5017)
- Native also parses MLT (MapLibre Tile) vector tiles: "Add support for parsing MLT-format vector tile sources (#3246)", plus "Enable FastPFOR encodings in MLT (#4146)". — [Android CHANGELOG](https://github.com/maplibre/maplibre-native/blob/main/platform/android/CHANGELOG.md)

**Other packaging formats and sizes (Alpine examples, read 2026-11-25)**
- **OsmAnd .obf** (zipped per region; each file holds "Map, Roads, POI, Transport, Address data"). Austria is split into its 9 Länder and Bavaria into Regierungsbezirke. Austria_tyrol_europe_2.obf.zip = 131.9 MB; Austria_salzburg = 83.1 MB (dated 01.11.2026). — [OsmAnd download list](https://download.osmand.net/list.php)
- **OsmAnd update strategy**: "OsmAnd Live" delta files on top of a base map. "Live files contain the differences from published map files." Hourly updates need a paid subscription, and per the builder blog the deltas "work in a reasonable way for 5-6 months" before the base map should be re-downloaded. These sources are partly old. — [OsmAnd Maps & Resources docs](https://www.osmand.net/docs/user/personal/maps-resources); [OsmAnd OSM Live blog](https://osmand.net/blog/osm-live)
- **CoMaps / Organic Maps .mwm**: CoMaps' `countries.txt` (map version 261105) splits countries into sub-regions:
  - Austria: 11 files, 41.6–147.2 MB each (e.g., Austria_Tyrol 97.6 MB, Salzburg 67.7 MB).
  - Switzerland: 8 files (36.0–120.8 MB).
  - Italy_Trentino-Alto Adige Sudtirol: 123.0 MB.
  - Slovenia: East 186.3 MB + West 140.3 MB.
  - Source: [CoMaps countries.txt](https://codeberg.org/comaps/comaps/src/branch/main/data/countries.txt)
- CoMaps decoupled map versions from app versions, enabling "weekly map updates without the need to update the app version first". — [CoMaps support: differences from Organic Maps](https://www.comaps.app/support/how-do-the-features-differ-from-those-of-organic-maps/)
- A 2025 OSM diary post compared Thailand: CoMaps splits it into three maps (largest 182 MB) vs. an OsmAnd map of over 500 MB (search-snippet level; not independently verified). — [SeverinGeo OSM diary](https://www.openstreetmap.org/user/SeverinGeo/diary/408690)
- **Mapsforge .map** (v5): austria.map 528 MB (2026-08-21); switzerland.map 319 MB (2026-09-23). — [download.mapsforge.org v5/europe](https://download.mapsforge.org/maps/v5/europe/)
- **OpenAndroMaps** (Mapsforge-based, zipped): Alps.zip 2.95 GB, Alps-East.zip 1.49 GB, Alps-West.zip 1.52 GB, Austria.zip 1.22 GB, Switzerland.zip 0.82 GB (Nov 2026). The zips may contain more than the .map file; contents not checked. — [OpenAndroMaps mapsV5/europe](https://ftp.gwdg.de/pub/misc/openstreetmap/openandromaps/mapsV5/europe/)
- **Raw OSM for reference**: Geofabrik austria-latest.osm.pbf = 816 MB; alps-latest.osm.pbf = 2.34 GB (2026-11-25). — [Geofabrik Austria](https://download.geofabrik.de/europe/austria-latest.osm.pbf); [Geofabrik Alps](https://download.geofabrik.de/europe/alps-latest.osm.pbf)
- **VersaTiles**:
  - Planet tileset `osm-vector.versatiles` (Shortbread schema, z0–14) = 62.1 GB (build 20261027). Earlier builds: 20260105 (58.1 GB), 20260413 (59.1 GB), 20260608 (62.0 GB).
  - The download page offers bounding-box selection and output as `.versatiles`, `.pmtiles`, `.mbtiles` or `.tar` via `versatiles convert "https://download.versatiles.org/osm-vector/osm-vector.versatiles" ...`, and asks: "Please use this download service only to download these files."
  - Also offered: `elevation-raster` "© Mapterhorn" (331.2 GB), `landcover-vector` (ESA WorldCover + OSM, 4.1 GB), `hillshade-vector` (105.4 GB, alpha).
  - Sources: [download.versatiles.org](https://download.versatiles.org/); [VersaTiles docs](https://docs.versatiles.org/)
- **Protomaps**: "A full planet file is roughly 120 gigabytes, including zoom levels from 0 to 15. Please note that URLs may change and hotlinking to these downloads are discouraged. Instead, you should copy the tileset to your own Cloud Storage." Daily v4 builds at maps.protomaps.com/builds; the bucket keeps "All builds for the past week" plus the latest build per patch version. Partial downloads use `pmtiles extract` (with `--maxzoom`); "Each additional zoom level roughly doubles the size of the file." — [Protomaps Basemap Downloads](https://docs.protomaps.com/basemaps/downloads)
- **PMTiles area-download efficiency**: PMTiles orders tiles on a Hilbert curve, so "tiles that are close together can be downloaded in only a few range requests", unlike one request per tile from z/x/y endpoints. — [maplibre-native Issue #2352](https://github.com/maplibre/maplibre-native/issues/2352)
- Mapsforge-style offline is the model in apps like Vespucci. Vespucci uses a Java PMTiles reader over OkHttp range requests. — [simonpoole/pmtiles-reader README](https://github.com/simonpoole/pmtiles-reader)

**Measured tile sizes (live endpoints, Alps near Innsbruck, 2026-11-25)**
- OpenFreeMap TileJSON: maxzoom 14, OpenMapTiles layers (`aerodrome_label, aeroway, boundary, building, housenumber, landcover, landuse, mountain_peak, park, place, poi, transportation, transportation_name, water, water_name, waterway`), build `20261122_124456_pt`. Sampled gzipped vector tiles: z14 = 6.1 KB, 15.5 KB, 53.7 KB; z13 = 28.4 KB; z12 = 37.1 KB. — [OpenFreeMap TileJSON](https://tiles.openfreemap.org/planet)
- Mapterhorn sampled tiles (512 px lossless WebP, RIFF/VP8L): z10 = 171–185 KB, z12 = 132–150 KB, z14 = 125–146 KB, z16 = 79–126 KB. TileJSON declares `"encoding":"terrarium","tileSize":512`. — [Mapterhorn TileJSON](https://tiles.mapterhorn.com/tilejson.json)

### Inferences
- **OpenFreeMap pack size budget** (calculation): at 47°N a z14 tile spans about 40,075 km × cos 47° / 16,384 ≈ 1.67 km, i.e., about 2.8 km². A 3,000-tile pack (z14 plus about 1/3 extra for lower zooms) holds about 2,250 z14 tiles, about 6,250 km² (about 79 × 79 km). At the sampled ~6–54 KB per tile, the 50 MB cap probably binds first in dense areas. A realistic single download is roughly 50×50 to 70×70 km in the Alps. A whole Land like Tyrol (≈12,600 km²) needs several user-started downloads, which the ToS explicitly allows.
- **Recommended M1 architecture**:
  1. Use maplibre-compose `OfflineStorage` packs against OpenFreeMap. Packs give tile revalidation via `invalidate` and bundle the style, glyphs and sprites.
  2. Enforce the 3,000-tile / 50 MB / 4-parallel limits client-side: pre-compute tile counts before `create`.
  3. Set a unique User-Agent. Whether `MapRequestInterceptor.headers` can override User-Agent was not verified (see Gaps).
- **Terrain**: keep Mapterhorn in app-managed PMTiles files rather than offline packs, so the same bytes serve hillshade (`pmtiles://file://` in the style JSON) and ray tracing (read by the app's own PMTiles reader).
- **Avoid in-place file replacement**: given #4891 and the MBTiles crash issues, write each update to a new versioned filename (e.g., `terrain-alps-2026-11.pmtiles`), switch the style to it, then delete the old file. Do not overwrite in place.
- **Prefer PMTiles over MBTiles for app-managed files** (more active development, asset byte-range reads, ambient cache). If MBTiles or another SQLite container is needed, maplibre-compose's `MapResourceProvider` can serve tiles from it on `Dispatchers.IO` while bypassing Native's crash-prone MBTiles source.
- **.obf/.mwm/.map are not options for a MapLibre renderer.** Their main lesson is UX: split countries into sub-regions of about 40–190 MB in a hierarchical catalogue, show the size before download, and offer weekly or monthly updates.
- **Updates for PMTiles** are full re-downloads per region file; no diff format exists. MapLibre packs can revalidate tile-by-tile (`invalidate`). OsmAnd-style deltas need server-side infrastructure the app does not have.

### Gaps
- Whether the 11.7.0 or 11.8.0 Android release first shipped PMTiles (docs and changelog disagree; 11.8.0 appears correct from the changelog).
- The default MapLibre Native offline tile-count limit (the Mapbox-era 6,000-tile limit is mentioned in the old changelog; the current default and whether maplibre-compose exposes it were not verified).
- Whether maplibre-compose's `MapRequestInterceptor.headers` can override the `User-Agent` header, or whether Native/FFI sets it separately (OpenFreeMap requires a unique UA).
- No current figures for Organic Maps/CoMaps diff updates (whether they ship mwm diffs or full files) were found.
- Exact PMTiles sizes of an Alpine OpenMapTiles/Shortbread extract were not measured (`pmtiles extract --dry-run` was not available in this environment).

---

## 2. Vector tile schemas and hiking data: OpenMapTiles vs Shortbread vs Protomaps; route overlays, contours, hillshade, 3D terrain

### Takeaway
None of the three open schemas carries `sac_scale`, `trail_visibility`, hiking route relations, via ferrata or springs. OpenMapTiles (used by OpenFreeMap) is the richest for hiking: it has a `mountain_peak` layer with `ele`, path subclasses, `mtb_scale`, `surface`, rock/scree/glacier landcover and protected areas. Shortbread lacks peaks entirely, and Protomaps v4 has peak POIs but no documented elevation field. Hiking-specific data therefore needs its own overlay. MapLibre Native has the 2025 hillshade methods and color-relief (Android 13.0.0 / iOS 6.24.0), no contour support (GL JS-only plugin), and 3D terrain is still on an unmerged feature branch.

### Cited Findings

**OpenMapTiles** (OpenFreeMap's schema; [schema page](https://openmaptiles.org/schema/))
- `transportation`:
  - `class` includes `path` and `track`.
  - `subclass` includes `path, footway, cycleway, steps, bridleway, corridor, platform, pedestrian`.
  - Fields: `mtb_scale` ("Original value of the mtb:scale tag (highways only)"), `surface` (`paved`/`unpaved`), `foot`, `horse`, `bicycle`, `access`, `official` ("Whether or not a path or trail is official").
  - No `sac_scale`/`trail_visibility`.
- `transportation_name` has `route_1_` … `route_6_` with `network`, `ref`, `name`, `colour`. The page does not say which route types (hiking vs. road) are included.
- `mountain_peak`: classes `peak, volcano, saddle, ridge, cliff, arete`; fields `ele` (m), `ele_ft`, `rank` ("Rank of the peak within one tile"), `customary_ft`.
- `landcover` subclasses include `bare_rock`, `scree`, `glacier`, `fell`, `heath`.
- `park` class is derived from `protection_title` (e.g., `national_park`, `nature_reserve`).
- `poi.subclass` holds the original `amenity`/`tourism`/... value, so `alpine_hut`, `drinking_water` etc. would appear as subclasses. The page gives no explicit list, so this is not confirmed there.

**Shortbread 1.0** (VersaTiles' schema; [schema](https://shortbread-tiles.org/schema/1.0/))
- Zoom 0–14.
- `streets`: kinds `track, footway, steps, path, pedestrian, cycleway` (13+); `tracktype`, `surface` (11+); `bicycle`, `horse` (14+); no `sac_scale`/`trail_visibility`; no `bridleway` kind.
- `pois` (z14 only) include `shelter`, `drinking_water`, `alpine_hut`, `viewpoint`, but **not** `wilderness_hut`, `spring` or `peak`.
- **No peak/mountain layer and no `ele` field.**
- `land` has `bare_rock`, `scree`, `shingle`; glaciers are in `water_polygons` (`kind=glacier`).
- `aerialways` (12+) with cable_car/gondola/chair_lift/drag_lift etc.
- No protected-area layer and no route layer.

**Protomaps basemap v4** ([layers](https://docs.protomaps.com/basemaps/layers))
- `roads` kind `path` with `kind_detail` `path, track, bridleway, steps, pedestrian, cycleway, corridor, sidewalk, crossing...`; no `sac_scale`/`trail_visibility`.
- `pois` kinds include `peak`, `alpine_hut`, `shelter`, `drinking_water`, `water_point`, `viewpoint`, `wilderness_hut`, `ranger_station`, `picnic_site`. The list "is not comprehensive"; no elevation field is documented.
- `landuse` includes `bare_rock`, `glacier`, `national_park`, `protected_area` (no `scree`).
- `transit` layer "is currently empty".

**Hiking route overlays**
- Waymarked Trails renders layers of marked hiking/cycling/MTB/riding/skating/slope routes plus hillshading over a base map. The site code is GPLv3. — [OSM Wiki: Waymarked Trails](https://wiki.openstreetmap.org/wiki/Waymarked_Trails)
- OSM tile servers forbid offline prefetch: the OSMF tile policy prohibits features like "Download city/country for offline use" and requires an identifying User-Agent. — [OSMF Tile Usage Policy](https://operations.osmfoundation.org/policies/tiles/)

**Hillshade and color relief (style spec)**
- `hillshade-method` values: `standard` (default, "legacy"), `basic` (like `gdaldem` default), `combined` (intensity scales with slope, like `gdaldem -combined`), `igor` ("tries to minimize effects on other map features beneath", like `gdaldem -igor`), `multidirectional` (multiple light sources).
- SDK support: js 5.5.0, **android 13.0.0, ios 6.24.0**.
- Defaults: `hillshade-illumination-direction` 335, `hillshade-illumination-altitude` 45 (new property, same SDK versions), `hillshade-exaggeration` 0.5.
- `color-relief` layer: `color-relief-color`, `color-relief-opacity`, `resampling`; android 13.0.0 / ios 6.24.0.
- `raster-dem` encodings: `terrarium`, `mapbox`, `custom` (with `redFactor/greenFactor/blueFactor/baseShift`).
- Source: [maplibre-style-spec v8.json](https://github.com/maplibre/maplibre-style-spec/blob/main/src/reference/v8.json)
- Native changelog entries:
  - "Update Hillshade Algorithms and add Color-Relief Layer support (#3965)" in Android 13.0.0 / iOS 6.24.0.
  - Fix for "color-relief/hillshade invisible above fill layers on Metal/Vulkan/WebGPU" (#4166).
  - iOS 7.1.0: hillshade/color-relief "no longer redo work on every frame", and hillshade is drawn "without pixel snapping while the camera moves".
  - Sources: [Android CHANGELOG](https://github.com/maplibre/maplibre-native/blob/main/platform/android/CHANGELOG.md); [iOS CHANGELOG](https://github.com/maplibre/maplibre-native/blob/main/platform/ios/CHANGELOG.md)
- GL JS has an official multidirectional hillshade example. — [MapLibre GL JS example](https://maplibre.org/maplibre-gl-js/docs/examples/add-a-multidirectional-hillshade-layer/)

**Contours**
- maplibre-contour is "a plugin to render contour lines in MapLibre GL JS from `raster-dem` sources" (terrarium or mapbox encoding). It works through GL JS's protocol hook (`demSource.setupMaplibre(maplibregl)`, `contourProtocolUrl(...)`) and generates vector tiles with per-zoom `thresholds` (e.g., z14: 50/200 m). — [maplibre-contour README](https://github.com/onthegomap/maplibre-contour)
- A native contour source for maplibre-native was proposed and implemented in an AI-assisted PR, then "Closed as per AI policy" (May 2026). A maintainer said contour lines will be a user story for the upcoming plugin system. — [Issue #4283](https://github.com/maplibre/maplibre-native/issues/4283); [PR #4284](https://github.com/maplibre/maplibre-native/pull/4284)
- Android 13.7.1 added "an experimental C plugin API for custom style layer types" (separate `-with-plugin-api` artifacts). — [Android CHANGELOG](https://github.com/maplibre/maplibre-native/blob/main/platform/android/CHANGELOG.md)

**3D terrain**
- The style spec's `terrain` property on Android/iOS links to issue #252 (not supported). — [v8.json](https://github.com/maplibre/maplibre-style-spec/blob/main/src/reference/v8.json)
- The "Terrain 3D" PR (#4190) is open on a `feature/terrain-3d` branch with active merges as of 2026-11-25. A "test and measurement groundwork before the merge to `main`" issue was opened 2026-11-18. — [PR #4190](https://github.com/maplibre/maplibre-native/pull/4190); [Issue #5036](https://github.com/maplibre/maplibre-native/issues/5036)

### Inferences
- **Hiking overlay**: the realistic route without an own server is a self-built overlay PMTiles, distributed as static files (e.g., release assets or object storage).
  - Build it with Planetiler (Java, Apache-2.0) in CI with a custom profile: paths with `sac_scale`/`trail_visibility`, route relations (`route=hiking` with network iwn/nwn/rwn/lwn, `osmc:symbol`), `via_ferrata`, `natural=spring`, huts, and peaks with `ele`/prominence.
  - It is ODbL-licensed (produced work/derivative database; see §4).
  - Waymarked Trails raster overlays are an alternative only for online use (no verified bulk/offline permission).
- **Contours on-device**: maplibre-contour cannot run on Native. The closest equivalent is to port its isoline algorithm to Kotlin and serve the generated MVT bytes through maplibre-compose's `MapResourceProvider` under a custom scheme (e.g., `app://contours/{z}/{x}/{y}`), declared as a `vector` source. This reuses the Mapterhorn tiles already on disk and avoids a second download. Native's plugin API could later host a native contour layer.
- **Hillshade defaults for a hiking map**: `igor` or `multidirectional` usually read best under dense topo symbology. Keep `standard` as the fallback for older Native builds (<13.0.0 Android / <6.24.0 iOS). `color-relief` gives hypsometric tints, but slope-angle shading (e.g., >30° avalanche terrain) needs the app's own computed raster, served via `MapResourceProvider`.
- **No 3D terrain** on Native in released versions; plan 2D hillshade + contours for M1 and treat 3D as future.

### Gaps
- No primary source found on which route types OpenMapTiles' `route_N_*` fields include (road routes only vs. also hiking networks), or on OpenFreeMap's exact OpenMapTiles version.
- The Waymarked Trails tile usage policy page could not be retrieved (404s); terms for third-party app use and offline caching are unverified.
- Whether Protomaps v4 peak POIs carry an elevation attribute in the actual tiles (docs list none).

---

## 3. Hiking/topographic map styles, and licensing of styles, fonts/glyphs and sprites for offline use

### Takeaway
All the major MapLibre vector styles are permissively licensed (MIT/BSD code; CC-BY 4.0 or CC0 design), but none is a hiking/topo style out of the box. OSM Liberty / OpenFreeMap Liberty is the best maintained OpenMapTiles base to fork. Using OpenMapTiles-derived styles requires a visible "© OpenMapTiles" credit. Fonts are typically Noto Sans (OFL) and icons Maki (CC0), so glyphs and sprites can be bundled offline. OpenTopoMap is the reference look for a hiking map, but it is CC-BY-SA raster, served from a shrinking volunteer server.

### Cited Findings
- **OpenFreeMap styles**:
  - Styles: Positron, Bright, Liberty, Dark, Fiord (plus 3D); e.g., `https://tiles.openfreemap.org/styles/liberty`.
  - Customized styles must be self-hosted ("host its style JSON yourself").
  - Source: [OpenFreeMap Quick Start](https://openfreemap.org/quick_start/)
- OpenFreeMap styles repo:
  - The OpenMapTiles styles (Bright, Positron, Dark, Fiord) "are abandoned by their upstream project. Liberty is fresh and alive".
  - Repo licence MIT. Liberty/Bright code is BSD-3, design CC BY 4.0 (derived from Mapbox Open Styles).
  - Fonts: "Noto Sans ... SIL Open Font License, Version 1.1". Icons: "Maki POI icon set ... CC0 1.0 Universal".
  - Sources: [hyperknot/openfreemap-styles README](https://github.com/hyperknot/openfreemap-styles); [LICENSE.md](https://github.com/hyperknot/openfreemap-styles/blob/main/LICENSE.md)
- **OpenMapTiles design licence**: CC-BY 4.0. "Products or services using maps derived from OpenMapTiles schema need to visibly credit 'OpenMapTiles.org' or reference 'OpenMapTiles' with a link". Example corner credit: "© OpenMapTiles © OpenStreetMap contributors". Exceptions need written permission from MapTiler. — [OpenMapTiles LICENSE.md](https://github.com/openmaptiles/openmaptiles/blob/master/LICENSE.md)
- OpenFreeMap's TileJSON attribution string: "OpenFreeMap © OpenMapTiles Data from OpenStreetMap". — [OpenFreeMap TileJSON](https://tiles.openfreemap.org/planet)
- **Protomaps basemaps**:
  - Licensing: "All code is BSD-3 · Map design is CC0 · Tilesets are ODbL, attribute OSM". Forks or services must be named differently from "Protomaps". Some styles include MIT-licensed Tangram icons.
  - Five default flavors, each with its own spritesheet. Custom sprites can be built with `spritegen`/`spreet` (e.g., from CC0 Maki).
  - Sources: [protomaps/basemaps README](https://github.com/protomaps/basemaps); [Protomaps Basemap Flavors](https://docs.protomaps.com/basemaps/flavors)
- **VersaTiles style**: MIT licence. `osm()` offers palettes `colorful`, `natural`, `muted`, `gray`, `toner`, each with dark variants, plus `satellite`. v7 adds "one light that shades terrain, 3D buildings and the globe". VersaTiles also publishes font-glyph and sprite generators. — [versatiles-style README](https://github.com/versatiles-org/versatiles-style); [VersaTiles docs](https://docs.versatiles.org/)
- **OpenTopoMap**:
  - Licence CC-BY-SA; tiles at `https://{a|b|c}.tile.opentopomap.org/{z}/{x}/{y}.png`; required credit "Kartendaten: © OpenStreetMap-Mitwirkende, SRTM | Kartendarstellung: © OpenTopoMap (CC-BY-SA)".
  - Use is fine "sofern unser Server z.B. durch Massendownloads nicht zu stark beansprucht wird" ("as long as our server is not overloaded, e.g. by mass downloads"), with no availability guarantee.
  - The render server moved "to a smaller vServer on 05.01.2026" after university hosting ended, and a vector-tile version is planned.
  - Source: [OpenTopoMap About](https://opentopomap.org/about)
- **Thunderforest** (commercial, including Outdoors/Landscape):
  - "Absolutely no bulk-downloading scraping, pre-downloading, pre-caching or anything similar without an appropriate plan"; bulk requires the "Small Business plan or higher".
  - "Tiles may be cached in-browser and on-device for offline use" (normal-use caching).
  - Source: [Thunderforest Terms](https://www.thunderforest.com/terms/)
- **Tracestrack** markets a "Vector based Topo map and Elevation API" as a commercial API (its Topo map is "a featured map on OpenStreetMap"). — [Tracestrack](https://www.tracestrack.com/en/terms/)
- **Offline glyphs and sprites**: maplibre-compose offline packs include "the style, and other assets". Native can load APK assets from `asset://` and `file:///android_asset/...` URIs ("the form used by WebView and Compose Multiplatform's `Res.getUri()`", #4501), so glyph PBFs and sprites can ship inside the app. — [maplibre-compose offline](https://maplibre.org/maplibre-compose/offline/); [Android CHANGELOG](https://github.com/maplibre/maplibre-native/blob/main/platform/android/CHANGELOG.md)
- Native fix: "Tiles whose labels need a glyph range that fails to load now render without those glyphs, and the range is requested again" (#4837). — [Android CHANGELOG](https://github.com/maplibre/maplibre-native/blob/main/platform/android/CHANGELOG.md)

### Inferences
- **Practical path**: fork OpenFreeMap Liberty (MIT/BSD + CC-BY 4.0 design; Noto Sans OFL; Maki CC0) into an in-app hiking style.
  - Add: hillshade (Mapterhorn), contours (on-device), a path-difficulty overlay (own tiles), peaks with `ele` labels from `mountain_peak`, and huts/water from `poi.subclass`.
  - Bundle style JSON, glyph ranges (at least Latin, plus the ranges needed for German/Italian/French/Slovenian names) and sprites as app assets. This decouples offline rendering from OpenFreeMap's style URL and avoids re-downloading glyphs per pack.
  - Keep "© OpenMapTiles" and "© OpenStreetMap" visible.
- **What makes a good hiking style** (synthesis of the data available, not from one source):
  - Strong path hierarchy with difficulty encoding (sac_scale, not available in base tiles).
  - Contours with index lines and elevation labels; hillshade tuned not to drown symbols (`igor`).
  - Rock/scree/glacier textures; peaks/saddles with elevation; huts, shelters, water sources.
  - Marked-route overlays; protected-area boundaries; aerialways; muted roads and buildings.
- **GPL-3.0 compatibility**: CC-BY 4.0 / CC0 / MIT / BSD / OFL assets can be bundled with a GPL-3.0 app (styles are data/assets, not linked code). A CC-BY-SA source (OpenTopoMap tiles) would impose share-alike on derived map images.

### Gaps
- Americana's licence and schema could not be fetched (README request failed); no verified details.
- Tracestrack terms for offline caching were not readable from the fetched page.
- No authoritative "hiking style best practices" document was found; the list above is synthesis.

---

## 4. Data sources and terms: OpenFreeMap, VersaTiles, Protomaps, Mapterhorn, commercial providers, government open data, Copernicus DEM, ODbL obligations, sustainability

### Takeaway
The M1 choices are legally sound. OpenFreeMap's ToS (updated 2026-11-24) explicitly allows user-started offline downloads within limits. Mapterhorn explicitly allows offline storage and caching, adds no licence of its own, and aggregates CC-BY/CC0/OGD sources (in the Alps: BEV and the Austrian Länder, swisstopo, Bavaria, South Tyrol CC0, IGN, ARSO). Attribution must follow OSMF guidelines plus per-source DEM credits. The main risk is sustainability. OpenFreeMap is a single-company, donation-funded service that "may discontinue it at any time without notice", and OpenTopoMap has already downsized. Endpoints must therefore be configurable, with a static-PMTiles fallback.

### Cited Findings

**OpenFreeMap**
- ToS (Hyperknot Software Kft., Hungary; "Last Updated: November 24, 2026"): users must not "Collect data from the service in automated ways, except for offline downloads as described below". Offline downloads are allowed if each is "at most 3,000 tiles and at most 50 MB", "made with at most 4 parallel requests", "sent with a unique User-Agent identifying your app". "Larger areas or long routes can be saved as several separate downloads, each started by the user and each within these limits." — [OpenFreeMap ToS](https://openfreemap.org/tos/)
- Same ToS: "We aim to maintain the Site's availability but may discontinue it at any time without notice". The service is provided "as-is". — [OpenFreeMap ToS](https://openfreemap.org/tos/)
- Funding is through GitHub Sponsors; the author asks for recurring donations "needed to cover server costs". Self-hosting with full-planet Btrfs images is documented. — [OpenFreeMap Quick Start](https://openfreemap.org/quick_start/)

**Mapterhorn**
- Distribution: "Terrarium-encoded terrain rgb tiles as webp images with 512 pixel width", bundled into multiple PMTiles archives; also a zxy endpoint `https://tiles.mapterhorn.com/{z}/{x}/{y}.webp`. Infrastructure support from Cloudflare (R2, Workers, bandwidth).
- Area extracts via `pmtiles extract --bbox=... https://download.mapterhorn.com/planet.pmtiles` (z0–z12) plus regional files such as `6-33-22.pmtiles` (z13–z17), merged with `pmtiles merge`. Multiple mirrors are listed.
- Source: [Mapterhorn Data Access](https://mapterhorn.com/data-access/)
- FAQ:
  - "Can I store Mapterhorn tiles offline or cache them? Yes, offline storage and caching is in accordance with the source data licenses to the best of our knowledge."
  - "Mapterhorn does not add its own license to the aggregated dataset." Attributing Mapterhorn itself is not required but requested.
  - Many sources require attribution; link to mapterhorn.com/attribution or self-host `attribution.json`, and see the "Attribute Visible Sources" example.
  - The tiles endpoint may be used commercially and "Currently it does not have rate-limiting. For bulk downloads we recommend using the PMTiles archives together with ... pmtiles extract".
  - The project aims to exclude sources with non-commercial or share-alike clauses.
  - Source: [Mapterhorn FAQ](https://mapterhorn.com/faq/)
- Sizes (download_urls.json, 459 files, about 9.9 TB total): `planet.pmtiles` z0–12 = 355.6 GB. Alpine regional z13+ archives: `6-33-22.pmtiles` (z13–18) 614.9 GB, `6-34-22.pmtiles` (z13–17) 166.1 GB, `6-33-23.pmtiles` 123.8 GB, `6-35-22.pmtiles` (z13–16) 33.2 GB. — [Mapterhorn download_urls.json](https://download.mapterhorn.com/download_urls.json)
- Sources (attribution.json, 151 entries):
  - Global base `glo30` (Copernicus GLO-30, 30 m) under the "COPERNICUS full, free and open license".
  - Austria: BEV 1 m (CC-BY-4.0), Kärnten/Salzburg/Oberösterreich 1 m and Burgenland 5 m (all CC BY 4.0).
  - Switzerland: swissALTI3D 0.5 m ("Open Government Data"), Kanton Zürich 0.25 m (CC0).
  - Bavaria: 1 m (CC BY 4.0, Bayerische Vermessungsverwaltung); other German states under Datenlizenz Deutschland (Namensnennung 2.0 or Zero 2.0).
  - Italy: South Tyrol 2.5 m (CC0); Trentino 5 m (CC BY 2.5); Aosta 2 m, Lombardia 5 m, Piemonte 5 m, TINITALY 10 m (CC BY 4.0).
  - France: IGN LiDAR HD 0.5 m and RGE ALTI 1/5 m (Licence Ouverte 2.0).
  - Slovenia: ARSO 1 m (CC BY 4.0). Liechtenstein: no source listed.
  - No entries carry NC/ND/SA/ODbL terms.
  - Source: [Mapterhorn attribution.json](https://download.mapterhorn.com/attribution.json)
- Live sampled resolution: z12 tiles in the Alps ≈ 130–150 KB lossless WebP. — [Mapterhorn tiles endpoint](https://tiles.mapterhorn.com/tilejson.json)

**Protomaps and VersaTiles**
- Protomaps: planet ≈120 GB, z0–15; "hotlinking to these downloads are discouraged. Instead, you should copy the tileset to your own Cloud Storage". The tileset is "an Open Database License Produced Work (OpenStreetMap attribution required)". The docs also point to Mapterhorn for terrain. — [Protomaps Basemap Downloads](https://docs.protomaps.com/basemaps/downloads)
- VersaTiles: the planet is Shortbread "© OpenStreetMap Contributors, available under ODbL". "Please use this download service only to download these files." It offers bbox conversion to PMTiles/MBTiles via the `versatiles` CLI, and a Mapterhorn-based `elevation-raster`. — [download.versatiles.org](https://download.versatiles.org/)

**Commercial providers**
- Thunderforest: no pre-caching/bulk without Small Business+ plan; on-device offline caching of normally viewed tiles is allowed. — [Thunderforest Terms](https://www.thunderforest.com/terms/)
- MapTiler terms: the offline/caching clause could not be extracted (page fetch returned mostly navigation text). See Gaps.

**Government open data (Alps)**
- **swisstopo / geo.admin.ch (FSDI)**:
  - "The acquisition and use of data or services is free of charge, subject to the provisions on fair use." Source citation "© Data: swisstopo".
  - "Automatic parsing of geoservices via bots with high query intensities is to be avoided. The download service should be used to obtain the datasets outside the context of the web services (use in offline systems, databases, etc.)."
  - "The integration of geoservices in web applications with an average of 20,000 users per day or desktop applications corresponds to fair use."
  - Availability: 98% during office hours, best effort 24/7.
  - Source: [geo.admin.ch General Terms of Use FSDI](https://www.geo.admin.ch/en/general-terms-of-use-fsdi)
- **basemap.at (Austria)**: licensed under "Open Government Data Lizenz (CC-BY 4.0)". Offered "online mittels APIs bzw. WebServices und offline als Filedumps" ("online via APIs/web services and offline as file dumps"): WMTS (EPSG:3857 and 31256), "basemap.at Raster Offline" products, and a vector tile service (BMAPV). Mostly financed by the nine Länder. — [basemap.at](https://basemap.at/)
- **Bavaria**: "Kostenfreie Geodaten der Bayerischen Vermessungsverwaltung (OpenData)" ("free geodata from the Bavarian survey administration"), offering single downloads, "Massendownload über Metalink" (bulk download via Metalink) and WMS/WMTS/WFS services. — [geodaten.bayern.de OpenData](https://geodaten.bayern.de/opengeodata/)

**OSM / ODbL obligations**
- Attribution "must be presented to anyone who uses, views ... the map". It "should not require individuals to interact with the map ... to see the attribution", "Attribution must be to 'OpenStreetMap'", and it must make clear the data is under ODbL (e.g., link to openstreetmap.org/copyright).
- For apps: a corner credit, or a splash screen/pop-up at startup. The credit may fade/collapse on dismiss, on map interaction, or "automatically after five seconds", but must stay findable (e.g., an "(i)" button or About menu). Apps embedding an OSM-based geocoder or router must credit OSM.
- Source: [OSMF Attribution Guidelines](https://osmfoundation.org/wiki/Licence/Attribution_Guidelines)
- Produced Work vs. Derivative Database: "If the published result of your project is intended for the extraction of the original data, then it is a database and not a Produced Work." Publishing a produced work also triggers ODbL 4.6 obligations to make the underlying (derivative) database available. — [OSMF Produced Work Guideline](https://osmfoundation.org/wiki/Licence/Community_Guidelines/Produced_Work_-_Guideline)

**How other FOSS apps handle tile hosting** (limited evidence)
- StreetComplete lists JawgMaps as a sponsor (map tiles) alongside NLnet grants and GitHub Sponsors/Liberapay/Patreon. — [StreetComplete README](https://github.com/streetcomplete/StreetComplete)
- OsmAnd and CoMaps distribute their own map files from their own infrastructure. — [OsmAnd download list](https://download.osmand.net/list.php); [CoMaps support](https://www.comaps.app/support/how-do-the-features-differ-from-those-of-organic-maps/)
- OpenTopoMap lost university hosting and moved to a smaller server in January 2026. — [OpenTopoMap About](https://opentopomap.org/about)

### Inferences
- **Attribution UI**:
  - Map corner: "© OpenStreetMap" (link to /copyright), "© OpenMapTiles", "OpenFreeMap", "© Mapterhorn" (optional but requested).
  - A "Data sources" screen listing the DEM providers actually used. Mapterhorn's `attribution.json` can be bundled and filtered to visible/downloaded tiles.
  - The overlay tiles (own ODbL build) need the OSM credit too.
- **Sustainability mitigations**:
  1. Make every endpoint (style URL, tile URL, terrain URL) configurable and versioned in a small remote-free config.
  2. Prefer static, mirrorable PMTiles for anything bulk. Mapterhorn already has mirrors; VersaTiles/Protomaps extracts can be re-hosted on cheap object storage or a CDN.
  3. Store downloaded data in open formats (PMTiles) so offline areas survive a provider shutdown.
  4. Add OpenFreeMap self-host or VersaTiles as fallbacks in the code path.
  5. Sponsor the upstream projects (both ask for it).
- **Government topo raster maps** (swisstopo Landeskarte, basemap.at, Bavarian WMTS) are attractive hiking layers. For offline, swisstopo's terms point to file downloads rather than WMTS scraping, and basemap.at offers offline file dumps, so a user-initiated bulk WMTS prefetch in-app is a grey area for swisstopo. Online viewing with normal caching is clearly fair use.
- **Copernicus DEM**: Mapterhorn already uses Copernicus GLO-30 as its global base under the Copernicus licence. Using Mapterhorn avoids handling Copernicus directly.

### Gaps
- MapTiler's terms on offline/caching could not be extracted.
- The Tracestrack offline policy is unverified.
- BEV ÖK (Austrian topographic map) open-data status, and the Bavarian topographic map (DTK) licence for WMTS use in apps, were not verified (the Bavarian page lists services but no licence text was retrieved).
- swisstopo per-dataset licence for the Landeskarte pixel maps (OGD since 2021 is commonly reported but was not verified here).
- Whether VersaTiles permits app-driven bbox extraction from download.versatiles.org (the page says to use the service only to download "these files"; app-scale usage is not addressed).

---

## 5. Offline search and POIs; elevation lookup

### Takeaway
Full geocoders (Photon, Nominatim) are server-scale and unsuitable on-device. The dedicated offline apps embed per-region search/address indices in their map files. For this app, the pragmatic approach is a small SQLite FTS5 (plus R*Tree) index built on-device from the downloaded vector tiles (OpenMapTiles `poi`, `mountain_peak`, `place`, `transportation_name`) or shipped per region. Elevation lookup is trivial from the Terrarium tiles already stored.

### Cited Findings
- **Photon** "requires Java, version 21+", runs on OpenSearch 3.x. "A planet-wide database requires about 95GB disk space (as of 2026...)" and "At least 64GB RAM are recommended". Dumps exist for the world and "selected country datasets", with names in English, German, French and the local language. — [Photon README](https://github.com/komoot/photon)
- **OsmAnd** region files bundle "Map, Roads, POI, Transport, Address data" per region, so search runs on per-region indices inside the .obf. — [OsmAnd download list](https://download.osmand.net/list.php)
- **SQLite on KMP**: AndroidX's bundled SQLite (`sqlite-bundled`) compiles with `-DSQLITE_ENABLE_FTS3`, `-DSQLITE_ENABLE_FTS4`, `-DSQLITE_ENABLE_FTS5`, `-DSQLITE_ENABLE_JSON1`, `-DSQLITE_ENABLE_RTREE`, `-DSQLITE_ENABLE_MATH_FUNCTIONS`. — [androidx sqlite-bundled build.gradle](https://github.com/androidx/androidx/blob/androidx-main/sqlite/sqlite-bundled/build.gradle)
- **OpenMapTiles fields usable for search**: `mountain_peak` (name, `ele`, `rank`, class peak/saddle/...), `poi` (class/subclass from the original tags, rank), `place`, `transportation_name` (name/ref and `route_N_*` ref/name). — [OpenMapTiles schema](https://openmaptiles.org/schema/)
- **Terrarium decoding**: "All values are positive with a 32,768 offset, split into the red, green, and blue channels, with 16 bits of integer and 8 bits of fraction". Red = 256s, green = 1s, blue = fraction (1/256 steps). Elevation = R·256 + G + B/256 − 32768. — [Tilezen joerd formats](https://github.com/tilezen/joerd/blob/master/docs/formats.md)
- **ODbL for indices**: a published result "intended for the extraction of the original data" is a database, not a Produced Work. — [OSMF Produced Work Guideline](https://osmfoundation.org/wiki/Licence/Community_Guidelines/Produced_Work_-_Guideline)
- **Credit**: apps that incorporate an OSM-based geocoder must credit OSM. — [OSMF Attribution Guidelines](https://osmfoundation.org/wiki/Licence/Attribution_Guidelines)

### Inferences
- **Recommended**: after a region download, decode the z14 tiles (or z13/z12 for peaks) and insert named features into an FTS5 table (name, alt names, class/subclass, ele, lon/lat), with an R*Tree for "near me" and bbox filtering.
  - Typical scope: peaks, huts, villages, passes, lakes, trails/routes by name.
  - Use the bundled-SQLite driver for identical FTS5 behaviour on Android and iOS.
  - The index is local to the user's device. If the project ever ships prebuilt indices, they are ODbL derivative databases and must be offered under ODbL.
- Tile-derived indices miss features filtered out of the base tiles (e.g., springs and via ferratas are absent from all three schemas). The project's own overlay build (§2) should therefore emit a POI layer, or a companion SQLite file, with hiking POIs.
- **Elevation lookup**: sample the highest-zoom Terrarium tile covering the point with bilinear interpolation. Tile ground resolution at 47°N is about 13 m/px at z12, 6.5 m/px at z13 and 3.3 m/px at z14 (512 px tiles; calculation). That is sufficient for profile, peak-elevation and ray-tracing use.

### Gaps
- No primary documentation was retrieved on the Organic Maps/CoMaps search index internals (embedded in the mwm, per common knowledge, but not verified here).
- Whether the Android framework (non-bundled) SQLite enables FTS5 was not verified. Use the bundled driver to avoid the question.

---

## 6. On-device data processing in KMP: WebP/PNG terrain decoding, PMTiles reading/writing, MVT decoding

### Takeaway
No mature Kotlin-common (multiplatform) PMTiles or MVT library exists. Mature options are Java/JVM (Android-compatible) only. PMTiles v3 and MVT are both small, well-specified formats (a header, varint directories, gzip and protobuf), so a compact `commonMain` implementation with platform decoders for WebP is the realistic path. Mapterhorn tiles are lossless WebP, which suits exact elevation decoding.

### Cited Findings
- **PMTiles readers/writers (JVM)**:
  - `simonpoole/pmtiles-reader`: "Small library to retrieve tiles from a PMTiles format file ... compatible with the Android Java runtimes back to Android 4.1". Leaf-directory cache (default 20). Supports HTTP range reads via a FileChannel wrapper; used in Vespucci with OkHttp. — [pmtiles-reader README](https://github.com/simonpoole/pmtiles-reader)
  - Planetiler: Java, Apache-2.0, about 2.3k stars, active (pushed 2026-11-25). It builds planet-scale vector tilesets and writes PMTiles (server/CI tool). — [onthegomap/planetiler](https://github.com/onthegomap/planetiler)
  - `tileverse-pmtiles`: "A Java 17+ library to read and eventually write PMTiles" (Apache-2.0). — [tileverse-io/tileverse-pmtiles](https://github.com/tileverse-io/tileverse-pmtiles)
  - `pmtiles-kotlin`: "A dependency-free pure-Kotlin/JVM reader for the PMTiles v3" (MIT, 0 stars, i.e., unproven). — [MinotaurG/pmtiles-kotlin](https://github.com/MinotaurG/pmtiles-kotlin)
  - The PMTiles format itself is "an open specification in the public domain". — [protomaps/basemaps README](https://github.com/protomaps/basemaps)
- **MVT (Mapbox Vector Tile) libraries (JVM)**:
  - `ElectronicChartCentre/java-vector-tile`: "A java encoder and decoder for vector tiles", Apache-2.0, active (Oct 2026).
  - `wdtinc/mapbox-vector-tile-java`: Apache-2.0, last pushed 2022.
  - A maintained fork, `sebasbaumh/mapbox-vector-tile-java`, was active in 2026.
  - No Kotlin-multiplatform MVT library turned up in GitHub search.
  - Source: [GitHub search results](https://github.com/search?q=mapbox+vector+tile+language%3Ajava&type=repositories); [java-vector-tile](https://github.com/ElectronicChartCentre/java-vector-tile)
- **WebP on Android**: Android lists WebP image support from Android 4.0+, with lossless encoding from Android 10. — [Android supported media formats](https://developer.android.com/media/platform/supported-formats)
- **Mapterhorn tile encoding**: tiles are 512 px WebP with RIFF chunk `VP8L` (lossless), observed in a fetched tile; Terrarium encoding is declared in the TileJSON. — [Mapterhorn TileJSON](https://tiles.mapterhorn.com/tilejson.json)
- **Serving app-generated tiles**: maplibre-compose's `MapResourceProvider` can serve app-generated bytes (e.g., computed tiles) to the renderer on `Dispatchers.IO`. — [maplibre-compose requests](https://maplibre.org/maplibre-compose/requests/); [maplibre-compose releases](https://github.com/maplibre/maplibre-compose/releases)

### Inferences
- **WebP decoding (expect/actual)**:
  - Android: `BitmapFactory` with ARGB_8888 and `inPremultiplied=false`. Terrarium tiles are opaque, but this avoids any alpha math. Then use `getPixels`.
  - iOS: ImageIO / CoreGraphics into an RGBA8 bitmap context with no colour-space conversion (use device RGB or untagged handling to avoid colour management altering channel values).
  - Verify bit-exact decoding against a known elevation (e.g., a summit) in tests.
- **PMTiles in `commonMain`**: write a reader (about 300–500 lines: header, varint directory decode, Hilbert tile-id) and a minimal writer for app-made extracts. Gzip/inflate needs a multiplatform implementation or expect/actual (java.util.zip on Android; zlib/Compression framework on iOS).
  - On Android-only paths, `pmtiles-reader` (Apache/compatible) can be used directly.
  - Use Planetiler only in CI for overlay builds, not in-app.
- **MVT in `commonMain`**: decode/encode with a protobuf library that supports KMP (e.g., Wire or kotlinx-serialization-protobuf), plus zig-zag/command geometry decoding. The encoder is needed for on-device contours.
- **On-device extraction**: implement `pmtiles extract` semantics in Kotlin (fetch the root and leaf directories, compute the tile-id ranges for the bbox, and coalesce range requests). This gives Mapterhorn region downloads without the Go CLI. It respects Mapterhorn's guidance to use PMTiles archives for bulk.

### Gaps
- No verified primary source was retrieved for iOS ImageIO WebP decode support (commonly iOS 14+), nor for Skia/skiko WebP decoding in Compose Multiplatform.
- No KMP gzip/zlib library was evaluated.
- No benchmark data for decoding 512 px lossless WebP terrain tiles on mid-range phones was found.
