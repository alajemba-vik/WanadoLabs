package com.wanadolabs.ui.screens.community

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.wanadolabs.data.community.CommunityLabDetail
import com.wanadolabs.data.community.LabPermission
import com.wanadolabs.data.community.LabVisibility
import com.wanadolabs.data.community.PublicationStatus
import com.wanadolabs.data.identity.LearnerSummary
import com.wanadolabs.data.link.ShareLink
import com.wanadolabs.data.safety.ReportKind
import com.wanadolabs.ui.components.CircleButton
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.GlyphIcon
import com.wanadolabs.ui.components.LabLikeButton
import com.wanadolabs.ui.components.LearnerName
import com.wanadolabs.ui.components.LearnerSafetyLink
import com.wanadolabs.ui.components.LinkButton
import com.wanadolabs.ui.components.PaddedCard
import com.wanadolabs.ui.components.PushButton
import com.wanadolabs.ui.components.QuietButton
import com.wanadolabs.ui.components.ReportDialog
import com.wanadolabs.ui.components.ShareLinkDialog
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopArt
import com.wanadolabs.ui.components.WorkshopLook
import com.wanadolabs.ui.components.illustration
import com.wanadolabs.ui.components.resolve
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.social_about
import wanadolabs.shared.generated.resources.social_custom_challenge
import wanadolabs.shared.generated.resources.social_more_actions
import wanadolabs.shared.generated.resources.social_no_description
import wanadolabs.shared.generated.resources.social_objectives
import wanadolabs.shared.generated.resources.social_report
import wanadolabs.shared.generated.resources.social_save
import wanadolabs.shared.generated.resources.social_saved
import wanadolabs.shared.generated.resources.social_share
import wanadolabs.shared.generated.resources.social_sign_in_continue
import wanadolabs.shared.generated.resources.social_start
import wanadolabs.shared.generated.resources.social_steps

/**
 * A community lab's page: its card, likes and saves, the full description and objectives, and
 * reporting. Start and Save stay below the scrolling part, always in reach.
 */
@Composable
internal fun ColumnScope.CommunityDetail(
    detail: CommunityLabDetail,
    author: LearnerSummary?,
    state: CommunityUiState,
    model: CommunityViewModel,
    actions: CommunityActions,
) {
    var reporting by remember { mutableStateOf(false) }
    var more by remember { mutableStateOf(false) }
    val canReport = LabPermission.REPORT in detail.viewer.permissions
    Column(
        Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        DetailCard(detail, author)
        Reactions(detail, state, model, onMore = if (canReport) ({ more = !more }) else null)
        // Reporting and learner safety wait behind the More button, out of the page's way.
        if (canReport && more) {
            LinkButton(
                stringResource(Res.string.social_report),
                { reporting = true },
                style = Type.captionStrong,
            )
            if (author != null)
                LearnerSafetyLink(detail.card.authorId, author.displayName) {
                    model.refresh()
                    model.select(detail.card.id, force = true)
                }
        }
        About(detail)
        if (detail.canChallenge)
            QuietButton(
                stringResource(Res.string.social_custom_challenge),
                { model.challenge(actions.onChallenge) },
                Modifier.fillMaxWidth(),
            )
    }
    state.notice?.let { Txt(it.resolve(), Type.caption, Ink.ink2) }
    StartAndSave(detail, state, model, actions)
    if (reporting)
        ReportDialog(
            stringResource(Res.string.social_report),
            ReportKind.LAB,
            state.changing,
            null,
            { reason, note ->
                model.report(reason, note)
                reporting = false
            },
            { reporting = false },
        )
}

/** Where a community page leads: play the lab, sign in, open a new challenge. */
internal class CommunityActions(
    val onPlay: (String) -> Unit,
    val onAccount: () -> Unit,
    val onChallenge: (String) -> Unit,
)

/**
 * Whether a challenge can be made with this lab: the reader can start it, it is shared, and it is
 * not the author's own lab still waiting for review.
 */
