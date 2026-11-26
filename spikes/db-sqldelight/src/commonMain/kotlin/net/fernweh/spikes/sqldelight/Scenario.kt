package net.fernweh.spikes.sqldelight

import app.cash.sqldelight.async.coroutines.awaitAsList
import app.cash.sqldelight.async.coroutines.awaitAsOne

data class Findings(
    val sqliteVersion: String,
    val ftsPrefixHits: List<String>,
    val ftsUmlautHits: List<String>,
    val bboxHits: List<Long>,
    val json: String,
)

suspend fun runScenario(db: SpikeDatabase): Findings {
    val q = db.trailQueries
    suspend fun insert(uuid: String, name: String, description: String, at: Long): Long {
        q.insert(uuid, name, description, at)
        return q.lastId().awaitAsOne()
    }
    val schynige = insert("a", "Schynige Platte loop", "Ridge walk above Interlaken", 1)
    val valley = insert("b", "Lauterbrunnen valley", "Waterfalls and meadows", 2)
    insert("c", "Höhenweg Mürren", "Über der Lütschine", 3)
    // R*Tree columns are untyped to SQLDelight: numbers have to be passed as text.
    q.insertBox("$schynige", "46.65", "46.67", "7.90", "7.95")
    q.insertBox("$valley", "46.55", "46.60", "7.89", "7.92")
    val info = q.info().awaitAsOne()
    return Findings(
        sqliteVersion = info.version.toString(),
        ftsPrefixHits = q.search("lauter*").awaitAsList().map { it.uuid },
        ftsUmlautHits = q.search("hohenweg").awaitAsList().map { it.uuid } + q.search("mürren").awaitAsList().map { it.uuid },
        bboxHits = q.boxesIn("46.58", "46.59", "7.90", "7.91").awaitAsList().map { it.id!! },
        json = info.json.toString(),
    )
}
