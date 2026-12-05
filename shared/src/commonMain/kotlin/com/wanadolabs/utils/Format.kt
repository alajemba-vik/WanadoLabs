package com.wanadolabs.utils

import kotlin.math.abs
import kotlin.math.roundToLong

/** Fixed-decimal formatting that behaves the same on every platform. */
fun fixed(value: Double, decimals: Int): String {
    var scale = 1L
    repeat(decimals) { scale *= 10 }
    val scaled = (abs(value) * scale).roundToLong()
    val whole = scaled / scale
    val fraction = scaled % scale
    val sign = if (value < 0 && scaled != 0L) "-" else ""
    return if (decimals == 0) "$sign$whole"
    else "$sign$whole." + fraction.toString().padStart(decimals, '0')
}

/** A resistance as printed on a part: "470 Ω", "4.7 kΩ", "1 MΩ". */
fun ohmsLabel(ohms: Double): String =
    when {
        ohms >= 1_000_000 -> trimZero(fixed(ohms / 1_000_000, 1)) + " MΩ"
        ohms >= 1000 -> trimZero(fixed(ohms / 1000, 1)) + " kΩ"
        else -> trimZero(fixed(ohms, 1)) + " Ω"
    }

/** Drops a trailing ".0", so 4.0 reads as "4". */
fun trimZero(number: String): String = number.removeSuffix(".0")

private const val BYTES_PER_KB = 1024L
private const val BYTES_PER_MB = BYTES_PER_KB * BYTES_PER_KB

/** A download size for people: "14 KB", "2.3 MB", "12 MB". Under a megabyte, at least "1 KB". */
fun megabytes(bytes: Long): String {
    val mb = bytes / BYTES_PER_MB.toDouble()
    return when {
        bytes < BYTES_PER_MB -> "${maxOf(1L, (bytes + BYTES_PER_KB / 2) / BYTES_PER_KB)} KB"
        mb < 10 -> fixed(mb, 1) + " MB"
        else -> fixed(mb, 0) + " MB"
    }
}
