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

    /** Every step is done; the bench should now show the lab's [goal]. */
    data class Goal(val goal: String) : CoachMessage

    /** Every step is done but the bench has not shown the lab's [goal] for a while. */
    data class GoalNotMet(val goal: String) : CoachMessage

    /**
     * A part ([part]) went in at [placed], but the step wants it at [wanted]; both are hole names
     * as the bench prints them.
     */
    data class WrongSpot(val part: String, val placed: String, val wanted: String) : CoachMessage

    /**
     * A part ([part]) went in at [placed], the mirror of [wanted] across the board's centre gap,
     * which nothing crosses on its own.
     */
    data class OtherHalf(val part: String, val placed: String, val wanted: String) : CoachMessage

    /** The learner took out the [removed] part, but the step asks for the [wanted] one. */
    data class WrongRemoval(val removed: String, val wanted: String) : CoachMessage

    /** A part placed in an earlier step has moved away from [sockets]. */
    data class EarlierPlacement(val part: String, val sockets: String) : CoachMessage

    /** A wire went in with both ends in the same strip, so it joins nothing. */
    data object ConnectsNothing : CoachMessage

    /**
     * A move in a fault-finding lab left the loop still open, between [fromPlus] (the last part
     * reached from the + side) and [fromMinus] (the last from the − side); null names that side's
     * rail.
     */
    data class LoopOpen(val fromPlus: String?, val fromMinus: String?) : CoachMessage

    /** A move on the bench while a question waits for its answer. */
    data object AnswerFirst : CoachMessage

    /** A fresh [part] went into the circuit that broke the last one, so it broke too. */
    data class SameFault(val part: String) : CoachMessage

    /**
     * The learner has done nothing on a step for a while: Puff-Puff says once, gently, what would
     * help, as [kind] says.
     */
    data class Nudge(val kind: NudgeKind) : CoachMessage
}

/** What a [CoachMessage.Nudge] suggests. */
enum class NudgeKind {
    /** The step is read or answered: Continue goes on. */
    CONTINUE,
    /** The step has hints: one is there when wanted. */
    HINT,
    /** The step has no hints: try it, a step at a time. */
    STEP,
}
