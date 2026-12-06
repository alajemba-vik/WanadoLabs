package com.wanadolabs.ui.screens.lab

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.wanadolabs.core.lab.CoachMessage
import com.wanadolabs.core.lab.LabRunner
import com.wanadolabs.data.repository.ProgressRepository

/**
 * The hints for the current step: whether the learner has opened them and which one shows. Once
 * opened they stay open for the step, and each new one is asked for, since hints and mistakes lower
 * the stars.
 */
class StepHints
internal constructor(
    private val runner: LabRunner,
    /** Where the cost notice is remembered; null in a lab that earns no stars (an induction). */
    private val progress: ProgressRepository?,
) {
    /** True until the learner first takes a hint, on any lab that earns stars. */
    private var costNoticeDue by mutableStateOf(progress?.hasSeenCoach(COST_NOTICE) == false)

    /**
     * Whether the hint showing is the learner's first ever, so it says once that hints lower the
     * stars. The Hint button itself never carries the cost, as learning apps keep a hint plain and
     * explain what it costs when it is first used.
     */
    var explainCost by mutableStateOf(false)
        private set

    var open by mutableStateOf(false)
        private set

    /** The hint showing; null until one is asked for. */
    var shown by mutableStateOf<CoachMessage?>(null)
        private set

    /** How many hints the learner has taken on this step, of [count]. */
    val used: Int
        get() = runner.hintsUsedForCurrentStep()

    val count: Int
        get() = runner.hintsForCurrentStep().size

    val hasAnother: Boolean
        get() = runner.hasAnotherHint()

    internal fun toggle() {
        open = !open
        if (open && shown == null) {
            shown = runner.takeHint()
            if (costNoticeDue) {
                progress?.markCoachSeen(COST_NOTICE)
                costNoticeDue = false
                explainCost = true
            }
        }
    }

    internal fun another() {
        if (open && hasAnother) shown = runner.takeHint()
    }

    /** Closes them for a new step. */
    internal fun reset() {
        shown = null
        open = false
        explainCost = false
    }

    private companion object {
        const val COST_NOTICE = "hint-costs-a-star"
    }
}
