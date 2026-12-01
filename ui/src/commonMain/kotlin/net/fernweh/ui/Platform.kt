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

    /** The time of day, short ("14:32"), in the phone's time zone and locale. */
    fun time(epochMillis: Long): String = formatTime(epochMillis)

    /** [fraction] (0–1) as a whole percentage, the locale's way ("45%", "45 %"). */
    fun percent(fraction: Double): String = formatPercent(fraction)

    /**
     * A storage size in megabytes (1,000,000 bytes, as the system's storage settings count): one
     * decimal below 10, and never "0.0" for something that is not empty.
     */
    fun megabytes(bytes: Long): String {
        val mb = (bytes / BYTES_PER_MB).let { if (bytes > 0) it.coerceAtLeast(SMALLEST_MB) else it }
        return decimal(mb, if (mb < ONE_DECIMAL_BELOW) 1 else 0)
    }

    /** A storage size in gigabytes (10⁹ bytes), one decimal. */
    fun gigabytes(bytes: Long): String = decimal(bytes / BYTES_PER_GB, 1)

    private const val BYTES_PER_MB = 1_000_000.0
    private const val BYTES_PER_GB = 1_000_000_000.0
    private const val SMALLEST_MB = 0.1
    private const val ONE_DECIMAL_BELOW = 10
}

/** Free space for the app's files at [path], in bytes. */
expect fun usableBytes(path: String): Long

internal expect fun formatDecimal(value: Double, decimals: Int): String
internal expect fun formatInteger(value: Long): String
internal expect fun formatDate(epochMillis: Long): String
internal expect fun formatTime(epochMillis: Long): String
internal expect fun formatPercent(fraction: Double): String
