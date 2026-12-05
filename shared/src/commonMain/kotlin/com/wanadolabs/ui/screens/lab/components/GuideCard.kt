package com.wanadolabs.ui.screens.lab.components

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wanadolabs.ui.components.Callout
import com.wanadolabs.ui.components.CloseButton
import com.wanadolabs.ui.components.FloatingCard
import com.wanadolabs.ui.components.HairlineDivider
import com.wanadolabs.ui.components.Tone
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.mascot.Mascot
import com.wanadolabs.ui.mascot.TappableMascot
import com.wanadolabs.ui.screens.lab.FeedbackKind
import com.wanadolabs.ui.screens.lab.LabSession
import com.wanadolabs.ui.screens.lab.LabUi
import com.wanadolabs.ui.screens.lab.PoseKey
import com.wanadolabs.ui.screens.lab.StepKind
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Motion
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.guide_about_part
import wanadolabs.shared.generated.resources.guide_almost_there
import wanadolabs.shared.generated.resources.guide_close
import wanadolabs.shared.generated.resources.guide_done_text
import wanadolabs.shared.generated.resources.guide_hint_count
import wanadolabs.shared.generated.resources.guide_lab_complete
import wanadolabs.shared.generated.resources.guide_not_quite
import wanadolabs.shared.generated.resources.guide_review_step
import wanadolabs.shared.generated.resources.guide_right
import wanadolabs.shared.generated.resources.guide_step
import wanadolabs.shared.generated.resources.guide_try_this

/**
 * How big the guide card is: its [width], the most it may grow to ([cardMax]), and the height the
 * learner gave it, if they resized it ([fixedHeight]).
 */
internal class GuideFrame(val width: Dp, val cardMax: Dp, val fixedHeight: Dp?)

/**
 * The open guide card: a header (Puff-Puff, the step and the close cross), the body (the step, its
 * answers and feedback) and a footer with only the actions this moment allows. [dragModifier] goes
 * on its header, so the card moves by its title bar. [review] is an earlier step the learner went
 * back to read, or null for the current one.
 */
@Composable
internal fun GuideCard(
    model: LabSession,
    ui: LabUi,
    frame: GuideFrame,
    review: Int?,
    setReview: (Int?) -> Unit,
    open: Animatable<Float, AnimationVector1D>,
    onTuck: () -> Unit,
    resize: ResizeHandlers,
    dragModifier: Modifier,
) {
    val viewed = review?.takeIf { it < ui.step } ?: ui.step
    val current = viewed == ui.step
    val scroll = rememberScrollState()
    LaunchedEffect(ui.step, viewed) {
        if (current) setReview(null)
        scroll.scrollTo(0)
    }
    // Once a question is answered, bring its explanation into view.
    LaunchedEffect(ui.step, ui.chosen) {
        if (ui.chosen != null) scroll.animateScrollTo(scroll.maxValue)
    }
    val fixed = frame.fixedHeight != null
    val actions = guideActions(model, ui, viewed, current, setReview)

    Box(
        Modifier.width(frame.width)
            .then(
                if (frame.fixedHeight != null) Modifier.height(frame.fixedHeight)
                else Modifier.heightIn(max = frame.cardMax)
            )
    ) {
        // A drag anywhere on the card scrolls its reading area (and never reaches the bench
        // below), so the learner doesn't have to find the one strip that scrolls. Inner handlers,
        // like the grab bar, go first.
        FloatingCard(
            Modifier.fillMaxWidth()
                .then(if (fixed) Modifier.fillMaxHeight() else Modifier)
                .overBench()
                .scrollable(scroll, Orientation.Vertical, reverseDirection = true)
        ) {
            // New text grows or shrinks the card smoothly, with a soft settle, instead of
            // snapping.
            Column(
                Modifier.then(
                        if (fixed) Modifier.fillMaxHeight()
                        else
                            Modifier.animateContentSize(
                                if (Motion.reduced) snap()
                                else spring(dampingRatio = SETTLE_DAMPING, stiffness = SETTLE)
                            )
                    )
                    .padding(top = Space.xxs)
            ) {
                GuideHeader(model, ui, viewed, current, open, onTuck, dragModifier)
                GuideDivider()
                GuideBody(model, ui, viewed, current, frame, scroll, actions.any)
                if (actions.any) {
                    GuideDivider()
                    GuideFooter(actions, onContinue = { model.continueStep(ui.step) })
                }
            }
        }
        // The resize grip, quieter than any action, in the card's corner; the footer keeps clear
        // of it. It shows only while the learner is arranging the workspace, so the lab never
        // looks like a window manager.
        if (model.arranging) {
            ArrangeOutline(RoundedCornerShape(Dim.radiusCard), Modifier.matchParentSize())
            ResizeGrip(
                Resizable.Guide,
                Ink.handle,
                resize,
                Modifier.align(Alignment.BottomEnd),
                size = GRIP_TOUCH,
                inset = Space.xs + Space.xxs,
            )
        }
    }
}

