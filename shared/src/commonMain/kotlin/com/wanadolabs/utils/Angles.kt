package com.wanadolabs.utils

import kotlin.math.PI

/** [degrees] in radians, for drawing code that thinks in degrees (dials, arcs, hue turns). */
fun radians(degrees: Float): Float = degrees * PI.toFloat() / 180f
