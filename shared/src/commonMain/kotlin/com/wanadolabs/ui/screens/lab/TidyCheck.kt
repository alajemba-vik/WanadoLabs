package com.wanadolabs.ui.screens.lab

import com.wanadolabs.core.field.isInstrument
import com.wanadolabs.core.lab.LabRunner

/**
 * The end-of-lab tidy-up: whether the finished bench had parts out to put away, and whether they
 * have all gone back since. Optional, and it never affects stars.
 */
internal class TidyCheck(private val runner: LabRunner) {
    private var needed = false
    private var done = false

    fun reset() {
        needed = false
        done = false
    }

    /** Checks the finished bench. Returns true the moment the last part goes back. */
    fun update(): Boolean {
        if (!runner.completed || done) return false
        val left = partsOut()
        if (!needed && left > 0) needed = true
        if (needed && left == 0) done = true
        return done
    }

    /** Parts still to put away, or null when there is nothing to tidy. */
    val left: Int?
        get() = if (runner.completed && needed) partsOut() else null

    /**
     * Parts that came out of the cabinet and are not back in it, plus anything left lying on the
     * bench.
     */
    private fun partsOut(): Int =
        runner.scene.parts.count { part ->
            !part.fixed &&
                !runner.field.isInstrument(part) &&
                ((runner.startedInTray(part.id) && !part.inTray) || part.isLying())
        }
}
