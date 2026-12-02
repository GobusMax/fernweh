# M1 step 6: plugin host and Ridge Light, design

Status: the user asked to go ahead without feedback (2026-12-02). Choices not fixed by
`docs/plans/m1.md` or ADR 0002 are marked **(my call)** for the user to review later.

## Intent
Ridge Light becomes Fernweh's first plugin: for a trail in the library, it shows where you will
walk in sun, in terrain shade or in the dark, for a chosen start time, and optionally with the
cloud forecast. The plugin computes; the host draws. The host owns the network, the terrain
data and the user's consent.

## Goals
- `:plugin-api` v0 with exactly what M1 uses: descriptor, `TrailAnalysis` v1, connectors, host
  services (terrain grids, network through connectors, storage, log); ABI recorded.
- `:plugin-host`: explicit registry, API-range check, lazy activation, fault containment,
  connector gateway with consent, terrain service, per-plugin storage.
- Ridge Light: classed stretches (sun, terrain shade, dark, unknown), legend, summary, accessible
  sentence, labelled as an estimate with its inputs; progress with stage labels; cancellable.
- The host draws the result on the trail: a band under the elevation profile and the selected
  trail's line on the map in the classes' colours and patterns.
- The plan (start date and time) is saved per trail.
- Clouds from Open-Meteo only with consent: coarse location (coordinates rounded to about 1 km,
  at most 6 points), user-triggered, cached.

## Non-goals (later)
Settings cards generated from descriptors (step 7), third-party plugins, sandboxing, other
extension points (`MapSource`, `Router`), Ridge Light's OsmAnd bridge, the companion app's day
chart.

## Constraints
- ADR 0002: data-only API, `explicitApi()`, ABI dump; plugins may depend only on `:plugin-api`,
  `:designsystem` and their engine; no network code in plugins (build check).
- Ridge Light's engine changes are committed in `../ridge_light`; its AWS bench checksum
  `49526569eb0d5b33` must stay unchanged.
- Terrain: Mapterhorn (Terrarium-encoded 512 px WebP), through the existing gateway and tile
  store, so terrain of offline areas is reused and nothing is fetched while working offline.
- Open-Meteo: at most 6 points, after consent (CLAUDE.md, ADR 0004).

## Approaches (for the rich panel)
- **A, chosen (my call):** the plugin module provides its panel as a Composable that the host's
  `:ui` calls directly, opted in with `@InternalPluginApi`. `:plugin-api` stays free of Compose.
- B: a Composable hook type in `:plugin-api`. Rejected: Compose in the data-only contract.

## Design

### API (`:plugin-api`, level 1)
- `PluginDescriptor(id, version, apiLevel, minHostApi, maxHostApi, name, description,
  contributions, connectors, terrainNeeds)`; texts are `Text(en, de)`.
- `Contribution.TrailAnalysis(id, version = 1, title)`; `@ExperimentalTrailAnalysis`.
- `Connector(id, kind: PublicApi(baseUrl, pathPrefixes) | UserConfigured, dataCategories,
  trigger, purpose)`.
- `TerrainNeed(zoom, radiusM)` around the trail.
- `TrailAnalysisV1.analyse(input: TrailSnapshot, plan: Map<String, String>, host: PluginHost):
  Flow<AnalysisEvent>`; events `Progress(stage, fraction?)` and `Result(AnalysisResult)`.
- `AnalysisResult(stretches: List<ClassedStretch(fromM, toM, classId)>, legend:
  List<LegendEntry(classId, label, colour: DataColour, pattern: LinePattern)>, summary:
  List<SummaryRow(label, value)>, accessibleSummary, inputs: List<SummaryRow>)`.
- `DataColour` is a host token (`SUN`, `SHADE`, `NIGHT`, `UNKNOWN`); `LinePattern` `SOLID`,
  `DASHED`, `DOTTED`; the host maps tokens to colours (≥ 3:1 on the map, ContrastTest).
