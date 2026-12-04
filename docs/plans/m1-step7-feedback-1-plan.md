# M1 step 7, feedback round 1: Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Ridge Light on the trail sheet looks and works like the companion app. The sheet and the
map lose buttons and text. Settings gets sliders. Plugins can be turned off. The map credit stops
taking a whole bar.

**Architecture:** The companion app's UI moves into the Ridge Light plugin as a first-party panel
and profile (`@InternalPluginApi`). It reads the engine state the plugin keeps. The app keeps
drawing the map line from the plugin's public result. Data colours come from a palette: the
companion app's by default, high-contrast with patterns as an opt-in. Pace becomes a factor, map
turning a switch plus an angle.

**Tech Stack:** Kotlin 2.4.21 KMP, Compose Multiplatform 1.12.2 / Material 3, Room 3, maplibre-compose 0.20.0, Ridge Light core (`../ridge_light`).

**Spec:** `docs/plans/m1-step7-feedback-1.md`

## Global Constraints
- **Text:**
  - Strings en/de in Compose resources, German informal "du".
  - Values with units joined by `&#160;`.
  - Explanations behind ⓘ, never as sentences on a screen (consent and errors excepted).
- **Code rules:**
  - No `java.*`/`android.*` in commonMain.
  - maplibre types only in `:maps` (except `MapState`).
  - Only `:net` opens connections.
  - Plugins have no network code.
- **Accessibility always on:**
  - 48 dp targets;
  - every drag has a non-drag way;
  - the spoken profile keeps adjustable and custom actions;
  - status uses live regions.
- **Colours:**
  - Default palette:
    - sun `#F0A830`;
    - sun between clouds `#D9BC7E`;
    - behind clouds `#9AA3AD`;
    - shade `#3F6FB5`;
    - below horizon `#6A4C93`;
    - unknown `#8A8A8A`.
  - Default lines are solid.
  - The high-contrast palette reaches 3:1 against the map, the band track and the white gap, with
    one pattern per class.
- **Engine:** Ridge Light's engine is unchanged; AWS bench checksum `49526569eb0d5b33`.
- **Network:** the forecast sends at most 6 places, rounded to 0.01°, only after consent. It is
  cached for 3 h per trail.
- **Build and verify:** `JAVA_HOME=/usr/lib/jvm/java-21-openjdk ./gradlew check :androidApp:assembleRelease`
  must pass. Plugin ABI changes are deliberate (`:plugin-api:updateKotlinAbi`).
- **Git:** commit to `main`. Commit messages end with:
  ```
  Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
  Claude-Session: https://claude.ai/code/session_01FGnk2YkYcZgmTLgwLzurf5
  ```

## Review Focus
1. **A plan saved before this round** (start, clouds, no breaks key) must still read. Breaks text
   that can't be read is ignored, never a crash. Pinned in Task 8.
2. **A break at the very start or end, or beyond the trail's length**, is dropped, not thrown by
   the engine. Pinned in Task 8.
3. **The forecast covering only part of a hike, or no forecast day at all**, makes "Which day?"
   say so and leaves the main result in terrain light. Pinned in Task 8.
4. **A cursor on a trail with gaps between parts** maps to the same place on the map and in the
   profile; the distance map handles gaps. Pinned in Task 9.
5. **Turning a plugin off while its analysis runs** cancels the run, and nothing shows afterwards.
   Pinned in Task 5.

---

### Task 1: Data palettes and "High-contrast lines"

**Files:**
- Modify:
  - `designsystem/.../DataBand.kt`: `DataColours` → palettes;
  - `plugin-api/.../TrailAnalysis.kt`;
  - `plugin-api/api/*`;
  - `data/.../Settings.kt`;
  - `ui/.../analysis/AnalysisDrawing.kt`;
  - `ui/.../App.kt` (provide the palette);
  - `ui/.../map/MapScreen.kt` (overlay colours).
- Test:
  - `designsystem/src/jvmTest/.../ContrastTest.kt`;
  - `ui/src/jvmTest/.../analysis/AnalysisDrawingTest.kt`;
  - `data/src/jvmTest/.../SettingsTest.kt`.

