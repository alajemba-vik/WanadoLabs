package com.wanadolabs.ui.screens.lab

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.wanadolabs.core.lab.Instrument
import com.wanadolabs.data.repository.ProgressRepository
import com.wanadolabs.ui.mascot.MascotPose
import com.wanadolabs.ui.screens.lab.components.InstrumentKind
import com.wanadolabs.ui.screens.lab.components.kind
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.coach_arrange_text
import wanadolabs.shared.generated.resources.coach_arrange_title
import wanadolabs.shared.generated.resources.coach_got_it
import wanadolabs.shared.generated.resources.coach_multimeter_text
import wanadolabs.shared.generated.resources.coach_multimeter_title
import wanadolabs.shared.generated.resources.coach_readout_text
import wanadolabs.shared.generated.resources.coach_readout_title

/**
 * Puff-Puff's coaching tips on the bench: which tip is showing, and which tips this learner has
 * already seen. Each tip shows once ever, and only for something genuinely new, like a measuring
 * tool.
 */
internal class CoachController(private val progress: ProgressRepository) {
    private var shown by mutableStateOf<CoachPrompt?>(null)
    /** The key the tip showing is remembered by once it is dismissed. */
    private var shownKey = ""

    /** Tips show only while both Puff-Puff and walkthroughs are switched on. */
    private val tipsOn: Boolean
        get() = progress.puffPuffOn && progress.walkthroughsOn

    /** The tip showing, or null; none shows while Puff-Puff or walkthroughs are switched off. */
    val current: CoachPrompt?
        get() = shown?.takeIf { tipsOn }

    /**
     * The tip for the lab's measuring tool, if it has one this learner has not met yet. No welcome
     * tour before the first lab: the step card already says what to do, so a newcomer's first touch
     * is a part, within seconds.
     */
    fun introduce(instrument: Instrument?) {
        if (instrument == null || !tipsOn) return
        val key = "$INSTRUMENT_PREFIX${instrument.type}"
        if (progress.hasSeenCoach(key)) return
        show(key, if (instrument.kind == InstrumentKind.MULTIMETER) MULTIMETER_TIP else READOUT_TIP)
    }

    /**
     * After the learner first moves a panel: resize handles are hidden in normal use, so this is
     * how people find out the workspace can be resized too. [busy] holds it back while another tip
     * shows or the learner is already arranging.
     */
    fun offerArrangeTip(busy: Boolean) {
        if (!busy && tipsOn && !progress.hasSeenCoach(ARRANGE)) show(ARRANGE, ARRANGE_TIP)
    }

    /** Closes the tip showing; it never shows again. */
    fun dismiss() {
        shown = null
        progress.markCoachSeen(shownKey)
    }

    private fun show(key: String, tip: CoachPrompt) {
        shownKey = key
        shown = tip
    }

    private companion object {
        const val ARRANGE = "arrange-workspace"
        const val INSTRUMENT_PREFIX = "instrument-"

        val ARRANGE_TIP =
            CoachPrompt(
                Res.string.coach_arrange_title,
                Res.string.coach_arrange_text,
                MascotPose.Calm,
                Res.string.coach_got_it,
            )
        val MULTIMETER_TIP =
            CoachPrompt(
                Res.string.coach_multimeter_title,
                Res.string.coach_multimeter_text,
                MascotPose.Focus,
                Res.string.coach_got_it,
            )
        val READOUT_TIP =
            CoachPrompt(
                Res.string.coach_readout_title,
                Res.string.coach_readout_text,
                MascotPose.Focus,
                Res.string.coach_got_it,
            )
    }
}
