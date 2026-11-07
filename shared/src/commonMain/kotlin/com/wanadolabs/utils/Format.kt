package com.wanadolabs.utils

import kotlin.math.abs
import kotlin.math.roundToLong

/** Fixed-decimal formatting that behaves the same on every platform. */
fun fixed(value: Double, decimals: Int): String {
    var scale = 1L
    repeat(decimals) { scale *= 10 }
    val scaled = (abs(value) * scale).roundToLong()
    val whole = scaled / scale
    val frac = scaled % scale
    val sign = if (value < 0 && scaled != 0L) "-" else ""
    return if (decimals == 0) "$sign$whole" else "$sign$whole." + frac.toString().padStart(decimals, '0')
}

fun ohmsLabel(ohms: Double): String = when {
    ohms >= 1_000_000 -> trimZero(fixed(ohms / 1_000_000, 1)) + " MΩ"
    ohms >= 1000 -> trimZero(fixed(ohms / 1000, 1)) + " kΩ"
    else -> trimZero(fixed(ohms, 1)) + " Ω"
}

fun trimZero(s: String): String = if (s.endsWith(".0")) s.dropLast(2) else s
