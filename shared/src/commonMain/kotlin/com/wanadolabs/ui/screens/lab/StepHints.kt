package com.wanadolabs.ui.screens.lab

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.wanadolabs.core.lab.CoachMessage
import com.wanadolabs.core.lab.LabRunner

/**
 * The hints for the current step: whether the learner has opened them and which one shows. Once
 * opened they stay open for the step, and each new one is asked for, since hints cost a star.
 */
class StepHints internal constructor(private val runner: LabRunner) {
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
        if (open && shown == null) shown = runner.takeHint()
    }

    internal fun another() {
        if (open && hasAnother) shown = runner.takeHint()
    }

    /** Closes them for a new step. */
    internal fun reset() {
        shown = null
        open = false
    }
}