private val CommunityLabDetail.canChallenge: Boolean
    get() {
        val ownAwaitingReview =
            LabPermission.EDIT in viewer.permissions &&
                status == PublicationStatus.PENDING_MODERATION &&
                visibility == LabVisibility.PUBLIC
        return LabPermission.START in viewer.permissions &&
            visibility != LabVisibility.PRIVATE &&
            !ownAwaitingReview
    }

@Composable
private fun DetailCard(detail: CommunityLabDetail, author: LearnerSummary?) {
    val card = detail.card
    PaddedCard(tint = WorkshopLook.forField(card.workshop.fieldId).tint) {
        WorkshopArt(card.artwork.illustration(), Modifier.fillMaxWidth().height(HERO_ART))
        Txt(card.title, Type.displayLg)
        LearnerName(author)
        Txt(
            pluralStringResource(Res.plurals.social_steps, card.stepCount, card.stepCount),
            Type.caption,
            Ink.ink2,
        )
    }
}

/** The like button, the save count, the share button and the More button ([onMore]). */
@Composable
private fun Reactions(
    detail: CommunityLabDetail,
    state: CommunityUiState,
    model: CommunityViewModel,
    onMore: (() -> Unit)?,
) {
    var sharing by remember { mutableStateOf(false) }
    val card = detail.card
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        LabLikeButton(
            detail.viewer.liked,
            card.stats.likes,
            state.likeMoment,
            LabPermission.LIKE in detail.viewer.permissions && !state.changing,
            model::toggleLike,
        )
        GlyphIcon(Glyph.Bookmark, Dim.iconSm, Ink.muted)
        Txt(card.stats.saves.toString(), Type.caption, Ink.ink2, Modifier.weight(1f))
        if (detail.visibility != LabVisibility.PRIVATE)
            CircleButton(
                stringResource(Res.string.social_share),
                Glyph.Share,
                { sharing = true },
                fill = Ink.surfaceMuted,
            )
        onMore?.let {
            CircleButton(
                stringResource(Res.string.social_more_actions),
                Glyph.More,
                it,
                fill = Ink.surfaceMuted,
            )
        }
    }
    if (sharing) ShareLinkDialog(ShareLink.Lab(card.id).url) { sharing = false }
}

@Composable
private fun About(detail: CommunityLabDetail) {
    Txt(stringResource(Res.string.social_about), Type.title)
    Txt(
        detail.description?.takeIf { it.isNotBlank() }
            ?: detail.card.summary.ifBlank { stringResource(Res.string.social_no_description) },
        Type.body,
        Ink.ink2,
    )
    if (detail.objectives.isEmpty()) return
    Txt(stringResource(Res.string.social_objectives), Type.title)
    detail.objectives.forEach {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            GlyphIcon(Glyph.Check, Dim.iconSm, Ink.mintDark)
            Txt(it, Type.body, Ink.ink2, Modifier.weight(1f))
        }
    }
}

@Composable
private fun StartAndSave(
    detail: CommunityLabDetail,
    state: CommunityUiState,
    model: CommunityViewModel,
    actions: CommunityActions,
) {
    if (!model.signedIn) {
        PushButton(
            stringResource(Res.string.social_sign_in_continue),
            actions.onAccount,
            Modifier.fillMaxWidth(),
        )
        return
    }
    val permissions = detail.viewer.permissions
    PushButton(
        stringResource(Res.string.social_start),
        { actions.onPlay(detail.card.id) },
        Modifier.fillMaxWidth(),
        enabled = LabPermission.START in permissions && !state.changing,
    )
    if (LabPermission.SAVE in permissions)
        QuietButton(
            stringResource(
                if (detail.viewer.saved) Res.string.social_saved else Res.string.social_save
            ),
            model::toggleSave,
            Modifier.fillMaxWidth(),
            enabled = !state.changing,
        )
}

private val HERO_ART = 124.dp