**Interfaces:**
- Produces in `:designsystem`:
  - `enum class DataClass { SUN, PARTLY_SUN, CLOUDED, SHADE, NIGHT, UNKNOWN }`;
  - `class DataPalette(val highContrast: Boolean) { fun colour(c: DataClass): Color; fun pattern(c: DataClass): DataPattern }`
    (default: SOLID for every class);
  - `DataPalette.Default`, `DataPalette.HighContrast`;
  - `val LocalDataPalette = staticCompositionLocalOf { DataPalette.Default }`;
  - `DataPattern` gains `LONG_DASH` (on 3, off 1.5) and `DASH_DOT_DOT` (2, 1.2, 1, 1.2, 1, 1.2);
  - `DataColours.track` and `DataColours.gap` stay.
- Produces in `:plugin-api`: `DataColour` gains `PARTLY_SUN, CLOUDED`; `LinePattern` gains `LONG_DASH, DASH_DOT_DOT`.
- Produces in `:data`: `Settings.highContrastLines: Flow<Boolean>` (default false), `suspend fun setHighContrastLines(on: Boolean)`.
- Produces in `:ui`:
  - `fun DataColour.dataClass(): DataClass`;
  - `fun bandOf(result: AnalysisResult, palette: DataPalette): List<BandPiece>`;
  - `fun classedLines(points: List<ProfilePoint>, result: AnalysisResult, palette: DataPalette): List<ClassedLines>`.

- [ ] **Step 1: Write failing tests.**
  - `ContrastTest.highContrastClassesReachThreeToOne`: every `DataClass` in `DataPalette.HighContrast`
    reaches ≥ 3.0 against the existing base-map colours, the track and the gap.
  - `ContrastTest.everyHighContrastClassHasItsOwnPattern`: six distinct patterns.
  - `ContrastTest.defaultPaletteIsTheCompanionApps`: `DataPalette.Default.colour(DataClass.SUN) == Color(0xFFF0A830)`
    and likewise for the other five; all solid.
  - `AnalysisDrawingTest.defaultLinesAreSolid`: `classedLines(..., DataPalette.Default)` has `dashes == null`
    for every class.
  - `AnalysisDrawingTest.highContrastLinesHavePatterns`: SHADE gets dashes with `DataPalette.HighContrast`.
  - `SettingsTest.highContrastLinesAreRemembered`: default false, then true after the setter.
- [ ] **Step 2:** Run `./gradlew :designsystem:jvmTest :ui:jvmTest :data:jvmTest`. Expected: compile failures and FAILs.
- [ ] **Step 3: Implement.**
  - High-contrast colours: the current sun, shade, night and unknown values, plus partly sun
    `#8A6420` and clouded `#55606C`. Adjust them if the contrast test says so.
  - Patterns: SUN SOLID, PARTLY_SUN LONG_DASH, CLOUDED DASH_DOT_DOT, SHADE DASHED, NIGHT DOTTED,
    UNKNOWN DASH_DOT.
  - `PatternSwatch` and `drawBand` take the palette's pattern.
  - `App` provides `LocalDataPalette` from the setting; `MapScreen` passes it to `classedLines`.
  - Run `:plugin-api:updateKotlinAbi`.
- [ ] **Step 4:** Run the same tests and `./gradlew check`. Expected: PASS.
- [ ] **Step 5:** Commit: "Data colours: the companion app's by default, high-contrast as an option".

### Task 2: Pace is a factor

