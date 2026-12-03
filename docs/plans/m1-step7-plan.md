# M1 step 7: settings and About, implementation plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Settings and About show and control what Fernweh does on the user's behalf: language, plugins and their consent, the privacy statement, attribution, licences and the accessibility statement. Map labels follow the text size, and camera moves respect "Remove animations".

**Architecture:**
- Pure models, tested on the JVM, sit in `:ui`, `:maps`, `:data` and `:plugin-host`:
  - plugin cards;
  - the privacy statement;
  - label scaling;
  - camera jumps.
- Compose screens render them.
- The platform supplies the per-app language (`LocaleManager`) and the generated library list (AboutLibraries).

**Tech Stack:**
- Kotlin 2.4.21 (KMP), Compose Multiplatform 1.12.2, Room 3, maplibre-compose 0.20.0;
- the AboutLibraries Gradle plugin 15.3.0 (2026-10-13).

**Spec:** `docs/plans/m1-step7-design.md`

## Global Constraints
- Build: `JAVA_HOME=/usr/lib/jvm/java-21-openjdk`, and `./gradlew check :androidApp:assembleRelease` green.
- **Strings:** en/de in Compose resources, informal "du", units with `&#160;`. Never colour alone; touch targets at least 48 dp.
- **Code placement:**
  - no `java.*`/`android.*` in commonMain;
  - maplibre types stay in `:maps`;
  - Gradle plugins only through build-logic.
- **Network:** nothing new leaves the phone. The library list is generated offline (`offlineMode = true`).
- **Emulator:** `RidgeLight_API34` only. Restore its locale, night mode, font scale and animation scales, then power off with `adb shell sync; adb shell reboot -p`.

## Review Focus
1. A request made at start while Work offline was on before the restart → none (Task 1 `workOfflineHoldsFromTheFirstRequest`).
2. A privacy statement that misses a host the gateway allows → the test fails (Task 5 `privacyNamesEveryHostTheAppMayContact`).
3. Consent turned off on the plugin page → the next run's request is refused (Task 3 `withdrawnConsentStopsTheConnector`).
4. Labels in zoom curves (`interpolate`, `step`, `stops`) → only the outputs are scaled, so the style stays valid (Task 2 `onlyLabelSizesGrow`).
5. "Turn on again" for an incompatible plugin → stays off (Task 3 `anIncompatiblePluginStaysOff`).

---

### Task 1: Work offline is remembered
- **Tests first:**
  - `SettingsTest.workOfflineIsRemembered`: default false; set true, then read again gives true.
  - `AppGraphTest.workOfflineHoldsFromTheFirstRequest`: stored true, so after `loadMapView()` and `mapViewReady`, `gateway.offline.value` is true.
  - `AppGraphTest.workOfflineChangesAreStored`: set `gateway.offline.value = true`, wait, and a fresh `Settings` reads true.
- **Code:**
  - `Settings.workOffline(): Boolean` and `setWorkOffline(Boolean)`, key `work.offline`.
  - `AppGraph.loadMapView()` reads it before `_mapViewReady`, then collects `gateway.offline` and persists changes.
- Commit "Work offline is remembered across restarts".

### Task 2: Map labels, Mapterhorn attribution, reduced motion (`:maps`)
- **Label tests** (`MapsTest` or a new `LabelScaleTest`):
  - `onlyLabelSizesGrow`: factor 2 doubles numeric `text-size`, every output of `interpolate` and of `step`, and legacy `stops` values. Inputs and zooms stay as they are; non-symbol layers and other properties are untouched.
  - `factorOneKeepsTheStyle`: the result equals the input.
  - `theBundledStyleStaysReadable`: Liberty scaled by 1.5 parses, and all its `text-size` values are scaled.
- **Camera tests:**
  - `cameraJumpsWhenAnimationsAreOff`: `reduceMotion()` is true inside `withContext(MotionDurationScale 0f)`, and false without one.
  - `jumpTarget` keeps the fields the update leaves out.
- **Code:**
  - `fun scaleLabels(styleJson: String, factor: Double): String`.
  - `BaseMap.styleJson(labelScale: Double = 1.0)`.
  - `FernwehMap` computes the factor from `LocalDensity` (`12.sp.toPx() / 12.dp.toPx()`) and keys the style on it.
  - `internal suspend fun reduceMotion()`, `internal fun jumpTarget(position, update)` and `MapState.move(update)`, used by `zoomBy`, `northUp` and `moveTo`.
  - The hillshade source gets `attributionHtml` with a link to Mapterhorn's attribution page.
- Commit "Map labels follow the text size; camera jumps without animations".

