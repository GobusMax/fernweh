# 0006 Map plumbing: one gateway, our own tile store

Status: accepted (2026-11-26, after the step-1 spike)

## Context
**Questions for step 1:**
- How do MapLibre's requests obey the app's network rules: declared hosts, offline switch, User-Agent, and OpenFreeMap's limit of 4 parallel requests?
- Where are offline tiles kept: MapLibre offline packs, native `mbtiles://` or `pmtiles://`, or our own store?
- Does terrain shading work with Mapterhorn?
- Which render backend?

**Spike:** maplibre-compose 0.20.0 on `RidgeLight_API34`, with the Lauterbrunnen area as the test area.

## Findings
- **maplibre-compose's `MapResourceProvider` can take over every request.** It loads any request it accepts: style, TileJSON, tiles (including `raster-dem`), glyphs and sprites. "A true accepts result replaces the engine HTTP client", and offline-pack downloads pass through it too. A provider that accepts all `http(s)` URLs is therefore MapLibre's only path to the network.
- **Verified on the emulator:**
  - All of the map's requests appeared in the gateway's log and counters.
  - The base map, labels and hillshade rendered.
  - With the emulator's network off and MapLibre's own cache deleted, the downloaded area drew completely from our store (tiles, TileJSON, glyphs, sprites).
  - With the offline switch on and the network up, requests to unstored areas were refused, not sent: 9 refused, 0 sent.
  - At most 4 parallel requests per host.
- **MapLibre's connectivity:** `MapConnectivity.mode = ForceOffline` would stop MapLibre asking the provider. It stays `ForceOnline`, and the gateway decides.
- **Measured tile sizes (Alps):**
  - OpenFreeMap: z2–z4 1.1–1.6 MB each, z9 about 270 KB, z12 about 47 KB, z13–z14 about 25 KB.
  - Mapterhorn z0–z12: 120–265 KB each.

  An area download therefore carries about 6 MB of fixed low-zoom overhead. With per-zoom estimates, about 40 × 40 km fits one OpenFreeMap download (≤ 50 MB).
- **Rendering:** Vulkan (emulator lavapipe) and OpenGL ES (SwiftShader) both rendered correctly.
- **JVM tests:** maplibre-compose's desktop JVM artifact is built for Java 25 (class file 69), so tests that load it need a JDK ≥ 25.

## Decision
- **One gateway:** `:net`'s `Gateway` sends every request the app makes: HTTPS only, declared hosts, the offline switch, per-host parallel limits, redirects re-checked, and the app User-Agent.
- **MapLibre routes through it:** `:maps`' `MapResources` is installed as the runtime's resource provider for all `http(s)` requests. No `MapRequestInterceptor` is needed.
- **Our own tile store** (`TileStore`: SQLite on the bundled driver):
  - Tiles are keyed by tile set and z/x/y, not URL, so OpenFreeMap's weekly version path doesn't invalidate them.
  - Area downloads write to it, and the provider serves stored tiles first.
  - Styles, TileJSON, glyphs and sprites are kept when fetched. Glyphs and sprites are served from the store once there; TileJSON is revalidated while online.
  - Tiles seen while browsing are left to MapLibre's ambient cache (50 MB in the cache directory).
  - Not used: MapLibre offline packs, native `mbtiles://` (a corrupt file aborts the process) and `pmtiles://`. PMTiles may come later for imports, as immutable files under versioned names.
- **Base style:** a bundled copy of OpenFreeMap's Liberty, passed as `BaseStyle.Json`. Liberty is MIT-licensed by OpenFreeMap, based on OSM Liberty (BSD). Area downloads prefetch Latin glyph ranges for its three fonts, and its sprites.
- **Terrain:**
  - Mapterhorn `raster-dem` (512 px, Terrarium, z ≤ 12), drawn with `hillshade-method: igor` below waterways, roads and labels.
  - Area downloads store it in the same store, which Ridge Light's DEM service will read (step 6).
- **Render backend: OpenGL ES** (`maplibre-compose-runtime-opengl-android`). It is supported on every Android 8+ device (minSdk 26). Vulkan works too and is a one-line switch in `androidApp/build.gradle.kts`. Revisit after real-device tests.
- **Download estimates** use per-zoom tile sizes measured in the Alps (`TileSet.typicalBytes`).

## Consequences
- **MapLibre types stay inside `:maps`.** The only leak so far is `MapState`; screens get a narrower facade in step 4.
- **`rememberFernwehMapState` is marked `@UiComposable`.** The compiler otherwise infers the MapLibre scope from its content lambda and warns at every caller.
- **JVM tests run on JDK 27** (Gradle property `fernweh.testJdk`); code still compiles for Java 21.
- **The offline switch is in memory for now.** It becomes a persisted setting in step 7.
- **Next:** offline areas with reference counts and the "Make trail offline" corridor come in step 3, on this store.
