# M1 step 4: map screen and trail page, implementation plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** the map tab shows all trails. Selecting one opens a three-height sheet (key numbers → elevation profile → trail page) that is linked both ways to the map, with time estimates, follow-me, a no-connection banner, and accessible equivalents.

**Architecture:**
- **Pure logic in `:core`:** profile, sections, DIN 33466 pace, simplification.
- **Storage in `:data`:** settings table, trail details and lines for the map.
- **Connection status:** in `:net` and `:maps`.
- **Reusable UI in `:designsystem`:** sheet, profile chart, colour tokens, info button.
- **MapLibre specifics stay in `:maps`:** trail layers, hit testing, camera, location.
- **In `:ui`:** the map screen, its view model and the trail page.

**Tech Stack:** Kotlin 2.4.21, Compose Multiplatform 1.12.2, Material3 1.12.0-alpha03, maplibre-compose 0.20.0, Room 3.0.3, Navigation 3 1.2.0, JetBrains lifecycle 2.11.0, navigationevent-compose 1.1.0.

**Spec:** `docs/plans/m1-step4-design.md` (approved 2026-11-27). Also `CLAUDE.md`, `ARCHITECTURE.md`, and ADRs 0001–0007.

## Global Constraints
- `JAVA_HOME=/usr/lib/jvm/java-21-openjdk ./gradlew check` passes after every task: tests, lint, detekt, ABI and plugin boundary.
- **Versions:** pinned in `gradle/libs.versions.toml`, each at least two weeks old. Gradle plugins only through `build-logic`.
- **Module rules:**
  - maplibre-compose types never leave `:maps`, except `MapState`.
  - No `java.*` or `android.*` in commonMain.
  - Platform code goes in `src/jvmShared/kotlin` or `:androidApp`, behind interfaces.
- **Strings:**
  - User-visible text in English and German (informal "du").
  - Values and units joined with `&#160;`.
  - `tnum` for every number that changes.
- **Accessibility:**
  - WCAG 2.2 AA.
  - Meaning never by colour alone.
  - Every drag has a non-drag alternative.
  - Touch targets of 48 dp or more.
  - Custom canvases get semantics.
  - Text FABs use `LabeledFab`.
- **Messages:** one-time messages go through a buffered `Channel` (`receiveAsFlow`).
- **Network and privacy:** no new hosts, and the location never leaves the phone.
- **Spec values:**
  - Ascent hysteresis 5 m.
  - Sections: at least 200 m, turning point at 5 m.
  - DIN 33466: 4 km/h; 300 m/h up; 500 m/h down; larger plus half the smaller.
  - Pace presets: Fast 0.75, Brisk 0.9, Signposts 1.0 (default), Relaxed 1.2, Leisurely 1.4.
  - `hitPadding` 14 dp on trail lines.
- **Emulator:** `RidgeLight_API34` only; restore locale, night mode and font scale afterwards.
- **Commits:** commit to `main` after each task (no push), ending with:
  ```
  Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
  Claude-Session: https://claude.ai/code/session_01FGnk2YkYcZgmTLgwLzurf5
  ```

## Review Focus
1. **A trail with several segments far apart:** the profile, map line and cursor never connect or interpolate across the gap. Test in Task 1.
2. **Only some points have elevations:** sections and ascent use the points that have one; the time estimate still uses the full distance. Tests in Tasks 1 and 2.
3. **Tiny trails** (shorter than one section, or a file with only waypoints): one section or none, the estimate is the distance only, and the sheet shows no profile but no error. Tests in Tasks 1, 2 and 10.
4. **Deleting the selected trail** (from the trail page or the library): the selection clears, the sheet hides and the route drops the id. Test in Task 10.
5. **Restoring a route whose trail is gone** (process death after a delete): the map opens with nothing selected and doesn't crash. Test in Task 10.

---

### Task 1: Profile and sections (`:core`)

**Files:**
- Create: `core/src/commonMain/kotlin/net/fernweh/core/track/Profile.kt`, `core/src/commonMain/kotlin/net/fernweh/core/track/Sections.kt`
- Test: `core/src/jvmTest/kotlin/net/fernweh/core/ProfileTest.kt`

**Interfaces:**
- Produces:
  - `data class ProfilePoint(val distanceM: Double, val lat: Double, val lon: Double, val ele: Double?, val part: Int)`
  - `class Profile(val points: List<ProfilePoint>)` with:
    - `val lengthM: Double`
    - `val hasElevation: Boolean`
    - `fun at(distanceM: Double): ProfilePoint`: interpolated within a part. At a part boundary it returns the boundary point and never mixes parts.
    - `fun nearest(lat: Double, lon: Double): Double`: the distance along the profile of the nearest segment point.
    - `companion fun of(parts: List<List<GpxPoint>>): Profile`: distance accumulates within parts only, matching `TrackStats.distanceM`.
  - `enum class SectionKind { CLIMB, DESCENT, FLAT }`
  - `data class Section(val kind: SectionKind, val fromM: Double, val toM: Double, val startEleM: Double, val endEleM: Double, val ascentM: Double, val descentM: Double)` with `lengthM` and `gradePercent`.
  - `object Sections { TURN_M = 5.0; FLAT_GRADE = 0.03; MIN_LENGTH_M = 200.0; fun of(profile: Profile): List<Section> }`: empty when `!hasElevation`.

