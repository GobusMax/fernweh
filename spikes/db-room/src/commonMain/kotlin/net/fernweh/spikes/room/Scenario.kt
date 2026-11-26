package net.fernweh.spikes.room

import androidx.room3.useReaderConnection
import androidx.room3.useWriterConnection

/** The questions the spike answers, as one scenario run on every platform. */
data class Findings(
    val sqliteVersion: String,
    val ftsPrefixHits: List<String>,
    val ftsUmlautHits: List<String>,
    val bboxHits: List<Long>,
    val json: String,
)

suspend fun runScenario(db: SpikeDb): Findings {
    val dao = db.trails()
    val schynige = dao.insert(TrailEntity(uuid = "a", name = "Schynige Platte loop", description = "Ridge walk above Interlaken", updatedAt = 1))
    val valley = dao.insert(TrailEntity(uuid = "b", name = "Lauterbrunnen valley", description = "Waterfalls and meadows", updatedAt = 2))
    dao.insert(TrailEntity(uuid = "c", name = "Höhenweg Mürren", description = "Über der Lütschine", updatedAt = 3))
    db.useWriterConnection { transactor ->
        transactor.usePrepared("INSERT INTO trail_bbox VALUES (?, ?, ?, ?, ?)") { st ->
            for ((id, box) in listOf(schynige to doubleArrayOf(46.65, 46.67, 7.90, 7.95), valley to doubleArrayOf(46.55, 46.60, 7.89, 7.92))) {
                st.bindLong(1, id)
                box.forEachIndexed { i, v -> st.bindDouble(i + 2, v) }
                st.step()
                st.reset()
            }
        }
    }
    val bbox = db.useReaderConnection { transactor ->
        transactor.usePrepared(
            "SELECT id FROM trail_bbox WHERE maxLat >= ? AND minLat <= ? AND maxLon >= ? AND minLon <= ? ORDER BY id",
        ) { st ->
            doubleArrayOf(46.58, 46.59, 7.90, 7.91).forEachIndexed { i, v -> st.bindDouble(i + 1, v) }
            buildList { while (st.step()) add(st.getLong(0)) }
        }
    }
    val (version, json) = db.useReaderConnection { transactor ->
        transactor.usePrepared("SELECT sqlite_version(), json_extract('{\"a\":{\"b\":42}}', '$.a.b')") { st ->
            st.step()
            st.getText(0) to st.getText(1)
        }
    }
    return Findings(
        sqliteVersion = version,
        ftsPrefixHits = dao.search("lauter*").map { it.uuid },
        ftsUmlautHits = dao.search("hohenweg").map { it.uuid } + dao.search("mürren").map { it.uuid },
        bboxHits = bbox,
        json = json,
    )
}
