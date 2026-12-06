package com.wanadolabs.ui.screens.lab.components

import androidx.compose.animation.core.animateIntAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import com.wanadolabs.core.lab.LabRunner
import com.wanadolabs.data.progression.RewardPolicy
import com.wanadolabs.ui.components.Callout
import com.wanadolabs.ui.components.DIALOG_WIDTH_EXPANDED
import com.wanadolabs.ui.components.FloatingCard
import com.wanadolabs.ui.components.Illustration
import com.wanadolabs.ui.components.LocalExpanded
import com.wanadolabs.ui.components.PushButton
import com.wanadolabs.ui.components.QuietButton
import com.wanadolabs.ui.components.StarRow
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopAction
import com.wanadolabs.ui.components.WorkshopArt
import com.wanadolabs.ui.components.rememberEntrance
import com.wanadolabs.ui.components.resolve
import com.wanadolabs.ui.mascot.Mascot
import com.wanadolabs.ui.mascot.MascotPose
import com.wanadolabs.ui.screens.lab.LabFinish
import com.wanadolabs.ui.screens.lab.LabSession
import com.wanadolabs.ui.screens.lab.LabUi
import com.wanadolabs.ui.screens.lab.ResultSubmission
import com.wanadolabs.ui.screens.lab.dismissResult
import com.wanadolabs.ui.screens.lab.puffPuffOn
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Motion
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import kotlin.time.Duration.Companion.milliseconds
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.guide_lab_complete
import wanadolabs.shared.generated.resources.guide_tidy_up
import wanadolabs.shared.generated.resources.result_back_home
import wanadolabs.shared.generated.resources.result_back_to_studio
import wanadolabs.shared.generated.resources.result_back_to_workshop
import wanadolabs.shared.generated.resources.result_brilliant
import wanadolabs.shared.generated.resources.result_hints
import wanadolabs.shared.generated.resources.result_inspect
import wanadolabs.shared.generated.resources.result_mistakes
import wanadolabs.shared.generated.resources.result_next_lab
import wanadolabs.shared.generated.resources.result_replay
import wanadolabs.shared.generated.resources.result_star_rule
import wanadolabs.shared.generated.resources.result_stars
import wanadolabs.shared.generated.resources.result_takeaway
import wanadolabs.shared.generated.resources.result_why_both
import wanadolabs.shared.generated.resources.result_why_hints
import wanadolabs.shared.generated.resources.result_why_mistakes
import wanadolabs.shared.generated.resources.result_xp
import wanadolabs.shared.generated.resources.safety_intro_complete
import wanadolabs.shared.generated.resources.safety_intro_continue
import wanadolabs.shared.generated.resources.social_pending
import wanadolabs.shared.generated.resources.social_retry

/**
 * The end of a lab. It says one thing worth keeping (the lab's takeaway), shows the stars, and
 * offers the next step. Everything else (saving, how stars are earned when all three are already
 * won) stays out of the way.
 *
 * The card sits beside the finished build on a wide screen and below it on a tall one, and the
 * bench frames the build in the space left, undimmed: the lit LED or the booted PC is the reward.
 * It starts at [veilTop], below the top bar, so the learner can still leave the lab or open its
 * options. In a short landscape window the card lays out in two columns so nothing needs scrolling.
 * Its main button, named for [finish], calls [onFinish].
 */
