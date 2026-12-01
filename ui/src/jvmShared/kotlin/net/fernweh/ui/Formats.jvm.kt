package net.fernweh.ui

import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

internal actual fun formatDecimal(value: Double, decimals: Int): String = NumberFormat.getNumberInstance(Locale.getDefault()).apply {
    minimumFractionDigits = decimals
    maximumFractionDigits = decimals
}.format(value)

internal actual fun formatInteger(value: Long): String = NumberFormat.getIntegerInstance(Locale.getDefault()).format(value)

internal actual fun formatDate(epochMillis: Long): String =
    DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(Locale.getDefault())
        .format(Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()))

internal actual fun formatTime(epochMillis: Long): String =
    DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(Locale.getDefault())
        .format(Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()))

internal actual fun formatPercent(fraction: Double): String = NumberFormat.getPercentInstance(Locale.getDefault()).format(fraction)

actual fun usableBytes(path: String): Long = java.io.File(path).usableSpace