**Files:**
- Modify:
  - `core/.../pace/Pace.kt`;
  - `data/.../Settings.kt`, `Library.kt`, `LibraryReads.kt`;
  - `ui/.../map/MapViewModel.kt`, `TrailSheet.kt`, `TrailWords.kt`;
  - `ui/.../settings/PaceDialog.kt` (rewritten as the companion app's dialog).
- Test:
  - `core/src/jvmTest/.../PaceTest.kt`;
  - `data/src/jvmTest/.../SettingsTest.kt`, `LibraryTest.kt`;
  - `ui/src/jvmTest/.../MapViewModelTest.kt`, `TrailTextTest.kt`.

**Interfaces:**
- Produces in `:core`:
  - `data class Pace(val factor: Double)`, with:
    - `val preset: PacePreset?` (exact preset within 1e-3);
    - `val stored: String` (the preset name, else the factor as "1.15");
    - `companion object { val MIN = 0.6; val MAX = 1.6; val STEP = 0.05; val SIGNPOSTS = Pace(1.0); fun of(stored: String?): Pace?; fun snapped(factor: Double): Pace }`.
  - `PacePreset` keeps its factors and gains `val pace: Pace`.
  - `TimeEstimate.pace: Pace`.
  - `Din33466.estimate(profile, sections, pace: Pace)`.
- Produces in `:data`:
  - `Settings.pace: Flow<Pace>` and `setPace(Pace)`;
  - `TrailSummary.pace: Pace?`;
  - `Library.setPace(id, pace: Pace?)`.
- Produces in `:ui`:
  - `MapAction.SetPace(pace: Pace?)`;
  - `TrailView.trailPace: Pace?`;
  - `TrailView.estimateAt(pace: Pace)`;
  - `@Composable fun paceLabel(pace: Pace): String` ("Relaxed ×1.2" or "×1.15");
  - `@Composable fun TrailPaceDialog(current: Pace?, default: Pace, timeAt: (Pace) -> String, onChoose: (Pace?) -> Unit, onDismiss: () -> Unit)`.

- [ ] **Step 1: Write failing tests.**
  - `PaceTest.storedPresetsReadAsBefore`: `Pace.of("RELAXED") == Pace(1.2)`.
  - `PaceTest.anyFactorRoundTrips`: `Pace.of(Pace(1.15).stored) == Pace(1.15)`, and
    `Pace(1.15).stored == "1.15"`, `Pace(1.2).stored == "RELAXED"`.
  - `PaceTest.snappedStaysInRange`: `Pace.snapped(0.42) == Pace(0.6)`, `Pace.snapped(1.13) == Pace(1.15)`,
    `Pace.snapped(9.0) == Pace(1.6)`.
  - `PaceTest.unreadableIsNull`: `Pace.of("fast-ish") == null`, `Pace.of("0") == null`.
  - `SettingsTest.paceKeepsAnyFactor`.
  - `LibraryTest.trailPaceKeepsAnyFactor`.
  - Existing tests are adapted to `Pace`.
- [ ] **Step 2:** Run `./gradlew :core:jvmTest :data:jvmTest :ui:jvmTest`. Expected: compile failures.
- [ ] **Step 3: Implement.**
  - `Pace.of` returns null for values outside MIN..MAX or unparseable ones; callers fall back to
    the default.
  - `TrailPaceDialog` follows the companion app's `PaceDialog`:
    - a title row with ⓘ (`pace_rule`);
    - "Default (<label>)" with its time;
    - the five presets as radio rows with their times;
    - the factor and time above the slider (0.6..1.6, steps of 0.05);
    - Cancel / Done, where Done applies.
    - Slider semantics: `contentDescription` = title, `stateDescription` = "<factor>, <time>".
- [ ] **Step 4:** Run the same tests. Expected: PASS.
- [ ] **Step 5:** Commit: "Pace is any factor; the trail's pace dialog as in Ridge Light".

### Task 3: Map turning is a switch and an angle

**Files:**
- Modify:
  - `data/.../Settings.kt`;
  - `ui/.../map/MapScreen.kt`;
  - `ui/.../map/LocationControl.kt` (if it reads turning).
- Delete: `ui/.../settings/TurningDialog.kt`.
- Test: `data/src/jvmTest/.../SettingsTest.kt`.

**Interfaces:**
- Produces in `:data`:
  - `data class MapTurning(val on: Boolean, val startDegrees: Double)`, with
    `companion object { val MIN = 3.0; val MAX = 30.0; val DEFAULT = MapTurning(true, 3.0) }`;
  - stored as `"on:12.0"` / `"off:12.0"`;
  - `Settings.mapTurning: Flow<MapTurning>` and `setMapTurning(MapTurning)`.
- Produces in `:ui`: `fun MapTurning.gesture(): TurnGesture`, giving `TurnGesture(on, startDegrees)`.

- [ ] **Step 1: Write failing test** `SettingsTest.oldTurningChoicesReadAsBefore`. Writing the raw
  values gives:
  - "OFF" → `MapTurning(false, 3.0)`;
  - "CLEAR_TWIST" → `(true, 25.0)`;
  - "EASY" → `(true, 3.0)`;
  - "off:12.0" → `(false, 12.0)`;
  - garbage → DEFAULT.
- [ ] **Step 2:** Run `./gradlew :data:jvmTest`. Expected: FAIL.
- [ ] **Step 3: Implement.** Angles are clamped to MIN..MAX. The heading mode is allowed when `on`.
- [ ] **Step 4:** Run `./gradlew :data:jvmTest :ui:jvmTest`. Expected: PASS.
- [ ] **Step 5:** Commit together with Task 4.

### Task 4: Settings with sliders, fewer words

**Files:**
- Modify:
  - `ui/.../settings/SettingsScreen.kt`;
  - `ui/.../settings/PluginScreen.kt` (the switch comes in Task 5);
  - strings en/de.
- Delete: the Settings use of `PaceDialog`; strings `pace_default_keeps`, `turning_*_text`,
  `work_offline_hint` (check for other users first).
- Test: `ui/src/jvmTest/.../SettingsRowsTest.kt` (new).

**Interfaces:**
- Consumes: `Pace`, `paceLabel`, `MapTurning`, `Settings.highContrastLines`.
- Produces: `internal fun sliderSteps(min: Double, max: Double, step: Double): Int`. Pace gives 19
  steps (21 positions); turning is continuous with 26 steps of 1°.

- [ ] **Step 1: Write failing test** `SettingsRowsTest.paceSliderHasAPositionPerStep`:
  `sliderSteps(0.6, 1.6, 0.05) == 19`.
- [ ] **Step 2:** Run it. Expected: FAIL.
- [ ] **Step 3: Implement** the rows, in this order:
  1. Work offline (switch, no hint);
  2. Offline maps;
  3. divider;
  4. Default walking pace: label + `paceLabel` on the right, then a slider with "Fast" and
     "Leisurely" under its ends. The pace is saved when the drag ends (`onValueChangeFinished`);
  5. Turn map with two fingers: a switch row, then a slider with "Easily" / "Clear twist", disabled
     while off;
  6. High-contrast lines (switch);
  7. Language;
  8. divider;
  9. Plugins;
  10. About.

  Sliders get `contentDescription` (the row's title) and `stateDescription` (the value).
- [ ] **Step 4:** Run `./gradlew :ui:jvmTest`. Expected: PASS.
- [ ] **Step 5:** Commit: "Settings: sliders for pace and map turning, high-contrast lines, fewer words".

### Task 5: Plugins can be turned off

**Files:**
- Modify:
  - `plugin-host/.../PluginRegistry.kt`;
  - `data/.../Settings.kt`;
  - `ui/.../analysis/PluginServices.kt`, `TrailAnalysisViewModel.kt`, `AnalysisSection.kt`;
  - `ui/.../settings/SettingsScreen.kt`, `PluginScreen.kt`, `PluginCard.kt`;
  - `ui/.../AppGraph.kt`.
- Test:
  - `plugin-host/src/jvmTest/.../PluginRegistryTest.kt`;
  - `ui/src/jvmTest/.../TrailAnalysisViewModelTest.kt`;
  - `ui/src/jvmTest/.../PluginServicesTest.kt` (new, or in the existing test for terrain tiles);
  - `data/src/jvmTest/.../SettingsTest.kt`.

**Interfaces:**
- Produces in `:plugin-host`:
  - `OffReason.TurnedOff : OffReason` (data object);
  - `PluginEntry.turnOff()`: from Active or Off(Failing), the status becomes Off(TurnedOff). It
    cancels runs in progress;
  - `PluginEntry.turnOn()`: from Off(Failing) or Off(TurnedOff) to Active, with a fresh analysis;
    IncompatibleApi stays off;
  - `PluginRegistry(plugins, turnedOff: Set<String> = emptySet(), log)`.
- Produces in `:data`: `suspend fun pluginsTurnedOff(): Set<String>`, `suspend fun setPluginOn(id: String, on: Boolean)` (key `plugin.<escaped id>.on`).
- Produces in `:ui`: `PluginServices.setOn(id: String, on: Boolean)`; `PluginCard.on: Boolean`.

- [ ] **Step 1: Write failing tests.**
  - `PluginRegistryTest.aPluginTurnedOffStopsAndComesBackFresh`: turnOff → status
    Off(TurnedOff), and a running analysis ends. turnOn → Active, and a new analysis instance is
    created.
  - `PluginRegistryTest.aPluginTurnedOffAtStartStaysOff`.
  - `TrailAnalysisViewModelTest.aTurnedOffPluginShowsNoSection`: state becomes null while off and
    returns with the trail when turned on.
  - `PluginServicesTest.aTurnedOffPluginAddsNoTerrain`: `terrainTiles(points)` is empty while off.
  - `SettingsTest.pluginsTurnedOffAreRemembered`.
- [ ] **Step 2:** Run the four modules' jvmTests. Expected: FAIL.
- [ ] **Step 3: Implement.**
  - `AppGraph` reads the turned-off set before building the registry (inside `loadMapView`'s
    start, or lazily before the first plugin use).
  - The section is hidden for Off(TurnedOff).
  - The Settings row gets a trailing switch, and the plugin page a "Use <name>" switch at the top.
  - "Turn on again" for Failing stays.
- [ ] **Step 4:** Run the tests. Expected: PASS.
- [ ] **Step 5:** Commit: "Plugins can be turned off".

### Task 6: Trail menu, share dialog, map buttons

**Files:**
- Modify:
  - `ui/.../map/TrailSheet.kt` (header ⋮, remove `TrailButtons`);
  - `ui/.../map/MapScreen.kt` (controls);
  - `ui/.../library/LibraryScreen.kt` (row menu);
  - `ui/.../map/MapViewModel.kt` (`MapAction.Share(hideEnds: Boolean)`);
  - strings.
- Create: `ui/.../ShareDialog.kt`.
- Test: `ui/src/jvmTest/.../ShareTest.kt` (new).

**Interfaces:**
- Produces:
  - `fun hidesEndsByDefault(origin: Origin): Boolean` (true for `Origin.RECORDING`);
  - `@Composable fun ShareDialog(name: String, origin: Origin, onShare: (hideEnds: Boolean) -> Unit, onDismiss: () -> Unit)`;
  - `@Composable fun TrailMenu(offline: AreaStatus?, onShare: () -> Unit, onOffline: () -> Unit, onRemoveOffline: () -> Unit, onRename: () -> Unit, onDelete: () -> Unit)`
    (the ⋮ button and its menu, shared by the sheet and the Library).

- [ ] **Step 1: Write failing tests.** `ShareTest.recordingsHideTheirEndsByDefault` (RECORDING → true,
  IMPORT → false).
- [ ] **Step 2:** Run `./gradlew :ui:jvmTest`. Expected: FAIL.
- [ ] **Step 3: Implement.**
  - **Header:** name, ⋮ (`TrailMenu`), ✕.
  - **Menu items:** "Share…", "Make available offline" or "Remove offline map", "Rename",
    "Delete" (error colour, last).
  - **Share dialog:** title "Share “<name>”"; one switch row "Hide start, end and times"; Cancel /
    Share.
  - **Map controls:** a FitTrail `FilledTonalIconButton` above My location while a trail is
    selected. It shows the whole trail, as the header button did. The Download button and the
    `onSelectArea` parameter go.
  - **Library row menu:** uses `TrailMenu`'s items and the same dialog.
  - Rename and delete dialogs move with the menu.
- [ ] **Step 4:** Run `./gradlew :ui:jvmTest`. Expected: PASS.
- [ ] **Step 5:** Commit: "Trail actions in a menu, sharing in one dialog, Show whole trail on the map".

### Task 7: A map credit that gets out of the way

**Files:**
- Modify: `maps/.../FernwehMap.kt`.
- Create: `maps/.../MapCredit.kt`.
- Test: `maps/src/jvmTest/.../MapCreditTest.kt`.

**Interfaces:**
- Produces:
  - `class CreditTimer(private val shownForMs: Long = 5_000)`, with
    `fun visible(sinceStartMs: Long, touched: Boolean): Boolean`;
  - `FernwehMap` passes its own overlay: the MapLibre logo, compass and scale bar as before, plus
    `MapCredit`, a small text in the bottom-left corner over a translucent surface, with no full
    width. The text is "© OpenStreetMap", linked to About → Sources through the `onCredit` callback;
  - `FernwehMap(..., onCredit: () -> Unit = {})`.

- [ ] **Step 1: Write failing tests.**
  - `MapCreditTest.showsAtFirst`: `visible(0, false)`.
  - `MapCreditTest.goesAfterFiveSeconds`: `!visible(5_000, false)`.
  - `MapCreditTest.goesAtTheFirstTouch`: `!visible(100, true)`.
- [ ] **Step 2:** Run `./gradlew :maps:jvmTest`. Expected: FAIL.
- [ ] **Step 3: Implement.**
  - The overlay content is checked with context7 or the jar, because 0.20's `MaplibreMap` overlay
    lambda replaces the defaults.
  - The credit is shown once per process. It is hidden for the rest of the session after a pan,
    zoom or tap, or after 5 s. With reduced motion it disappears without fading.
- [ ] **Step 4:** Run `./gradlew :maps:jvmTest`. Expected: PASS.
- [ ] **Step 5:** Commit: "Map credit: a small line that fades, no attribution bar".

### Task 8: Ridge Light keeps what its own UI needs

**Files:**
- Modify:
  - `plugins/ridgelight/.../RidgeLightPlan.kt`;
  - `RidgeLightAnalysis.kt`;
  - `Clouds.kt`;
  - `RidgeLightPlugin.kt`;
  - `Words.kt`.
- Create: `plugins/ridgelight/.../RidgeLightState.kt`.
- Test:
  - `plugins/ridgelight/src/jvmTest/.../RidgeLightAnalysisTest.kt`;
  - `CloudsTest.kt`;
  - `RidgeLightPlanTest.kt` (new).

**Interfaces:**
- Produces:
  - `data class PlannedBreak(val atM: Double, val minutes: Int)`, where `atM` is the distance along
    the trail;
  - `RidgeLightPlan(startUtc, clouds, breaks: List<PlannedBreak> = emptyList(), forecastAfter: Long = 0)`.
    Its map keys are `start`, `clouds`, `breaks` (`"4200.0:30;8800.0:15"`) and `forecastAfter`;
  - `class RidgeLightState` (internal to the plugin module, read by its composables), with:
    - `trailId`, `plan`;
    - `result: SunResult`, `sky: SkyReport?`;
    - `clouds: CloudStatus` (sealed: `Off`, `Loading`, `Ready(fetchedAt: Long)`,
      `Unavailable(reason: CloudOutcome)`, `NotForDate`);
    - `sweep: List<SweepEntry>?`, `days: List<DayEntry>?`;
    - `distances: DistanceMap`;
  - `data class DayEntry(val dayUtcNoon: Long, val combined: Map<SkyLight, Double>, val duration: Double)`;
  - `RidgeLightPlugin.state: StateFlow<RidgeLightState?>`, shared with every analysis it creates.
- With clouds and a forecast, stretches and legend use the combined classes:
  - `SkyLight.SUN` → "sun";
  - `SUN_AND_CLOUDS` → "partly" (`DataColour.PARTLY_SUN`);
  - `CLOUDED` → "clouded" (`DataColour.CLOUDED`);
  - `SHADE` → "shade";
  - `DARK` → "dark";
  - `UNKNOWN` → "unknown".

- [ ] **Step 1: Write failing tests.**
  - `RidgeLightPlanTest.oldPlansStillRead`: a map with only `start` and `clouds` gives no breaks.
  - `RidgeLightPlanTest.breaksRoundTrip`.
  - `RidgeLightPlanTest.unreadableBreaksAreIgnored`: `"x:y;4200:30"` gives `[4200:30]`.
  - `RidgeLightAnalysisTest.breaksLengthenTheHike`: one 30-min break mid-trail adds 1800 s to
    `state.result.duration`.
  - `RidgeLightAnalysisTest.breaksAtTheEndsOrBeyondAreDropped`: breaks at 0, at the length and at
    length + 1 km don't throw, and the duration is unchanged.
  - `RidgeLightAnalysisTest.cloudsColourTheStretches`: with a canned forecast of overcast sky, the
    stretches have class "clouded" where the terrain had sun.
  - `RidgeLightAnalysisTest.startTimesAndDaysFollowTheResult`:
    - the sweep is non-empty, with departures 30 min apart;
    - days has one entry per forecast day from today, or is empty when the forecast doesn't cover
      the start time.
  - `CloudsTest.oneRequestCoversTheWholeForecast`: the query's dates run from today (UTC) to
    today + 15, and there are ≤ 6 places, rounded.
  - `CloudsTest.forecastAfterSkipsTheCache`.
- [ ] **Step 2:** Run `./gradlew :plugins:ridgelight:jvmTest`. Expected: FAIL.
- [ ] **Step 3: Implement.**
  - The schedule is built with `withBreaks`, converting trail metres to route metres through
    `DistanceMap`. Breaks within 50 m of either end are dropped.
  - Sweep and days are computed after `Done` is sent, under the lock. The state is updated in
    stages: the result first, then the sweep, then the days.
  - The state is cleared when another trail is analysed.
- [ ] **Step 4:** Run `./gradlew :plugins:ridgelight:jvmTest` and the Ridge Light bench
  (`cd ../ridge_light && ./gradlew :core:jvmTest`). Expected: PASS, checksum unchanged.
- [ ] **Step 5:** Commit: "Ridge Light: breaks, combined cloud classes, start times and days".

### Task 9: Ridge Light's own section and profile

**Files:**
- Create in `plugins/ridgelight/src/commonMain/kotlin/net/fernweh/plugins/ridgelight/ui/`:
  - `RidgeLightProfile.kt` (port of the companion `ProfileChart` plus `Readout`);
  - `RidgeLightSection.kt` (plan row, headline, Clouds switch and status, tiles);
  - `Pages.kt` (Start times and Which day, as full-screen dialogs);
  - `PlanDialogs.kt` (date, start time, breaks, add a break);
  - `Info.kt` (ⓘ popup, from the companion `InfoButton`);
  - `Readings.kt` (pure helpers).
- Modify:
  - `plugins/ridgelight/src/commonMain/composeResources/values{,-de}/strings.xml`;
  - `ui/.../map/TrailSheet.kt` (`ProfileOrNote` uses Ridge Light's profile when its state is for
    this trail);
  - `ui/.../analysis/AnalysisSection.kt` and `AnalysisSlot.kt` (the Ridge Light section replaces
    the generic result for this plugin);
  - `ui/.../AppGraph.kt` / `PluginServices.kt` (keep the `RidgeLightPlugin` instance).
- Delete: `RidgeLightPanel.kt` (replaced).
- Test: `plugins/ridgelight/src/jvmTest/.../ReadingsTest.kt`.

**Interfaces:**
- Consumes: `RidgeLightPlugin.state`, `LocalDataPalette`, `DataClass`.
- Produces:
  - `@InternalPluginApi @Composable fun RidgeLightProfile(plugin: RidgeLightPlugin, trailId: String, cursorM: Double?, onCursor: (Double) -> Unit, onPlan: (Map<String, String>) -> Unit, modifier: Modifier = Modifier): Boolean`
    (false when there is no state for this trail; the app then draws its own);
  - `@InternalPluginApi @Composable fun RidgeLightSection(plugin: RidgeLightPlugin, trailId: String, plan: Map<String, String>?, nowMs: Long, cursorM: Double?, onPlan: (Map<String, String>) -> Unit, onUseConnector: (String, Map<String, String>) -> Unit)`;
  - in `Readings.kt`:
    - `fun lightChanges(result: SunResult, sky: SkyReport?): List<Double>`;
    - `fun secondsAtTrailM(state: RidgeLightState, m: Double): Double`;
    - `fun trailMAtSeconds(state: RidgeLightState, s: Double): Double`;
    - `fun bestStart(sweep: List<SweepEntry>): SweepEntry?` (null below 60 s of expected sun);
    - `fun bestDay(days: List<DayEntry>): DayEntry?` (null below 600 s);
    - `fun SkyLight.dataClass(): DataClass`.

- [ ] **Step 1: Write failing tests** in `ReadingsTest`:
  - `cursorRoundTripsThroughTime`: for a two-part trail,
    `trailMAtSeconds(secondsAtTrailM(m)) ≈ m` (±1 m) at 10 points, including both sides of the gap;
  - `bestStartNeedsAMinuteOfSun`;
  - `bestDayNeedsTenMinutesOfSun`;
  - `lightChangesFindEachChange`.
- [ ] **Step 2:** Run `./gradlew :plugins:ridgelight:jvmTest`. Expected: FAIL.
- [ ] **Step 3: Implement**, porting from `../ridge_light/companion-app/.../ui/`:
  - **`MainScreen.kt`:**
    - `PlanRow` (Date | Start – back | Breaks), with Material 3 `DatePickerDialog` and `TimeInput`;
    - `SunCard`'s `Headline`, `CloudStatus`, Clouds switch + ⓘ (`CloudsInfo`), and `ProfileInfo`;
    - `PreviewTiles`, `Tile`, `MiniColumns`.
  - **`Charts.kt`:** `ProfileChart` (cursor in trail metres through `Readings`; colours from
    `LocalDataPalette`; area alpha 0.3, line 2.5 dp; patterns only when high-contrast) and
    `SegmentBar`.
  - **`DetailScreens.kt`:** Start times and Which day pages, `PickRow`, `Comparison`.
  - **`Dialogs.kt`:** `BreaksDialog`, `BreakDialog`.
  - **Strings** from `companion-app/src/main/res/values{,-de}/strings.xml`, with German informal
    "du".
  - **Behaviour:**
    - Clouds on goes through `onUseConnector` (consent).
    - "Refresh" in the clouds ⓘ sets `forecastAfter = now`.
    - Before the first run: the section shows its title with ⓘ (the terrain note) and the start
      button.
    - Problems and failures keep the app's generic messages.
- [ ] **Step 4:** Run `./gradlew :plugins:ridgelight:jvmTest :ui:jvmTest check`. Expected: PASS.
- [ ] **Step 5:** Commit: "Ridge Light on the trail sheet as in its own app".

### Task 10: Documents, emulator, review, release

**Files:**
- Modify:
  - `CLAUDE.md` (the colour rule);
  - `docs/adr/0002-plugin-api.md` (first-party panel and profile, tokens);
  - `docs/adr/0008-map-screen.md` (menu, controls, credit);
  - `docs/adr/0011-settings-and-about.md` (sliders, plugin switch, high-contrast lines);
  - `docs/adr/0004-endpoints-and-terms.md` (16-day forecast; credit placement);
  - the accessibility statement strings (en/de).

- [ ] **Step 1:** Update the documents and strings. The statement names High-contrast lines as the
  way to full AA for data lines.
- [ ] **Step 2: Emulator pass** on RidgeLight_API34 with the release build, in English and German,
  light and dark, at 1× and 2× text. Check:
  - Lauterbrunnen (no file elevations) and Dolomites: profile, plan row, breaks, clouds on (colours
    change), Start times, Which day;
  - ⋮ menu and share dialog;
  - Show whole trail;
  - the credit fading;
  - the Settings sliders and the plugin switch off/on.

  Restore the settings, then `adb shell sync; adb shell reboot -p`.
- [ ] **Step 3:** `code-review` at high on the round's range. Fix Important findings with a test
  first (RED → GREEN), and keep minors in the ledger.
- [ ] **Step 4:** Commit, `scripts/publish-release.sh v0.1.0-dev.7.1 "M1 step 7, feedback round 1: Ridge Light as in its own app" <notes>`,
  and send the arm64 APK.