/** The grab bar, Puff-Puff, the step and the close cross. Drag it to move the card. */
@Composable
private fun GuideHeader(
    model: LabSession,
    ui: LabUi,
    viewed: Int,
    current: Boolean,
    open: Animatable<Float, AnimationVector1D>,
    onTuck: () -> Unit,
    dragModifier: Modifier,
) {
    Column(dragModifier) {
        Box(Modifier.fillMaxWidth().height(HANDLE_STRIP), contentAlignment = Alignment.Center) {
            Box(
                Modifier.size(GRAB_BAR_WIDTH, GRAB_BAR_HEIGHT)
                    .clip(RoundedCornerShape(Dim.radiusSm))
                    .background(Ink.handle.copy(alpha = GRAB_BAR_ALPHA))
            )
        }
        Row(
            // The cross's touch target runs to the card's edge, so its glyph sits as far right as
            // the text sits left.
            Modifier.fillMaxWidth()
                .heightIn(min = Dim.touch)
                .padding(start = Space.lg, end = Space.xxs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.xs),
        ) {
            // While the card goes into Puff-Puff or comes back out, the travelling Puff-Puff
            // stands in for this one.
            if (model.puffPuffOn)
                Box(Modifier.graphicsLayer { alpha = if (open.value >= OPEN) 1f else 0f }) {
                    if (current && !ui.completed && model.hints.count > 0)
                        TappableMascot(
                            ui.pose,
                            PUFF_IN_CARD,
                            model::toggleHint,
                            milestone = ui.step,
                        )
                    else Mascot(if (current) ui.pose else PoseKey.FOCUS, PUFF_IN_CARD)
                }
            Txt(
                when {
                    !current -> stringResource(Res.string.guide_review_step, viewed + 1)
                    ui.completed -> stringResource(Res.string.guide_lab_complete)
                    ui.step >= ui.totalSteps -> stringResource(Res.string.guide_almost_there)
                    // Do not advertise the finish line while someone is concentrating on a
                    // physical task. The next actionable step is all they need right now.
                    else -> stringResource(Res.string.guide_step, viewed + 1)
                },
                Type.bodyStrong,
                Ink.brand,
                Modifier.weight(1f),
                maxLines = 1,
            )
            // Close tucks the card into Puff-Puff. A bare cross: the quietest thing on the card.
            CloseButton(stringResource(Res.string.guide_close), onTuck)
        }
    }
}

/**
 * The instruction and everything that belongs to it, scrolling on its own when it is long. A
 * question stays pinned above its answers, so scrolling the answers never hides what is asked.
 */
@Composable
private fun ColumnScope.GuideBody(
    model: LabSession,
    ui: LabUi,
    viewed: Int,
    current: Boolean,
    frame: GuideFrame,
    scroll: ScrollState,
    hasFooter: Boolean,
) {
    val text =
        when {
            current && ui.completed -> stringResource(Res.string.guide_done_text)
            current -> ui.text
            else ->
                model.lab.steps
                    .getOrNull(viewed)
                    ?.let { step -> step.say.ifBlank { step.rounds.firstOrNull()?.say.orEmpty() } }
                    .orEmpty()
        }
    // iOS Compose rejects a vertical scroller that is measured with an unbounded height, so the
    // reading area gets a finite height before verticalScroll rather than relying on the card's
    // maximum trickling down. It leaves room for the header and the footer, each one touch target
    // tall, plus the card's padding and dividers, so the actions are never pushed out of the card.
    val readingHeight =
        (frame.cardMax - Dim.touch * 2 - HANDLE_STRIP - Space.xl - Space.sm - Space.md * 2)
            .coerceAtLeast(Dim.touch)
    val pinQuestion = current && ui.options.isNotEmpty()
    val spoken = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
    if (pinQuestion)
        Txt(
            text,
            Type.bubble,
            modifier =
                Modifier.padding(start = Space.lg, end = Space.lg, top = Space.sm) then spoken,
        )
    Column(
        // A card the learner sized gives all its spare height to the reading area, with the
        // actions kept at the foot.
        (if (frame.fixedHeight != null) Modifier.weight(1f)
            else
                Modifier.heightIn(
                    max =
                        if (pinQuestion) (readingHeight - PINNED_QUESTION).coerceAtLeast(Dim.touch)
                        else readingHeight
                ))
            .verticalScroll(scroll)
            .padding(
                start = Space.lg,
                end = Space.lg,
                top = Space.sm,
                bottom = if (hasFooter) Space.sm else Space.md,
            ),
        verticalArrangement = Arrangement.spacedBy(Space.xs),
    ) {
        if (!pinQuestion) Txt(text, Type.bubble, modifier = spoken)
        if (current) CurrentStep(model, ui, text) else ReviewedStep(model, viewed)
    }
}

