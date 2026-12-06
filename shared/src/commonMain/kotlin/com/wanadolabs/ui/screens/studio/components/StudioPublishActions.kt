package com.wanadolabs.ui.screens.studio.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.wanadolabs.data.community.CommunityLimits
import com.wanadolabs.data.community.LabVisibility
import com.wanadolabs.data.link.ShareLink
import com.wanadolabs.ui.components.CircleButton
import com.wanadolabs.ui.components.DialogActions
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.Pill
import com.wanadolabs.ui.components.PushButton
import com.wanadolabs.ui.components.QuietButton
import com.wanadolabs.ui.components.ShareLinkDialog
import com.wanadolabs.ui.components.TextInput
import com.wanadolabs.ui.components.Tone
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopDialog
import com.wanadolabs.ui.components.label
import com.wanadolabs.ui.components.resolve
import com.wanadolabs.ui.screens.library.MineStatus
import com.wanadolabs.ui.screens.library.label
import com.wanadolabs.ui.screens.library.tone
import com.wanadolabs.ui.screens.studio.StudioViewModel
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.library_older_version
import wanadolabs.shared.generated.resources.social_cancel
import wanadolabs.shared.generated.resources.social_custom_challenge
import wanadolabs.shared.generated.resources.social_publish
import wanadolabs.shared.generated.resources.social_publish_confirm_withdraw
import wanadolabs.shared.generated.resources.social_publish_note
import wanadolabs.shared.generated.resources.social_publish_public
import wanadolabs.shared.generated.resources.social_publish_stop
import wanadolabs.shared.generated.resources.social_publish_withdraw
import wanadolabs.shared.generated.resources.social_save_first
import wanadolabs.shared.generated.resources.social_share
import wanadolabs.shared.generated.resources.social_share_unlisted
import wanadolabs.shared.generated.resources.social_summary
import wanadolabs.shared.generated.resources.studio_title

/**
 * Sharing the open saved lab from Lab Studio's preview: where it stands (status chips) with the
 * share button, Publish (to the Library, after review, or by link), and challenging friends with it
 * on its page in the Library. Only a saved lab with no unsaved changes can be shared.
 */
@Composable
internal fun StudioPublishActions(
    model: StudioViewModel,
    signedIn: Boolean,
    locked: Boolean,
    onOpenCommunity: (String) -> Unit,
) {
    val session = model.session
    val publishing = model.publishing
    if (!signedIn || session.lab == null) return
    var open by remember(session.savedId) { mutableStateOf(false) }
    var share by remember(session.savedId) { mutableStateOf(false) }
    var confirmWithdraw by remember(session.savedId) { mutableStateOf(false) }
    val publication = publishing.publication
    Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        publication?.let {
            SharingStatus(
                MineStatus.of(it),
                olderVersionShared = publishing.hasUnsharedChanges,
                onShare = if (it.linkWorks) ({ share = true }) else null,
            )
        }
        publishing.problem?.let { Txt(it.resolve(), Type.caption, Ink.bad) }
        QuietButton(
            stringResource(Res.string.social_publish),
            { open = true },
            Modifier.fillMaxWidth(),
            enabled =
                !locked && !publishing.busy && !session.unsaved && session.savedId.isNotBlank(),
        )
        if (session.unsaved || session.savedId.isBlank())
            Txt(stringResource(Res.string.social_save_first), Type.caption, Ink.ink2)
        if (publication?.linkWorks == true)
            QuietButton(
                stringResource(Res.string.social_custom_challenge),
                { onOpenCommunity(publication.id) },
                Modifier.fillMaxWidth(),
            )
    }
    if (open)
        PublishDialog(
            model,
            onClose = { open = false },
            onWithdraw = {
                open = false
                confirmWithdraw = true
            },
        )
    if (share && publication?.linkWorks == true)
        ShareLinkDialog(ShareLink.Lab(publication.id).url) { share = false }
    if (confirmWithdraw)
        WorkshopDialog(
            stringResource(Res.string.social_publish_withdraw),
            { confirmWithdraw = false },
        ) {
            Txt(stringResource(Res.string.social_publish_confirm_withdraw), Type.body)
            DialogActions(
                primary = stringResource(Res.string.social_publish_withdraw),
                onPrimary = {
                    model.withdraw()
                    confirmWithdraw = false
                },
                secondary = stringResource(Res.string.social_cancel),
                onSecondary = { confirmWithdraw = false },
                destructive = true,
            )
        }
}

/** The listing to publish (title and summary), and how to share it or stop sharing it. */
@Composable
private fun PublishDialog(model: StudioViewModel, onClose: () -> Unit, onWithdraw: () -> Unit) {
    val publishing = model.publishing
    val initial = publishing.startingListing() ?: return
    val publication = publishing.publication
    var title by remember(initial.title) { mutableStateOf(initial.title) }
    var summary by remember(initial.summary) { mutableStateOf(initial.summary) }
    val listing = initial.copy(title = title.trim(), summary = summary.trim())
    val ready = !publishing.busy && title.trim().length >= CommunityLimits.TITLE_MIN
    WorkshopDialog(stringResource(Res.string.social_publish), onClose) {
        TextInput(
            stringResource(Res.string.studio_title),
            title,
            { title = it.take(CommunityLimits.TITLE_MAX) },
            Modifier.fillMaxWidth(),
            enabled = !publishing.busy,
        )
        TextInput(
            stringResource(Res.string.social_summary),
            summary,
            { summary = it.take(CommunityLimits.SUMMARY_MAX) },
            Modifier.fillMaxWidth(),
            minLines = 2,
            maxLines = 4,
            enabled = !publishing.busy,
        )
        Txt(stringResource(Res.string.social_publish_note), Type.caption, Ink.ink2)
        PushButton(
            stringResource(Res.string.social_publish_public),
            {
                model.submitToLibrary(listing)
                onClose()
            },
            Modifier.fillMaxWidth(),
            enabled = ready,
        )
        QuietButton(
            stringResource(Res.string.social_share_unlisted),
            {
                model.shareByLink(listing)
                onClose()
            },
            Modifier.fillMaxWidth(),
            enabled = ready,
        )
        if (publication != null && !publication.status.locked) {
            if (publication.visibility == LabVisibility.UNLISTED)
                QuietButton(
                    stringResource(Res.string.social_publish_stop),
                    {
                        model.stopSharing()
                        onClose()
                    },
                    Modifier.fillMaxWidth(),
                    enabled = ready,
                )
            QuietButton(
                stringResource(Res.string.social_publish_withdraw),
                onWithdraw,
                Modifier.fillMaxWidth(),
                enabled = ready,
            )
        }
    }
}

/**
 * Where the open lab stands, as status chips, and the share button while its link works (the same
 * share icon as a lab's page in the Library).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SharingStatus(
    status: MineStatus,
    olderVersionShared: Boolean,
    onShare: (() -> Unit)?,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        FlowRow(
            Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(Space.xs),
            verticalArrangement = Arrangement.spacedBy(Space.xs),
        ) {
            Pill(stringResource(status.label()), tone = status.tone())
            if (olderVersionShared)
                Pill(stringResource(Res.string.library_older_version), tone = Tone.Warm)
        }
        onShare?.let {
            CircleButton(
                stringResource(Res.string.social_share),
                Glyph.Share,
                it,
                fill = Ink.surfaceMuted,
            )
        }
    }
}
