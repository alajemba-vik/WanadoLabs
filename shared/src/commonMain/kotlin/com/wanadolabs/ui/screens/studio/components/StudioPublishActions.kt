package com.wanadolabs.ui.screens.studio.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.wanadolabs.data.community.CommunityLimits
import com.wanadolabs.data.community.LabVisibility
import com.wanadolabs.data.link.ShareLink
import com.wanadolabs.ui.components.DialogActions
import com.wanadolabs.ui.components.LinkButton
import com.wanadolabs.ui.components.PushButton
import com.wanadolabs.ui.components.QuietButton
import com.wanadolabs.ui.components.ShareLinkDialog
import com.wanadolabs.ui.components.TextInput
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopDialog
import com.wanadolabs.ui.components.label
import com.wanadolabs.ui.components.resolve
import com.wanadolabs.ui.screens.library.label
import com.wanadolabs.ui.screens.studio.StudioViewModel
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.social_cancel
import wanadolabs.shared.generated.resources.social_custom_challenge
import wanadolabs.shared.generated.resources.social_description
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
 * Sharing the open saved lab from Lab Studio's preview: where it stands, Publish (to the library,
 * after review, or by link), its share link, and challenging friends with it on its Community page.
 * Only a saved lab with no unsaved changes can be shared.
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
            Txt(stringResource(it.status.label(it.visibility)), Type.captionStrong, Ink.brand)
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
        if (publication?.linkWorks == true) {
            LinkButton(stringResource(Res.string.social_share), { share = true })
            LinkButton(
                stringResource(Res.string.social_custom_challenge),
                {
                    onOpenCommunity(publication.id)
                },
            )
        }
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
        initial.description?.let {
            Txt(stringResource(Res.string.social_description), Type.bodyStrong)
            Txt(it, Type.body, Ink.ink2)
        }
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
                    enabled = ready,
                )
            QuietButton(
                stringResource(Res.string.social_publish_withdraw),
                onWithdraw,
                enabled = ready,
            )
        }
    }
}
