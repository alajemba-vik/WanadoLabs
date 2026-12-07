package com.wanadolabs.core.lab

import com.wanadolabs.core.field.Field
import com.wanadolabs.core.field.isInstrument
import com.wanadolabs.core.scene.Scene

/**
 * The sockets that glow for [step] now. A step with one target ([StepSpec.pointAt]) keeps it until
 * the step is done. A step with two ([StepSpec.pointNext] too, a meter's two probes) shows both at
 * once, and each goes out when an instrument's lead reaches its strip, so the learner always sees
 * every place still waiting for something.
 */
fun Field.targetsOf(step: StepSpec, scene: Scene): List<String> {
    if (step.pointAt.isEmpty()) return emptyList()
    if (step.pointNext.isEmpty()) return listOf(step.pointAt)
    val reached =
        scene.parts
            .filter { !it.inTray && isInstrument(it) }
            .flatMap { part -> part.pins.values.filterNotNull().map(::socketGroup) }
            .toSet()
    return listOf(step.pointAt, step.pointNext).filter { socketGroup(it) !in reached }
}
