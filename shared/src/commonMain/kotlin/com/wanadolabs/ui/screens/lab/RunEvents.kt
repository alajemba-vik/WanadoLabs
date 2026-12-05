package com.wanadolabs.ui.screens.lab

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.wanadolabs.core.lab.LabRunner
import com.wanadolabs.data.repository.ProgressRepository
import com.wanadolabs.fields.electronics.ElectronicsFacts
import com.wanadolabs.ui.bench.FieldRenderer

/**
 * What the run's events mean for the learner: a buzz and a puff of smoke for everything that breaks
 * (a short circuit, a burned LED, a blown fuse), and the stars saved once the lab is done.
 */
internal class RunEvents(
    private val labId: String,
    private val runner: LabRunner,
    private val renderer: FieldRenderer,
    private val progress: ProgressRepository,
    private val effects: BenchEffects,
) {
    /** Goes up on every short circuit or burned part, so the screen can buzz. */
    var warnings by mutableStateOf(0)
        private set

    /** True once this run's stars are saved, so a completed lab is recorded once. */
    private var recorded = false

    /** Forgets the run, as when the lab starts again. */
    fun reset() {
        recorded = false
    }

    /**
     * Handles what happened since the last frame, given the facts the screen showed then. Returns
     * true when the lab was completed in it.
     */
    fun handle(shownFacts: Map<String, Any>): Boolean {
        if (ElectronicsFacts.shorted(runner.facts) && !ElectronicsFacts.shorted(shownFacts))
            warnings++
        var completed = false
        for (event in runner.pendingEvents) {
            if (event == LabRunner.LAB_COMPLETED) {
                if (!recorded) {
                    progress.record(labId, runner.stars)
                    recorded = true
                }
                completed = true
            } else {
                warnings++
                renderer.eventPos(event, runner.scene)?.let(effects::smokeAt)
            }
        }
        runner.pendingEvents.clear()
        return completed
    }
}
