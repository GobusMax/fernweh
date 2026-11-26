package net.fernweh.ui

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import net.fernweh.data.ImportProblem
import net.fernweh.data.ImportResult
import net.fernweh.data.Library

/** The outcome of importing a batch of files, for one message to the user. */
data class ImportSummary(
    val imported: Int,
    val alreadyThere: List<String>,
    val failed: List<Pair<String, ImportProblem?>>,
)

/**
 * Imports files from the picker or from other apps. The latest result waits in [pending] until a
 * screen has shown it ([shown]); files shared while the app starts are reported once, not lost
 * and not repeated.
 */
class ImportInbox(private val library: Library) {
    private val _pending = MutableStateFlow<ImportSummary?>(null)
    val pending: StateFlow<ImportSummary?> = _pending

    fun shown(summary: ImportSummary) = _pending.update { if (it === summary) null else it }

    /** [files] that could not be read at all arrive with null bytes. */
    suspend fun import(files: List<Pair<String?, ByteArray?>>) {
        if (files.isEmpty()) return
        var imported = 0
        val already = mutableListOf<String>()
        val failed = mutableListOf<Pair<String, ImportProblem?>>()
        for ((name, bytes) in files) {
            val label = name ?: "?"
            if (bytes == null) {
                failed += label to null
                continue
            }
            when (val result = library.import(bytes, name)) {
                is ImportResult.Imported -> imported++
                is ImportResult.AlreadyThere -> already += result.name.ifEmpty { label }
                is ImportResult.Failed -> failed += label to result.problem
            }
        }
        _pending.value = ImportSummary(imported, already, failed)
    }
}
