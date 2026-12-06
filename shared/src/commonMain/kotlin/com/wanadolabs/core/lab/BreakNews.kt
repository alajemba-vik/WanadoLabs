package com.wanadolabs.core.lab

import com.wanadolabs.core.field.Field
import com.wanadolabs.core.scene.Scene

/**
 * What Puff-Puff says when a part breaks ("led1.burned"): the lab's or workshop's reaction, kept up
 * while the part is still broken. A part fitted after the same break went into the circuit that
 * broke the last one, so that is said instead.
 */
internal class BreakNews(
    private val coach: LabCoach,
    private val field: Field,
    private val scene: Scene,
) {
    /** Events whose broken part the learner has replaced at least once. */
    private val replaced = HashSet<String>()

    fun reset() = replaced.clear()

    /** The part broken by [event] was replaced with a fresh one. */
    fun repaired(event: String) {
        replaced.add(event)
    }

    /** Says what [event] means, with [facts] for the reaction's numbers. */
    fun report(event: String, facts: Map<String, Any>) {
        val owner = event.substringBefore('.')
        val before = coach.seq
        val again = scene.part(owner)?.takeIf { event in replaced }
        if (again != null) coach.say(CoachMessage.SameFault(field.label(again)), FeedbackKind.BAD)
        else
            coach.reactTo(
                EVENT_PREFIX + event,
                event.substringBeforeLast('.'),
                FeedbackKind.BAD,
                facts,
            )
        if (coach.seq != before)
            coach.standUntilFixed { scene.part(owner)?.let(field::isDamaged) == true }
    }
}