@Composable
internal fun ResultSheet(
    session: LabSession,
    ui: LabUi,
    finish: LabFinish,
    onFinish: () -> Unit,
    veilTop: Dp,
) {
    val entrance = rememberEntrance(ENTER)
    val expanded = LocalExpanded.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // The card sits beside the finished work on a wide screen and below it on a tall one; the
        // bench frames the work in the half left free, undimmed, so the result is in view.
        val beside = maxWidth > maxHeight
        LaunchedEffect(beside) { session.director.frameResult(beside) }
        Box(
            Modifier.matchParentSize().padding(top = veilTop).pointerInput(Unit) {
                detectTapGestures {}
            }
        )
        val sideways = beside && maxHeight < SIDEWAYS_HEIGHT && maxWidth >= SIDEWAYS_MIN_SCREEN
        val inner =
            Modifier.verticalScroll(rememberScrollState())
                .padding(if (sideways) Space.lg else Space.xl)
        val actions = @Composable { ResultActions(session, ui, finish, onFinish) }
        val takeaway =
            @Composable {
                Callout(
                    session.lab.learned,
                    label = stringResource(Res.string.result_takeaway),
                    style = Type.body,
                )
            }
        val cardWidth =
            when {
                sideways -> SIDEWAYS_WIDTH
                expanded -> DIALOG_WIDTH_EXPANDED
                else -> PHONE_WIDTH
            }
        FloatingCard(
            Modifier.align(if (beside) Alignment.CenterEnd else Alignment.BottomCenter)
                .safeDrawingPadding()
                .padding(Space.lg)
                .widthIn(max = if (beside) min(cardWidth, maxWidth * CARD_SHARE) else cardWidth)
                .fillMaxWidth()
                .heightIn(max = if (beside) maxHeight else maxHeight * CARD_SHARE),
            sheet = true,
            tint = Ink.paper,
            entrance = entrance,
        ) {
            if (sideways)
                Row(
                    inner,
                    horizontalArrangement = Arrangement.spacedBy(Space.xl),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        Modifier.weight(SIDEWAYS_SCORE_SHARE),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(Space.sm),
                    ) {
                        Celebration(session, compact = true)
                        ResultScore(session, ui)
                    }
                    Column(
                        Modifier.weight(1f - SIDEWAYS_SCORE_SHARE),
                        verticalArrangement = Arrangement.spacedBy(Space.md),
                    ) {
                        takeaway()
                        actions()
                    }
                }
            else
                Column(
                    inner,
                    verticalArrangement = Arrangement.spacedBy(Space.md),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Celebration(session, compact = false)
                    ResultScore(session, ui)
                    takeaway()
                    actions()
                }
        }
    }
}

/** The headline, the stars with the XP counting up, and which star was missed, if one was. */
@Composable
private fun ResultScore(session: LabSession, ui: LabUi) {
    if (session.info.induction) {
        Txt(
            stringResource(Res.string.safety_intro_complete),
            Type.displayLg,
            align = TextAlign.Center,
        )
        return
    }
    var counting by remember { mutableStateOf(Motion.reduced) }
    LaunchedEffect(Unit) { counting = true }
    val allStars = ui.stars == LabRunner.MAX_STARS
    Txt(
        stringResource(
            if (allStars) Res.string.result_brilliant else Res.string.guide_lab_complete
        ),
        Type.displayLg,
        align = TextAlign.Center,
    )
    val xp by
        animateIntAsState(
            if (counting) ui.stars * RewardPolicy.XP_PER_STAR else 0,
            Motion.tween(XP_COUNT),
        )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        StarRow(ui.stars, STAR, reveal = true)
        if (session.earnsXp)
            Txt(stringResource(Res.string.result_xp, xp), Type.number, Ink.glowDark)
    }
    // Only say how stars are earned when one was missed: what cost it, then the rule.
    if (!allStars) {
        Txt(starsWhy(ui), Type.body, Ink.ink2, align = TextAlign.Center)
        Txt(
            stringResource(Res.string.result_star_rule),
            Type.caption,
            Ink.muted,
            align = TextAlign.Center,
        )
    }
}

/** "2 stars: you used a hint." Names what cost the missing stars. */
@Composable
private fun starsWhy(ui: LabUi): String {
    val stars = pluralStringResource(Res.plurals.result_stars, ui.stars, ui.stars)
    val hints = pluralStringResource(Res.plurals.result_hints, ui.hintsUsed, ui.hintsUsed)
    val mistakes = pluralStringResource(Res.plurals.result_mistakes, ui.mistakes, ui.mistakes)
    return when {
        ui.mistakes == 0 -> stringResource(Res.string.result_why_hints, stars, hints)
        ui.hintsUsed == 0 -> stringResource(Res.string.result_why_mistakes, stars, mistakes)
        else -> stringResource(Res.string.result_why_both, stars, hints, mistakes)
    }
}

/**
 * The usual order: the one primary action (where [finish] leads) full width, the secondary actions
 * sharing a row under it.
 */
