package net.fernweh.app

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.fernweh.data.Library
import net.fernweh.ui.PickedFile
import net.fernweh.ui.PlatformFiles
import java.io.File

/** The system file picker, share sheet and save dialog. Create it in onCreate (it registers activity results). */
class AndroidFiles(private val activity: ComponentActivity) : PlatformFiles {
    private var picked: CompletableDeferred<List<Uri>>? = null
    private var saved: CompletableDeferred<Uri?>? = null

    private val picker = activity.registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { picked?.complete(it) }
    private val saver = activity.registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) {
        saved?.complete(it)
    }

    override suspend fun pickGpx(): List<PickedFile> {
        val result = CompletableDeferred<List<Uri>>().also { picked = it }
        // GPX has no reliable MIME type across file managers; the library checks the content.
        picker.launch(arrayOf("*/*"))
        return withContext(Dispatchers.IO) { result.await().map { read(it) } }
    }

    override suspend fun share(fileName: String, mimeType: String, bytes: ByteArray) {
        val file = withContext(Dispatchers.IO) {
            val dir = File(activity.cacheDir, "exports").apply { mkdirs() }
            dir.listFiles()?.forEach { it.delete() }
            File(dir, fileName).apply { writeBytes(bytes) }
        }
        val uri = FileProvider.getUriForFile(activity, "${activity.packageName}.files", file)
        val send = Intent(Intent.ACTION_SEND)
            .setType(mimeType)
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri(fileName, uri)
        activity.startActivity(Intent.createChooser(send, fileName))
    }

    override suspend fun save(fileName: String, mimeType: String, bytes: ByteArray): Boolean {
        val result = CompletableDeferred<Uri?>().also { saved = it }
        saver.launch(fileName)
        val uri = result.await() ?: return false
        return withContext(Dispatchers.IO) {
            activity.contentResolver.openOutputStream(uri)?.use { it.write(bytes) } != null
        }
    }

    /** Reads a picked or shared file; null bytes when it cannot be read or is far too large. */
    fun read(uri: Uri): PickedFile {
        val resolver = activity.contentResolver
        val name = runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: uri.lastPathSegment
        val bytes = runCatching {
            resolver.openInputStream(uri)?.use { input ->
                // One byte more than the limit, so the library can say "too large" instead of reading gigabytes.
                val limit = Library.MAX_IMPORT_BYTES + 1
                val buffer = java.io.ByteArrayOutputStream()
                val chunk = ByteArray(CHUNK_BYTES)
                while (buffer.size() < limit) {
                    val n = input.read(chunk, 0, minOf(chunk.size, limit - buffer.size()))
                    if (n < 0) break
                    buffer.write(chunk, 0, n)
                }
                buffer.toByteArray()
            }
        }.getOrNull()
        return PickedFile(name, bytes)
    }

    private companion object {
        const val CHUNK_BYTES = 64 * 1024
    }
}
