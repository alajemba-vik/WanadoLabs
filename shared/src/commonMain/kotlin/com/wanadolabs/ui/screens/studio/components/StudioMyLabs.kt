package com.wanadolabs.ui.screens.studio.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.wanadolabs.AppConfig
import com.wanadolabs.data.model.UserLab
import com.wanadolabs.data.model.WorkshopInfo
import com.wanadolabs.data.model.labId
import com.wanadolabs.ui.components.Eyebrow
import com.wanadolabs.ui.components.LinkButton
import com.wanadolabs.ui.components.PaddedCard
import com.wanadolabs.ui.components.QuietButton
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopLook
import com.wanadolabs.ui.components.resolve
import com.wanadolabs.ui.components.savedLabTitle
import com.wanadolabs.ui.screens.studio.MyLabsState
import com.wanadolabs.ui.screens.studio.StudioSession
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.studio_delete
import wanadolabs.shared.generated.resources.studio_edit
import wanadolabs.shared.generated.resources.studio_loading
import wanadolabs.shared.generated.resources.studio_nothing_saved
import wanadolabs.shared.generated.resources.studio_play
import wanadolabs.shared.generated.resources.studio_really_delete
import wanadolabs.shared.generated.resources.studio_sign_in_keep
import wanadolabs.shared.generated.resources.studio_sign_in_or_create
import wanadolabs.shared.generated.resources.tile_my_labs

/**
 * The person's saved labs as Studio's workbench sees them: each one to play, open for changes, or
 * delete (asked twice). The lab open in Studio is highlighted. [workshops] name the workshops this
 * app version doesn't know.
 */
@Composable
fun StudioMyLabs(
    session: StudioSession,
    myLabs: MyLabsState,
    workshops: List<WorkshopInfo>,
    onDelete: (UserLab) -> Unit,
    onOpenLab: (String) -> Unit,
    onOpenAccount: () -> Unit,
) {
    if (!AppConfig.accountsEnabled) return
    // The lab whose Delete was pressed once and now asks to be pressed again.
    var confirmingDelete by remember { mutableStateOf<String?>(null) }
    PaddedCard {
        Eyebrow(stringResource(Res.string.tile_my_labs))
        if (!myLabs.signedIn) {
            Txt(stringResource(Res.string.studio_sign_in_keep), Type.body, Ink.ink2)
            QuietButton(
                stringResource(Res.string.studio_sign_in_or_create),
                onOpenAccount,
                Modifier.fillMaxWidth(),
            )
            return@PaddedCard
        }
        MyLabsSyncError(myLabs)
        if (myLabs.labs.isEmpty())
            Txt(
                stringResource(
                    if (myLabs.syncing) Res.string.studio_loading
                    else Res.string.studio_nothing_saved
                ),
                Type.body,
                Ink.ink2,
            )
        myLabs.labs.forEach { lab ->
            SavedLabRow(
                lab,
                workshops.firstOrNull { it.id == lab.field }?.title.orEmpty(),
                open = lab.id == session.savedId,
                confirming = confirmingDelete == lab.id,
                onPlay = { onOpenLab(lab.labId) },
                onEdit = { session.edit(lab) },
                onDelete = {
                    if (confirmingDelete != lab.id) confirmingDelete = lab.id
                    else {
                        onDelete(lab)
                        confirmingDelete = null
                    }
                },
            )
        }
    }
}

/**
 * One saved lab: its title and workshop, then Play, Edit and Delete. [catalogTitle] is its
 * workshop's title in the catalog, blank when the catalog doesn't list it.
 */
@Composable
private fun SavedLabRow(
    lab: UserLab,
    catalogTitle: String,
    open: Boolean,
    confirming: Boolean,
    onPlay: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().studioPanel(if (open) Ink.brandLight else Ink.canvasWarm),
        verticalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Txt(savedLabTitle(lab), Type.bodyStrong, Ink.ink)
            val workshop = WorkshopLook.forField(lab.field).title(catalogTitle)
            if (workshop.isNotEmpty()) Eyebrow(workshop)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
            LinkButton(stringResource(Res.string.studio_play), onPlay, style = Type.caption)
            LinkButton(stringResource(Res.string.studio_edit), onEdit, style = Type.caption)
            LinkButton(
                stringResource(
                    if (confirming) Res.string.studio_really_delete else Res.string.studio_delete
                ),
                onDelete,
                color = Ink.bad,
                style = Type.caption,
            )
        }
    }
}

/**
 * Why My labs could not sync, shown the same on Home and in Lab Studio. In `brandDark` rather than
 * `bad`: a list that could not refresh is not a failed action.
 */
@Composable
fun MyLabsSyncError(myLabs: MyLabsState) {
    myLabs.error?.let { Txt(it.resolve(), Type.caption, Ink.brandDark) }
}
