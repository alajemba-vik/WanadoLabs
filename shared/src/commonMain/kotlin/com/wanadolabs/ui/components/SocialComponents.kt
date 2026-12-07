package com.wanadolabs.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.wanadolabs.data.community.LabArtwork
import com.wanadolabs.data.identity.LearnerSummary
import com.wanadolabs.data.progression.Rank
import com.wanadolabs.ui.screens.account.components.PuffAvatar
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.problem_activity_sign_in
import wanadolabs.shared.generated.resources.problem_challenge_sign_in
import wanadolabs.shared.generated.resources.problem_community_sign_in
import wanadolabs.shared.generated.resources.problem_invitation_sign_in
import wanadolabs.shared.generated.resources.problem_league_sign_in
import wanadolabs.shared.generated.resources.problem_profile_sign_in
import wanadolabs.shared.generated.resources.problem_safety_sign_in
import wanadolabs.shared.generated.resources.social_accept
import wanadolabs.shared.generated.resources.social_copied
import wanadolabs.shared.generated.resources.social_copy_failed
import wanadolabs.shared.generated.resources.social_copy_link
import wanadolabs.shared.generated.resources.social_decline
import wanadolabs.shared.generated.resources.social_former
import wanadolabs.shared.generated.resources.social_loading
import wanadolabs.shared.generated.resources.social_place_nd
import wanadolabs.shared.generated.resources.social_place_rd
import wanadolabs.shared.generated.resources.social_place_shared
import wanadolabs.shared.generated.resources.social_place_shared_note
import wanadolabs.shared.generated.resources.social_place_st
import wanadolabs.shared.generated.resources.social_place_th
import wanadolabs.shared.generated.resources.social_rank_apprentice
import wanadolabs.shared.generated.resources.social_rank_curious_explorer
import wanadolabs.shared.generated.resources.social_rank_experimenter
import wanadolabs.shared.generated.resources.social_rank_grand_master
import wanadolabs.shared.generated.resources.social_rank_inventor
import wanadolabs.shared.generated.resources.social_rank_master_scientist
import wanadolabs.shared.generated.resources.social_rank_science_legend
import wanadolabs.shared.generated.resources.social_retry
import wanadolabs.shared.generated.resources.social_share
import wanadolabs.shared.generated.resources.social_sign_in
import wanadolabs.shared.generated.resources.social_you

/** The illustration a community lab's card shows: one of the approved pictures, never an upload. */
fun LabArtwork.illustration(): Illustration =
    when (this) {
        LabArtwork.CIRCUIT -> Illustration.Circuit
        LabArtwork.METER -> Illustration.Meter
        LabArtwork.COMPUTER -> Illustration.Computer
    }

/** The name of a scientific rank. */
fun Rank.label(): StringResource =
    when (this) {
        Rank.APPRENTICE -> Res.string.social_rank_apprentice
        Rank.CURIOUS_EXPLORER -> Res.string.social_rank_curious_explorer
        Rank.EXPERIMENTER -> Res.string.social_rank_experimenter
        Rank.INVENTOR -> Res.string.social_rank_inventor
        Rank.MASTER_SCIENTIST -> Res.string.social_rank_master_scientist
        Rank.GRAND_MASTER -> Res.string.social_rank_grand_master
        Rank.SCIENCE_LEGEND -> Res.string.social_rank_science_legend
    }

/**
 * A rank's insignia ([Rank.insignia] names its picture). The rank's name goes beside it as text.
 */
@Composable
fun RankArt(rank: Rank, modifier: Modifier = Modifier) {
    val bitmap = rememberIllustration(rank.insignia + ".png")
    if (bitmap == null) Box(modifier) else Image(bitmap, null, modifier)
}

/**
 * A learner's public name and Puff-Puff; "Former learner" when the account is gone. [name] replaces
 * the public name, such as "You" on the reader's own row.
 */
@Composable
fun LearnerName(
    learner: LearnerSummary?,
    modifier: Modifier = Modifier,
    name: String? = null,
) {
    Row(
        modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        PuffAvatar(learner?.displayName, Dim.iconTile, avatar = learner?.avatar)
        Txt(
            name ?: learner?.displayName ?: stringResource(Res.string.social_former),
            Type.bodyStrong,
        )
    }
}

/**
 * A page's loading line, or its [problem] with Try again ([retry]). A problem that only signing in
 * can solve (a share link opened while signed out) is said plainly, not in red, with a Sign in
 * button ([LocalSignIn]) in place of a Try again that could change nothing.
 */
@Composable
fun SocialProblem(
    problem: UiText?,
    loading: Boolean,
    retry: (() -> Unit)?,
) {
    val signIn = LocalSignIn.current
    when {
        loading -> Txt(stringResource(Res.string.social_loading), Type.body, Ink.ink2)
        problem != null ->
            Column(
                Modifier.fillMaxWidth().padding(vertical = Space.lg),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Space.md),
            ) {
                val needsAccount = problem.asksToSignIn()
                Txt(
                    problem.resolve(),
                    Type.body,
                    if (needsAccount) Ink.ink2 else Ink.bad,
                    align = TextAlign.Center,
                )
                when {
                    needsAccount && signIn != null ->
                        PushButton(stringResource(Res.string.social_sign_in), signIn)
                    needsAccount -> Unit
                    retry != null -> QuietButton(stringResource(Res.string.social_retry), retry)
                }
            }
    }
}

