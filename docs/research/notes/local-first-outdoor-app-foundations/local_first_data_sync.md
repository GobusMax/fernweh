# Local-first data, storage & sync for a KMP outdoor/hiking app (2023–2026)

> Scope: local-first principles; sync technologies; connectors to remote trail databases; on-device storage; interchange formats.
> Research date: 2026-11-25. Sources are primary docs or source code where possible. Vendor blogs and forum posts are flagged.
> The strongest primary source for connector design turned out to be **wanderer's own repository** (`open-wanderer/wanderer`, branch `dev`): its Flutter app's sync-state model, its WASM connector-plugin protocol, and its trail-merge/dedup docs.

## 1. What local-first means in practice (vs. offline-first), and lessons from Obsidian, Anytype, Logseq, Excalidraw, Linear and others

### Takeaway
"Local-first" = the device holds the primary, fully writable copy, and servers are optional peers. "Offline-first" = the app survives outages, but the server stays authoritative.

Shipping products mostly avoid general-purpose CRDTs for structured data. They use per-record or per-file last-writer-wins (LWW), version counters, or server-authoritative change logs. CRDTs show up where free-form collaborative content dominates: Anytype, Automerge users, Obsidian's text merge.

For single-user, multi-device data, conflicts are rare and simple rules work well. That was Ink & Switch's own finding, and the Cinapse case study (Q2) confirms it.

### Cited Findings