- [ ] **Step 1: Write the failing tests** in `ProfileTest`, using synthetic points along 46.6° N (about 76.5 m per 0.001° of longitude):
  - `distanceAndInterpolationStayWithinParts`: two parts, 1 km each, 10 km apart. `lengthM` is within 1 % of 2000. `at(1000.0).part == 0` and `at(1000.1).part == 1`. `nearest` at a point halfway across the gap returns 1000.0 ± 1.
  - `sectionsFindClimbDescentAndFlat`: 1 km flat at 500 m, 1 km rising to 600 m, 1 km falling to 500 m gives kinds `[FLAT, CLIMB, DESCENT]`. The climb's `ascentM` is 100 ± 1 and its `gradePercent` is 10 ± 0.2.
  - `noiseAndShortBumpsDoNotMakeSections`: 2 km at 500 m with ±3 m alternating noise plus one 150 m long, 20 m high bump gives a single `FLAT` section.
  - `pointsWithoutElevationAreSkipped`: every third point has `ele = null` on the climb profile, and the result has the same kinds as the full profile.
  - `noElevationGivesNoSections`: `Sections.of` is empty and `hasElevation` is false.
  - `tinyTrailGivesOneSection`: 80 m rising 2 m gives exactly one `FLAT` section.
- [ ] **Step 2: Run them; they fail.** `./gradlew :core:jvmTest --tests '*ProfileTest*'` fails with unresolved references.
- [ ] **Step 3: Implement `Profile`.** Elevations stay nullable per point.
- [ ] **Step 4: Implement `Sections.of`:**
  1. Find the turning points of the elevations with 5 m hysteresis (the same rule as `TrackStats`).
  2. Each run between turning points is FLAT if |rise|/length < 0.03, otherwise CLIMB or DESCENT by sign.
  3. Merge adjacent runs of the same kind.
  4. Repeatedly merge the shortest run under 200 m into its longer neighbour, re-classifying the merged run by its overall grade.
  5. Treat parts separately, then concatenate.
- [ ] **Step 5: Run; they pass.** Then `./gradlew check`, then commit "core: profile and sections".

### Task 2: DIN 33466 pace and line simplification (`:core`)

**Files:**
- Create: `core/src/commonMain/kotlin/net/fernweh/core/pace/Pace.kt`, `core/src/commonMain/kotlin/net/fernweh/core/geo/Simplify.kt`
- Test: `core/src/jvmTest/kotlin/net/fernweh/core/PaceTest.kt`

**Interfaces:**
- Consumes: `Profile`, `Section` (Task 1).
- Produces:
  - `enum class PacePreset(val factor: Double) { FAST(0.75), BRISK(0.9), SIGNPOSTS(1.0), RELAXED(1.2), LEISURELY(1.4) }`
  - `data class TimeEstimate(val movingSeconds: Double, val usesElevation: Boolean, val pace: PacePreset)`
  - `object Din33466 { HORIZONTAL_KMH = 4.0; ASCENT_M_PER_H = 300.0; DESCENT_M_PER_H = 500.0; fun estimate(profile: Profile, sections: List<Section>, pace: PacePreset): TimeEstimate }`. It works per section; without sections it uses horizontal time only (`usesElevation = false`).
  - `object Simplify { fun rdp(points: List<LatLon>, toleranceM: Double): List<LatLon> }`, Douglas–Peucker in a local equirectangular projection. It keeps the first and last point.

- [ ] **Step 1: Write the failing tests:**
  - `flatFourKilometresTakeAnHour`: 3600 s ± 1.
  - `steepKilometreUsesTheLargerPlusHalfTheSmaller`: 1 km rising 300 m gives (1 h + 0.25 h / 2) = 4050 s ± 5.
  - `descentCountsAtFiveHundredMetresPerHour`: 1 km falling 500 m gives 1 h + 0.125 h = 4050 s ± 5.
  - `paceScalesEverything`: FAST is 0.75 × SIGNPOSTS.
  - `withoutElevationOnlyDistanceCounts`: 2 km gives 1800 s and `usesElevation == false`.
  - `rdpDropsCollinearPoints`: 100 points on a straight line give 2.
  - `rdpKeepsRealBends`: a zigzag with 50 m amplitude keeps all its corners at 10 m tolerance.
- [ ] **Step 2: Run them; they fail.**
- [ ] **Step 3: Implement.** The KDoc names the formula and its source, Ridge Light's `Din33466Pace`.
- [ ] **Step 4: Run; they pass.** Then `./gradlew check`, then commit "core: DIN 33466 pace presets and line simplification".

### Task 3: Settings storage (`:data`)