/** An earlier question, read again: the answer the learner gave, the right one, and why. */
@Composable
private fun ReviewedStep(model: LabSession, viewed: Int) {
    val reviewed =
        model.lab.steps.getOrNull(viewed)?.takeIf { it.kind == StepKind.PREDICT } ?: return
    Spacer(Modifier.height(Space.xs))
    val chosen = model.runner.predictionChoice(viewed)
    AnswerChoices(reviewed.options, chosen ?: reviewed.answer, reviewed.answer) {}
    if (reviewed.why.isNotBlank()) Txt(reviewed.why, Type.caption, Ink.ink2)
}

/** Everything under the current step's text: answers, feedback, the hint and what to try. */
@Composable
private fun CurrentStep(model: LabSession, ui: LabUi, text: String) {
    // The answers come straight under the question; the explanation follows them, so choosing
    // never pushes the answers out of the card.
    if (ui.options.isNotEmpty()) {
        Spacer(Modifier.height(Space.xs))
        AnswerChoices(ui.options, ui.chosen, ui.answer) { index -> model.answer(ui.step, index) }
    }
    Feedback(model, ui, text)
    if (model.hints.open && model.hints.text.isNotEmpty())
        Callout(
            model.hints.text,
            label =
                stringResource(Res.string.guide_hint_count, model.hints.used, model.hints.count),
        )
    // The lab's "what if" is an invitation, so it is labelled as one rather than read as an
    // order.
    val tryThis =
        model.lab.whatIf.takeIf { ui.completed && it.isNotBlank() && it != model.lab.learned }
    if (tryThis != null) Callout(tryThis, label = stringResource(Res.string.guide_try_this))
    if (ui.completed && ui.tidyLeft >= 0) TidyUp(ui.tidyLeft)
    if (ui.checks.isNotEmpty()) CheckProgress(ui.checks, ui.testedChecks, ui.liveChecks)
    // Tapping a part always offers to learn about it, even while Puff-Puff is explaining
    // something.
    model.selectedText
        ?.takeIf { it.long.isNotEmpty() }
        ?.let { info ->
            GuideAction(
                stringResource(Res.string.guide_about_part, info.name),
                model::openPartDetails,
            )
        }
}

/**
 * Puff-Puff's reaction to what the learner just did. An answered prediction keeps its explanation
 * for as long as the step is open, instead of the five seconds other feedback gets.
 */
@Composable
private fun Feedback(model: LabSession, ui: LabUi, text: String) {
    val why = if (ui.chosen != null) model.lab.steps.getOrNull(ui.step)?.why.orEmpty() else ""
    val right = ui.chosen == ui.answer
    val feedback =
        when {
            why.isNotBlank() ->
                stringResource(
                    if (right) Res.string.guide_right else Res.string.guide_not_quite,
                    why,
                )
            else -> ui.feedbackNote?.let { stringResource(it) } ?: ui.feedback
        }
    if (feedback.isBlank() || feedback == text) return
    val kind =
        if (why.isNotBlank()) (if (right) FeedbackKind.GOOD else FeedbackKind.BAD)
        else ui.feedbackKind
    Callout(
        feedback,
        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        tone =
            when (kind) {
                FeedbackKind.GOOD -> Tone.Good
                FeedbackKind.BAD -> Tone.Bad
                else -> Tone.Warm
            },
    )
}

@Composable
private fun GuideDivider() {
    HairlineDivider(Modifier.padding(end = Space.lg), start = Space.lg)
}

/** The strip above the header that holds the grab bar. */
internal val HANDLE_STRIP = 12.dp

/** The resize grip's touch area in the card's corner. */
internal val GRIP_TOUCH = 30.dp

/**
 * The smallest the learner can make the guide card: still wide enough for the header and one
 * action.
 */
internal val GUIDE_MIN_WIDTH = 260.dp
internal val GUIDE_MIN_HEIGHT = 120.dp

private val GRAB_BAR_WIDTH = 28.dp
private val GRAB_BAR_HEIGHT = 4.dp
private const val GRAB_BAR_ALPHA = .55f

/** The room a question pinned above the reading area takes from it. */
private val PINNED_QUESTION = 56.dp

/** The card's open spring has settled once it is this close to fully open. */
private const val OPEN = .999f

/** The soft settle as the card grows or shrinks with new text. */
private const val SETTLE_DAMPING = .85f
private const val SETTLE = 380f