- `PluginHost`: `terrain(needs, around): List<ElevationGrid>` with progress, `get(connectorId,
  path, query): ConnectorResult` (`Ok(body)`, `NoConsent`, `Offline`, `Failed`), `storage`
  (`get/put(key, trailId?)`), `language`, `log`.

### Host (`:plugin-host`)
- `PluginRegistry(listOf(RidgeLightPlugin))`: descriptors read first; a plugin outside the host's
  API range is turned off with the reason.
- Fault containment: each plugin gets a `SupervisorJob` scope; an analysis has a time limit
  (2 min); exceptions are attributed and logged; three failures turn the plugin off for the
  session.
- Connector gateway: a connector's base URL becomes a `HostRule` of the app's `Gateway` (purpose
  from the descriptor); requests are checked against its path prefixes (no `..`, no other
  host), need consent when the data categories are not `NONE`, and respect "Work offline".
- Consent: stored in the settings table per plugin and connector (`consent.<plugin>.<connector>`);
  asked with a dialog generated from the declaration (purpose, what is sent); revocable later in
  Settings (step 7).
- Terrain service: plans tiles for the needs around the trail, takes stored tiles, fetches missing
  ones through the gateway (unless offline), decodes Terrarium WebP to heights (Android:
  `BitmapFactory`; JVM: ImageIO with a WebP reader, tests only), with progress.
- Storage: the existing `plugin_data` table (key per plugin and trail).

### Ridge Light engine (`../ridge_light`, committed there)
- `TileLevel(zoom, radiusM, tileSize = 256)`; the padding uses the tile size's pixel size.
- `TilePlanner.MAPTERHORN_LEVELS = [TileLevel(12, 3 600 m, 512), TileLevel(10, 46 000 m, 512)]`.
- Tests; AWS bench checksum unchanged (the defaults don't change).

### Ridge Light plugin
- Descriptor: id `ridgelight`, contribution "Sun and shade", terrain needs = Mapterhorn levels,
  connector `open-meteo` (PublicApi `https://api.open-meteo.com`, `/v1/forecast`, coarse
  location, user trigger, purpose "Cloud forecast along the trail").
- Analysis: snapshot → `Route` → terrain grids → `TerrainModel` → `SampledRoute` → schedule with
  the trail's pace (`Din33466Pace(factor)`) → `SunAnalyzer.analyse` at the planned start. Stages:
  "Loading terrain", "Computing horizons". Classes from `Light`: sun, terrain shade, dark,
  unknown. Summary: time in each (with %); inputs: start, pace, terrain source, clouds or not.
- Plan per trail in storage: start date and time (default **(my call)**: the next 9:00), clouds
  on or off.
- Clouds: when on and consented, Open-Meteo for up to 6 points (rounded to 0.01°, about 1 km);
  cached per rounded point and day for 3 hours; the summary adds sky totals.

### Host UI
- Trail sheet, full height **(my call)**: a "Sun and shade" section from the plugin: before a run
  a button "Show sun and shade" (terrain may be downloaded; working offline uses stored tiles);
  while running, the stage label and progress; afterwards the rich panel (start date and time,
  clouds switch, summary with legend, best start times chart ported from the companion app).
- The result also draws: a band under the profile (colours + patterns) and the selected trail's
  map line in the classes' colours; the legend explains both (never colour alone: patterns too).
- Screen readers get the accessible summary and, on the profile, the class at the cursor.

## Verification
- JVM tests: API types; registry (range check, failures turn off); connector gateway (prefix,
  `..`, consent, offline); WebP decoding bit-exact on a real Mapterhorn tile of a known summit;
  terrain planning; Ridge Light analysis on fake grids; plan storage; Open-Meteo rounding and
  cache; ContrastTest for the class colours.
- `../ridge_light`: `:core:jvmTest` and the bench checksum.
- Emulator: run on Rigi trail, panel, clouds with consent, working offline, German/dark/2×.
- `security-review` of the step's diff (plugin boundary, consent, network), then `code-review`.
