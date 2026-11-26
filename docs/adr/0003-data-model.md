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

## Implementation (M1 step 2)
- **Tables (Room 3, `:data`):**
  - `trail`: a local row id, the UUIDv7, the summary numbers, `edited`, the source hash and name.
  - `trail_fts`: FTS5 with external content and the `unicode61` tokenizer, so accents are ignored. Room generates the sync triggers.
  - `trail_geometry`:
    - points as codec-v1 "parts" (each track segment, then each route);
    - kept XML of individual points as JSON;
    - the rest of the GPX document as a JSON skeleton.
  - `waypoint`, with its kept XML as JSON.
  - `plugin_data`.
  - `source_file`, with the bytes in `files/blobs/sha256/xx/<hash>`.
  - `trail_bbox`: an R*Tree, raw SQL, written on import.
- **GPX handling (`:core`):**
  - Names, descriptions, elevation and time are parsed. Every other element is kept verbatim with the namespaces it uses.
  - GPX 1.0 is read and 1.1 is written.
  - Unedited imports export byte-identical from the stored original. Edited ones are written fresh, keeping that XML.
- **Duplicates:** a file whose SHA-256 is already in the library is not imported twice ("Already in your library").
- **Ascent and descent:** climbs and drops of at least 5 m from the last turning point, within segments only.
- **"Share safely":**
  - Every point within a random 300–500 m circle around each track's start and end is removed, wherever along the track it lies, and segments are split there.
  - Way points inside those circles are removed too.
  - Times, extensions, author, links and device are stripped.
  - When nothing is left, it says so instead of sharing an empty file.
- **Tombstones:** a deleted trail keeps a tombstone row (UUID, revision, `deleted_at`). Its geometry, way points and bounding box go, and the original file goes too once no trail uses it.
