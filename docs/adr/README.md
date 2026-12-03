# Architecture decision records

One file per decision: the context, what was decided, and what follows from it. A decision that
changes is superseded by a new record, not edited away.

| # | Decision |
|---|---|
| [0001](0001-stack.md) | Stack, version policy and the experimental APIs in use |
| [0002](0002-plugin-api.md) | Plugin API: descriptor-first, data-only, host-owned network; deprecation policy |
| [0003](0003-data-model.md) | Data model: local-first, sync-ready, lossless |
| [0004](0004-endpoints-and-terms.md) | External data sources, their terms, and how the app stays independent of them |
| [0005](0005-database.md) | Room 3 on bundled SQLite (spike result) |
| [0006](0006-map-plumbing.md) | Map plumbing: every request through one gateway, our own tile store, OpenGL ES (spike result) |
| [0007](0007-offline-areas.md) | Offline areas: shared tiles with reference counts, limits on what is fetched, trail corridors, user-started downloads |
| [0008](0008-map-screen.md) | Map screen: one sheet with three heights, selection in the route, linked profile, explained numbers, no-connection causes |
| [0009](0009-recording.md) | Recording: the database is the truth, the service follows it; started only on screen; segments across gaps |
| [0010](0010-plugin-host.md) | Plugin host: explicit registry, contained runs, connectors with consent, terrain for plugins, plans per trail |
| [0011](0011-settings-and-about.md) | Settings and About: generated plugin pages and privacy statement, consent you can withdraw, attribution and licences, the app's language, motion and label size on the map |
