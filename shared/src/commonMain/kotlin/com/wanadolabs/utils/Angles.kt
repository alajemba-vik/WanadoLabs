package com.wanadolabs.utils

import kotlin.math.PI

/** [degrees] in radians, for drawing code that thinks in degrees (dials, arcs, hue turns). */
fun radians(degrees: Float): Float = degrees * PI.toFloat() / 180f

/** [radians] in degrees, for turning a direction on screen back into a dial angle. */
fun degrees(radians: Float): Float = radians * 180f / PI.toFloat()
