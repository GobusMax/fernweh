package net.fernweh.ui

/** A file the user picked or shared to the app; [bytes] is null when it could not be read. */
class PickedFile(val name: String?, val bytes: ByteArray?)

/** What the platform does with files on the user's behalf (pickers, share sheet, save dialog). */
interface PlatformFiles {
    /** Lets the user pick GPX files; empty when cancelled. */
    suspend fun pickGpx(): List<PickedFile>

    /** Offers [bytes] to other apps through the share sheet. */
    suspend fun share(fileName: String, mimeType: String, bytes: ByteArray)

    /** Lets the user choose where to save [bytes]; false when cancelled. */
    suspend fun save(fileName: String, mimeType: String, bytes: ByteArray): Boolean
}

/** Locale-aware formatting of numbers and dates (platform number and date formats). */
object Formats {
    fun decimal(value: Double, decimals: Int): String = formatDecimal(value, decimals)
    fun integer(value: Long): String = formatInteger(value)
    fun date(epochMillis: Long): String = formatDate(epochMillis)
}

internal expect fun formatDecimal(value: Double, decimals: Int): String
internal expect fun formatInteger(value: Long): String
internal expect fun formatDate(epochMillis: Long): String
