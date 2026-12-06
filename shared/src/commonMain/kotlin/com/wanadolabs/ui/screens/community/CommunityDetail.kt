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
import com.wanadolabs.data.identity.LearnerSummary
import com.wanadolabs.data.link.ShareLink
import com.wanadolabs.data.safety.ReportReason
import com.wanadolabs.data.safety.SafetyPolicy
import com.wanadolabs.ui.components.*
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.*

/** A lab's full description and permissions, with its play/save actions outside the scroller. */
@Composable
internal fun ColumnScope.CommunityDetail(
    detail: CommunityLabDetail,
    author: LearnerSummary?,
    state: CommunityUiState,
    model: CommunityViewModel,
    onPlay: (String) -> Unit,
    onAccount: () -> Unit,
    onChallenge: (String) -> Unit,
) {
    val card = detail.card
    val permissions = detail.viewer.permissions
    var sharing by remember { mutableStateOf(false) }
    var reporting by remember { mutableStateOf(false) }
    Column(
        Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        PaddedCard(tint = WorkshopLook.forField(card.workshop.fieldId).tint) {
            WorkshopArt(card.artwork.illustration(), Modifier.fillMaxWidth().height(HERO_ART))
            Txt(card.title, Type.displayLg)
            LearnerName(author)
            Txt(stringResource(Res.string.social_steps, card.stepCount), Type.caption, Ink.ink2)
        }
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.sm),
        ) {
            LabLikeButton(
                detail.viewer.liked,
                card.stats.likes,
                state.likeMoment,
                LabPermission.LIKE in permissions && !state.changing,
                model::toggleLike,
            )
            GlyphIcon(Glyph.Bookmark, Dim.iconSm, Ink.muted)
            Txt(card.stats.saves.toString(), Type.caption, Ink.ink2, Modifier.weight(1f))
            if (detail.visibility != com.wanadolabs.data.community.LabVisibility.PRIVATE)
                CircleButton(
                    stringResource(Res.string.social_share),
                    Glyph.Share,
                    { sharing = true },
                    fill = Ink.surfaceMuted,
                )
        }
        Txt(stringResource(Res.string.social_about), Type.title)
        Txt(
            detail.description?.takeIf { it.isNotBlank() }
                ?: card.summary.ifBlank {
                    stringResource(Res.string.social_no_description)
                },
            Type.body,
            Ink.ink2,
        )
        if (detail.objectives.isNotEmpty()) {
            Txt(stringResource(Res.string.social_objectives), Type.title)
            detail.objectives.forEach {
                Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    GlyphIcon(Glyph.Check, Dim.iconSm, Ink.mintDark)
                    Txt(it, Type.body, Ink.ink2, Modifier.weight(1f))
                }
            }
        }
        if (
            LabPermission.START in permissions &&
                detail.visibility != com.wanadolabs.data.community.LabVisibility.PRIVATE &&
                !(LabPermission.EDIT in permissions &&
                    detail.status ==
                        com.wanadolabs.data.community.PublicationStatus.PENDING_MODERATION &&
                    detail.visibility == com.wanadolabs.data.community.LabVisibility.PUBLIC)
        )
            LinkButton(
                stringResource(Res.string.social_custom_challenge),
                { model.challenge(onChallenge) },
            )
        if (LabPermission.REPORT in permissions)
            LinkButton(
                stringResource(Res.string.social_report),
                { reporting = true },
                style = Type.captionStrong,
            )
        if (LabPermission.REPORT in permissions)
            LearnerSafetyLink(card.authorId) {
                model.refresh()
                model.select(card.id, force = true)
            }
    }
    state.notice?.let { Txt(it.resolve(), Type.caption, Ink.ink2) }
    if (!model.signedIn)
        PushButton(
            stringResource(Res.string.social_sign_in_continue),
            onAccount,
            Modifier.fillMaxWidth(),
        )
    else {
        PushButton(
            stringResource(Res.string.social_start),
            { onPlay(card.id) },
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
    if (sharing) ShareLinkDialog(ShareLink.Lab(card.id).url) { sharing = false }
    if (reporting)
        ReportLabDialog({ reporting = false }) { reason, note ->
            model.report(reason, note)
            reporting = false
        }
}

private val HERO_ART = 124.dp

@Composable
private fun ReportLabDialog(onClose: () -> Unit, onSend: (ReportReason, String) -> Unit) {
    var reason by remember { mutableStateOf(ReportReason.INAPPROPRIATE) }
    var note by remember { mutableStateOf("") }
    WorkshopDialog(stringResource(Res.string.social_report), onClose) {
        Txt(stringResource(Res.string.social_report_reason), Type.body)
        SegmentedSwitch(
            listOf(ReportReason.INAPPROPRIATE, ReportReason.MISLEADING_SCIENCE),
            reason,
            {
                stringResource(
                    if (it == ReportReason.INAPPROPRIATE) Res.string.social_report_inappropriate
                    else Res.string.social_report_misleading
                )
            },
            { reason = it },
            Modifier.fillMaxWidth(),
        )
        TextInput(
            "",
            note,
            { note = it.take(SafetyPolicy.REPORT_NOTE_MAX) },
            Modifier.fillMaxWidth(),
            minLines = 3,
            maxLines = 8,
        )
        PushButton(
            stringResource(Res.string.social_send_report),
            { onSend(reason, note) },
            Modifier.fillMaxWidth(),
        )
    }
}
