# 0003 Data model

Status: accepted (2026-11-26); tables arrive in M1 steps 2–5.

## Context
The phone holds the primary, fully writable copy of the user's data. Servers (wanderer and
others) are optional connectors added later (M3), and so is sync between the user's own devices.
Retrofitting identity, history and losslessness later is expensive. The shipping local-first apps
studied use per-record last-writer-wins, not CRDTs.

## Decision
- **Identity and history:**
  - UUIDv7 ids generated on the device.
  - Every record has `rev`, a hybrid-logical-clock `updated_at` and `deleted_at` (tombstones).
  - Writes run in transactions, so an outbox can be added later.
- **Tracks:**
  - A `trail` (kind: track or plan; name, description, origin) has its points as an immutable, codec-versioned blob.
  - The bounding box goes in an R*Tree.
  - Recorded and derived values (for example GPS versus DEM elevation) are stored separately.
- **Recording:** points go to an append-only `recording_point` table as they arrive, and are compacted into a blob when the recording stops. Nothing is lost if the app is killed.
- **Lossless import:**
  - Original files are stored content-addressed (`files/blobs/sha256/…`).
  - Unknown GPX extensions are kept verbatim and written back on export.
- **Search:** FTS5 on names and descriptions, with accents ignored.
- **Plugin data:** a `plugin_data` table (plugin, optional trail, key, value, `syncable`).
- **Offline map areas:** `offline_area` plus a tile store per source, reference-counted by area, so overlapping areas are stored once.
- **Conflicts and sync:**
  - No CRDT library.
  - Conflicts with remote copies are resolved per record: keep mine, take theirs, or keep both.
  - Device sync starts as a library export to a user-chosen folder.

## Consequences
- **Connectors (M3)** add a `remote_link` table (remote id, remote version or hash, sync state) without touching existing tables.
- **Export-all and delete-all** are straightforward. Backups exclude caches, tiles and logs (`data_extraction_rules.xml`).