**Files:**
- Create: `data/src/commonMain/kotlin/net/fernweh/data/Settings.kt`
- Modify:
  - `data/src/commonMain/kotlin/net/fernweh/data/Entities.kt` (add `SettingEntity`)
  - `data/src/commonMain/kotlin/net/fernweh/data/FernwehDatabase.kt` (version 2, `autoMigrations = [AutoMigration(from = 1, to = 2)]`, `SettingDao`)
- Generated: `data/schemas/net.fernweh.data.FernwehDatabase/2.json`
- Test: `data/src/jvmTest/kotlin/net/fernweh/data/SettingsTest.kt`
- Modify `gradle/libs.versions.toml` / `data/build.gradle.kts` only if `room3-testing` is not yet on `jvmTest`.

**Interfaces:**
- Produces:
  - `@Entity(tableName = "setting") class SettingEntity(@PrimaryKey val key: String, val value: String)`
  - `data class SavedView(val lat: Double, val lon: Double, val zoom: Double)`
  - `class Settings(db: FernwehDatabase)` with:
    - `val pace: Flow<PacePreset>`: SIGNPOSTS when unset or unknown.
    - `suspend fun setPace(p: PacePreset)`
    - `suspend fun mapView(): SavedView?`
    - `suspend fun setMapView(v: SavedView)`
  - Keys: `"pace"` and `"map.view"`. The view is stored as `"lat,lon,zoom"` with a dot as the decimal separator.

- [ ] **Step 1: Write the failing tests:**
  - `migratesVersionOneKeepingTrails`: Room 3 `MigrationTestHelper` with the bundled driver on the JVM. Create version 1 with one `trail` row, run the migration to 2 with validation, and the row is still there.
  - `paceDefaultsToSignpostsAndPersists`
  - `unknownPaceFallsBackToSignposts`: the raw value `"WARP"` gives SIGNPOSTS.
  - `mapViewRoundTrips`
- [ ] **Step 2: Run them; they fail.**
- [ ] **Step 3: Implement.** Add the entity, DAO (`get(key)`, `observe(key): Flow<String?>`, `put`), version bump, auto-migration and `Settings`. Regenerate the schema with a build.
- [ ] **Step 4: Run; they pass.** Then `./gradlew check`, then commit "data: settings table (schema 2) for pace and map view".

### Task 4: Trail details and map lines (`:data`)

**Files:**
- Modify: `data/src/commonMain/kotlin/net/fernweh/data/Library.kt`
- Test: `data/src/jvmTest/kotlin/net/fernweh/data/LibraryTest.kt` (add tests)

**Interfaces:**
- Consumes: `Profile` (Task 1), `Simplify.rdp` (Task 2), `GpxDocument.lines()` (existing).
- Produces:
  - `data class TrailLine(val id: String, val name: String, val lines: List<List<LatLon>>)`: simplified at `MAP_TOLERANCE_M = 10.0`.
  - `data class TrailDetails(val summary: TrailSummary, val description: String?, val lines: List<List<LatLon>>, val profile: Profile, val waypoints: List<GpxWaypoint>)`
  - `fun Library.trailLines(): Flow<List<TrailLine>>`: re-emits on library changes, and decodes on `Dispatchers.Default`.
  - `suspend fun Library.details(id: String): TrailDetails?`: null for unknown or deleted ids.
  - `fun Library.summary(id: String): Flow<TrailSummary?>`
  - `suspend fun Library.summaries(ids: List<String>): List<TrailSummary>`: in the given order, skipping unknown ids (for "What's here").

- [ ] **Step 1: Write the failing tests:**
  - `trailLinesListEveryTrailSimplified`: import the Lauterbrunnen fixture. There is one `TrailLine`, with fewer points than the original and identical first and last points.
  - `detailsHaveProfileAndWaypoints`: the fixture's `profile.lengthM` is within 1 m of `summary.distanceM`.
  - `detailsOfADeletedTrailAreNull`
  - `trailLinesFollowDeletes`: emissions go from 1 to 0 after `delete`.
- [ ] **Step 2: Run them; they fail.**
- [ ] **Step 3: Implement.** Use the existing geometry decoding (codec v1), the document's description and `waypoints`.
- [ ] **Step 4: Run; they pass.** Then `./gradlew check`, then commit "data: trail details and simplified map lines".

### Task 5: Connection problem detection (`:net`, `:maps`, `:androidApp`)

**Files:**
- Create:
  - `net/src/commonMain/kotlin/net/fernweh/net/Connection.kt`
  - `androidApp/src/main/kotlin/net/fernweh/app/AndroidNetworkMonitor.kt`
- Modify:
  - `net/src/commonMain/kotlin/net/fernweh/net/Gateway.kt`
  - `maps/src/commonMain/kotlin/net/fernweh/maps/MapResources.kt`
  - `maps/src/commonMain/kotlin/net/fernweh/maps/MapServices.kt`
  - `ui/src/commonMain/kotlin/net/fernweh/ui/AppGraph.kt`
  - `androidApp/src/main/kotlin/net/fernweh/app/FernwehApplication.kt`
  - `androidApp/src/main/AndroidManifest.xml` (`ACCESS_NETWORK_STATE`)
