package com.wanadolabs.core.lab

import com.wanadolabs.core.field.Field
import com.wanadolabs.core.scene.Part
import com.wanadolabs.core.scene.Scene

/**
 * Says what was wrong with a move that left the step undone, from what the step's condition asks
 * for: a part one hole off or across the centre gap, or the wrong part taken out. Silence when the
 * step does not say where the part belongs.
 */
internal object WrongMoves {
    /** After [part] went in during [step], which it did not finish. */
    fun placed(step: StepSpec?, part: Part, field: Field): CoachMessage? {
        val wants =
            step?.done?.flatten().orEmpty().filterIsInstance<Condition.Placed>().filter {
                it.at.isNotEmpty() && (it.partOrType == part.id || it.partOrType == part.type)
            }
        if (wants.isEmpty()) return null
        val sockets = part.pins.values.filterNotNull()
        if (wants.any { it.at.toSet() == sockets.toSet() }) return null
        val placed = sockets.firstOrNull() ?: return null
        val wanted = wants.first().at.first()
        val name = field.label(part)
        return if (field.acrossGap(placed, wanted))
            CoachMessage.OtherHalf(name, field.holeName(placed), field.holeName(wanted))
        else CoachMessage.WrongSpot(name, field.holeName(placed), field.holeName(wanted))
    }

    /** After [part] came off the board during [step], which asks for another part out. */
    fun removed(
        step: StepSpec?,
        part: Part,
        scene: Scene,
        field: Field,
    ): CoachMessage? {
        val wanted =
            step?.done?.flatten().orEmpty().filterIsInstance<Condition.Removed>().firstOrNull {
                it.id != part.id
            } ?: return null
        val other = scene.part(wanted.id)?.takeIf { it.placed() } ?: return null
        return CoachMessage.WrongRemoval(field.label(part), field.label(other))
    }

    /** This condition and every condition inside it. */
    private fun Condition.flatten(): List<Condition> =
        listOf(this) +
            when (this) {
                is Condition.All -> conditions.flatMap { it.flatten() }
                is Condition.AnyOf -> conditions.flatMap { it.flatten() }
                is Condition.Seq -> conditions.flatMap { it.flatten() }
                is Condition.Hold -> condition.flatten()
                // A part the step wants gone is not a place it wants filled.
                is Condition.Not -> emptyList()
                else -> emptyList()
            }
}
