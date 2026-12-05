package com.wanadolabs.ui.screens.lab

import com.wanadolabs.core.lab.LabRunner
import com.wanadolabs.core.lab.LabSpec
import org.jetbrains.compose.resources.StringResource

/**
 * Everything the lab screen shows that is not drawn on the bench itself. Compared by value, so
 * unchanged frames cost nothing.
 */
data class LabUi(
    val step: Int = 0,
    val totalSteps: Int = 1,
    val completed: Boolean = false,
    val stars: Int = 0,
    val mistakes: Int = 0,
    val destroyed: Int = 0,
    val text: String = "",
    val options: List<String> = emptyList(),
    val canContinue: Boolean = false,
    /** Puff-Puff's latest reaction, from the lab, while it is fresh. */
    val feedback: String = "",
    /** The session's own news (the bench is tidy), shown in place of [feedback] when set. */
    val feedbackNote: StringResource? = null,
    /**
     * What kind of news the feedback is: one of [FeedbackKind]. Comes from the reaction, not its
     * wording.
     */
    val feedbackKind: String = "",
    val pose: String = PoseKey.POINT,
    val recover: List<String> = emptyList(),
    val facts: Map<String, Any> = emptyMap(),
    val checks: List<String> = emptyList(),
    val testedChecks: Set<String> = emptySet(),
    val liveChecks: Set<String> = emptySet(),
    /** For a prediction: the option chosen (null until answered) and the right one. */
    val chosen: Int? = null,
    val answer: Int = -1,
    /**
     * After the lab: how many parts still need putting away (used parts back in their drawers,
     * nothing left lying on the bench), or -1 when there was nothing to tidy.
     */
    val tidyLeft: Int = -1,
)

/**
 * What the screen shows of the run this frame. [reacting] while the latest reaction is fresh;
 * [note] is the session's own news, which outranks the runner's message. [tidyLeft] as in [LabUi].
 */
internal fun LabRunner.toUi(
    lab: LabSpec,
    reacting: Boolean,
    note: StringResource?,
    hintOpen: Boolean,
    tidyLeft: Int,
): LabUi {
    val step = currentStep
    val kind = if (note != null) FeedbackKind.GOOD else messageKind
    val asking = step?.kind == StepKind.PREDICT
    val pose =
        when {
            completed -> PoseKey.CHEER
            reacting && kind == FeedbackKind.BAD -> PoseKey.ALARM
            reacting && kind == FeedbackKind.GOOD -> PoseKey.CHEER
            hintOpen -> PoseKey.THINKING
            step?.kind == StepKind.SAY || asking -> PoseKey.CALM
            else -> PoseKey.POINT
        }
    return LabUi(
        step = stepIndex,
        totalSteps = lab.steps.size.coerceAtLeast(1),
        completed = completed,
        stars = stars,
        mistakes = mistakes,
        destroyed = destroyed,
        text = if (completed) lab.whatIf.ifEmpty { lab.learned } else instruction,
        // A prediction keeps its question and options on screen after it is answered, locked, so
        // the learner can see what they chose next to the explanation.
        options = step?.takeIf { asking }?.options.orEmpty(),
        chosen = if (asking) predictionChoice(stepIndex) else null,
        answer = step?.answer ?: -1,
        canContinue = !completed && (step?.kind == StepKind.SAY || (asking && predictionAnswered)),
        feedback = if (reacting && note == null) message else "",
        feedbackNote = note.takeIf { reacting },
        feedbackKind = kind,
        pose = pose,
        recover = recoverOptions().map { it.button },
        facts = facts,
        checks = step?.checks.orEmpty(),
        testedChecks = testedSockets,
        liveChecks = liveSockets,
        tidyLeft = tidyLeft,
    )
}

/** One of Puff-Puff's coaching tips: a dialog with a title, the tip and one button. */
data class CoachPrompt(
    val title: StringResource,
    val text: StringResource,
    val pose: String,
    val action: StringResource,
)

/** The poses the lab asks Puff-Puff for. */
internal object PoseKey {
    const val POINT = "point"
    const val CALM = "calm"
    const val CHEER = "cheer"
    const val ALARM = "alarm"
    const val THINKING = "thinking"
    const val FOCUS = "focus"
    const val HAPPY = "happy"
    const val BURNED = "burned"
}

/** What kind of news a reaction is, as the lab runner reports it. */
internal object FeedbackKind {
    const val GOOD = "good"
    const val BAD = "bad"
}

/** The kinds of lab step the screen treats differently. */
internal object StepKind {
    /** Choose something on the bench or the circuit diagram. */
    const val PICK = "pick"
    /** Read, then continue. */
    const val SAY = "say"
    /** Answer a question before seeing what happens. */
    const val PREDICT = "predict"
}

/** The part type of the multimeter on the bench. */
internal const val METER_TYPE = "meter"
