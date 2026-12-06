# 0002 Plugin API

Status: accepted (2026-11-26 in outline; 2026-12-02 with the v1 types of M1 step 6). The host side is [0010](0010-plugin-host.md).

## Context
Plugins (Ridge Light first; later avalanche layers, webcams, routers, connectors to trail
databases) must be able to evolve without breaking, and may later run outside the app process.
Long-lived systems (VS Code, IntelliJ, Backstage, wanderer) share one shape:
- a manifest the host can read before running any plugin code;
- extension points owned by the host;
- lazy activation;
- a narrow, data-only contract.

OsmAnd's wide in-process plugin base class is the counter-example: powerful, but such a plugin
can never leave the process. In-process Kotlin cannot be sandboxed either; JEP 486 removed the
Security Manager.

## Decision
- **`:plugin-api` is data-only:**
  - commonMain only, DTOs (plain data classes until the first out-of-process transport makes them serializable), `suspend` and `Flow`;
  - `explicitApi()`;
  - the ABI is recorded in `plugin-api/api/` and checked by `checkKotlinAbi` on every `check`.
- **Descriptor first.** A `PluginDescriptor` is readable without instantiating the plugin. It holds:
  - id, version, `apiLevel`, `[minHostApi, maxHostApi]`;
  - contributions, each with its own capability version (`trailAnalysis.v1`, `mapSource.v1`);
  - connectors and declared data needs.

  The host keeps an explicit registry (no `ServiceLoader`), activates plugins lazily, and turns off plugins whose API range doesn't fit, telling the user why.
- **Plugins return data, the host draws.**
  - A trail analysis returns classed stretches, a legend (text label, colour token, line pattern), summary rows and an accessible summary.
  - The host draws the profile band, the map line and the screen-reader views.
  - A rich `@Composable` panel is allowed only behind `@InternalPluginApi`. That is first-party only and excluded from the ABI.
  - Ridge Light uses this (M1 step 7, feedback round 1): once a trail has a result, it draws its own profile and section on the trail sheet, ported from its companion app, from its engine's state (`RidgeLightPlugin.state`). The host still draws the map line from the `AnalysisResult`, which also stays the channel for the spoken summary. A later version may draw everything from data instead (an app-drawn profile), once a second plugin needs it.
- **The host owns the network.**
  - **Connectors:** plugins declare named connectors, each with:
    - a kind: `PublicApi(baseUrl, pathPrefixes)` or `UserConfigured`;
    - data categories: none, coarse location, precise location, route geometry or credentials;
    - a trigger (user or app) and a purpose.
  - **Requests:** they name a connector plus a relative path, and the host makes the call. It checks the scheme, host, path prefix, redirects, the offline switch and consent.
  - **Generated from the declarations:** the consent prompt, the Settings card and the privacy statement.
  - **Build-time enforcement:** `fernweh.plugin-module` runs `checkPluginBoundary`. Plugin modules may depend only on `:plugin-api`, `:designsystem` and their own engines, and may not depend on or import network libraries (`java.net`, Ktor, OkHttp…).
- **Fault containment:** each plugin gets its own `SupervisorJob` scope with timeouts. Exceptions are attributed to the plugin, which is turned off after repeated failures.

## The v1 types (M1 step 6)
- `PluginDescriptor` with `Text(en, de)` name and description, `Contribution.TrailAnalysis(id, title, version, start)`, `Connector`, `TerrainNeed(zoom, radiusM, tileSize)`.
- `TrailAnalysisV1.analyse(trail: TrailSnapshot, plan, host): Flow<AnalysisEvent>` behind `@ExperimentalTrailAnalysis`; events `Progress(stage, fraction)`, `Done(AnalysisResult)`, `Problem(reason)`.
- `AnalysisResult`: classed stretches in the trail's own distances, legend (label, `DataColour` token, `LinePattern` SOLID/DASHED/DOTTED/DASH_DOT/LONG_DASH/DASH_DOT_DOT), summary rows, accessible summary, inputs. Since 2026-12-06 the host doesn't show `inputs` (they were behind the section title's ⓘ, which the user found irrelevant and had removed); the field stays in v1 for compatibility.
- `DataColour` tokens: SUN, PARTLY_SUN, CLOUDED, SHADE, NIGHT, UNKNOWN. The host maps them to its palette: the companion app's colours by default, darker ones that reach 3:1 with "High-contrast lines". The plugin's `LinePattern` is drawn only with high-contrast lines.
- `PluginHost`: `language`, `storage`, `terrain(needs, around, onProgress)`, `get(connector, path, query)`, `log`.
- `PLUGIN_API_LEVEL` is 1.

## Stability and deprecation policy
- **Extension points:**
  - Each new one carries its own `@RequiresOptIn` marker at error level.
  - It becomes stable once two plugins use it.
  - Interfaces that may gain members use `@SubclassOptInRequired`.
- **API level:** `PLUGIN_API_LEVEL` rises when the contract changes incompatibly.
- **Deprecation:** deprecated API stays as a warning for at least two app releases or six months (whichever is longer), then becomes an error, and is removed with the next API level.
- **ABI dump:** changes to `plugin-api/api/*.api` are reviewed like code. An unexpected diff fails the build.

## Consequences
- **Later transports reuse the same contracts:**
  - Android add-on apps over AIDL (chunked payloads under Binder's 1 MB);
  - JSON-only data plugins;
  - sandboxed WASM (an Extism-style ABI on Endive; F-Droid opt-in; never on iOS).

  Every payload must therefore be splittable.
- **Data-only outputs feed the accessible views and theming for free.** Plugin UI beyond that is a first-party privilege.
