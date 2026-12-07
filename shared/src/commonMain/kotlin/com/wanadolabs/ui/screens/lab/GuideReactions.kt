package com.wanadolabs.ui.screens.lab

import com.wanadolabs.core.lab.CoachMessage
import com.wanadolabs.core.lab.FeedbackKind
import com.wanadolabs.ui.components.UiText

/**
 * What Puff-Puff is reacting to on the guide card: the lab's latest message, or the session's own
 * [SessionNote]. A reaction stays until the learner's next action ([acted]) or until something new
 * is said; there is no timer, so nothing vanishes before it can be read and the card never jumps
 * under a finger. News of a fault (a short, a burned LED) stays up while the fault is on the bench,
 * whatever the learner does. Puff-Puff's idle nudge ([CoachMessage.Nudge]) is the quietest news: it
 * shows only when nothing else is showing, and goes on any action.
 *
 * When the move that finished a step said something, that news is carried onto the next step,
 * headed with the finished step's number, and kept as the step's [outcome] for reading again.
 *
 * Pure state: [LabSession] feeds it the runner's messages, the learner's actions and step changes.
 */
internal class GuideReactions {
    private var message: CoachMessage? = null
    private var kind: FeedbackKind? = null
    private var note: SessionNote? = null
    /** The finished step (counted from 1) that [message] came from, once carried to the next. */
    private var doneStep: Int? = null
    /** True once the learner did something after the reaction was said. */
    private var acted = false
    private var lastSeq = 0
    /** The bench gesture that last counted as an action; -1 before any. */
    private var lastGesture = -1
    private val outcomes = mutableMapOf<Int, StepOutcome>()

    /** Forgets every reaction and every step's outcome, as when the lab starts again at [seq]. */
    fun reset(seq: Int) {
        clear()
        lastSeq = seq
        lastGesture = -1
        outcomes.clear()
    }

    /**
     * Picks up the lab's message [said] of [kind], numbered [seq]; it replaces whatever was
     * showing. Returns true when it is new. An idle nudge never replaces a reaction still showing;
     * it is passed over.
     */
    fun catchUp(seq: Int, said: CoachMessage?, kind: FeedbackKind?): Boolean {
        if (seq == lastSeq) return false
        lastSeq = seq
        if (said is CoachMessage.Nudge && showing) return false
        message = said
        this.kind = kind
        note = null
        doneStep = null
        acted = false
        return true
    }

    /** The session says [note], in place of anything showing, until the learner's next action. */
    fun say(note: SessionNote) {
        this.note = note
        doneStep = null
        acted = false
    }

    /**
     * The learner did something: a change on the bench, an answer, Hint, Previous, Next or
     * Continue. What was showing goes, except a standing fault. Every change one bench [gesture]
     * makes (a lead dropped and then plugged in at its fixed end) is one action: only its first
     * counts, so news the gesture's first change made is not cleared by the next.
     */
    fun acted(gesture: Int? = null) {
        if (gesture != null) {
            if (gesture == lastGesture) return
            lastGesture = gesture
        }
        acted = true
        note = null
        doneStep = null
    }

    /**
     * The run moved from step [from] (a 0-based index) to another step, or only to another round
     * when [sameStep]; [news] is whether the move that did it said something. That news is kept as
     * step [from]'s outcome and, unless the new step [asks] a question (where it would read as a
     * clue to the answer), carried over headed "Step N done". A fault still on the bench
     * ([faultStanding]) stays too. Anything older goes.
     */
    fun stepChanged(
        from: Int,
        sameStep: Boolean,
        news: Boolean,
        asks: Boolean,
        faultStanding: Boolean,
    ) {
        val said = message.takeIf { news }
        if (said != null && !sameStep) outcomes[from] = StepOutcome(said, kind)
        when {
            said != null && !asks -> if (!sameStep) doneStep = from + 1
            standing(faultStanding) -> doneStep = null
            else -> clear()
        }
    }

    /**
     * What the card shows now, or null. [faultStanding] says the lab's latest message reports a
     * fault still on the bench, which keeps it up through the learner's actions; a nudge is never
     * kept that way.
     */
    fun shown(faultStanding: Boolean): Reaction? {
        note?.let { if (!acted) return Reaction(null, it.text, it.kind, null) }
        val said = message ?: return null
        if (acted && !standing(faultStanding)) return null
        return Reaction(said, null, kind, doneStep)
    }

    /** True while a reaction shows that the learner has not acted on yet. */
    private val showing: Boolean
        get() = !acted && (note != null || message != null)

    private fun standing(faultStanding: Boolean): Boolean =
        faultStanding && message != null && message !is CoachMessage.Nudge

    /** What the move that finished step [step] (0-based) said, if anything. */
    fun outcome(step: Int): StepOutcome? = outcomes[step]

    private fun clear() {
        message = null
        kind = null
        note = null
        doneStep = null
        acted = false
    }
}

/**
 * One reaction on the guide card: the lab's [message] or the session's [note], its [kind], and the
 * finished step (from 1) it is carried from, if it is.
 */
internal data class Reaction(
    val message: CoachMessage?,
    val note: UiText?,
    val kind: FeedbackKind?,
    val doneStep: Int?,
)

/** What the move that finished a step said, for reading again with Previous. */
data class StepOutcome(val message: CoachMessage, val kind: FeedbackKind?)
