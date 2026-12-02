# M1 step 6: plugin host and Ridge Light, implementation plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Ridge Light runs as Fernweh's first plugin: sun, terrain shade and dark along a library trail, drawn by the host, with an optional cloud forecast behind consent.

**Architecture:** `:plugin-api` holds data-only contracts; `:plugin-host` owns the registry, fault containment, the connector gateway with consent, terrain grids and storage; `:plugins:ridgelight` adapts the engine and returns classed stretches; `:ui` draws them and shows the plugin's first-party panel.

**Tech Stack:** Kotlin 2.4.21 (KMP), Compose Multiplatform 1.12.2, Room 3, Ktor via `:net`, Ridge Light core (included build).

**Spec:** `docs/plans/m1-step6-design.md`

## Global Constraints
- `JAVA_HOME=/usr/lib/jvm/java-21-openjdk`; `./gradlew check` green (tests, lint, detekt, `checkKotlinAbi`, `checkPluginBoundary`).
- Plugins depend only on `:plugin-api`, `:designsystem` and their engine; no network code.
- Ridge Light's AWS bench checksum `49526569eb0d5b33` unchanged; engine changes committed in `../ridge_light`.
- Open-Meteo: at most 6 points, coordinates rounded to 0.01°, only after consent, never while working offline.
- Strings en/de in Compose resources (informal "du"); units with `&#160;`; never colour alone.
- Emulator `RidgeLight_API34` only; restore settings; power off with `reboot -p`.

## Review Focus
1. A plugin's network request to another host, path or via `..` → refused (Task 3 `requestsStayInsideTheConnector`).
2. Clouds without consent, or while working offline → no request at all (Task 3 `noConsentNoRequest`, `workOfflineNoRequest`).
3. Terrain missing (offline, tiles not stored) → the analysis says so instead of hanging or showing all "unknown" (Task 5 `missingTerrainIsReported`).
4. A plugin that throws or hangs → attributed, the screen stays usable, three failures turn it off (Task 3 `failuresAreContained`).
5. Trail without elevations or with one point → no crash; a clear "can't analyse" (Task 5 `tooShortTrailIsRefused`).

---

### Task 1: Ridge Light engine (in `../ridge_light`)
- Tests first in `core/src/commonTest`: `paddingFollowsTheTileSize` (a 512 px level pads by the 512 px pixel size), `mapterhornLevels` (z12/3 600 m/512, z10/46 000 m/512).
- `TileLevel(zoom, radiusM, tileSize: Int = 256)`; `addAround` uses `pixelSize(lat, z, tileSize)`; `TilePlanner.MAPTERHORN_LEVELS`.
- `./gradlew :core:jvmTest` in ridge_light; bench prints checksum `49526569eb0d5b33`; commit there.

### Task 2: `:plugin-api` v1 types
- Types per the design's API section; `PLUGIN_API_LEVEL = 1`; `@ExperimentalTrailAnalysis` (error level).
- Tests: `descriptorHoldsItsDeclarations`, `textPicksTheLanguage`; `updateKotlinAbi` (deliberate API change), `checkKotlinAbi` green.

### Task 3: `:plugin-host`
- `PluginRegistry`, `PluginSandbox` (scope, 2 min limit, failure count), `ConnectorGateway` (rules from descriptors, prefix check, consent, offline), `Consents` (settings table), `PluginStore` (plugin_data).
- Tests: `incompatiblePluginIsTurnedOffWithAReason`, `failuresAreContained`, `requestsStayInsideTheConnector`, `noConsentNoRequest`, `workOfflineNoRequest`, `storageIsPerPluginAndTrail`.

### Task 4: Terrain grids
- `:maps`: `expect fun decodeTerrarium(bytes: ByteArray): FloatArray?` (Android `BitmapFactory`; JVM ImageIO + WebP reader, test-only dependency on the JVM); fixture: one Mapterhorn tile with a known summit.
- `:plugin-host`: `TerrainService` (plan → stored tiles → fetch missing through the gateway unless offline → decode), progress.
- Tests: `decodesASummitBitExact`, `plansTheNeedsAroundTheTrail`, `offlineUsesStoredTilesOnly`.

### Task 5: Ridge Light plugin
- `RidgeLightPlugin` (descriptor, `TrailAnalysisV1`), `PlanStore` (start, clouds), classes and legend, summary, accessible sentence, inputs.
- Tests with a fake host and synthetic grids: `sunnyRidgeIsSun`, `valleyBehindAWallIsShade`, `nightIsDark`, `tooShortTrailIsRefused`, `missingTerrainIsReported`, `planIsSavedPerTrail`, `progressStagesComeFirst`.

### Task 6: Host UI
- Trail page section (button, progress, panel), profile band, map line classes, legend, accessible texts; class colours in `TrailColors` + ContrastTest; strings.
- Tests: `bandFollowsTheStretches` (pure mapping), ContrastTest; emulator in Task 8.

### Task 7: Clouds
- Open-Meteo connector use in the plugin: rounding to 0.01°, ≤ 6 points, cache 3 h per point and day (storage); consent dialog generated from the declaration in `:ui`.
- Tests: `pointsAreRoundedAndAtMostSix`, `forecastIsCachedThreeHours`, `cloudsNeedConsent`.

### Task 8: ADRs, emulator, security review, code review
- ADR 0002 → accepted with the v1 types; ADR 0010 (plugin host); ADR 0001 opt-ins; README index.
- Emulator pass (Rigi; clouds with consent; offline; German/dark/2×); restore settings.
- `security-review`, `code-review` high; fixes with tests; commit; APK.
