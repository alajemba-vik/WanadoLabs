package com.wanadolabs.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import com.wanadolabs.data.community.LabArtwork
import com.wanadolabs.data.identity.LearnerSummary
import com.wanadolabs.data.progression.Rank
import com.wanadolabs.ui.screens.account.components.PuffAvatar
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.social_accept
import wanadolabs.shared.generated.resources.social_copied
import wanadolabs.shared.generated.resources.social_copy_failed
import wanadolabs.shared.generated.resources.social_copy_link
import wanadolabs.shared.generated.resources.social_decline
import wanadolabs.shared.generated.resources.social_former
import wanadolabs.shared.generated.resources.social_loading
import wanadolabs.shared.generated.resources.social_rank_apprentice
import wanadolabs.shared.generated.resources.social_rank_curious_explorer
import wanadolabs.shared.generated.resources.social_rank_experimenter
import wanadolabs.shared.generated.resources.social_rank_grand_master
import wanadolabs.shared.generated.resources.social_rank_inventor
import wanadolabs.shared.generated.resources.social_rank_master_scientist
import wanadolabs.shared.generated.resources.social_rank_science_legend
import wanadolabs.shared.generated.resources.social_retry
import wanadolabs.shared.generated.resources.social_share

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

/** A learner's public name and Puff-Puff; "Former learner" when the account is gone. */
@Composable
fun LearnerName(learner: LearnerSummary?, modifier: Modifier = Modifier) {
    Row(
        modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        PuffAvatar(learner?.displayName, Dim.iconTile, avatar = learner?.avatar)
        Txt(learner?.displayName ?: stringResource(Res.string.social_former), Type.bodyStrong)
    }
}

/** What a social page says while it reads, or its failure with a way to try again. */
@Composable
fun SocialProblem(
    problem: UiText?,
    loading: Boolean,
    retry: () -> Unit,
) {
    when {
        loading -> Txt(stringResource(Res.string.social_loading), Type.body, Ink.ink2)
        problem != null -> {
            Txt(problem.resolve(), Type.body, Ink.bad)
            QuietButton(stringResource(Res.string.social_retry), retry)
        }
    }
}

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
 * One row of a standings list: the [place] (null where results aren't ranked), the learner, an
 * optional [detail] line and a [score]. The reader's own row is [own], tinted like a selected item.
 * [actions] (challenge, safety) sit under the row.
 */
@Composable
fun StandingRow(
    place: Int?,
    learner: LearnerSummary?,
    detail: String?,
    score: String,
    own: Boolean,
    actions: @Composable () -> Unit = {},
) {
    Column(
        Modifier.fillMaxWidth()
            .background(if (own) Ink.selectedFill else Ink.surface)
            .padding(horizontal = Space.rowH, vertical = Space.rowV),
        verticalArrangement = Arrangement.spacedBy(Space.xs),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            if (place != null) Txt(place.toString(), Type.number)
            Column(Modifier.weight(1f)) {
                LearnerName(learner)
                if (detail != null) Txt(detail, Type.caption, Ink.ink2)
            }
            Txt(score, Type.captionStrong)
        }
        actions()
    }
}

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
