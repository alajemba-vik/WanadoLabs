package com.wanadolabs.ui.screens.onboarding.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wanadolabs.ui.components.BrandLockup
import com.wanadolabs.ui.components.BrandMark
import com.wanadolabs.ui.components.LocalCompact
import com.wanadolabs.ui.components.PushButton
import com.wanadolabs.ui.components.TalkBubble
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopProgress
import com.wanadolabs.ui.mascot.ExcitedMascot
import com.wanadolabs.ui.mascot.WelcomeMood
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Motion
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.action_skip
import wanadolabs.shared.generated.resources.onboarding_reply_hello_1
import wanadolabs.shared.generated.resources.onboarding_reply_hello_2
import wanadolabs.shared.generated.resources.onboarding_reply_lab_1
import wanadolabs.shared.generated.resources.onboarding_reply_lab_2
import wanadolabs.shared.generated.resources.onboarding_skip_label

/** How a piece of a welcome page comes in. */
enum class Arrival {
    /** Drops onto the bench and settles with a bounce (the art). */
    Drop,
    /** Pops open from its left edge (the speech bubble). */
    Pop,
    /** Rises gently into place (the words). */
    Rise,
}

/**
 * Brings a piece of the page in after [after], the way [from] says, so each page assembles itself
 * instead of just appearing. With reduced motion it is simply there.
 */
@Composable
fun Arrive(after: Duration, from: Arrival, content: @Composable () -> Unit) {
    val still = Motion.reduced
    val progress = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!still) {
            delay(after)
            progress.animateTo(
                1f,
                spring(
                    dampingRatio = if (from == Arrival.Rise) 1f else BOUNCE_DAMPING,
                    stiffness = ARRIVE_STIFFNESS,
                ),
            )
        }
    }
    Box(
        Modifier.graphicsLayer {
            val shown = progress.value
            val left = 1f - shown
            alpha = shown.coerceIn(0f, 1f)
            when (from) {
                Arrival.Drop -> {
                    translationY = -left * DROP_HEIGHT.toPx()
                    rotationZ = left * DROP_TILT
                }
                Arrival.Pop -> {
                    scaleX = POP_START + (1f - POP_START) * shown
                    scaleY = POP_START + (1f - POP_START) * shown
                    transformOrigin = TransformOrigin(0f, .5f)
                }
                Arrival.Rise -> translationY = left * RISE_HEIGHT.toPx()
            }
        }
    ) {
        content()
    }
}

private const val BOUNCE_DAMPING = .48f
private const val ARRIVE_STIFFNESS = 260f
private val DROP_HEIGHT = 60.dp
private const val DROP_TILT = -7f
private const val POP_START = .6f
private val RISE_HEIGHT = 18.dp

/**
 * The welcome's top bar: the brand, how far through the welcome the learner is ([progress], 0 to
 * 1), and Skip.
 */
@Composable
fun OnboardingTopBar(progress: Float, onSkip: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Space.screen, vertical = Space.md),
        horizontalArrangement = Arrangement.Center,
    ) {
        Row(
            Modifier.widthIn(max = BAR_WIDTH).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            // The brand stays put throughout the welcome, and the progress bar keeps one position
            // across it. A phone shows the mark alone so the bar keeps a useful length beside Skip.
            if (LocalCompact.current) BrandMark() else BrandLockup()
            WorkshopProgress(progress, Modifier.weight(1f))
            Txt(
                stringResource(Res.string.action_skip),
                Type.bodyStrong,
                Ink.brand,
                Modifier.clip(RoundedCornerShape(Dim.radiusSm))
                    .clickable(
                        role = Role.Button,
                        onClickLabel = stringResource(Res.string.onboarding_skip_label),
                        onClick = onSkip,
                    )
                    .heightIn(min = Dim.touch)
                    .padding(horizontal = Space.md, vertical = Space.md),
            )
        }
    }
}

/**
 * An excited Puff-Puff with a real speech bubble pointing at him. Tapping him makes him spin and
 * say one of a few replies for his [mood], before he goes back to [text].
 */
@Composable
fun PuffSays(
    text: String,
    modifier: Modifier,
    mood: WelcomeMood,
    size: Dp,
) {
    val replies =
        when (mood) {
            WelcomeMood.Hello ->
                listOf(
                    stringResource(Res.string.onboarding_reply_hello_1),
                    stringResource(Res.string.onboarding_reply_hello_2),
                )
            WelcomeMood.Attentive ->
                listOf(
                    stringResource(Res.string.onboarding_reply_lab_1),
                    stringResource(Res.string.onboarding_reply_lab_2),
                )
        }
    // Which reply is showing, or NO_REPLY.
    var reply by rememberSaveable(mood) { mutableIntStateOf(NO_REPLY) }
    // A reply is a small moment, not replacement copy: it returns to the page's own line.
    LaunchedEffect(reply) {
        if (reply != NO_REPLY) {
            delay(REPLY_SHOWN)
            reply = NO_REPLY
        }
    }
    // The tail starts at the bubble edge, so a small gap leaves its point close to Puff-Puff
    // without crowding his fins. Keeping the pair centred makes it read as one conversation, not
    // two columns.
    Row(
        modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.sm, Alignment.CenterHorizontally),
    ) {
        ExcitedMascot(size, mood = mood, onTap = { reply = (reply + 1) % replies.size })
        TalkBubble(
            if (reply != NO_REPLY) replies[reply] else text,
            // Puff-Puff's fin sits inset from his layout bounds; pull the bubble back so its tail
            // lands near the visible fin rather than leaving a detached-looking gutter.
            Modifier.offset(x = -FIN_INSET)
                .weight(1f, fill = false)
                .align(Alignment.CenterVertically)
                .semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

private const val NO_REPLY = -1
private val REPLY_SHOWN = 3.6.seconds
private val FIN_INSET = 14.dp

/**
 * The next-step button along the bottom: right-aligned on wide screens, full width on phones. No
 * divider above it: on a plain page the button itself marks the end of the content, as in most
 * mobile apps.
 */
@Composable
fun OnboardingBottomBar(action: String, onAction: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Space.screen, vertical = Space.lg),
        horizontalArrangement = Arrangement.Center,
    ) {
        Row(
            Modifier.widthIn(max = BAR_WIDTH).fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            PushButton(action, onAction, Modifier.widthIn(min = BUTTON_MIN_WIDTH))
        }
    }
}

/** The widest the top and bottom bars' content grows on a large screen. */
private val BAR_WIDTH = 1040.dp
private val BUTTON_MIN_WIDTH = 200.dp
