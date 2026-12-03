# M1 step 7: settings and About, design

Status: approved by the user on 2026-12-03 ("go"), from the sketch in the conversation.
Choices the sketch left open are marked **(my call)**.

## Intent
The person using the app can see and change what Fernweh does on their behalf. That covers
four things:
- what leaves the phone, and to whom;
- which plugins run, and whether they may send data (consent can be withdrawn);
- in which language the app speaks;
- whose data the map and the analyses are built from.

About gives the legal and accessibility information a release needs: attribution, licence,
privacy and accessibility.

## Goals
1. **Settings**, in this order:
   - Work offline;
   - Offline maps;
   - Hiking pace;
   - Map turning;
   - Language (new);
   - a "Plugins" heading with one row per plugin (new);
   - About (new).
2. **Work offline** is remembered across restarts. Nothing is requested before the stored value is
   known.
3. **Plugin page**, built from the descriptor:
   - the description;
   - where its contribution shows ("On a trail's page: Sun and shade");
   - for each connector, its purpose and what goes where and when, with a consent switch when a
     data category needs consent;
   - its terrain downloads;
   - its version;
   - if it is turned off, why, and "Turn on again" when it was turned off for failing.
4. **Settings row per plugin:** its contributions, plus "may send to <host>" while consent is
   given **(my call: the provider is named after the connector's host, `api.` stripped)**.
5. **Language:** "Phone's language", English or Deutsch, through Android's per-app language
   (`LocaleManager`, with `localeConfig`), so the phone's settings show the same choice. The row
   exists only on Android 13 and later; older phones follow the phone's language.
6. **About:**
   - "Fernweh <version>";
   - "Free software (GPL-3.0 or later), no warranty", linked to the licence;
   - links to Privacy, Map and data sources, Accessibility, Open-source libraries and the source
     code.
7. **Privacy, generated:**
   - every host the app contacts, what each receives and when: map tiles; terrain, including
     around the trails the plugins analyse; each plugin connector, with its consent state;
   - what every request carries (app name and version, IP address);
   - that Work offline stops all of them;
   - what Android's backup includes.

   A test checks that the statement names exactly the gateway's hosts.
8. **Map and data sources:**
   - OpenStreetMap (ODbL), OpenMapTiles, OpenFreeMap;
   - the Liberty style (MIT, after OSM Liberty, BSD);
   - Natural Earth;
   - Mapterhorn and all its terrain sources (bundled from `attribution.json`);
   - Open-Meteo (CC BY 4.0).

   The map's own (i) was to gain "© Mapterhorn"; maplibre-compose 0.20 doesn't list a runtime
   source's credit, so About carries it (see the ledger ruling).
9. **Accessibility statement:**
   - the target (WCAG 2.2 AA) and how it was last checked;
   - what works and the known gaps;
   - where to report problems (the GitHub issues of the public repository).
10. **Open-source libraries:** a list of every library in the release build with its version and
    licence, generated at build time.
11. **Reduce motion:** with the phone's "Remove animations" on, camera moves jump instead of
    easing. Fitting a trail already jumps.
12. **Map labels:** they follow the phone's text size, scaled in the style (MapLibre #3057).

## Non-goals
- Help pages.
- A log of requests.
- A repository copy of the privacy statement (step 8, with the store texts).
- Filtering Mapterhorn sources by area: `attribution.json` has no coverage areas.
- An in-app language choice on Android 8–12.
- Provider attribution in plugin descriptors (until a second plugin needs it).

## Constraints
- CLAUDE.md:
  - en/de strings, informal "du", units with `&#160;`;
  - WCAG 2.2 AA, never colour alone, 48 dp targets;
  - no `java.*`/`android.*` in commonMain;
  - only `:net` opens connections (links open in the browser, which is not the app);
  - versions at least two weeks old;
  - Gradle plugins only through build-logic.
- No new data leaves the phone. The library list is built offline: no network at build time,
  F-Droid friendly.
- The user's UI rules: no repeated information, numbers over sentences, one fact once per screen.

## Approaches
- **Language:**
  - *A, chosen:* an in-app dialog backed by `LocaleManager` (Android 13+). It is one setting with
    the system, persisted by Android.
  - *B:* open the system's app-language page. That leaves the app, and it has no dialog
    consistent with pace and turning.
  - *C:* our own locale override with `attachBaseContext`. That is a second source of truth, and
    plugins and formats would also need it.
- **Library list:**
  - *A, chosen:* the AboutLibraries Gradle plugin in the app module generates the list at build
    time. The app reads it through the platform, and the UI is our own. It is always current and
    includes transitive libraries.
  - *B:* a hand-kept list. It goes stale and misses transitive libraries.
  - **(my call)** If the plugin fails with AGP 9, fall back to its manual export, committed into
    `ui`'s resources.
- **Reduce motion:**
  - *A, chosen:* read Compose's `MotionDurationScale` from the coroutine context of the camera
    call. On Android it follows "Remove animations". It needs no platform code.
  - *B:* a platform flag. That means more plumbing for the same answer.
- **Consent switch place:** the plugin page only. Privacy shows the state, so there is one place to
  change it. (Approved in the sketch.)

## Design notes for the builder
- **Work offline:**
  - `Settings.workOffline()` and `setWorkOffline()`.
  - `AppGraph.loadMapView()` (run before any map shows) reads it before `mapViewReady`.
  - A collector persists `gateway.offline` changes.
- **Consent:** `Settings.consentFlow(plugin, connector)` observes it.
- **Turning a plugin back on:** `PluginEntry.turnOn()` resets the failures, only from
  `Off(Failing)`.
- **Routes:** `Route.Plugin(id)`, `About`, `Privacy`, `Sources`, `TerrainSources`,
  `Accessibility` and `Libraries`, all registered for saving.
- **Privacy model:** `privacyRecipients(descriptors, granted)` → hosts with what, when and
  consent; Compose renders it. Test: its hosts equal `gateway.hosts`.
- **Labels:** `scaleLabels(styleJson, factor)` in `:maps` multiplies the outputs of `text-size`:
  plain numbers, `interpolate` and `step` outputs, and legacy `stops`. The factor is
  `12.sp.toPx() / 12.dp.toPx()`, Android 14's non-linear font scaling included.
- **Camera:**
  - `MapState.move(update)` jumps (sets `cameraPosition`) when
    `MotionDurationScale.scaleFactor == 0`.
  - `zoomBy`, `northUp` and `moveTo` use it.
- **Terrain sources:** `ui/composeResources/files/mapterhorn-sources.json` holds producer, name,
  licence and website, sorted, with the source URL and fetch date.
- **Version:** AppGraph keeps `appVersion` for About.
