package com.wanadolabs.core.lab

import com.wanadolabs.core.field.Field
import com.wanadolabs.core.lab.WrongMoves.flatten
import com.wanadolabs.core.scene.Part
import com.wanadolabs.core.scene.Scene

/** Placements explicitly completed by earlier steps, until a later step asks to move them. */
internal class PreviousPlacements(private val scene: Scene, private val field: Field) {
    private val places = mutableMapOf<String, Map<String, String?>>()

    fun clear() = places.clear()

    fun remember(step: StepSpec) {
        val placements = step.done?.flatten().orEmpty().filterIsInstance<Condition.Placed>()
        for (want in placements) {
            for (part in scene.parts) {
                if (part.type == "meter") continue
                if (part.id != want.partOrType && part.type != want.partOrType) continue
                if (!part.placed()) continue
                if (
                    want.at.isNotEmpty() &&
                        part.pins.values.filterNotNull().toSet() != want.at.toSet()
                )
                    continue
                places[part.id] = part.pins.toMap()
            }
        }
    }

    fun before(part: Part, step: StepSpec?): Map<String, String?>? {
        val old = places[part.id] ?: return null
        if (askedFor(part, step)) return null
        return old.takeIf { part.pins == it && part.placed() }
    }

    fun forgetIfAsked(part: Part, step: StepSpec?) {
        if (askedFor(part, step) && (places[part.id] != part.pins || !part.placed())) {
            places.remove(part.id)
        }
    }

    fun message(part: Part, old: Map<String, String?>): CoachMessage? {
        if (part.pins == old && part.placed()) return null
        val sockets = old.values.filterNotNull().map(field::holeName)
        if (sockets.isEmpty()) return null
        return CoachMessage.EarlierPlacement(field.label(part), sockets.joinToString(" and "))
    }

    private fun askedFor(part: Part, step: StepSpec?): Boolean =
        step?.done?.flatten().orEmpty().any { condition ->
            when (condition) {
                is Condition.Placed ->
                    condition.partOrType == part.id || condition.partOrType == part.type
                is Condition.Removed -> condition.id == part.id
                is Condition.Fact -> condition.name.startsWith("${part.id}.")
                is Condition.ProbesOn -> condition.part == part.id
                is Condition.Joined -> {
                    val groups = part.pins.values.filterNotNull().map(field::socketGroup)
                    field.socketGroup(condition.from) in groups ||
                        field.socketGroup(condition.to) in groups
                }
                else -> false
            }
        }
}