- Test: `net/src/jvmTest/kotlin/net/fernweh/net/GatewayTest.kt` (add), `maps/src/jvmTest/kotlin/net/fernweh/maps/MapsTest.kt` (add)

**Interfaces:**
- Produces:
  - `interface NetworkMonitor { val available: StateFlow<Boolean> }`, plus `object AlwaysOnline : NetworkMonitor`.
  - `enum class ConnectionProblem { WORK_OFFLINE, NO_NETWORK, UNREACHABLE }`
  - `fun connectionProblem(workOffline: Boolean, networkVisible: Boolean, requestsFailing: Boolean): ConnectionProblem?`, checked in that order of precedence. It returns null when none applies.
  - `Gateway.failing: StateFlow<Boolean>`: true after a request fails without an HTTP status (connection error), false after any successful response. Refusals don't change it.
  - `MapResources.tilesMissing: StateFlow<Boolean>`, exposed as `MapServices.tilesMissing`: true after a tile load fails, false after a tile load succeeds (from the store or the network).
  - `AppGraph(..., network: NetworkMonitor = AlwaysOnline)` and `AppGraph.connectionProblem: StateFlow<ConnectionProblem?>`. It combines the offline switch, `network.available`, `gateway.failing` and `maps.tilesMissing`, and is null unless tiles are missing.
  - `AndroidNetworkMonitor(context)`: `ConnectivityManager.registerDefaultNetworkCallback`. Available means a default network with `NET_CAPABILITY_INTERNET`.

- [ ] **Step 1: Write the failing tests:**
  - `connectionProblemPrecedence`: the full truth table of the three inputs.
  - `failingFollowsConnectionErrorsAndRecovers`: MockEngine throws `IOException` once, then 200; `failing` goes true, then false.
  - `refusalsDoNotCountAsFailing`: offline switch on; `failing` stays false.
  - `tilesMissingSetAndClearedByTileLoads`
- [ ] **Step 2: Run them; they fail.**
- [ ] **Step 3: Implement.** Wire `AndroidNetworkMonitor` in `FernwehApplication`.
- [ ] **Step 4: Run; they pass.** Then `./gradlew check`, then commit "net/maps: detect and explain connection problems".

### Task 6: Design tokens and info button (`:designsystem`)

**Files:**
- Create:
  - `designsystem/src/commonMain/kotlin/net/fernweh/designsystem/TrailColors.kt`
  - `designsystem/src/commonMain/kotlin/net/fernweh/designsystem/InfoButton.kt`
  - `designsystem/src/jvmTest/kotlin/net/fernweh/designsystem/ContrastTest.kt`

**Interfaces:**
- Produces:
  - `object TrailColors { val line; val lineCasing; val selected; val selectedCasing; val cursor; val you: Color }`. The same values in light and dark, because the map style is light in both.
  - `fun contrast(a: Color, b: Color): Double` (WCAG relative luminance).
  - `@Composable fun InfoButton(title: String, text: String, contentDescription: String)`: an icon button (48 dp) that opens an `AlertDialog` with the text and an OK button. Its label (`ok`) comes in as a parameter: `InfoButton(..., confirmLabel: String)`.
- Liberty reference colours to test against: background `#F8F4F0`, park `#D8E8C8`, wood `#ADD19E` (approximate), water `#A0C8F0`, residential `#EAE6E1`, glacier `#FFFFFF`.

