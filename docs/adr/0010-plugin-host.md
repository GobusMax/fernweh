# 0010 Plugin host

Status: accepted (2026-12-02, M1 step 6). Builds on [0002](0002-plugin-api.md).

## Context
Step 6 brings the first plugin, Ridge Light, and with it the host side of the plugin contract:
who runs plugin code and how failures stay contained, how a plugin's requests reach the network
without network code of its own, where terrain comes from, where a plugin keeps its values, and
how the user agrees before data leaves the phone. The module graph (ARCHITECTURE.md) lets
`:plugin-host` depend only on `:net`, `:plugin-api` and `:core`.

## Decision
- **Registry:** `PluginRegistry` holds an explicit list (`shippedPlugins()` in `:ui`). Descriptors are
  read at start (they feed the gateway's rules); plugin code runs only when an analysis is asked for.
  A plugin outside the host's API range is turned off with the reason.
- **Fault containment:** `PluginEntry.analyse` runs the plugin's flow on a worker dispatcher with a
  2-minute limit on the plugin's own time: time in host calls (terrain downloads, connector
  requests) doesn't count, so a slow connection never turns a plugin off. A crash or timeout ends that run with `RunEvent.Failed` (the screen says which
  plugin failed and offers Try again); three failures in a session turn the plugin off, until the user turns it on again (Settings or the trail's section, [0011](0011-settings-and-about.md)). Events sent
  before a crash still arrive (the plugin's flow runs in the host's coroutine, not behind `flowOn`).
  The limit ends with the plugin's result (`AnalysisEvent.Done`): what it does after it (Ridge Light compares start times and days) has no limit and ends when the run is replaced or the trail closed, and a crash after the result is logged, neither shown nor counted (M1 step 7, feedback round 1).
- **Turned off by the user:** the set is read at start, in the background; analyses wait for it, so a plugin the user turned off never runs, even for a trail restored at a cold start.
- **Connectors:** a connector's base URL becomes a gateway `HostRule` whose purpose names the plugin.
  A request names a connector, a path and a query; the host builds the URL. It is sent only if the
  path is plain segments under a declared prefix (no `..`, escapes, query or fragment), the user
  agreed (unless the connector sends nothing about them), and the app is online. Connector requests
  never follow redirects (`Gateway.get(followRedirects = false)`): a prefix check can't cover a
  redirect target.
- **Consent:** stored in settings (`consent.<plugin>.<connector>`, dots in ids escaped), off until granted. It is asked
  when a plugin's own control uses a connector, in a dialog generated from the declaration (purpose
  as title; plugin, data categories and host in the text); "Not now" changes nothing. It is given or
  withdrawn with a switch on the plugin's page in Settings ([0011](0011-settings-and-about.md)).
- **Terrain:** the host plans the tiles for the needs a plugin declared (others are ignored; at most
  400 tiles), by the same rule as Ridge Light's `TilePlanner` (a test compares them tile for tile).
  Tiles come from offline areas first, else through the gateway (never while working offline), and
  are decoded to Terrarium heights (`BitmapFactory` on Android; ImageIO on the JVM, WebP via
  TwelveMonkeys in tests). Downloads are kept in memory for the session (32 MB); a trail made
  available offline keeps its plugins' terrain for good: the corridor gets exactly the tiles this
  planner gives for the trail's profile points (what a run gets as the trail). A tile that doesn't
  decode is not kept in memory, so Try again downloads it anew.
  `TerrainResult.offline` tells the plugin why tiles are missing.
- **Storage:** plugin values live in `plugin_data`, per plugin and per trail (or plugin-wide), and a
  trail's values are deleted with the trail. The host keeps each plugin's plan per trail
  (`PluginPlans`, under the key `host.plan`; keys starting with `host.` are out of the plugin's
  reach): no plan means never analysed (nothing runs or downloads until the user starts
  it); a plan means it runs again when the trail is selected.
- **Texts across the API** are `Text(en, de)` pairs (stages, problems) or strings in the host's
  language (`PluginHost.language`), because the contract is data-only. The host's and a
  first-party panel's own words stay in Compose resources.
- **Drawing:** the host maps colour tokens to `DataColours` (3:1 on the base map, the band's
  track and the dash gaps) and line patterns to dashes. The profile gets a band, the map draws the
  selected trail by class, and the legend shows each class's line sample beside its share; the
  spoken summary is the plugin's sentence, and the profile's spoken cursor names the class.

## Consequences
- In-process plugins can't be sandboxed: the build check (`checkPluginBoundary`), the descriptor
  and the host's checks are the boundary. A hostile in-process plugin could still use reflection;
  third-party plugins wait for an out-of-process transport.
- DTOs are plain data classes; serialization is added with the first transport.
- The analysis of a trail re-downloads its terrain after an app restart unless the trail is
  available offline.