@Composable
private fun ResultActions(
    session: LabSession,
    ui: LabUi,
    finish: LabFinish,
    onFinish: () -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        val submission = session.socialCompletion
        when (val state = submission?.state) {
            ResultSubmission.Sending,
            ResultSubmission.NotStarted ->
                Txt(stringResource(Res.string.social_pending), Type.caption, Ink.ink2)
            is ResultSubmission.Failed -> {
                Txt(state.problem.resolve(), Type.caption, Ink.bad)
                PushButton(
                    stringResource(Res.string.social_retry),
                    submission::retry,
                    Modifier.fillMaxWidth(),
                )
            }
            ResultSubmission.Confirmed,
            null -> WorkshopAction(stringResource(finish.label), onFinish, Modifier.fillMaxWidth())
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            if (submission == null)
                QuietButton(
                    stringResource(Res.string.result_replay),
                    session::restart,
                    Modifier.weight(1f),
                )
            QuietButton(
                stringResource(
                    if ((ui.tidyLeft ?: 0) > 0) Res.string.guide_tidy_up
                    else Res.string.result_inspect
                ),
                session::dismissResult,
                Modifier.weight(1f),
            )
        }
    }
}

/** The words on the result's main button. */
private val LabFinish.label: StringResource
    get() =
        when (this) {
            is LabFinish.NextLab -> Res.string.result_next_lab
            LabFinish.BackToWorkshop -> Res.string.result_back_to_workshop
            LabFinish.Home -> Res.string.result_back_home
            LabFinish.BackToStudio -> Res.string.result_back_to_studio
            is LabFinish.BackToSocial -> action
            LabFinish.NextInSequence -> Res.string.result_next_lab
            LabFinish.BackToLab -> Res.string.safety_intro_continue
        }

/** The earned badge on a quiet glow, with Puff-Puff cheering beside it. */
@Composable
private fun Celebration(session: LabSession, compact: Boolean) {
    val puffPuff = session.puffPuffOn
    val art = if (compact) BADGE_COMPACT else BADGE
    Box(
        Modifier.size(if (compact) STAGE_COMPACT else STAGE),
        contentAlignment = Alignment.Center,
    ) {
        // A quiet glow gives the badge a stage without turning the result into a game splash.
        Box(
            Modifier.size(art * GLOW_SHARE)
                .clip(CircleShape)
                .background(Ink.glow.copy(alpha = GLOW_ALPHA))
        )
        WorkshopArt(
            if (session.info.induction) Illustration.SafetyBadge else Illustration.Badge,
            Modifier.size(art).align(if (puffPuff) Alignment.CenterStart else Alignment.Center),
        )
        if (puffPuff)
            Mascot(
                MascotPose.Cheer,
                art * PUFF_SHARE,
                Modifier.align(Alignment.BottomEnd),
                celebrate = true,
            )
    }
}

private val ENTER = 215.milliseconds
private val XP_COUNT = 420.milliseconds
private val STAR = 30.dp
/**
 * The most of the screen the card takes (its width beside the work, its height below it); the bench
 * frames the finished work in the rest ([CameraDirector.frameResult]).
 */
private const val CARD_SHARE = .5f
/**
 * A landscape window shorter than this lays the result out in two columns. Taller than the app's
 * sideways phone height, so a short tablet window gets the two columns too.
 */
private val SIDEWAYS_HEIGHT = 560.dp
private val SIDEWAYS_WIDTH = 760.dp
private val PHONE_WIDTH = 470.dp
/** The narrowest screen whose free half takes the two-column card. */
private val SIDEWAYS_MIN_SCREEN = SIDEWAYS_WIDTH / CARD_SHARE
private const val SIDEWAYS_SCORE_SHARE = .42f
/** The badge, and the stage it stands on with Puff-Puff; smaller in the two-column layout. */
private val BADGE = 106.dp
private val BADGE_COMPACT = 84.dp
private val STAGE = DpSize(180.dp, 114.dp)
private val STAGE_COMPACT = DpSize(150.dp, 92.dp)
private const val GLOW_SHARE = .9f
private const val GLOW_ALPHA = .20f
private const val PUFF_SHARE = .83f
