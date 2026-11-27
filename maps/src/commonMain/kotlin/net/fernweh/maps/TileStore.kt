package net.fernweh.maps

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** A resource the map needs besides tiles (TileJSON, glyphs, sprites), as last fetched. */
class StoredResource(val bytes: ByteArray, val etag: String?)

enum class AreaKind { REGION, TRAIL }

/**
 * An offline area: a set of tiles the user asked to keep. [name] is null when the app found no
 * name for it (the screen then shows a generic one); [trailId] is set for a trail's corridor.
 */
data class AreaRecord(
    val id: Long,
    val name: String?,
    val kind: AreaKind,
    val trailId: String?,
    val bounds: Bounds,
    val createdAt: Long,
    val complete: Boolean,
)

/** How much of an area is on the phone, and how much deleting it would free (tiles no other area uses). */
data class AreaUsage(val tiles: Int, val storedTiles: Int, val bytes: Long, val exclusiveBytes: Long) {
    val missingTiles: Int get() = tiles - storedTiles
}

/**
 * The app's store for offline map data (docs/adr/0007-offline-areas.md): tiles keyed by set and
 * z/x/y, the small resources a map needs to draw them, and the offline areas that keep them.
 *
 * - **Reference counts:** each area lists its tiles in `area_tile`; a tile is used by as many
 *   areas as list it. Deleting an area deletes the tiles no other area lists, so areas share
 *   their overlap and nothing is left behind.
 * - **No content:** a tile the provider does not have (404) is stored with empty data, so a
 *   complete area never asks again and the map is told there is nothing to draw.
 * - **Format:** one SQLite file on the bundled SQLite, the same on every platform. The schema is
 *   created (or migrated) on first use, off the calling thread.
 */