/** Opens sign-in, for a page whose content needs an account; provided by the navigation. */
val LocalSignIn = compositionLocalOf<(() -> Unit)?> { null }

/** True for the words that say an area needs an account, whichever area said them. */
private fun UiText.asksToSignIn(): Boolean = this is UiText.Resource && id in SIGN_IN_PROBLEMS

private val SIGN_IN_PROBLEMS =
    setOf(
        Res.string.problem_invitation_sign_in,
        Res.string.problem_profile_sign_in,
        Res.string.problem_challenge_sign_in,
        Res.string.problem_league_sign_in,
        Res.string.problem_community_sign_in,
        Res.string.problem_activity_sign_in,
        Res.string.problem_safety_sign_in,
    )

/** Accept and Decline for an invitation, side by side, the acceptance on the right. */
@Composable
fun InvitationAnswer(
    onAccept: () -> Unit,
    onDecline: () -> Unit,
    enabled: Boolean,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
        QuietButton(
            stringResource(Res.string.social_decline),
            onDecline,
            Modifier.weight(1f),
            enabled = enabled,
        )
        PushButton(
            stringResource(Res.string.social_accept),
            onAccept,
            Modifier.weight(1f),
            enabled = enabled,
        )
    }
}

/**
 * Where a row stands: its [place] (1 for first) and whether another row [shares] it, which reads
 * "=1st".
 */
data class Place(val place: Int, val shares: Boolean)

/** [places] as [Place]s, each marked when another row has the same place. */
fun placesOf(places: List<Int>): List<Place> {
    val counts = places.groupingBy { it }.eachCount()
    return places.map { Place(it, (counts[it] ?: 0) > 1) }
}

/** "1st", "2nd", "=3rd". */
@Composable
fun Place.label(): String {
    val ordinal =
        stringResource(
            when {
                place % 100 in 11..13 -> Res.string.social_place_th
                place % 10 == 1 -> Res.string.social_place_st
                place % 10 == 2 -> Res.string.social_place_nd
                place % 10 == 3 -> Res.string.social_place_rd
                else -> Res.string.social_place_th
            },
            place,
        )
    return if (shares) stringResource(Res.string.social_place_shared, ordinal) else ordinal
}

/** A challenge's total time as a clock reads it: "4:12", or "1:04:12" past an hour. */
fun Duration.clockLabel(): String {
    val seconds = inWholeSeconds
    val minutes = (seconds / 60) % 60
    val secs = (seconds % 60).toString().padStart(2, '0')
    val hours = seconds / 3600
    return if (hours > 0) "$hours:${minutes.toString().padStart(2, '0')}:$secs"
    else "$minutes:$secs"
}

/** Under standings with a shared place: what "=" means. */
@Composable
fun SharedPlaceNote(places: List<Place>) {
    if (places.any { it.shares })
        Txt(stringResource(Res.string.social_place_shared_note), Type.caption, Ink.ink2)
}

/**
 * One row of a standings list: the [place] (null where results aren't ranked), the learner ("You"
 * on the reader's [own] row, tinted like a selected item), an optional [detail] line and a [score].
 * [menu] (another learner's ⋯ button, [LearnerMenu]) ends the row; the reader's own row has none.
 */
@Composable
fun StandingRow(
    place: Place?,
    learner: LearnerSummary?,
    detail: String?,
    score: String,
    own: Boolean,
    menu: (@Composable () -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth()
            .background(if (own) Ink.selectedFill else Ink.surface)
            .padding(horizontal = Space.rowH, vertical = Space.rowV),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        if (place != null) Txt(place.label(), Type.number, modifier = Modifier.widthIn(min = PLACE))
        Column(Modifier.weight(1f)) {
            LearnerName(learner, name = if (own) stringResource(Res.string.social_you) else null)
            if (detail != null) Txt(detail, Type.caption, Ink.ink2)
        }
        Txt(score, Type.captionStrong)
        menu?.invoke()
    }
}

/** Room for "=10th", so names line up down the list. */
private val PLACE = 40.dp

/**
 * A share link, readable and selectable, with a button that copies it. Links point at the web app,
 * so anyone can open one; where WanadoLabs is installed it opens there instead.
 */
@Composable
fun ShareLinkDialog(link: String, onClose: () -> Unit) {
    var copied by remember(link) { mutableStateOf(false) }
    var failed by remember(link) { mutableStateOf(false) }
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    WorkshopDialog(stringResource(Res.string.social_share), onClose) {
        SelectionContainer { Txt(link, Type.body, Ink.brand) }
        PushButton(
            stringResource(if (copied) Res.string.social_copied else Res.string.social_copy_link),
            {
                scope.launch {
                    // A browser may refuse the clipboard; the link stays selectable to copy by
                    // hand, and the failure is said.
                    failed =
                        try {
                            clipboard.setClipEntry(plainTextClip(link))
                            false
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            true
                        }
                    copied = !failed
                }
            },
            Modifier.fillMaxWidth(),
        )
        if (failed) Txt(stringResource(Res.string.social_copy_failed), Type.caption, Ink.bad)
    }
}
