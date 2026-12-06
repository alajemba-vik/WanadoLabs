package com.wanadolabs.core.lab

import com.wanadolabs.core.field.BenchChange
import com.wanadolabs.core.field.BenchPower
import com.wanadolabs.core.field.Field
import com.wanadolabs.core.field.PowerCommand
import com.wanadolabs.core.field.SafetyFacts
import com.wanadolabs.core.field.SafetyProblem
import com.wanadolabs.core.field.SupplyState
import com.wanadolabs.core.scene.Scene

/** Owns a run's safety feedback and delegates equipment-specific decisions to its field. */
internal class SafetyGate(private val field: Field, private val scene: Scene) {
    var power: BenchPower? = null
        private set

    var problem: SafetyProblem? = null
        private set

    /** The supply's state when [problem] was refused: once it changes, the refusal is old news. */
    private var refusedAt: SupplyState? = null

    var warnings = 0
        private set

    fun reset() {
        field.safety?.prepare(scene)
        power = null
        problem = null
        warnings = 0
    }

    fun allows(partId: String, change: BenchChange): Boolean {
        val part = scene.part(partId) ?: return false
        return assess(field.safety?.check(scene, part, change))
    }

    fun command(command: PowerCommand): Boolean {
        val safety = field.safety ?: return false
        return assess(safety.command(scene, command))
    }

    fun accepted() {
        problem = null
    }

    fun facts(): Map<String, Any> {
        val current = field.safety?.power(scene)
        power = current
        if (problem != null && current?.state != refusedAt) problem = null
        return current
            ?.let {
                mapOf(
                    SafetyFacts.POWER to it.state.name,
                    SafetyFacts.ISOLATED to (it.state == SupplyState.ISOLATED),
                )
            }
            .orEmpty()
    }

    private fun assess(refusal: SafetyProblem?): Boolean {
        if (refusal == null) return true
        problem = refusal
        refusedAt = field.safety?.power(scene)?.state
        warnings++
        return false
    }
}
