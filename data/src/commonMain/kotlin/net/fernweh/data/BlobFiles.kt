package net.fernweh.data

/** File access for the blob store (content-addressed originals). */
interface BlobFiles {
    fun write(path: String, bytes: ByteArray)
    fun read(path: String): ByteArray?
    fun delete(path: String)
    fun deleteAll()
}

/** The blob store rooted at [root] on this platform. */
expect fun platformBlobFiles(root: String): BlobFiles

/** Lower-case hex SHA-256 of [bytes]. */
expect fun sha256(bytes: ByteArray): String

/** A ZIP archive (deflated) of [entries], name to content. */
expect fun zip(entries: List<Pair<String, ByteArray>>): ByteArray
