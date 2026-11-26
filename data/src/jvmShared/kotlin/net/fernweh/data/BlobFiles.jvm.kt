package net.fernweh.data

import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

actual fun platformBlobFiles(root: String): BlobFiles = object : BlobFiles {
    private val dir = File(root)

    override fun write(path: String, bytes: ByteArray) {
        val target = File(dir, path)
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, target.name + ".tmp")
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(target)) {
            target.delete()
            check(tmp.renameTo(target)) { "Could not store $path" }
        }
    }

    override fun read(path: String): ByteArray? = File(dir, path).takeIf { it.isFile }?.readBytes()

    override fun delete(path: String) {
        File(dir, path).delete()
    }

    override fun deleteAll() {
        dir.deleteRecursively()
    }
}

actual fun sha256(bytes: ByteArray): String =
    MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

actual fun zip(entries: List<Pair<String, ByteArray>>): ByteArray {
    val out = ByteArrayOutputStream()
    ZipOutputStream(out).use { zip ->
        for ((name, content) in entries) {
            zip.putNextEntry(ZipEntry(name))
            zip.write(content)
            zip.closeEntry()
        }
    }
    return out.toByteArray()
}
