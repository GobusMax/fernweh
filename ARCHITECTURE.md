# Architecture

Fernweh is a local-first outdoor app: the phone holds the user's data, everything works offline
once an area is downloaded, and servers are optional connectors. The rule behind the structure:
**the host app owns network, storage, drawing and lifecycle; plugins, map sources, routers and
connectors declare what they need and return data.**

## Modules

```
                         :androidApp
                              │
                             :ui ───────────────┐
              ┌───────────┬───┴──────┬──────────┤
            :maps     :plugin-host  :data    :designsystem
              │           │          │           │
              └──── :core ┴──────────┘           │
                          │                       │
                     :plugin-api ◄──── :plugins:* ┘
                                          │
                                 engines (e.g. net.ridgelight:core)
```

| Module | Owns |
|---|---|
| `:androidApp` | Activity, recording foreground service, file intents, signing, backup rules |
| `:ui` | Screens, navigation (Navigation 3), view models |
| `:designsystem` | Theme, fixed data-colour tokens, shared components (sheet, info popups, profile chart) |
| `:maps` | Map facade over maplibre-compose, request interceptor, tile store, offline areas, styles, attribution, overlay slots |
| `:plugin-host` | Plugin registry, network gateway (connectors), consent, DEM service, plugin storage, fault containment |
| `:data` | Room database, repositories, blob store, search, export and delete |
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
- **Network:** all of it goes through `:plugin-host`'s gateway. MapLibre's requests go through `:maps`' interceptor, which asks the same gateway.

## Where things are decided
- `docs/adr/`: architecture decisions.
- `docs/plans/`: milestone plans.
- `docs/research/`: the research behind them, with sources.
