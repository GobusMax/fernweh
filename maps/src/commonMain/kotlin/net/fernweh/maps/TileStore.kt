package net.fernweh.maps

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** A resource the map needs besides tiles (TileJSON, glyphs, sprites), as last fetched. */
class StoredResource(val bytes: ByteArray, val etag: String?)

/**
 * The app's own store for offline map data: tiles keyed by set and z/x/y, plus the small resources
 * a map needs to draw them. One SQLite file on the bundled SQLite, so its format is ours and the
 * same on every platform. (Areas and reference counts arrive in M1 step 3.)
 */
class TileStore(path: String, driver: SQLiteDriver = BundledSQLiteDriver()) {
    private val connection: SQLiteConnection = driver.open(path)
    private val lock = Mutex()

    init {
        connection.execSQL("PRAGMA journal_mode = WAL")
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS tile (tile_set TEXT NOT NULL, z INTEGER NOT NULL, x INTEGER NOT NULL, y INTEGER NOT NULL, " +
                "data BLOB NOT NULL, PRIMARY KEY (tile_set, z, x, y)) WITHOUT ROWID",
        )
        connection.execSQL("CREATE TABLE IF NOT EXISTS resource (url TEXT PRIMARY KEY NOT NULL, data BLOB NOT NULL, etag TEXT)")
    }

    private suspend fun <T> use(block: SQLiteConnection.() -> T): T = withContext(Dispatchers.IO) { lock.withLock { connection.block() } }

    suspend fun tile(key: TileKey): ByteArray? = use {
        prepare("SELECT data FROM tile WHERE tile_set = ? AND z = ? AND x = ? AND y = ?").use { st ->
            st.bindText(1, key.set)
            st.bindLong(2, key.z.toLong())
            st.bindLong(3, key.x.toLong())
            st.bindLong(4, key.y.toLong())
            if (st.step()) st.getBlob(0) else null
        }
    }

    suspend fun missing(keys: List<TileKey>): List<TileKey> = use {
        prepare("SELECT 1 FROM tile WHERE tile_set = ? AND z = ? AND x = ? AND y = ?").use { st ->
            keys.filter { key ->
                st.reset()
                st.bindText(1, key.set)
                st.bindLong(2, key.z.toLong())
                st.bindLong(3, key.x.toLong())
                st.bindLong(4, key.y.toLong())
                !st.step()
            }
        }
    }

    suspend fun putTiles(tiles: List<Pair<TileKey, ByteArray>>) = use {
        transaction {
            prepare("INSERT OR REPLACE INTO tile (tile_set, z, x, y, data) VALUES (?, ?, ?, ?, ?)").use { st ->
                for ((key, data) in tiles) {
                    st.reset()
                    st.bindText(1, key.set)
                    st.bindLong(2, key.z.toLong())
                    st.bindLong(3, key.x.toLong())
                    st.bindLong(4, key.y.toLong())
                    st.bindBlob(5, data)
                    st.step()
                }
            }
        }
    }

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

    /** Stored tiles per tile set, with their total size in bytes. */
    suspend fun summary(): Map<String, Pair<Int, Long>> = use {
        prepare("SELECT tile_set, COUNT(*), SUM(LENGTH(data)) FROM tile GROUP BY tile_set").use { st ->
            buildMap { while (st.step()) put(st.getText(0), st.getLong(1).toInt() to st.getLong(2)) }
        }
    }

    fun close() = connection.close()
}