### Task 3: Plugin cards, consent and turning a plugin on again
- **Tests first:**
  - `PluginRegistryTest.aPluginTurnedOffForFailingCanBeTurnedOnAgain` (Active again, and runs).
  - `PluginRegistryTest.anIncompatiblePluginStaysOff`.
  - `SettingsTest.consentCanBeWatched`.
  - `PluginCardTest`:
    - `aCardSaysWhatGoesWhere`: purpose, categories, host, trigger, consent needed and its state;
    - `terrainIsListedWhenNeeded`;
    - `theRowNamesWhereItMaySend`: "may send to open-meteo.com" only while granted;
    - `aConnectorThatSendsNothingHasNoSwitch`.
  - `ConnectorsTest.withdrawnConsentStopsTheConnector`.
  - `RouteTest` covers the new routes.
- **Code:**
  - `PluginEntry.turnOn()`.
  - `Settings.consentFlow`.
  - In `ui/settings/PluginCard.kt`: `pluginCard(descriptor, status, granted)` → `PluginCard(...)`.
  - `PluginScreen`.
  - Settings: the plugin rows under a "Plugins" heading, and Offline maps moved below Work offline.
  - `Route.Plugin(id)`.
  - Strings en/de.
- Commit "Plugin pages: what each plugin sends, consent, turn on again".

### Task 4: Language
- **Tests first:** `LanguageTest.choiceFollowsTheTag`:
  - null → PHONE, "de"/"de-CH" → GERMAN, "en"/"fr" → ENGLISH;
  - each choice's tag: null, "en", "de".
- **Code:**
  - `ui/settings/Language.kt`: `enum class LanguageChoice` and `interface AppLanguages { val canChoose; fun chosen(): String?; fun choose(tag: String?) }`, with `PhoneLanguageOnly` as the default;
  - `AppGraph(languages = …)`;
  - `LanguageDialog`.
  - In androidApp: `AndroidLanguages` (API 33+ `LocaleManager`), `res/xml/locales_config.xml` and `android:localeConfig`.
- Commit "Language: phone's, English or Deutsch (Android 13+)".

### Task 5: About, privacy, sources and accessibility
- **Tests first:**
  - `PrivacyTest`:
    - `privacyNamesEveryHostTheAppMayContact`: the recipients' hosts equal `graph.gateway.hosts`;
    - `consentStateIsShown`;
    - `terrainNamesThePluginsThatUseIt`.
  - `SourcesTest.terrainSourcesAreBundled`: the bundled file parses, has more than 100 sources, each with a producer, a licence and a website, and includes swisstopo.
- **Code:**
  - `Gateway.hosts`;
  - `ui/about/Privacy.kt` (model) and its screens: About, Privacy, Sources, TerrainSources, Accessibility;
  - `files/mapterhorn-sources.json`, trimmed from `attribution.json`;
  - `AppGraph.appVersion`;
  - the About row in Settings;
  - routes and strings en/de.
- Commit "About: privacy, sources, accessibility, licence".

### Task 6: Open-source libraries
- **Build:**
  - the AboutLibraries Gradle plugin through build-logic, applied to `:androidApp` (Android variant, generating `R.raw.aboutlibraries`);
  - `offlineMode = true`, and `excludeFields` for developers and funding.
- **Test first:** `LibrariesTest.librariesAreReadFromTheBuildList`, on a sample of the generated format: name, version, licence names and URL, sorted by name.
- **Code:**
  - `ui/about/Libraries.kt` (parser) and `LibrariesScreen`;
  - `AppGraph(libraries: suspend () -> String?)`, read from the raw resource in androidApp;
  - ADR 0001 lists the new plugin.
- **Fallback (my call):** if the plugin can't work with AGP 9.5, use its manual export into `ui/src/commonMain/composeResources/files/libraries.json` (committed), and record a ruling.
- Commit "Open-source libraries in About".

### Task 7: Docs, emulator, release
- **ADRs:**
  - ADR 0011 "Settings and About": the generated statement, the consent switch, language, the library list, reduce motion and labels;
  - ADR 0004: Mapterhorn sources are all listed;
  - ADR 0010: withdrawing consent and turning a plugin on again;
  - ARCHITECTURE and the ADR index.
- **Emulator** (release build):
  - Settings, the plugin page with consent on and off, Language English → Deutsch → phone's;
  - About and each sub-page;
  - map labels at 2× text;
  - "Remove animations" on: zoom buttons jump;
  - Work offline across a restart;
  - German, dark, 2×, and a TalkBack pass on the plugin page.
- **Code review:** `code-review` at high on the step's range; fixes RED→GREEN.
- **Release:** commit, then `scripts/publish-release.sh v0.1.0-dev.7`, then send the APK.
