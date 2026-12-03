# Architecture

Fernweh is a local-first outdoor app: the phone holds the user's data, everything works offline
once an area is downloaded, and servers are optional connectors. The rule behind the structure:
**the host app owns network, storage, drawing and lifecycle; plugins, map sources, routers and
connectors declare what they need and return data.**

## Modules

Who depends on whom (arrows point to dependencies):

```
:androidApp   → :ui
:ui           → :maps, :plugin-host, :plugins:*, :data, :designsystem, :core
:maps         → :net, :core
:plugin-host  → :net, :plugin-api, :core
:data         → :core
:plugins:*    → :plugin-api, :designsystem, their own engines (e.g. net.ridgelight:core)
```

| Module | Owns |
|---|---|
| `:androidApp` | Activity, recording foreground service, file intents, signing, backup rules |
| `:ui` | Screens, navigation (Navigation 3), view models, `AppGraph` (hand-wired). It talks to the platform through `PlatformFiles` (picker, share sheet, save dialog), `RecorderHost`, `AppLanguages` (per-app language) and the build's library list. Settings and About generate the plugin pages and the privacy statement from the descriptors ([0011](docs/adr/0011-settings-and-about.md)). It lists the shipped plugins and shows first-party plugin panels (`@InternalPluginApi`). |
| `:designsystem` | Theme, fixed data-colour tokens, shared components (sheet, info popups, profile chart) |
| `:maps` | Map facade over maplibre-compose, the resource provider that routes all of MapLibre's requests, tile store, offline areas, styles, attribution, overlay slots |
| `:plugin-host` | Plugin registry, connectors on top of the gateway, consent, DEM service, plugin storage, fault containment |
| `:net` | The gateway: the only code that opens connections (HTTPS, declared hosts, offline switch, User-Agent, per-host limits, network log) |
| `:data` | Room database and `Library`, the only way to read and change trails: import, search, export, "share safely", delete. Also the blob store for originals. |
| `:core` | Domain model, GPX read and write, statistics, time estimates |
| `:plugin-api` | The plugin contract: DTOs, `suspend` and `Flow`, opt-in markers. ABI-checked. |
| `:plugins:*` | Plugins. They may use only `:plugin-api`, `:designsystem` and their own engines. |

## Rules the build enforces
- **Plugin boundary:** `checkPluginBoundary` fails if a plugin module depends on another project or on a network library, or imports networking APIs.
- **Plugin ABI:** `checkKotlinAbi` fails if `:plugin-api`'s public ABI differs from `plugin-api/api/`. Run `updateKotlinAbi` only for deliberate changes.
- **Static analysis:** detekt and Android lint run in `check`.

## Rules by convention (reviewed)
- **commonMain is platform-free:** no `java.*` or `android.*`. Platform code goes behind interfaces, not `expect`/`actual`, except where a library requires it.
- **Volatile libraries stay contained:** maplibre-compose types never leave `:maps`.
- **Strings:** user-visible text is in Compose resources, English and German, with plurals where needed.
- **Accessibility:** data never relies on colour alone, and every drag has a non-drag alternative. The target is WCAG 2.2 AA.
- **Network:** all of it goes through `:net`'s `Gateway`. MapLibre's requests reach it through `:maps`' `MapResources` provider, and plugins reach it through `:plugin-host`'s connectors. Only `:net` depends on Ktor.

## Where things are decided
- `docs/adr/`: architecture decisions.
- `docs/plans/`: milestone plans.
- `docs/research/`: the research behind them, with sources.