**Principles and definitions**
- The seven ideals (Ink & Switch, April 2019; published at Onward! 2019, pp. 154–178):
  1. No spinners: the primary copy is on the device.
  2. Not trapped on one device.
  3. The network is optional: sync over LAN or Bluetooth is fine.
  4. Seamless collaboration.
  5. "The Long Now": data outlives the vendor.
  6. Security and privacy by default: servers hold only encrypted data.
  7. Ultimate ownership and control.
  — [Ink & Switch essay](https://www.inkandswitch.com/essay/local-first/)
- The same essay's practical guidance:
  - Treat servers as "cloud peers", not the source of truth.
  - Export to standard formats.
  - Let users back up, duplicate and delete their documents.
  - In its prototypes, conflicts "were rarely a problem" and generic resolution worked well.
  - It warns against putting experimental CRDT libraries in production in place of proven tools.
  — [Ink & Switch essay](https://www.inkandswitch.com/essay/local-first/)
- The essay's verdict on Dropbox/Drive-style file sync: good on desktop thanks to a watched folder, but mobile clients are thin, fetch on demand, and are not offline by default. Concurrent edits produce conflicts that must be merged by hand. — [Ink & Switch essay](https://www.inkandswitch.com/essay/local-first/)
- **"Local, first, forever"** (Tonsky, 24 June 2024) proposes commodity file sync (Dropbox, iCloud, OneDrive, Drive, Syncthing) as a sync layer that outlives the app vendor. Three patterns:
  - (a) One shared state file, merged with a CRDT when the provider creates conflict copies.
  - (b) **One file per device**: each device writes only its own file and reads the others, so the provider never sees a write conflict.
  - (c) Per-device append-only op logs, split into chunks, with each device tracking a read position.
  - Pitfalls: no conflict API (you get duplicate files or silent loss); large files are not delta-synced reliably; no change events, so the app must poll or watch.
  - Verdict: "not real-time, but good enough for casual, eventually consistent syncing".
  — [tonsky.me](https://tonsky.me/blog/crdt-filesync/)
- Offline-first vs. local-first, as framed in vendor and secondary blogs:
  - Offline-first is a UX goal; the server remains the source of truth, and the app is often read-only offline.
  - Local-first is a data architecture with full local read/write; the hard part is reconciling concurrent offline edits.
  - These are vendor framings, and the terms are used loosely.
  — [OpenReplay](https://blog.openreplay.com/local-first-pwa-architecture/); [PowerSync](https://powersync.com/blog/local-first-key-concepts-offline-first-vs-local-first)

**Conferences**
- **Local-First Conf 2025** (Berlin, 26–28 May 2025, ~300 attendees). Themes: CRDT-based sync and conflict resolution, access control, encryption. — [wal.sh](https://wal.sh/events/localfirst-conf-2025)
  - PowerSync's reflections: the "ideals" crowd fits Local-First Conf, while sync-engine vendors fit the companion SyncConf. They highlight Ink & Switch's Keyhive (access control) and Beelay (sync) research. — [PowerSync reflections](https://www.powersync.com/blog/local-first-conf-2025-reflections)
- **Local-First Conf 2026**: Martin Kleppmann's keynote "Local-first in an unstable world" (12 July 2026) argues local-first improves resilience "against things going wrong" and is moving "from a personal nice-to-have to a strategic must-have" given geopolitical tension. Only the abstract was available. — [Kleppmann](https://martin.kleppmann.com/2026/07/12/local-first-conf.html)

**How shipping apps sync**
- **Obsidian Sync** (file-based):
  - Markdown files get a three-way merge with diff-match-patch; the default "Automatically merge" can occasionally duplicate text.
  - Non-Markdown files (e.g. canvases) use **last-modified-wins**.
  - Settings JSON is merged by key.
  - Since 1.9.7 there is a per-device "Create conflict file" option.
  - Users report overwrites and duplicated sections.
  — [Obsidian help](https://obsidian.md/help/sync/troubleshoot); [DeepWiki summary](https://deepwiki.com/obsidianmd/obsidian-help/2.3-synchronization-and-conflict-resolution); [forum](https://forum.obsidian.md/t/robust-sync-conflict-resolution/93544)
- **Anytype (any-sync)**: an open-source protocol for local-first sync built on CRDT-style updates in signed DAGs, verified per device. Sync nodes store and relay **encrypted** data they cannot read. Conflict resolution happens on the device, and users hold the keys. The node types (sync, coordinator, file, consensus) are separate services. The Docker Compose self-host setup is described by its maintainers as suitable "for home usage", not heavy use. — [anyproto/any-sync](https://github.com/anyproto/any-sync); [any-sync-dockercompose](https://www.github.com/anyproto/any-sync-dockercompose); [tech-docs](https://github.com/anyproto/tech-docs). Partly from search snippets of older package pages.
- **Logseq**:
  - The DB version (SQLite-based) syncs through a new "RTC" (real-time collaboration) mechanism. RTC was in alpha and the DB version in beta on the GitHub README.
  - DB beta plus RTC sync opened to monthly backers in July 2026.
  - A forum answer says RTC resolves conflicts automatically, whereas syncing the SQLite file via Git/Dropbox needs manual conflict resolution.
  - RTC will **not** be open source and will be part of paid Logseq Pro. A self-hosted option is "planned".
  - Whether RTC uses CRDTs was not confirmed.
  — [logseq GitHub](https://github.com/logseq/logseq/); [Open Collective update](https://opencollective.com/logseq/updates); [forum](https://discuss.logseq.com/t/will-logseq-sync-be-open-source/31903)
- **Excalidraw** collaboration uses per-element LWW:
  - Each edit increments an element's `version` and sets `versionNonce` to a random integer.
  - On merge, the higher version wins; equal versions with different data are broken deterministically by the lower `versionNonce`.
  - Undo/redo produces new versions.
  — [Excalidraw P2P collaboration blog](https://plus.excalidraw.com/blog/building-excalidraw-p2p-collaboration-feature); [scene schema](https://plus.excalidraw.com/docs/api/scene-content-schema)
- **Linear** (third-party reverse engineering):
  - The client keeps a near-complete copy of the workspace in IndexedDB, used as a real DB.
  - The server is authoritative; a sync server tails the Postgres replication log.
  - Offline transactions are cached and resent on reconnect.
  - "Naive LWW, no CRDT/OT" is an unverified HN claim.
  — [reverse-linear-sync-engine](https://github.com/wzhudev/reverse-linear-sync-engine); [Convex: object sync engines](https://stack.convex.dev/object-sync-engine)

### Inferences
- An outdoor library is mostly **single-author structured records plus large, effectively immutable blobs** (recorded tracks, photos). Excalidraw-style per-record version + nonce, or HLC-based LWW, fits this data. A CRDT does not.
- A practical reading of the ideals for this app:
  - (1–3) SQLite is the source of truth, and every feature works offline, including editing items already synced to a server.
  - (5)/(7) An open, documented library export plus open file formats.
  - (2) Device sync is an add-on: file-based first, a service later if ever.
  - (4) Collaboration comes "for free" via wanderer/ActivityPub on the server side.
  - (6) Any future relay should store only encrypted data, Anytype-style.
- Logseq shows that "sync the SQLite file through Dropbox/Git" leads to manual conflicts. Do **not** offer raw DB-file sync. Sync logical changes or per-entity files instead.

### Gaps
- **Things** (Things Cloud) internals: no source retrieved.
- Talk-by-talk content of Local-First Conf 2024–2026 (videos only). Archive: https://buttondown.com/local-first/archive/
- Ink & Switch Keyhive/Beelay details were not read.

## 2. Sync technologies (CRDTs, sync engines, KMP options, simpler alternatives) and their fit for geodata and large tracks

### Takeaway
CRDT engines matured: Automerge 3 cut memory use more than 10×, and Loro reached 1.0. But **Kotlin/KMP bindings are thin or absent**: automerge-java is 0.0.x, and Loro has no Kotlin binding listed. Server sync engines (ElectricSQL, Zero, PowerSync) all assume a central Postgres-class backend you operate. **PowerSync is the only mature KMP SDK**: stable since 1.0, runs over Room/SQLDelight, and has a local-only mode.

The SQLite session extension can produce changesets, but it is **not compiled into AndroidX's bundled SQLite**.

For a small team, the pragmatic path is a self-maintained "LWW per record + outbox/change log" over SQLite, plus file-based device sync. Keep PowerSync as a later option.

### Cited Findings

**CRDT libraries**
- **Automerge 3.0**:
  - Memory use is cut "by over 10x": Moby Dick takes 700 MB in Automerge 2 and 1.3 MB in Automerge 3, because the compressed format is now used at runtime.
  - Same file format as v2.
  - API mostly compatible; the old Text API was removed.
  — [Automerge 3 blog](https://automerge.org/blog/automerge-3/); [migration guide](https://automerge.org/docs/guides/migrating-from-automerge-2-to-automerge-3/)
- **automerge-java** wraps the Rust core. Its Android-compatible artifact `org.automerge:automerge` is pinned at 0.0.6/0.0.7 in the README. No KMP/iOS-from-Kotlin binding was found. — [automerge-java](https://github.com/automerge/automerge-java)
- **Loro**:
  - 1.0 shipped 21 Oct 2024.
  - Rust, JS/WASM and Swift are supported; Swift (built with UniFFI) is "experimental".
  - loro-ffi lists Swift, Python, React Native, C# and Go bindings. **No Kotlin.**
  — [Loro v1.0](https://www.loro.dev/changelog/v1.0.0-beta); [loro-swift](https://github.com/loro-dev/loro-swift); [loro-ffi](https://docs.rs/crate/loro-ffi/latest/source/README.md)

**Server sync engines**
- **ElectricSQL 1.0**:
  - GA on 17 Mar 2025, after a 2024 rewrite.
  - A **read-path** Postgres sync engine over HTTP; writes go through your own API.
  - No breaking changes in minor or patch releases.
  - 1.4.x by March 2026.
  — [Electric 1.0](https://electric-sql.com/blog/2025/03/17/electricsql-1.0-released); [hex.pm](https://www.hex.pm/packages/electric/1.0.19)
- **PowerSync KMP SDK**:
  - Stable since 1.0.0; the docs show 1.12+.
  - Targets: Android, JVM and Apple (iOS, macOS, tvOS, watchOS). Web is experimental.
  - Writes are queued locally and pushed via your `uploadData` connector to your backend.
  - Supports **local-only tables** and works **without `connect()`** (local-only mode).
  - Works with **SQLDelight and Room**.
  — [PowerSync KMP docs](https://docs.powersync.com/client-sdk-references/kotlin-multiplatform); [1.0 announcement](https://releases.powersync.com/announcements/powersync-kotlin-multiplatform-sdk-v1-0-0)
- **Rocicorp Zero** 1.0 (stable) shipped around June 2026 and is web-focused. Replicache is in maintenance mode, open-sourced and free. — [InfoQ](https://infoq.com/news/2026/06/zero-version-1); [replicache.dev](https://replicache.dev/)
- **Triplit** was acquired by Supabase (PitchBook dates the deal 8 Oct 2025). Supabase says it will not integrate Triplit directly and the founder will open-source more of the code. — [Supabase](https://supabase.com/blog/triplit-joins-supabase); [PitchBook](https://pitchbook.com/profiles/company/463303-99)
- **cr-sqlite**: no authoritative status. The only signal is a third-party "Healthy" label from May 2026. — [RepoPilot](https://repopilot.app/r/vlcn-io/cr-sqlite)

**Simpler building blocks**
- **SQLite session extension**:
  - Records INSERT/UPDATE/DELETE into **changesets**: an UPDATE stores the PK plus old and new values of changed columns. **Patchsets** are smaller but detect fewer conflicts.
  - Changes within a session are coalesced, and changesets can be concatenated or inverted.
  - Requires tables with a declared PRIMARY KEY; virtual tables (FTS, R*Tree) are not captured.
  - On apply, a conflict handler is called for DATA / NOTFOUND / CONFLICT / CONSTRAINT / FOREIGN_KEY cases; the default without a handler is abort.
  - **Disabled by default**: needs `-DSQLITE_ENABLE_SESSION -DSQLITE_ENABLE_PREUPDATE_HOOK`.
  — [SQLite sessions](https://www.sqlite.org/sessionintro.html)
- **AndroidX `sqlite-bundled` build flags** (androidx-main):
  - Included: FTS3/4/5, RTREE, JSON1, MATH_FUNCTIONS, STAT4, SECURE_DELETE, etc.
  - **Not** set: SESSION, PREUPDATE_HOOK, GEOPOLY.
  — [sqlite-bundled build.gradle](https://android.googlesource.com/platform/frameworks/support/+/refs/heads/androidx-main/sqlite/sqlite-bundled/build.gradle)
- **CRDT growth risk.** Cinapse (2 Oct 2025) hit the 4 GB WASM ceiling as Automerge document history grew. Its data was mostly structured fields edited by distinct roles. It moved to PowerSync (server-authoritative) with last-change-wins: 89% fewer support tickets and hosting costs down 66%. Lesson: "choose sync technology based on your data shape". — [PowerSync blog (Cinapse)](https://www.powersync.com/blog/why-cinapse-moved-away-from-crdts-for-sync)
- **File-based sync**: the one-file-per-device and chunked-op-log patterns avoid provider conflicts entirely. — [tonsky.me](https://tonsky.me/blog/crdt-filesync/)

### Inferences

**Fit for geodata**
- A recorded track (thousands of points) is written once. Later "edits" (trim, split, join, smoothing) are best modelled as producing a *new immutable point blob*, identified by its content hash. A CRDT list of points would keep per-element history for nothing: the Cinapse failure mode.
- Planned routes (anchors plus routed legs) are small. Whole-route LWW is fine. Legs are derived and can be recomputed, so they are not synced.
- Metadata (name, description, tags, difficulty) works with per-record LWW, or per-field LWW if needed.
- Collection membership works best as a join table with tombstones (add-wins).

**Recommended architecture for a small KMP team**
1. Make the schema sync-ready from day 1:
   - client-generated UUIDv7/ULID ids
   - `rev` (incremented on every edit) plus an HLC timestamp `updated_at`
   - `deleted_at` tombstones
   - an **outbox** table written in the same transaction as each change
   - All are cheap, and they serve connectors *and* device sync later.
2. Hand-written outbox vs. the session extension: the session extension would need a custom SQLite build (the bundled one lacks it), doesn't track FTS/R*Tree virtual tables, and isn't portable to iOS without the same custom build. A hand-written outbox is simpler.
3. Device sync v1 = full library export/backup to a user-chosen folder (Android SAF; Syncthing/Nextcloud/Drive users just point it at a synced folder).
4. Device sync v2 = Tonsky-style **per-device change-log files** plus content-addressed blobs (`blobs/sha256/…`) in that folder. Apply them with LWW (version, then HLC, then a device-id tiebreak, Excalidraw-style). No server.
5. A hosted sync service is optional and much later. PowerSync is the only realistic KMP drop-in (it sits on Room/SQLDelight), but it needs Postgres/Mongo/MySQL plus the PowerSync service.

**What to avoid**
- No CRDT library now: KMP bindings are immature, and the data shape doesn't need one. Revisit only for collaborative rich text.

### Gaps
- Yjs/y-crdt Kotlin bindings were not researched.
- PowerSync's backend list, Open Edition licence and default conflict semantics were not confirmed on the page fetched. The Cinapse post implies app-defined LWW.
- No benchmark was found for CRDTs over large coordinate arrays.
- cr-sqlite's maintenance status is unknown.
- iOS: whether Apple's system SQLite (via `NativeSQLiteDriver`) has R*Tree/FTS5 was not checked. Using `BundledSQLiteDriver` on both platforms sidesteps this.

## 3. Connectors to remote databases (entity mapping, two-way sync vs. import/export, conflict UX, deduplication) and how OsmAnd, Organic Maps, Locus, Gaia and wanderer do it

### Takeaway
All surveyed outdoor apps use **coarse, per-item sync with explicit local-vs-cloud choices**, or silent overwrite. None merges fields.

wanderer's source code provides a ready-made model for this app's connectors:
- A persisted **sync-state enum** for locally captured trails: `synced, pending, uploading, failed, draft`.
- Bounded retry with backoff.
- A **connector plugin protocol** with a two-step list/detail import, deduplication on `source.provider` + `source.externalId`, and persistent provider cursors kept separate from transient page cursors.
- **Geometry-based duplicate merging.**

Recommended mapping for this app: local entity + per-connector link record (remote id, remote updated/hash, state) + an explicit conflict choice ("keep mine / take theirs / keep both").

### Cited Findings

**wanderer**
- **REST API**:
  - Base `/api/v1`. Cookie auth via POST `/auth/login` with `username`/`password`. API tokens exist and are also used by the bulk-upload folder.
  - The API "largely follows the CRUD conventions implemented by the PocketBase backend".
  - `PUT /trail/upload` with `Content-Type: application/gpx+xml` creates a trail from a GPX body; the other fields are then set through update.
  - The OpenAPI spec is generated at build time (`web/static/docs/api/wanderer.openapi.json`) and served at `/docs/api/index.html` on each instance.
  — [API docs](https://wanderer.to/develop/api); [sync-openapi.js](https://github.com/open-wanderer/wanderer/blob/dev/docs/scripts/sync-openapi.js)
- **Native app** (beta; Flutter with ObjectBox per the source):
  - The Library lists trails recorded, imported or planned on the device but "not yet uploaded".
  - UI states: "Waiting to upload" (instance unreachable), "Uploading…", "Upload failed · Tap to retry". Upload is automatic when reachable; there is no manual offline mode.
  - **Editing or deleting existing instance trails requires a connection.** So do comments, summit logs, lists, search, route planning (server-side) and importing non-GPX formats.
  - "Download" caches a trail's route, waypoints, photos and turn-by-turn directions, and checks offline map coverage.
  — [offline use](https://wanderer.to/app/offline-use)
- **Sync-state model** in the app source:
  - `enum TrailSyncState { synced, pending, uploading, failed, draft }`, persisted by enum index.
  - The comments say the order is "load-bearing" and "append-only", because existing rows default to index 0 (`synced`).
  - `draft` = "durably stored on this device, deliberately never uploaded automatically". It becomes `pending` only through explicit user action.
  - All non-synced states (drafts included) gate sign-out warnings, deletes and orphan-photo sweeps.
  - The displayed state comes from one resolver function, so the chip and detail views can't disagree. An in-flight set overrides the persisted state.
  — [trail_sync_state.dart](https://github.com/open-wanderer/wanderer/blob/dev/app/lib/models/trail_sync_state.dart)
- **Retry policy**:
  - `kMaxSyncAttempts = 4`; backoff of 30 s, 2 min, then 10 min (clamped); after the last attempt the trail is parked as `failed`.
  - Deliberately no transient-vs-permanent error taxonomy: misreading a 401 during token refresh as permanent would "park a perfectly good trail".
  — [sync_backoff.dart](https://github.com/open-wanderer/wanderer/blob/dev/app/lib/util/local/sync_backoff.dart)
- **Connector plugin system** (server-side, WASM; first-party Strava, komoot and Hammerhead plugins):
  - Capabilities: `list_routes.v1` / `get_route_detail.v1` (planned routes), `list_activities.v1` / `get_activity_detail.v1` (completed activities), `prepare_trail_send.v1` (export to a provider).
  - Import is two-step: list returns lightweight items `{source: {provider, externalId, url}, kind}`. The host **deduplicates on `source.provider` + `source.externalId`** and fetches detail only for new items.
  - `plugin_instances` stores per user: `enabled, auth (encrypted), config, state, status, last_error, last_sync_at, retry_not_before`.
  - `state` holds only **persistent provider cursors**, valid across runs (sync tokens, delta cursors). Batch cursors like `page` are discarded.
  - Network access goes through manifest-declared connectors (fixed base URL plus allowed path prefixes), with host-injected auth.
  - An optional auto-merge runs after import.
  — [plugin-system.md](https://github.com/open-wanderer/wanderer/blob/dev/docs/src/content/docs/develop/plugin-system.md)
- **Duplicate handling ("Merge trails")**:
  - Merging turns the source trail into a **summit log** on the target trail. Photos, comments, tags and likes can optionally move too, and plugin external references move to the target "so future imports can still recognize already-linked trails".
  - "Merge with similar trail" finds strong **geometric matches with the same forward direction**; out-and-back reversals don't count.
  - Target choice prefers existing summit logs, external references, content richness, geometric centrality, and age as a fallback.
  - Batch review lives under "Settings → Repeated trails / duplicates".
  - Plugins auto-merge only when there is exactly one clear candidate. Merges are transactional.
  — [merge-trails.md](https://github.com/open-wanderer/wanderer/blob/dev/docs/src/content/docs/use/merge-trails.md)
- **Import/export**:
  - Export of selected or all trails as a ZIP in GPX **or** GeoJSON, optionally with photos and the summit book.
  - Bulk import via a watched server folder (`UPLOAD_FOLDER/<api-token>/…`) that accepts .gpx, .fit and .kml.
  — [import-export.md](https://github.com/open-wanderer/wanderer/blob/dev/docs/src/content/docs/use/import-export.md)
- **Federation**:
  - A trail is an ActivityPub `Note` with a GPX `Document` attachment (`mediaType: "application/xml+gpx"`), a `Place` location, metrics as `tag` name/content strings (e.g. `"8902.000000m"`), and `startTime`.
  - Waypoints, comments and summit logs are fetched on demand from the origin.
  - Activities: Create/Update/Follow/Accept/Undo/Like (Delete and Announce also exist in source).
  — [federation docs](https://wanderer.to/develop/federation); [db/federation source](https://github.com/open-wanderer/wanderer/tree/dev/db/federation)

**OsmAnd Cloud**
- Login by email plus verification code. Pro syncs tracks; the free "Start" plan covers Favorites, settings and OSM edits (5 MB).
- Maps are **not uploaded**, only a record of which maps exist.
- The sync screen shows counts of "Local changes", "Cloud changes" and "Conflicts". "Sync now" does not resolve conflicts.
- A conflict is defined as "the local and cloud versions of a file differ". The user chooses **"Upload Local Version"** or **"Download Cloud Version"** after seeing both versions' modified and upload times.
- Version history (deletable); 30-day Trash with restore; Android auto-backup about hourly.
— [OsmAnd Cloud](https://docs.osmand.net/docs/user/personal/osmand-cloud)

**Organic Maps**
- iCloud backup and sync of all bookmarks and tracks (June 2024, initially experimental). The mechanism and conflict rules are undocumented.
- One-file **KMZ** export of everything (since March 2024).
- Imports KML/KMZ/GPX/GeoJSON. No Google Drive sync.
— [iCloud news](https://organicmaps.app/news/2024-06-06/organic-maps-now-with-icloud-backup-and-sync); [March 2024 news](https://organicmaps.app/news/2024-03-11/); [import FAQ](https://organicmaps.app/faq/bookmarks/how-to-import/)

**Locus Map** (Premium Gold)
- Syncs tracks, routes and points. The first sync should be from the device with the most complete data; after that, changes sync immediately.
- **"Compute sync plan"** runs a dry-run simulation; **"Full download"** wipes local data and pulls the cloud copy.
- Media were not synced and selective sync was "planned" (circa 2023).
- Synced data is editable in the web planner.
— [Locus sync manual](https://docs.locusmap.app/doku.php/manual:user_guide:sync)

**Gaia GPS**
- Hub-and-spoke via gaiagps.com; device-to-device sync is "not possible".
- "Sync to Mobile" lets users choose per item what lives on the phone.
- Help docs warn that a phone sync can **overwrite website edits**. Users see "Sync Incomplete" states.
— [switch device](https://help.gaiagps.com/hc/en-us/articles/360035406714-Switch-Gaia-GPS-to-a-new-device); [Sync to Mobile](https://help.gaiagps.com/hc/en-us/articles/27974405865111)

**OSM GPS traces** (a possible upload target)
- Upload via `api/0.6/gpx/create` with a `visibility` field.
- The four visibility levels:
  - identifiable: linked to the user, timestamps exposed
  - public: listed, no timestamps via API
  - trackable: unlisted, timestamps, anonymous
  - private: unlisted, untimestamped
- A 2026 change (openstreetmap-website PR #7146) **sunsets public and private**: new traces may only be trackable or identifiable, other values are rejected. Deployment status was not confirmed.
— [OSM wiki: visibility](https://wiki.openstreetmap.org/wiki/Visibility_of_GPS_traces); [OSM community](https://community.openstreetmap.org/t/changes-coming-to-gps-trace-uploads/145728); [rails-dev PR #7146](https://lists.openstreetmap.org/pipermail/rails-dev/2026-June/050751.html)

**Duplicate-detection heuristics elsewhere** (community sources, anecdotal)
- A Strava support reply (quoted secondhand) says Strava blocks duplicates only when the file's **first start-date matches to the second**. Different devices often slip through. — [TrainerRoad forum](https://www.trainerroad.com/forum/t/strava-dupe-checking-failing-lately/90725)
- intervals.icu treats activities as duplicates if they **start within 1 minute and distance and elapsed time are within 1%**. — [intervals.icu forum](https://forum.intervals.icu/t/garmin-connect-strava-duplicate-handling/2325)

### Inferences

**Link table and states.** Keep local entities connector-agnostic and add a link table:

```
remote_link(local_id, entity_type, connector_id, account_id,
            remote_id, remote_url, remote_updated, remote_hash,
            local_rev_at_sync, local_hash_at_sync, last_synced_at,
            state, attempts, retry_not_before, last_error)
```

- `state` ∈ {`draft`, `pending`, `uploading`, `synced`, `failed`, `local_changed`, `remote_changed`, `conflict`, `remote_deleted`}.
- Copy wanderer's lessons: persist enums by stable name rather than ordinal (or treat them as append-only); route every display through one resolver; cap retries with clamped backoff; protect every unsynced state on sign-out and delete.
- `draft` = local only, never auto-uploaded. This matches the local-first stance and wanderer's own semantics.

**Two-way sync with wanderer.** It is an owned instance with PocketBase CRUD, so full two-way sync of trails, metadata, waypoints and photos is feasible.
- Create via `PUT /trail/upload`, then update.
- Detect remote change by comparing PocketBase `updated` (background knowledge: every PocketBase record has `created`/`updated`; verify in the OpenAPI spec) against `remote_updated`. Detect local change by `rev`/hash.
- Rules: both changed → `conflict`; one side changed → push or pull.
- **Unlike wanderer's own app, allow offline edits of synced trails** and queue them. This is a concrete local-first advantage.

**One-way import connectors.** OSM traces, Strava, komoot and GPX databases are import-only: keep `origin(provider, externalId, url, imported_at, original_file_hash)`. Mirror wanderer's plugin protocol:
- list (cheap IDs + cursor) → dedupe on (provider, externalId) → fetch detail only for new items
- persist only durable cursors
- per-connector `status/last_error/last_sync_at/retry_not_before`
- Aligning field names with wanderer's (`source.provider`, `source.externalId`) eases a later "push to wanderer" that keeps external references, so wanderer's plugins won't re-import the same activity.

**Conflict UX.**
- Per-item choice in OsmAnd style ("Keep this device's version / Use server version"), plus **"Keep both"**, which forks a new local trail.
- Show both versions' modified times, distance, point count and a mini-map.
- Never silently overwrite (Gaia's warning shows why).
- Offer a Locus-style dry-run "sync plan" before the first sync of a large library.

**Dedup ladder** (inference, combining the sources above):
1. Exact: SHA-256 of the original file bytes.
2. Same origin: (provider, externalId).
3. Semantic: hash of normalised points (lat/lon rounded to about 1e-5°, time in seconds).
4. Fuzzy (suggest, don't auto-merge): start within ±60 s and distance/duration within 1–2% (the intervals.icu rule); for untimed planned routes, a geometric match with the same direction (wanderer's rule).
5. Resolution: wanderer-style "merge as repeat outing" on a canonical trail, not deletion.

### Gaps
- The full wanderer OpenAPI spec (PocketBase filter syntax, pagination, `updated` exposure, token header name) is generated at build time and not committed. Check `/docs/api/index.html` on a live instance.
- How the wanderer app pulls remote changes into its local ObjectBox store was not examined; only the upload path was.
- Organic Maps iCloud internals and Locus conflict policy are undocumented.
- Komoot/Strava export APIs and their terms were not researched (wanderer's plugins are the best reference: `plugins/komoot`, `plugins/strava`).

## 4. On-device data model and storage (SQLite schema for tracks, spatial index, Room KMP vs SQLDelight, FTS, photos, backup and portability)

### Takeaway
Use SQLite through **AndroidX `BundledSQLiteDriver`** on all platforms; it ships FTS5, R*Tree and JSON1. Both options are viable:
- **Room 3** (`androidx.room3`, KMP-first): 3.0.0 stable around July 2026, with `@Fts5`.
- **SQLDelight 2.x**: SQL-first, longer KMP track record.

Store track metadata in rows, points as compact immutable blobs (optionally chunked), and per-track or per-chunk bounding boxes in an R*Tree. Keep the original files and photos as content-addressed files outside the DB.

### Cited Findings

**Room 3**
- First alpha March 2026. New package `androidx.room3:room3-runtime`. KMP-focused, adding JS/Wasm to Android/iOS/JVM. Kotlin codegen and KSP only. DAOs are `suspend` unless they return Flow. SupportSQLite only via the `room3-sqlite-wrapper` artifact. — [Android Developers Blog](https://android-developers.googleblog.com/2026/03/room-30-modernizing-room.html)
- The release notes list **FTS5 support via an `@Fts5` annotation** in 3.0; the Italian notes page dates 3.0.0 to 1 July 2026. Later releases up to 3.0.3 (9 Sep 2026, per a search snippet). — [Room3 release notes](https://developer.android.com/jetpack/androidx/releases/room3)
- The `Fts5` reference says availability depends on the driver; on Android, `BundledSQLiteDriver` supports FTS5. A Slack thread shows "no such module: FTS5" with the framework driver. — [Fts5 reference](https://developer.android.com/reference/androidx/room3/Fts5); [kotlinlang Slack](https://slack-chats.kotlinlang.org/t/34195444/room-3-with-fts5)
- Room KMP setup docs:
  - Versions: `room3 = "3.1.0-alpha04"`, `androidx.sqlite:sqlite-bundled` 2.7.1.
  - **`BundledSQLiteDriver` recommended** for consistent SQLite across platforms; alternatives are `AndroidSQLiteDriver` and `NativeSQLiteDriver`.
  - Migrations take a `SQLiteConnection`; raw queries use `RoomRawQuery`; transactions use `useWriterConnection { it.immediateTransaction {} }`.
  - Not available in KMP: pre-packaged DB (`createFromAsset`/`File`), multi-instance invalidation, auto-close, query callback.
  — [Room for KMP](https://developer.android.com/kotlin/multiplatform/room)
- Room 2.7.0 was reportedly the first stable Room with KMP (forum answer). — [kotlinlang Slack](https://slack-chats.kotlinlang.org/t/23185342/hi-in-kmp-context-is-room-now-considered-stable-enough-for-p?t=v2)

**SQLDelight**
- 2.1.0 (16 May 2025): wasmJs web-worker driver, a native-driver readonly fix. Native driver 2.2.1 on Maven (14 Nov 2025). — [SQLDelight releases](https://www.github.com/cashapp/sqldelight/releases); [Maven](https://mvnrepository.com/artifact/app.cash.sqldelight/native-driver-iosx64)
- One community poster reports SQLDelight beating Room on iOS in most benchmarks (anecdotal). — [kotlinlang Slack](https://slack-chats.kotlinlang.org/t/23185342/hi-in-kmp-context-is-room-now-considered-stable-enough-for-p?t=v2)

**SQLite and spatial building blocks**
- The bundled SQLite compiles in **FTS3/4/5, RTREE, JSON1, MATH_FUNCTIONS, STAT4, SECURE_DELETE**, with `DEFAULT_WAL_SYNCHRONOUS=1` and `TEMP_STORE=3`. There is **no** SESSION or GEOPOLY. — [sqlite-bundled build.gradle](https://android.googlesource.com/platform/frameworks/support/+/refs/heads/androidx-main/sqlite/sqlite-bundled/build.gradle)
- **PowerSync** runs underneath Room or SQLDelight, which keeps a later sync-engine option open either way. — [PowerSync KMP docs](https://docs.powersync.com/client-sdk-references/kotlin-multiplatform)
- **SQLite R*Tree**:
  - Stores only an integer id and a bounding box; join other data by id.
  - Bounds are **32-bit floats**. Overlap queries "never miss" an entry; contained-within queries may drop edge entries, so expand the box.
  - Maximum 5 dimensions; enabled depending on the build (it is in the bundled driver).
  — [SQLite R*Tree](https://sqlite.org/rtree.html)
- The `tracematch` Rust crate indexes **per-activity bounding boxes** in an R-tree, not individual points. — [tracematch source](https://docs.rs/crate/tracematch/0.0.3/source/src/engine/spatial_index.rs)
- **GeoPackage** (OGC, current 1.4): conventions for vector features, tile matrix sets of imagery or raster maps, and extensions inside a single platform-independent SQLite file, readable and updatable "natively, without format conversion". Community extensions include vector tiles. — [OGC GeoPackage](https://www.ogc.org/standard/geopackage/); [1.4 spec](https://docs.ogc.org/is/12-128r19/12-128r19.html); [extensions](https://www.geopackage.org/extensions.html)
- No authoritative mobile benchmark of row-per-point vs. blob storage was found; only server-side trajectory research. — [MIT TrajStore](https://dspace.mit.edu/bitstream/handle/1721.1/62803/Madden_Trajstore%20an.pdf)

### Inferences

**Schema sketch** (common columns on every syncable table: `id TEXT PK` (UUIDv7), `rev`, `updated_at` (HLC), `deleted_at`)

| Table | Contents |
|---|---|
| `track` | name, description, activity, start/end time, distance, ascent, descent, min/max ele, point_count, bbox, `points_hash`, `source_file_hash`, `origin_json` |
| `track_points` | (`points_hash` PK, `codec_version`, `data` BLOB), immutable and shared by content hash. Columnar encoding: lat/lon as int32 × 1e-7° with delta + zigzag varint; elevation in dm; time as ms deltas; optional sensor channels (hr, cad, temp, power) from Garmin TPX/FIT. Google-style polyline encoding drops time and sensors, so use it only for previews. Store a simplified preview polyline per track for list and map rendering. |
| `track_rtree` | `USING rtree(id, minLat, maxLat, minLon, maxLon)` on the track's integer rowid. Add per-chunk boxes (e.g. every 256–1024 points) for "near me" and viewport queries on long tracks. |
| `route`, `route_leg` | `route(…, anchors_json, routing_profile)`. `route_leg(route_id, idx, points BLOB, engine, computed_at)`: derived, not synced. |
| `waypoint` | (lat, lon, ele, name, desc, sym, track_id/route_id NULL) |
| `collection`, `collection_item` | `collection_item(collection_id, item_type, item_id, position, deleted_at)` |
| `photo` | (file_hash, mime, w, h, taken_at, lat, lon, track_id NULL). Bytes live in app storage at `blobs/sha256/<hash>`, which dedupes and is file-sync friendly. |
| `plugin_data` | (plugin_id, entity_type, entity_id, key, value, schema_version, updated_at, `syncable` flag). Analysis caches are not synced; per-trail settings are. |
| `fts_trail` | `USING fts5(name, description, tags, place_names, content='…')` for search, via Room `@Fts5` or SQLDelight `.sq`. |
| `outbox`, `remote_link` | see Q2/Q3 |
| `original_file` | (hash, mime, size, path): the untouched imported GPX/FIT/KML, for lossless round-trip and re-parse. |

**Room 3 vs. SQLDelight.** Pick SQLDelight if the team wants plain SQL for virtual tables, spatial queries and migrations (`.sq`/`.sqm`). Pick Room 3 for annotation DAOs, auto-migration validation and Google backing; Room 3 now covers FTS5 but is newly stable (2026). Both run on the bundled driver and under PowerSync.

**Backup and portability**
- (a) An exact backup: a consistent copy of the SQLite DB (via `VACUUM INTO`, background knowledge) plus the blobs folder.
- (b) An open **library export** ZIP:
  - one GPX per track/route, with extensions preserved
  - `library.json` (collections, waypoints, metadata, origins, connector links, plugin data)
  - photos
  - optional GeoJSON
- This mirrors wanderer's GPX/GeoJSON ZIP export and Organic Maps' one-file KMZ backup.

**GeoPackage** is a good *interchange or offline-layer* format (QGIS-readable). It is not a good primary app schema, since its required metadata tables add weight. Consider exporting the library as GeoPackage for GIS users.

### Gaps
- No measured blob-vs-rows comparison on mobile. Benchmark with representative tracks (10k–100k points).
- SpatiaLite on KMP was not researched. The bundled R*Tree plus Kotlin geometry code likely suffices.
- Exact Room 3.0.0 date: Italian release-notes page via search snippet; not cross-checked.

## 5. Interchange formats (GPX 1.1 and extensions, GeoJSON, FIT, KML/KMZ, TCX, GeoPackage), round-tripping unknown extensions, ActivityPub and emerging route-sharing standards

### Takeaway
GPX 1.1 remains the lingua franca. Its XSD allows `<extensions>` with any foreign-namespace content (`##other`, `processContents="lax"`) at gpx, metadata, wpt/rtept/trkpt, rte, trk and trkseg level, so an app can preserve unknown extensions losslessly.

The extensions that matter:
- Garmin TrackPointExtension v2: sensors, speed, course.
- OsmAnd's `osmand:` namespace: color, width, activity, icons.
- `gpx_style`: line color, opacity, width (used by gpx.studio).

Other formats:
- GeoJSON (RFC 7946) has no standard per-point time and only WGS84 lon/lat/alt.
- KML `gx:Track` carries time as parallel arrays.
- FIT is binary, under Garmin's proprietary (royalty-free) FIT Protocol License.

There is **no FEP or open standard** for route sharing. wanderer's ActivityPub `Note` + GPX attachment is the de facto pattern. TrailFed is an emerging but different (places, not routes) protocol.

### Cited Findings

**GPX 1.1**
- `gpxType` = "a metadata header, followed by waypoints, routes, and tracks. You can add your own elements to the extensions section". `creator` is required.
- `extensionsType` is `xsd:any namespace="##other" processContents="lax"`.
- `extensions` is allowed in gpxType, metadataType, wptType (also used for rtept/trkpt), rteType, trkType and trksegType.
— [GPX 1.1 XSD](https://www.topografix.com/GPX/1/1/gpx.xsd)

**Common GPX extensions**
- **Garmin TrackPointExtension v2**:
  - Namespace `http://www.garmin.com/xmlschemas/TrackPointExtension/v2`.
  - Elements: `atemp`, `wtemp`, `depth`, `hr`, `cad`, `speed`, `course`, `bearing`.
  - v1 lacks speed and course. A heart rate of 0 is invalid.
  — [Garmin XSD](https://www8.garmin.com/xmlschemas/TrackPointExtensionv2.xsd). Units (secondary source): speed m/s, hr bpm, cad rpm, course/bearing degrees true. — [logiqx](https://logiqx.github.io/gps-wizard/gpx)
- **OsmAnd GPX**:
  - The `osmand:` namespace must be declared; a missing declaration broke OSM uploads.
  - Track `color` (#RRGGBB/#AARRGGBB), `width` ("thin"/"medium"/"bold" or 1–24), arrows.
  - `<osmand:activity>` under metadata extensions (values from `activities.json`, Android 5.0+).
  - Waypoint `osmand:color/icon/background` (circle, square, octagon).
  - Route attributes for calculated routes.
  — [OsmAnd GPX](https://docs.osmand.net/docs/technical/osmand-file-formats/osmand-gpx); [OSM help](https://help.openstreetmap.org/questions/78790/gpx-import-failure-of-files-generated-by-osmand)
- **gpx_style** (topografix `gpx_style/0/2`): `<gpx_style:line>` with `color`, `opacity`, `width`, read and written by gpx.studio's code. JOSM's drawing extension uses #RRGGBB(AA) colors and opacity 0–1. — [gpx.studio commit (fork)](https://code.stevenpolley.net/steven/gpx.studio/commit/bae0a3f93baea420a4ea037beb484caff583756f); [JOSM XSD](https://josm.openstreetmap.de/svn/trunk/resources/data/gpx-drawing-extensions-1.0.xsd)

**Other formats**
- **GeoJSON RFC 7946**:
  - WGS 84 only; the `crs` member was removed (§4, App. B.1).
  - Positions are `[lon, lat, (alt)]`, and implementations "SHOULD NOT extend positions beyond three elements". Time is out of scope (§3.1.1).
  - Mind the cost of excess precision (§11.2).
  - Split geometries at the antimeridian (§3.1.9).
  - Foreign members are allowed with "no normative processing model" (§6.1).
  - bbox is west, south, east, north (§5).
  — [RFC 7946](https://www.rfc-editor.org/rfc/rfc7946)
- **KML `gx:Track`** pairs `<when>` and `<gx:coord>` **by position** (parallel arrays). Parsers differ when counts mismatch: GPSPrune drops all times; fastkml pads. Keep counts equal and in order. — [Google KML time docs](https://developers.google.com/kml/documentation/time); [Google Maps API blog (2010)](https://maps-apis.googleblog.com/2010/07/making-tracks-new-kml-extensions-in.html); [GPSPrune KmlHandler](https://sources.debian.org/src/gpsprune/26.1-1/tim/prune/load/xml/KmlHandler.java)
- **FIT**:
  - Governed by Garmin's **FIT Protocol License**: non-exclusive, royalty-free. Use and modification are allowed while interoperability is maintained. **Redistribution of the SDK source to third parties is restricted**, and the SDK is provided "as is".
  - The Java SDK is on Maven Central (`com.garmin:fit`), with source on GitHub. Whether bundling the JAR in a GPL app is OK was not officially answered.
  — [FIT download/licence](https://developer.garmin.com/fit/download); [FIT Protocol License](https://thisisant.developer.garmin.com/pages/developer/ant/licensing/flexible-and-interoperable-data-transfer-fit-protocol-license/index.html); [Garmin forum](https://forums.garmin.com/developer/fit-sdk/f/discussion/439800/redistribution-of-the-garmin-fit-java-library)
- **GeoPackage**: a single-file SQLite container for features, tiles and extensions (see Q4). — [OGC GeoPackage](https://www.ogc.org/standard/geopackage/)
- **Format support elsewhere**: wanderer bulk-imports .gpx/.fit/.kml and exports GPX or GeoJSON. Organic Maps imports KML/KMZ/GPX/GeoJSON and backs up as KMZ. — [wanderer import/export](https://github.com/open-wanderer/wanderer/blob/dev/docs/src/content/docs/use/import-export.md); [Organic Maps FAQ](https://organicmaps.app/faq/bookmarks/how-to-import/)

**ActivityPub and route-sharing standards**
- **wanderer's trail object** is the only deployed trail object in the fediverse: a `Note` with the GPX as a `Document` attachment (`application/xml+gpx`; note that the REST upload uses `application/gpx+xml`), a `Place`, string metric `tag`s with an "m" suffix, and `startTime`. — [wanderer federation](https://wanderer.to/develop/federation)
- **No FEP** (Fediverse Enhancement Proposal) for GPX or route sharing was found. **Pathodon** is a concept proposing GPX attached like an image, with an `application/gpx` link in the object's `url` list (ad hoc). — [Pathodon gist](https://gist.github.com/mgerdts/4e07d01ff2debc976a95cd257f851af5)
- **TrailFed** (AGPL, repo created April 2026, v0.2 draft spec):
  - An "open protocol for keeping travel place data in sync between apps" (campsites, water, closures), not routes.
  - Design: append-only **facts** (`place`, `observation`, `link`, `retraction`) instead of records; a normative shared status-resolution rule with test vectors; a cursor feed with full history for catch-up; OSM ids as identity and OSM tags as vocabulary; per-entry licence and credit.
  - ActivityPub is only an optional bridge. The project dropped its ActivityPub-first v0.1 for a "sync-protocol-first" design (ADR-0010).
  — [TrailFed](https://github.com/trailfed/trailfed)
- A 2022 proposal for an ActivityPub outdoor-activity feed flags home-location leakage and suggests fuzzing start/end points by default. — [erikjohannes.no](https://erikjohannes.no/posts/20220802-a-feed-for-sports-and-outdoors-activities/)

### Inferences

**Round-trip strategy**
1. Always keep the original file bytes, content-addressed.
2. Parse known extensions into first-class fields:
   - TPX v1/v2 → sensor channels
   - `osmand:color/width/activity/icon` and `gpx_style:line` → internal style and activity
3. Keep every **unknown `<extensions>` child** as a raw XML fragment with its namespace declarations, at the level where it appeared. Store them per entity, with per-point extensions in a sparse side-channel of the points blob. Write them back verbatim on export. The XSD's `##other`/`lax` rule guarantees they're legal anywhere `<extensions>` is.
4. On export, write the app's own namespace (e.g. `xmlns:fw`) plus OsmAnd and gpx_style equivalents for style and activity, always declaring the namespaces. Never place app data outside `<extensions>`.

**GeoJSON** is for map overlays and web interop, not lossless tracks. If exporting tracks, put per-point times in a property array; `coordTimes` is the togeojson convention (background knowledge, unverified). Round to about 6 decimals, around 0.1 m (inference from §11.2).

**FIT and KML**
- **FIT import** is valuable (devices, Strava/Garmin exports). For a GPL-3.0 app, prefer a clean-room or permissively licensed parser, or check the Garmin licence terms before bundling `com.garmin:fit`.
- **KML/KMZ**: import Placemarks plus `gx:Track`; export KMZ only for Organic Maps and Google Earth interop.

**Fediverse.** For wanderer, consume and publish GPX via the AP `Document` attachment. Parse metric tags by stripping the unit suffix. Accept both GPX media types. Store the AP object `id` as the remote id. Apply privacy fuzzing of start/end near home when publishing.

**TrailFed's model** of append-only facts, cursor feed, deterministic resolution rule and OSM ids is a good template if this app ever shares POI condition reports (e.g. "trail closed", "water source dry") across apps.

### Gaps
- **TCX** (Garmin Training Center XML) was not researched. wanderer's federation post mentions TCX upload support; details are unverified.
- The authoritative URI for the `gpx_style` 0/2 schema and gpx.studio's own docs were not found; the evidence is source code only.
- Garmin's answer on bundling `com.garmin:fit` in open-source apps was not found.
- Locus's and Organic Maps' own GPX/KML extension namespaces were not reviewed.
