package com.wanadolabs.ui.screens.lab

import com.wanadolabs.core.field.SafetyProblem
import com.wanadolabs.core.field.SupplyState
import com.wanadolabs.core.lab.LabRunner

/**
 * Which refused move the screen warns about. A refusal shows until it is dealt with: the learner
 * makes the power safe (the state changes), makes another move the bench takes, or moves on to
 * another step; and at most [SHOW_SECONDS], so an old warning never hangs over later work.
 */
internal class SafetyNotice(private val runner: LabRunner) {
    /** The run's refusal count when last looked at, so a new refusal is noticed. */
    private var seen = 0
    private var shown: SafetyProblem? = null
    private var since = 0f
    private var step = 0
    private var power: SupplyState? = null

    fun reset() {
        seen = 0
        shown = null
    }

    /** The refusal to show at [time] (the session's clock, in seconds), or null. */
    fun current(time: Float): SafetyProblem? {
        if (runner.safetyWarnings != seen) {
            seen = runner.safetyWarnings
            shown = runner.safetyProblem
            since = time
            step = runner.stepIndex
            power = runner.benchPower?.state
        }
        val problem = shown ?: return null
        val dealtWith =
            runner.safetyProblem == null ||
                runner.stepIndex != step ||
                runner.benchPower?.state != power ||
                time - since > SHOW_SECONDS
        if (!dealtWith) return problem
        shown = null
        return null
    }

    private companion object {
        const val SHOW_SECONDS = 8f
    }
}