- [ ] **Step 1: Write the failing test** `trailColoursStandOutOnTheBaseMap`. `line`, `selected` and `cursor` each reach ≥ 3:1 against every reference colour (non-text graphics). `selected` differs from `line` by more than colour, because the plan draws it 2 dp wider; that's asserted in Task 9's layer test.
- [ ] **Step 2: Run it; it fails.**
- [ ] **Step 3: Choose the values and implement.** A suggested start is line `#7A2E8A` (purple, distinct from Ridge Light's amber and grey) and selected `#C2185B`, each with a white casing. Adjust until the test passes.
- [ ] **Step 4: Run; it passes.** Then `./gradlew check`, then commit "designsystem: trail colour tokens (contrast-tested) and info button".

### Task 7: Elevation profile chart (`:designsystem`)

**Files:**
- Create: `designsystem/src/commonMain/kotlin/net/fernweh/designsystem/ElevationProfile.kt`
- Modify: `designsystem/build.gradle.kts`, `gradle/libs.versions.toml` (`compose-ui-test = org.jetbrains.compose.ui:ui-test`, version.ref compose-multiplatform, on jvmTest with the skiko runtime for the current OS)
- Test: `designsystem/src/jvmTest/kotlin/net/fernweh/designsystem/ElevationProfileTest.kt`

**Interfaces:**
- Consumes: plain numbers only; `:designsystem` does not depend on `:core`.
- Produces:
  - `data class ProfileSeries(val distancesM: DoubleArray, val elevationsM: DoubleArray, val partStarts: IntArray, val sectionStartsM: DoubleArray)`
  - `@Composable fun ElevationProfile(series: ProfileSeries, cursorM: Double?, onCursor: (Double) -> Unit, describe: (Double) -> String, nextSectionLabel: String, previousSectionLabel: String, modifier: Modifier = Modifier)`
- Behaviour:
  - **Drawing:** a Canvas that draws parts separately (no line across gaps) and a cursor line with a dot.
  - **Gestures:** tap and horizontal drag only (`detectHorizontalDragGestures` and tap), calling `onCursor`.
  - **Semantics:**
    - `contentDescription` from `describe(cursorM ?: 0.0)`;
    - `progressBarRangeInfo` over 0..length;
    - `setProgress` (TalkBack swipe up/down = ±1 % of the length);
    - custom actions next and previous section (jump to the next or previous entry of `sectionStartsM`).

- [ ] **Step 1: Write the failing tests** with `runComposeUiTest`:
  - `setProgressMovesTheCursor`: `performSemanticsAction(SetProgress) { it(500f) }` makes `onCursor` receive 500.0.
  - `nextSectionActionJumps`: sections at [0, 1000, 2000] and cursor 10; the custom action "Next section" gives 1000.0.
  - `descriptionFollowsCursor`.

  If the desktop UI test runtime cannot start headless, move these three tests to `designsystem/src/androidDeviceTest` with `createComposeRule()`. Note it in the commit message.
- [ ] **Step 2: Run them; they fail.**
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run; they pass.** Then `./gradlew check`, then commit "designsystem: elevation profile chart with adjustable semantics".

### Task 8: Map sheet with three heights (`:designsystem`)

**Files:**
- Create: `designsystem/src/commonMain/kotlin/net/fernweh/designsystem/MapSheet.kt`
- Test: `designsystem/src/jvmTest/kotlin/net/fernweh/designsystem/MapSheetTest.kt`

**Interfaces:**
- Produces:
  - `enum class SheetHeight { HIDDEN, PEEK, HALF, FULL }`
  - `class MapSheetState(initial: SheetHeight)` with:
    - `val current: SheetHeight`
    - `suspend fun show(h: SheetHeight)`
    - `fun stepDown(): SheetHeight?`: FULL → HALF → PEEK → HIDDEN, null at HIDDEN.
    - `val visibleHeight: Dp`: snapshot state, for camera padding and control placement.
  - `@Composable fun rememberMapSheetState(initial: SheetHeight = SheetHeight.HIDDEN): MapSheetState`
  - `@Composable fun MapSheet(state: MapSheetState, peekHeight: Dp, content: @Composable ColumnScope.() -> Unit, modifier: Modifier = Modifier)`
- Behaviour:
  - Built on `AnchoredDraggableState`; HALF sits at 45 % of the available height and FULL leaves the status bar free.
  - Nested scrolling: an inner scroll at its top hands vertical drags to the sheet.
  - There is a drag handle with semantics: role Button and the actions expand and collapse.
  - The content scrolls only at FULL.

- [ ] **Step 1: Write the failing tests:**
  - `stepDownGoesFullHalfPeekHidden` (pure state).
  - `handleActionsChangeHeight` (`runComposeUiTest`, same fallback as Task 7).
  - `visibleHeightMatchesHalf`
- [ ] **Step 2: Run them; they fail.**
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run; they pass.** Then `./gradlew check`, then commit "designsystem: map sheet with peek, half and full".

### Task 9: Trail layers, hit testing, camera and location (`:maps`)

**Files:**
- Create:
  - `maps/src/commonMain/kotlin/net/fernweh/maps/TrailOverlay.kt`
  - `maps/src/commonMain/kotlin/net/fernweh/maps/YouAreHere.kt`
- Modify: `maps/src/commonMain/kotlin/net/fernweh/maps/FernwehMap.kt`
- Test: `maps/src/jvmTest/kotlin/net/fernweh/maps/TrailOverlayTest.kt`

**Interfaces:**
- Consumes: `LatLon` (core) and the colours from `:designsystem`, passed in as `TrailStyle`. `:maps` must not depend on `:designsystem`.
- Produces:
  - `data class MapTrail(val id: String, val lines: List<List<LatLon>>)`
  - `data class TrailStyle(val line: Color, val lineCasing: Color, val selected: Color, val selectedCasing: Color, val cursor: Color, val you: Color)`
  - `class TrailOverlay` (snapshot state) with:
    - `var library: List<MapTrail>`
    - `var selected: MapTrail?`
    - `var cursor: LatLon?`
    - `var you: YouAreHere.Fix?`
    - `var onTrailsTapped: (List<String>) -> Unit`
    - `var onSelectedTapped: (LatLon) -> Unit`
  - `rememberFernwehMapState(baseMap, start, outlines = emptyList(), overlay: TrailOverlay? = null, style: TrailStyle? = null)`
  - `fun trailsGeoJson(trails: List<MapTrail>): String`: a MultiLineString feature per trail with property `id`. It's pure and tested.
  - `fun distinctTrailIds(featureIds: List<String?>): List<String>`: order kept, duplicates and nulls dropped. Pure and tested.
  - `@Composable fun FernwehMap(state: MapState, modifier: Modifier = Modifier, onPanStart: () -> Unit = {})`: tilt disabled, rotation snapping to four bearings, and `onPanStart` called on user pans (through maplibre-compose `MapInteractions`).
  - Camera helpers:
    - `suspend fun MapState.showBounds(bounds: Bounds, bottom: Dp)`: fits with bottom padding.
    - `val MapState.bearing: Double`
    - `suspend fun MapState.northUp()`
    - `suspend fun MapState.moveTo(lat: Double, lon: Double, bearing: Double?)`
  - `class YouAreHere` wraps maplibre-compose `LocationState`:
    - `data class Fix(val lat: Double, val lon: Double, val bearing: Double?)`
    - `val fix: Fix?`
    - `val permission: Permission { GRANTED, DENIED, UNKNOWN }`
    - `fun requestPermission()`
    - `@Composable fun rememberYouAreHere(active: Boolean): YouAreHere`: tracking runs only while `active`.
- Layers:
  - **ids:** `fernweh-trails-casing`, `fernweh-trails`, `fernweh-selected-casing`, `fernweh-selected`, `fernweh-cursor`, `fernweh-you`, `fernweh-you-heading`.
  - **Order:** above the base map, trails below the selected trail, the cursor and "you" on top.
  - **Hit testing:** `hitPadding = 14.dp` on `fernweh-trails` and `fernweh-selected`.
  - **Widths:** line 3 dp with a 5 dp casing; selected 5 dp with a 8 dp casing.
  - **Heading:** `fernweh-you-heading` is a SymbolLayer with `image(painter)` of an arrow, rotated by `bearing`. It is omitted when the bearing is null.

- [ ] **Step 1: Write the failing tests** (pure parts):
  - `geoJsonHasOneFeaturePerTrailWithItsId`
  - `separateLinesStaySeparate`: a MultiLineString with two line arrays.
  - `distinctIdsKeepOrderAndDropDuplicates`
- [ ] **Step 2: Run them; they fail.**
- [ ] **Step 3: Implement the layers, interactions, camera helpers and location wrapper.** Check the `MapInteractions` builder names against the maplibre-compose 0.20.0 sources (`interaction/MapInteractions.kt`).
- [ ] **Step 4: Run; they pass.** Then `./gradlew check`, then commit "maps: trail layers, hit testing, camera helpers, location".

### Task 10: Trail actions and map view model (`:ui`)

**Files:**
- Create:
  - `ui/src/commonMain/kotlin/net/fernweh/ui/TrailActions.kt`
  - `ui/src/commonMain/kotlin/net/fernweh/ui/map/MapViewModel.kt`
- Modify: `ui/src/commonMain/kotlin/net/fernweh/ui/library/LibraryViewModel.kt` (use `TrailActions`), `AppGraph.kt` (add `settings`)
- Test: `ui/src/jvmTest/kotlin/net/fernweh/ui/MapViewModelTest.kt`; the existing `LibraryViewModelTest` stays green.

**Interfaces:**
- Consumes: `Library.trailLines/details/summary` (Task 4), `Settings` (Task 3), `Sections`, `Din33466` (Tasks 1–2), `AppGraph.connectionProblem` (Task 5).
- Produces:
  - `class TrailActions(library, offline: OfflineAreas, files: PlatformFiles, gateway: Gateway, pluginLayers: List<CorridorLayer>)`. It holds the share, rename, delete and offline-offer logic now in `LibraryViewModel`, unchanged in behaviour:
    - `suspend fun share(id: String, safely: Boolean): TrailMessage?`
    - `suspend fun rename(id: String, name: String)`
    - `suspend fun delete(id: String)` (also deletes the trail's corridor)
    - `suspend fun offerOffline(id: String, name: String): OfflineOfferResult`
    - `suspend fun startOffline(offer: PendingOffline)`
    - `suspend fun removeOffline(id: String)`
  - `TrailMessage` replaces the trail-related `LibraryMessage` cases. `LibraryMessage` keeps import and export.
  - `data class PendingOffline(val offer: OfflineOffer, val plan: AreaPlan)`
  - `sealed interface OfflineOfferResult { data class Offer(val pending: PendingOffline); data class TooLarge(val approxBytes: Long); data object WorkOffline; data object NoGeometry }`
  - `data class TrailView(val details: TrailDetails, val sections: List<Section>, val estimate: TimeEstimate, val offline: AreaStatus?)`
  - `data class MapUiState(val trails: List<TrailLine>? = null, val selected: TrailView? = null, val loadingSelection: Boolean = false, val cursorM: Double? = null, val whatsHere: List<TrailSummary>? = null, val problem: ConnectionProblem? = null, val pace: PacePreset = PacePreset.SIGNPOSTS)`
  - `sealed interface MapAction`:
    - `Select(id)`, `Deselect`, `TapTrails(ids: List<String>)`
    - `Cursor(m: Double)`, `TapSelected(lat: Double, lon: Double)`
    - `Share(safely)`, `Rename(name)`, `Delete`
    - `MakeOffline`, `ConfirmOffline`, `DismissOffline`, `RemoveOffline`
  - `class MapViewModel(library, settings, actions: TrailActions, offline: OfflineAreas, problem: StateFlow<ConnectionProblem?>, initialTrailId: String?)` with `val state: StateFlow<MapUiState>`, `val messages: Flow<TrailMessage>` and `fun onAction(a: MapAction)`.
- Rules:
  - `TapTrails` with one id selects it; with several it fills `whatsHere`.
  - `Select` of an unknown or deleted id leaves `selected = null` with no error.
  - `Delete` of the selected trail clears the selection.
  - The estimate is recomputed when the pace changes.

- [ ] **Step 1: Write the failing tests** (pattern of `LibraryViewModelTest`: real Room in memory, `real {}` waits):
  - `tappingOneTrailSelectsIt`
  - `tappingSeveralShowsWhatsHere`
  - `selectedTrailHasSectionsAndEstimate`: the Lauterbrunnen fixture gives an estimate > 0 and `usesElevation`.
  - `waypointOnlyFileSelectsWithoutProfile`: no sections, `usesElevation == false`, no exception.
  - `deletingTheSelectedTrailClearsTheSelection`
  - `restoringAGoneTrailSelectsNothing`: `initialTrailId = "gone"` gives `selected == null`.
  - `changingPaceRecomputesTheEstimate`: Relaxed is 1.2 × Signposts.
  - `tapOnSelectedMovesCursor`
- [ ] **Step 2: Run them; they fail.**
- [ ] **Step 3: Implement.** Extract `TrailActions` first and keep `LibraryViewModelTest` green, then `MapViewModel`.
- [ ] **Step 4: Run; they pass.** Then `./gradlew check`, then commit "ui: trail actions shared by library and map; map view model".

### Task 11: Sheet content: peek, half and trail page (`:ui`)

**Files:**
- Create:
  - `ui/src/commonMain/kotlin/net/fernweh/ui/map/TrailSheet.kt`
  - `ui/src/commonMain/kotlin/net/fernweh/ui/map/TrailText.kt` (summary paragraph, section and number texts)
- Modify: `ui/src/commonMain/composeResources/values/strings.xml`, `values-de/strings.xml`
- Test: `ui/src/jvmTest/kotlin/net/fernweh/ui/TrailTextTest.kt`

**Interfaces:**
- Consumes: `TrailView`, `MapAction`, `ElevationProfile`, `InfoButton`, `SheetHeight`.
- Produces:
  - `@Composable fun TrailSheetContent(view: TrailView, height: SheetHeight, cursorM: Double?, onAction: (MapAction) -> Unit, onHeight: (SheetHeight) -> Unit)`
  - `@Composable fun WhatsHereContent(trails: List<TrailSummary>, onSelect: (String) -> Unit)`
  - Pure text builders, testable without Compose. They receive the localized templates as a `TrailWords` data class:
    - `fun summaryParagraph(view: TrailView, words: TrailWords): String`
    - `fun sectionLine(s: Section, words: TrailWords): String`
- Content:
  - **Peek:** name, then distance · ascent · "≈ h:mm" (moving time), and buttons "Show details" / "Show map".
  - **Half:** the profile (with `describe` = "km x, y m, climbing/descending/flat") plus the numbers grid.
  - **Full:**
    - header with the summary paragraph (a heading for screen readers);
    - numbers: distance, ascent and descent, highest and lowest, recorded duration;
    - the time estimate with an `InfoButton` listing the assumptions and the pace (and "distance only" when `!usesElevation`);
    - the elevation source label and an ascent `InfoButton` (5 m smoothing);
    - the profile;
    - sections list rows with custom action "Show on map";
    - description;
    - waypoints;
    - actions: make available offline or remove, share, share safely, rename, delete (with confirmation dialogs as in the library).
  - No profile when `!profile.hasElevation`: the text "This trail has no elevation data". A loading indicator while `loadingSelection`, never "no data".

- [ ] **Step 1: Write the failing tests:**
  - `summaryParagraphNamesDistanceAscentAndTime`
  - `summaryWithoutElevationSaysDistanceOnly`
  - `sectionLineHasKindLengthHeightAndGrade`, e.g. "Climb, 1.2 km, ↑ 140 m, 12 %" with NBSPs, using English templates.
- [ ] **Step 2: Run them; they fail.**
- [ ] **Step 3: Implement the content and strings** (English and German).
- [ ] **Step 4: Run; they pass.** Then `./gradlew check`, then commit "ui: trail sheet (peek, half, trail page) and texts".

### Task 12: Map screen assembly, routes and back handling (`:ui`)

**Files:**
- Modify:
  - `ui/src/commonMain/kotlin/net/fernweh/ui/map/MapScreen.kt` (rewrite)
  - `Route.kt` (`Route.Map` becomes `data class Map(val trailId: String? = null) : Tab`)
  - `App.kt` (tab selection by type, a library row tap opens `Route.Map(id)`, the per-entry view model)
  - `library/LibraryScreen.kt` (row click)
  - `ui/build.gradle.kts` and `gradle/libs.versions.toml` (`org.jetbrains.androidx.navigationevent:navigationevent-compose:1.1.0` for `NavigationBackHandler`)
  - strings
- Test: `ui/src/jvmTest/kotlin/net/fernweh/ui/RouteTest.kt`

**Interfaces:**
- Consumes everything from Tasks 5–11.
- Produces:
  - `fun NavBackStack<NavKey>.showTab(route: Route.Tab)`: compares by tab type; `Route.Map(id)` replaces `Route.Map(null)`.
  - `fun openTrailOnMap(backStack, id)`
- Screen structure:
  - **Map:** full-bleed. `overlay.library = state.trails`, `selected` from `state.selected`, and the cursor is `profile.at(cursorM)`.
  - **Camera:**
    - On selection, `showBounds(trail bounds, bottom = sheet.visibleHeight)`.
    - On pan, follow mode switches off.
    - Follow modes: OFF → NORTH_UP → HEADING → OFF; the button's icon and label say the state.
    - On first tap, without permission, it asks with a rationale dialog. When denied, a snackbar explains how to allow it in the system settings.
  - **Controls:**
    - The right stack above the sheet (offset by `visibleHeight`): "Download area" icon button and follow button, both 48 dp and labelled.
    - Compass top right while `bearing != 0`, with the label "North up".
    - Attribution "(i)": keep MapLibre's attribution, but lift it above the sheet; check it stays readable at PEEK.
  - **No-connection banner:** top, when `state.problem != null`, with the text per cause and a "Turn off" button for WORK_OFFLINE.
  - **Sheet:** shows `TrailSheetContent` or `WhatsHereContent`, HIDDEN when nothing is selected.
  - **Back:** `NavigationBackHandler` steps the sheet down, then deselects (and updates the route to `Route.Map(null)`).
  - **Empty library:** a card "No trails yet" with "Import GPX", which switches to the library and triggers import.
  - **Map view:** saved to `Settings.setMapView` on idle and restored at start.

- [ ] **Step 1: Write the failing tests:**
  - `showTabReplacesMapWithAnyTrail`
  - `openTrailOnMapSelectsTheMapTab`
- [ ] **Step 2: Run them; they fail.**
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run; they pass.** Then `./gradlew check`, then commit "ui: map screen with trails, sheet, follow, compass and no-connection banner".

### Task 13: Pace setting (`:ui`)

**Files:**
- Modify: `ui/src/commonMain/kotlin/net/fernweh/ui/settings/SettingsScreen.kt`, strings
- Create: `ui/src/commonMain/kotlin/net/fernweh/ui/settings/PaceDialog.kt`

**Interfaces:**
- Consumes: `Settings.pace/setPace` (Task 3).
- Produces: a Settings row "Hiking pace" showing the current preset, opening a radio dialog. Each option shows its factor and whom it suits. Take the wording from the Ridge Light companion app's pace strings (`../ridge_light/companion-app/src/main/res/values*/strings.xml`, keys `pace_*`), adapted to "du".

- [ ] **Step 1:** Implement the row and dialog, with semantics: radio group, selected state.
- [ ] **Step 2:** `./gradlew check`, then commit "ui: hiking pace setting".

### Task 14: Verification, review and docs

- [ ] **Step 1: Docs.**
  - Write ADR `docs/adr/0008-map-screen.md`: the one-sheet layout, back stepping, selection in the route, colours and hit padding, location handling, connection-problem rules, settings table. Index it in `docs/adr/README.md`.
  - Update ADR 0001's experimental API list if anything new is used (for example `@ExperimentalFoundationApi` for anchored dragging).
- [ ] **Step 2:** `./gradlew check :androidApp:assembleRelease` passes.
- [ ] **Step 3: Emulator `RidgeLight_API34`, release build:**
  - tap to select, "What's here" on overlapping trails, sheet heights by drag and by buttons, Back stepping;
  - profile scrub moves the map marker, and a tap on the track moves the profile cursor;
  - follow modes with a mock location (`adb emu geo fix 7.908 46.593`), and a pan leaves follow mode;
  - the rotated map shows the compass, which turns north up;
  - no-connection banner: "Work offline" on, airplane mode, and an undeclared-host scenario is not needed;
  - German, dark mode, font scale 2.0, and a TalkBack pass on the trail page (profile adjustable, sections actions).

  Restore the emulator settings afterwards.
- [ ] **Step 4:** Run `code-review` (high) on the step's commits. Fix the findings, with tests where testable, then re-run `./gradlew check`.
- [ ] **Step 5:** Commit; send the arm64 release APK; report to the user.
