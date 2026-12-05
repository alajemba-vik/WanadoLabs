package com.wanadolabs.ui.screens.lab

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.wanadolabs.core.lab.Instrument
import com.wanadolabs.data.repository.ProgressRepository
import com.wanadolabs.ui.mascot.MascotPose
import com.wanadolabs.ui.screens.lab.components.InstrumentType
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.coach_arrange_text
import wanadolabs.shared.generated.resources.coach_arrange_title
import wanadolabs.shared.generated.resources.coach_got_it
import wanadolabs.shared.generated.resources.coach_multimeter_text
import wanadolabs.shared.generated.resources.coach_multimeter_title
import wanadolabs.shared.generated.resources.coach_readout_text
import wanadolabs.shared.generated.resources.coach_readout_title

/**
 * Puff-Puff's coaching tips on the bench: which script is running, which tip of it is showing, and
 * which tips this learner has already seen. Each tip shows once ever, and only for something
 * genuinely new, like a measuring tool.
 */
internal class CoachController(private val progress: ProgressRepository) {
    /** The tip showing, counted from 1; 0 when none is. */
    private var step by mutableStateOf(0)
    private var key = ""
    private var script: List<CoachPrompt> = emptyList()

    /** True while more tips follow the one showing, so the dialog offers to skip them. */
    val hasMore: Boolean
        get() = step in 1 until script.size

    /** The tip showing, or null; none shows while Puff-Puff or walkthroughs are switched off. */
    val current: CoachPrompt?
        get() =
            if (progress.puffPuffOn && progress.walkthroughsOn) script.getOrNull(step - 1) else null

    /**
     * The tip for the lab's measuring tool, if it has one this learner has not met yet. No welcome
     * tour before the first lab: the step card already says what to do, so a newcomer's first touch
     * is a part, within seconds.
     */
    fun introduce(instrument: Instrument?) {
        if (instrument == null || !progress.puffPuffOn || !progress.walkthroughsOn) return
        val tool = "$INSTRUMENT_PREFIX${instrument.type}"
        if (progress.hasSeenCoach(tool)) return
        start(
            tool,
            if (instrument.type == InstrumentType.MULTIMETER) MULTIMETER_TIP else READOUT_TIP,
        )
    }

    /**
     * After the learner first moves a panel: resize handles are hidden in normal use, so this is
     * how people find out the workspace can be resized too. [busy] holds it back while another tip
     * shows or the learner is already arranging.
     */
    fun offerArrangeTip(busy: Boolean) {
        if (!busy && progress.puffPuffOn && !progress.hasSeenCoach(ARRANGE))
            start(ARRANGE, ARRANGE_TIP)
    }

    /** Shows the next tip. Returns true when the script has ended. */
    fun advance(): Boolean {
        if (step < script.size) {
            step++
            return false
        }
        finish()
        return true
    }

    /** Ends the script without showing the rest. */
    fun finish() {
        step = 0
        progress.markCoachSeen(key)
    }

    private fun start(key: String, prompts: List<CoachPrompt>) {
        this.key = key
        script = prompts
        step = 1
    }

    private companion object {
        const val ARRANGE = "arrange-workspace"
        const val INSTRUMENT_PREFIX = "instrument-"

        val ARRANGE_TIP =
            listOf(
                CoachPrompt(
                    Res.string.coach_arrange_title,
                    Res.string.coach_arrange_text,
                    MascotPose.CALM,
                    Res.string.coach_got_it,
                )
            )
        val MULTIMETER_TIP =
            listOf(
                CoachPrompt(
                    Res.string.coach_multimeter_title,
                    Res.string.coach_multimeter_text,
                    MascotPose.FOCUS,
                    Res.string.coach_got_it,
                )
            )
        val READOUT_TIP =
            listOf(
                CoachPrompt(
                    Res.string.coach_readout_title,
                    Res.string.coach_readout_text,
                    MascotPose.FOCUS,
                    Res.string.coach_got_it,
                )
            )
    }
}
