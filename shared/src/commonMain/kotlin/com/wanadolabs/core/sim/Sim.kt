package com.wanadolabs.core.sim

import com.wanadolabs.core.scene.Scene

/**
 * What a simulator reports. Facts are plain values keyed by name ("led1.status" = "GOOD",
 * "led1.mA" = 14.9). Labs refer only to fact names, which keeps the lab runner field-neutral.
 */
class SimResult(val facts: Map<String, Any>)

fun interface Simulator {
    /** Must be a pure function of the scene. */
    fun solve(scene: Scene): SimResult
}
