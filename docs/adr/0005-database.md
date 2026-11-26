# 0005 Room 3 on bundled SQLite

Status: accepted (2026-11-26, after the step-0 spike)

## Context
The data model ([0003](0003-data-model.md)) needs SQLite with FTS5, R*Tree and JSON1 on every
platform. The Android framework's SQLite varies by device and may lack FTS5, so the bundled
SQLite (`androidx.sqlite:sqlite-bundled`) is required. Candidates: SQLDelight 2.4.1 and Room 3.0.3.

## Spike
The same scenario was run with both libraries on the JVM and on the emulator (`RidgeLight_API34`, API 34). The code is in commit c049315. The scenario:
- insert three trails;
- FTS5 prefix search, and a search ignoring accents ("hohenweg" finds "Höhenweg");
- an R*Tree area query;
- `json_extract`;
- a 1→2 migration that adds a column and the R*Tree table while keeping the data.

| | Room 3.0.3 | SQLDelight 2.4.1 |
|---|---|---|
| Bundled SQLite driver | First-party (`BundledSQLiteDriver`), documented | Only through the community `com.eygraber:sqldelight-androidx-driver` 0.5.0-alpha.11 |
| SQLite version (JVM and Android) | 3.50.1 | 3.50.1 |
| FTS5 | `@Fts5(contentEntity = …)`; sync triggers generated, typed `MATCH` queries | Works; triggers hand-written |
| R*Tree | Not an entity. Created in a migration and an `onCreate` callback, queried with `usePrepared`. Works. | Works, but the compiler doesn't know R*Tree column types: parameters and results come out as `String?`, even with `CAST` |
| JSON1 | Works (raw query) | Works (`sqlite-json-module`) |
| Migrations | Exported schemas plus `MigrationTestHelper` validate the migrated schema | `.sqm` files; tested by hand |
| Code generation | KSP | Own compiler plugin |

## Decision
**Room 3 on `BundledSQLiteDriver`, on every platform.** Both work. Room is first-party and stable
with the bundled driver, keeps FTS in sync automatically, and validates migrations against
committed schemas. SQLDelight's only route to bundled SQLite is an alpha community driver, and its
R*Tree support is untyped.

## Consequences
- **R*Tree:** spatial queries live in one small repository class that uses Room's connection API (`useReaderConnection`/`useWriterConnection` with `usePrepared`). The R*Tree table is created in migrations and on first creation.
- **Build:** Room modules apply `fernweh.room` (KSP for each target, schemas in `schemas/`, committed).
- **Room 3 package names:** `androidx.room3`. Migrations are suspend functions on `SQLiteConnection` (`androidx.sqlite.execSQL`).
