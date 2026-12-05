package com.wanadolabs.ui.screens.lab

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.wanadolabs.core.lab.LabRunner

/**
 * The hints for the current step: whether the learner has opened them and which one shows. Once
 * opened they stay open for the step, and each new one is asked for, since hints cost a star.
 */
class StepHints internal constructor(private val runner: LabRunner) {
    var open by mutableStateOf(false)
        private set

    var text by mutableStateOf("")
        private set

    val used: Int
        get() = runner.hintsUsedForCurrentStep()

    val count: Int
        get() = runner.hintsForCurrentStep().size

    val hasAnother: Boolean
        get() = used < count

    internal fun toggle() {
        open = !open
        if (open && text.isEmpty()) text = runner.hint()
    }

    internal fun another() {
        if (open && hasAnother) text = runner.hint()
    }

    /** Closes them for a new step. */
    internal fun reset() {
        text = ""
        open = false
    }
}
