package com.wanadolabs.ui.screens.lab.components

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wanadolabs.ui.components.CloseButton
import com.wanadolabs.ui.components.FloatingCard
import com.wanadolabs.ui.components.HairlineDivider
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.mascot.Mascot
import com.wanadolabs.ui.mascot.MascotPose
import com.wanadolabs.ui.mascot.TappableMascot
import com.wanadolabs.ui.screens.lab.LabSession
import com.wanadolabs.ui.screens.lab.LabUi
import com.wanadolabs.ui.screens.lab.arranging
import com.wanadolabs.ui.screens.lab.puffPuffOn
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Motion
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.guide_almost_there
import wanadolabs.shared.generated.resources.guide_close
import wanadolabs.shared.generated.resources.guide_lab_complete
import wanadolabs.shared.generated.resources.guide_review_step
import wanadolabs.shared.generated.resources.guide_step

/**
 * How big the guide card is: its [width], the most it may grow to ([cardMax]), and the height the
 * learner gave it, if they resized it ([fixedHeight]).
 */
internal class GuideFrame(
    val width: Dp,
    val cardMax: Dp,
    val fixedHeight: Dp?,
)

/**
 * The open guide card: a header (Puff-Puff, the step and the close cross), the body (the step, its
 * answers and feedback) and a footer with only the actions this moment allows. [dragModifier] goes
 * on its header, so the card moves by its title bar. [review] is an earlier step the learner went
 * back to read, or null for the current one.
 */
@Composable
internal fun GuideCard(
    session: LabSession,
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
    val actions = guideActions(session, ui, viewed, current, setReview)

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
                    .padding(top = HEADER_TOP)
            ) {
                GuideHeader(session, ui, viewed, current, open, onTuck, dragModifier)
                GuideDivider()
                GuideBody(session, ui, viewed, current, frame, scroll, actions.any)
                if (actions.any) {
                    GuideDivider()
                    GuideFooter(actions, onContinue = { session.continueStep(ui.step) })
                }
            }
        }
        // The resize grip, quieter than any action, in the card's corner; the footer keeps clear
        // of it. It shows only while the learner is arranging the workspace, so the lab never
        // looks like a window manager.
        if (session.arranging) {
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
    session: LabSession,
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
                .padding(start = HEADER_START, end = Space.xxs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.xs),
        ) {
            // While the card goes into Puff-Puff or comes back out, the travelling Puff-Puff
            // stands in for this one.
            if (session.puffPuffOn)
                Box(Modifier.graphicsLayer { alpha = if (open.value >= OPEN) 1f else 0f }) {
                    if (current && !ui.completed && session.hints.count > 0)
                        TappableMascot(
                            ui.pose,
                            PUFF_IN_CARD,
                            session::toggleHint,
                            milestone = ui.step,
                        )
                    else Mascot(if (current) ui.pose else MascotPose.Focus, PUFF_IN_CARD)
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

@Composable
private fun GuideDivider() {
    HairlineDivider(Modifier.padding(end = Space.lg), start = Space.lg)
}

/** The strip above the header that holds the grab bar. */
internal val HANDLE_STRIP = 12.dp

/**
 * The card's inset above its grab bar, and the header row's inset before Puff-Puff. GuideOverlay
 * places the travelling Puff-Puff by the same two values, so the tuck lands exactly on the one in
 * the header.
 */
internal val HEADER_TOP = Space.xxs
internal val HEADER_START = Space.lg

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

/** The card's open spring has settled once it is this close to fully open. */
private const val OPEN = .999f

/** The soft settle as the card grows or shrinks with new text. */
private const val SETTLE_DAMPING = .85f
private const val SETTLE = 380f
