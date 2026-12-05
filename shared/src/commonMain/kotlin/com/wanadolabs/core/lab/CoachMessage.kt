package com.wanadolabs.core.lab

/**
 * Something Puff-Puff says during a lab. Words written in a lab file or a workshop's reactions
 * arrive finished, as [Text]. The lines the runner makes up itself are typed, carrying only their
 * parts, so the app words them in its own language: core has no string resources, and it also runs
 * in the lab checker.
 */
sealed interface CoachMessage {
    /** Finished words from the lab or the workshop. */
    data class Text(val text: String) : CoachMessage

    /** A right prediction, followed by the lab's explanation [why]. */
    data class Right(val why: String) : CoachMessage

    /** A wrong prediction, followed by the lab's explanation [why]. */
    data class NotQuite(val why: String) : CoachMessage

    /** The right pick; [part] names it when it is a part on the bench. */
    data class RightPick(val part: String?) : CoachMessage

    /** A wrong pick, when the lab gives no words of its own: it was the [picked] one. */
    data class WrongPick(val picked: String) : CoachMessage

    /** A tap outside the probe step's [column]. */
    data class StayInColumn(val column: String) : CoachMessage

    /** Every step is done but the bench does not show the lab's [goal] yet. */
    data class GoalNotMet(val goal: String) : CoachMessage
}