@Suppress("TooManyFunctions") // One file, one connection and lock: tiles, resources and areas share transactions.
class TileStore(
    private val path: String,
    private val now: () -> Long,
    private val driver: SQLiteDriver = BundledSQLiteDriver(),
) {
    private var connection: SQLiteConnection? = null
    private val lock = Mutex()

    private suspend fun <T> use(block: SQLiteConnection.() -> T): T = withContext(Dispatchers.IO) {
        lock.withLock { (connection ?: driver.open(path).also { open(it); connection = it }).block() }
    }

    private fun open(db: SQLiteConnection) {
        val hadTables = db.long("SELECT COUNT(*) FROM sqlite_master WHERE type = 'table'") > 0
        val hadTiles = db.long("SELECT COUNT(*) FROM sqlite_master WHERE type = 'table' AND name = 'tile'") > 0
        // Space freed by deleting an area goes back to the system. This must come before the switch
        // to WAL, which writes the file header and fixes the mode for good; an existing file needs a
        // VACUUM (once). If that fails (a full disk), the store still works, just without shrinking.
        if (db.long("PRAGMA auto_vacuum") != INCREMENTAL) {
            db.execSQL("PRAGMA auto_vacuum = INCREMENTAL")
            if (hadTables) runCatching { db.execSQL("VACUUM") }
        }
        db.execSQL("PRAGMA journal_mode = WAL")
        val version = db.long("PRAGMA user_version")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS tile (tile_set TEXT NOT NULL, z INTEGER NOT NULL, x INTEGER NOT NULL, y INTEGER NOT NULL, " +
                "data BLOB NOT NULL, PRIMARY KEY (tile_set, z, x, y)) WITHOUT ROWID",
        )
        db.execSQL("CREATE TABLE IF NOT EXISTS resource (url TEXT PRIMARY KEY NOT NULL, data BLOB NOT NULL, etag TEXT)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS area (id INTEGER PRIMARY KEY, name TEXT, kind TEXT NOT NULL, trail_id TEXT, " +
                "west REAL NOT NULL, south REAL NOT NULL, east REAL NOT NULL, north REAL NOT NULL, " +
                "created_at INTEGER NOT NULL, complete INTEGER NOT NULL)",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS area_tile (area_id INTEGER NOT NULL, tile_set TEXT NOT NULL, z INTEGER NOT NULL, " +
                "x INTEGER NOT NULL, y INTEGER NOT NULL, PRIMARY KEY (area_id, tile_set, z, x, y)) WITHOUT ROWID",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS area_tile_by_tile ON area_tile (tile_set, z, x, y)")
        if (version < SCHEMA_VERSION) {
            if (hadTiles) adoptUnownedTiles(db)
            db.execSQL("PRAGMA user_version = $SCHEMA_VERSION")
        }
    }

    /**
     * Before areas existed (schema 1), downloads were loose tiles. They become one area, so
     * nothing the user downloaded disappears and the storage view accounts for it.
     */
    private fun adoptUnownedTiles(db: SQLiteConnection) {
        val unowned = "FROM tile t WHERE NOT EXISTS (SELECT 1 FROM area_tile a $SAME_TILE)"
        if (db.long("SELECT COUNT(*) $unowned") == 0L) return
        val bounds = db.prepare(
            "SELECT z, MIN(x), MAX(x), MIN(y), MAX(y) FROM tile WHERE z = (SELECT MAX(z) FROM tile)",
        ).use { st ->
            st.step()
            TileMath.bounds(st.getInt(0), st.getInt(1)..st.getInt(2), st.getInt(3)..st.getInt(4))
        }
        db.transaction {
            val id = insertArea(null, AreaKind.REGION, null, bounds, now(), complete = true)
            execSQL("INSERT INTO area_tile (area_id, tile_set, z, x, y) SELECT $id, tile_set, z, x, y $unowned")
        }
    }

    /** The stored tile; empty bytes mean the provider has no tile there. */
    suspend fun tile(key: TileKey): ByteArray? = use {
        prepare("SELECT data FROM tile WHERE tile_set = ? AND z = ? AND x = ? AND y = ?").use { st ->
            st.bindKey(key)
            if (st.step()) st.getBlob(0) else null
        }
    }

    suspend fun missing(keys: Collection<TileKey>): List<TileKey> = use {
        prepare("SELECT 1 FROM tile WHERE tile_set = ? AND z = ? AND x = ? AND y = ?").use { st ->
            keys.filter { key ->
                st.reset()
                st.bindKey(key)
                !st.step()
            }
        }
    }

    suspend fun putTiles(tiles: List<Pair<TileKey, ByteArray>>) = use {
        transaction {
            prepare("INSERT OR REPLACE INTO tile (tile_set, z, x, y, data) VALUES (?, ?, ?, ?, ?)").use { st ->
                for ((key, data) in tiles) {
                    st.reset()
                    st.bindKey(key)
                    st.bindBlob(5, data)
                    st.step()
                }
            }
        }
    }

    suspend fun resource(url: String): StoredResource? = use {
        prepare("SELECT data, etag FROM resource WHERE url = ?").use { st ->
            st.bindText(1, url)
            if (st.step()) StoredResource(st.getBlob(0), if (st.isNull(1)) null else st.getText(1)) else null
        }
    }

    suspend fun putResource(url: String, bytes: ByteArray, etag: String?) = use {
        prepare("INSERT OR REPLACE INTO resource (url, data, etag) VALUES (?, ?, ?)").use { st ->
            st.bindText(1, url)
            st.bindBlob(2, bytes)
            if (etag == null) st.bindNull(3) else st.bindText(3, etag)
            st.step()
        }
    }

    /** Creates an area listing [tiles] (stored or not yet); returns its id. */
    suspend fun createArea(name: String?, kind: AreaKind, trailId: String?, bounds: Bounds, tiles: Collection<TileKey>): Long = use {
        var id = 0L
        transaction {
            id = insertArea(name, kind, trailId, bounds, now(), complete = false)
            prepare("INSERT OR IGNORE INTO area_tile (area_id, tile_set, z, x, y) VALUES (?, ?, ?, ?, ?)").use { st ->
                for (key in tiles) {
                    st.reset()
                    st.bindLong(1, id)
                    st.bindKey(key, from = 2)
                    st.step()
                }
            }
        }
        id
    }

    @Suppress("LongParameterList")
    private fun SQLiteConnection.insertArea(
        name: String?,
        kind: AreaKind,
        trailId: String?,
        bounds: Bounds,
        createdAt: Long,
        complete: Boolean,
    ): Long {
        prepare(
            "INSERT INTO area (name, kind, trail_id, west, south, east, north, created_at, complete) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
        ).use { st ->
            var column = 0
            st.bindTextOrNull(++column, name)
            st.bindText(++column, kind.name)
            st.bindTextOrNull(++column, trailId)
            listOf(bounds.west, bounds.south, bounds.east, bounds.north).forEach { st.bindDouble(++column, it) }
            st.bindLong(++column, createdAt)
            st.bindLong(++column, if (complete) 1 else 0)
            st.step()
        }
        return long("SELECT last_insert_rowid()")
    }

    /** All areas, newest first, with their storage use. */
    suspend fun areas(): List<Pair<AreaRecord, AreaUsage>> = use {
        val records = prepare(
            "SELECT id, name, kind, trail_id, west, south, east, north, created_at, complete FROM area ORDER BY created_at DESC, id DESC",
        ).use { st ->
            buildList { while (st.step()) add(st.areaRecord()) }
        }
        records.map { it to usage(it.id) }
    }

    private fun SQLiteConnection.usage(areaId: Long): AreaUsage = prepare(
        "SELECT COUNT(*), COUNT(t.z), COALESCE(SUM(LENGTH(t.data)), 0), " +
            "COALESCE(SUM(CASE WHEN NOT EXISTS (SELECT 1 FROM area_tile b WHERE b.area_id != a.area_id AND b.tile_set = a.tile_set " +
            "AND b.z = a.z AND b.x = a.x AND b.y = a.y) THEN LENGTH(t.data) END), 0) " +
            "FROM area_tile a LEFT JOIN tile t ON t.tile_set = a.tile_set AND t.z = a.z AND t.x = a.x AND t.y = a.y " +
            "WHERE a.area_id = ?",
    ).use { st ->
        st.bindLong(1, areaId)
        st.step()
        AreaUsage(st.getInt(0), st.getInt(1), st.getLong(2), st.getLong(3))
    }

    /** The tiles of an area that are not stored yet. */
    suspend fun missingTiles(areaId: Long): List<TileKey> = use {
        prepare("SELECT a.tile_set, a.z, a.x, a.y FROM area_tile a WHERE a.area_id = ? AND NOT EXISTS (SELECT 1 FROM tile t $SAME_TILE)")
            .use { st ->
                st.bindLong(1, areaId)
                buildList { while (st.step()) add(TileKey(st.getText(0), st.getInt(1), st.getInt(2), st.getInt(3))) }
            }
    }

    suspend fun setComplete(areaId: Long, complete: Boolean) = use {
        prepare("UPDATE area SET complete = ? WHERE id = ?").use { st ->
            st.bindLong(1, if (complete) 1 else 0)
            st.bindLong(2, areaId)
            st.step()
        }
    }

    suspend fun rename(areaId: Long, name: String) = use {
        prepare("UPDATE area SET name = ? WHERE id = ?").use { st ->
            st.bindText(1, name)
            st.bindLong(2, areaId)
            st.step()
        }
    }

    /** Deletes the area and the tiles only it used; tiles other areas list stay. */
    suspend fun deleteArea(areaId: Long) = use {
        transaction {
            prepare(
                "DELETE FROM tile WHERE (tile_set, z, x, y) IN (SELECT a.tile_set, a.z, a.x, a.y FROM area_tile a WHERE a.area_id = ? " +
                    "AND NOT EXISTS (SELECT 1 FROM area_tile b WHERE b.area_id != a.area_id AND b.tile_set = a.tile_set " +
                    "AND b.z = a.z AND b.x = a.x AND b.y = a.y))",
            ).use { st ->
                st.bindLong(1, areaId)
                st.step()
            }
            for ((table, column) in listOf("area_tile" to "area_id", "area" to "id")) {
                prepare("DELETE FROM $table WHERE $column = ?").use { st ->
                    st.bindLong(1, areaId)
                    st.step()
                }
            }
        }
        // Returns the freed pages to the file system; each step frees one page, so run them all.
        prepare("PRAGMA incremental_vacuum").use { st ->
            while (st.step()) continue
        }
    }

    /** Bytes of stored tiles and resources. */
    suspend fun storedBytes(): Long = use {
        long("SELECT (SELECT COALESCE(SUM(LENGTH(data)), 0) FROM tile) + (SELECT COALESCE(SUM(LENGTH(data)), 0) FROM resource)")
    }

    /** Stored tiles per tile set, with their total size in bytes. */
    suspend fun summary(): Map<String, Pair<Int, Long>> = use {
        prepare("SELECT tile_set, COUNT(*), SUM(LENGTH(data)) FROM tile GROUP BY tile_set").use { st ->
            buildMap { while (st.step()) put(st.getText(0), st.getLong(1).toInt() to st.getLong(2)) }
        }
    }

    fun close() = connection?.close()

    private companion object {
        const val SCHEMA_VERSION = 2L
        const val INCREMENTAL = 2L
        const val SAME_TILE = "WHERE a.tile_set = t.tile_set AND a.z = t.z AND a.x = t.x AND a.y = t.y"
    }
}

private fun SQLiteConnection.long(sql: String): Long = prepare(sql).use { st ->
    st.step()
    st.getLong(0)
}

/** Reads a row of `id, name, kind, trail_id, west, south, east, north, created_at, complete`. */
private fun SQLiteStatement.areaRecord(): AreaRecord {
    var column = 0
    return AreaRecord(
        id = getLong(column++),
        name = getTextOrNull(column++),
        kind = AreaKind.valueOf(getText(column++)),
        trailId = getTextOrNull(column++),
        bounds = Bounds(getDouble(column++), getDouble(column++), getDouble(column++), getDouble(column++)),
        createdAt = getLong(column++),
        complete = getLong(column) != 0L,
    )
}

private fun SQLiteStatement.bindKey(key: TileKey, from: Int = 1) {
    bindText(from, key.set)
    bindLong(from + 1, key.z.toLong())
    bindLong(from + 2, key.x.toLong())
    bindLong(from + 3, key.y.toLong())
}

private fun SQLiteStatement.bindTextOrNull(index: Int, value: String?) = if (value == null) bindNull(index) else bindText(index, value)

private fun SQLiteStatement.getTextOrNull(index: Int): String? = if (isNull(index)) null else getText(index)

private inline fun SQLiteConnection.transaction(block: SQLiteConnection.() -> Unit) {
    execSQL("BEGIN IMMEDIATE")
    try {
        block()
        execSQL("COMMIT")
    } catch (@Suppress("TooGenericExceptionCaught") e: Throwable) {
        execSQL("ROLLBACK")
        throw e
    }
}
