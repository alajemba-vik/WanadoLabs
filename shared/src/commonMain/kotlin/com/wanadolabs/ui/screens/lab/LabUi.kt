package com.wanadolabs.ui.screens.lab

import com.wanadolabs.core.field.BenchPower
import com.wanadolabs.core.field.SafetyProblem
import com.wanadolabs.core.lab.CoachMessage
import com.wanadolabs.core.lab.FeedbackKind
import com.wanadolabs.core.lab.LabRunner
import com.wanadolabs.core.lab.LabSpec
import com.wanadolabs.core.lab.StepKind
import com.wanadolabs.ui.components.UiText
import com.wanadolabs.ui.mascot.MascotPose
import org.jetbrains.compose.resources.StringResource

/**
 * Everything the lab screen shows that is not drawn on the bench itself. Compared by value, so
 * unchanged frames cost nothing.
 */
data class LabUi(
    val step: Int = 0,
    val totalSteps: Int = 1,
    /** What the lab is for, shown once every step is done and the bench has yet to show it. */
    val goal: String = "",
    val completed: Boolean = false,
    val stars: Int = 0,
    val mistakes: Int = 0,
    val destroyed: Int = 0,
    val hintsUsed: Int = 0,
    /** The step's words, or after the lab what it taught. */
    val text: CoachMessage = CoachMessage.Text(""),
    val options: List<String> = emptyList(),
    val canContinue: Boolean = false,
    /** Puff-Puff's latest reaction, until the learner's next action. */
    val feedback: CoachMessage? = null,
    /** The session's own news (the bench is tidy), shown in place of [feedback] when set. */
    val feedbackNote: UiText? = null,
    /** What kind of news the feedback is. Comes from the reaction, not its wording. */
    val feedbackKind: FeedbackKind? = null,
    /**
     * The step (counted from 1) the move that finished it made [feedback] on, when that news is
     * carried onto the next step; null otherwise.
     */
    val feedbackDoneStep: Int? = null,
    val pose: MascotPose = MascotPose.Point,
    /** The labels of the buttons that repair a broken build, such as fitting a new LED. */
    val recoverButtons: List<String> = emptyList(),
    val facts: Map<String, Any> = emptyMap(),
    val power: BenchPower? = null,
    /** A refused move the learner hasn't dealt with yet; see [SafetyNotice]. */
    val safetyProblem: SafetyProblem? = null,
    val checks: List<String> = emptyList(),
    val testedChecks: Set<String> = emptySet(),
    val liveChecks: Set<String> = emptySet(),
    /** For a prediction: the option chosen (null until answered) and the right one. */
    val chosen: Int? = null,
    val answer: Int? = null,
    /**
     * After the lab: how many parts still need putting away (used parts back in their drawers,
     * nothing left lying on the bench), or null when there was nothing to tidy.
     */
    val tidyLeft: Int? = null,
)

/**
 * What the screen shows of the run this frame. [reaction] is Puff-Puff's reaction showing, if any
 * (see [GuideReactions]). [tidyLeft] and [safetyProblem] as in [LabUi].
 */
internal fun LabRunner.toUi(
    lab: LabSpec,
    reaction: Reaction?,
    hintOpen: Boolean,
    tidyLeft: Int?,
    safetyProblem: SafetyProblem?,
): LabUi {
    val step = currentStep
    val reacting = reaction != null
    val kind = if (safetyProblem != null) FeedbackKind.BAD else reaction?.kind ?: messageKind
    val asking = step?.kind == StepKind.PREDICT
    val pose =
        when {
            safetyProblem != null -> MascotPose.Alarm
            completed -> MascotPose.Cheer
            reacting && kind == FeedbackKind.BAD -> MascotPose.Alarm
            reacting && kind == FeedbackKind.GOOD -> MascotPose.Cheer
            hintOpen -> MascotPose.Thinking
            step?.kind == StepKind.SAY || asking -> MascotPose.Calm
            else -> MascotPose.Point
        }
    return LabUi(
        step = stepIndex,
        totalSteps = lab.steps.size.coerceAtLeast(1),
        goal = lab.goalLabel,
        completed = completed,
        stars = stars,
        mistakes = mistakes,
        destroyed = destroyed,
        hintsUsed = hintsUsed,
        text = if (completed) CoachMessage.Text(lab.whatIf.ifEmpty { lab.learned }) else guidance,
        // A prediction keeps its question and options on screen after it is answered, locked, so
        // the learner can see what they chose next to the explanation.
        options = step?.takeIf { asking }?.options.orEmpty(),
        chosen = if (asking) predictionChoice(stepIndex) else null,
        answer = step?.answer,
        canContinue = !completed && (step?.kind == StepKind.SAY || (asking && predictionAnswered)),
        feedback = reaction?.message,
        feedbackNote = reaction?.note,
        feedbackKind = kind,
        feedbackDoneStep = reaction?.doneStep,
        pose = pose,
        recoverButtons = recoverOptions().map { it.button },
        facts = facts,
        power = benchPower,
        safetyProblem = safetyProblem,
        checks = step?.checks.orEmpty(),
        testedChecks = testedSockets,
        liveChecks = liveSockets,
        tidyLeft = tidyLeft,
    )
}

/**
 * News from the session itself rather than the lab (the bench is tidy, that drawer is for another
 * part), shown like one of Puff-Puff's reactions.
 */
class SessionNote(val text: UiText, val kind: FeedbackKind)

/** One of Puff-Puff's coaching tips: a dialog with a title, the tip and one button. */
data class CoachPrompt(
    val title: StringResource,
    val text: StringResource,
    val pose: MascotPose,
    val action: StringResource,
)
