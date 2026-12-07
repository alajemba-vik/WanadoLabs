package com.wanadolabs.ui.screens.studio.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.wanadolabs.data.model.UserLab
import com.wanadolabs.data.model.WorkshopInfo
import com.wanadolabs.data.model.labId
import com.wanadolabs.ui.components.ArtThumb
import com.wanadolabs.ui.components.CircleButton
import com.wanadolabs.ui.components.DialogActions
import com.wanadolabs.ui.components.EmptyState
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.Illustration
import com.wanadolabs.ui.components.LinkButton
import com.wanadolabs.ui.components.LoadingLine
import com.wanadolabs.ui.components.QuietButton
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.UiText
import com.wanadolabs.ui.components.WorkshopDialog
import com.wanadolabs.ui.components.WorkshopLook
import com.wanadolabs.ui.components.rememberLabPicture
import com.wanadolabs.ui.components.resolve
import com.wanadolabs.ui.components.savedLabTitle
import com.wanadolabs.ui.screens.library.MineChips
import com.wanadolabs.ui.screens.library.MineEntry
import com.wanadolabs.ui.screens.studio.MyLabsState
import com.wanadolabs.ui.screens.studio.StudioSession
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.studio_current_lab
import wanadolabs.shared.generated.resources.studio_delete
import wanadolabs.shared.generated.resources.studio_delete_open_unsaved
import wanadolabs.shared.generated.resources.studio_delete_question
import wanadolabs.shared.generated.resources.studio_drawer_empty_title
import wanadolabs.shared.generated.resources.studio_edit
import wanadolabs.shared.generated.resources.studio_guest_title
import wanadolabs.shared.generated.resources.studio_keep_working
import wanadolabs.shared.generated.resources.studio_lab_actions
import wanadolabs.shared.generated.resources.studio_loading
import wanadolabs.shared.generated.resources.studio_nothing_saved
import wanadolabs.shared.generated.resources.studio_play
import wanadolabs.shared.generated.resources.studio_sign_in_keep
import wanadolabs.shared.generated.resources.studio_sign_in_or_create

/**
 * The person's saved labs, in Lab Studio's drawer. Tapping one opens it in the preview; its menu
 * plays, opens or deletes it, and deleting asks first. The lab open in Studio is tinted. [problem]
 * says why a lab could not be opened or deleted. [workshops] name the workshops this app version
 * doesn't know.
 */
@Composable
fun StudioMyLabs(
    session: StudioSession,
    myLabs: MyLabsState,
    statuses: Map<String, MineEntry>,
    workshops: List<WorkshopInfo>,
    problem: UiText?,
    locked: Boolean,
    onOpen: (UserLab) -> Unit,
    onPlay: (labId: String) -> Unit,
    onDelete: (UserLab) -> Unit,
    onOpenAccount: () -> Unit,
) {
    if (!myLabs.signedIn) {
        EmptyState(
            Illustration.LibraryCreated,
            stringResource(Res.string.studio_sign_in_keep),
            compact = true,
            title = stringResource(Res.string.studio_guest_title),
        ) {
            QuietButton(
                stringResource(Res.string.studio_sign_in_or_create),
                onOpenAccount,
                Modifier.fillMaxWidth(),
                enabled = !locked,
            )
        }
        return
    }
    // The lab whose menu is open, and the lab whose deletion is being asked about.
    var menuFor by remember { mutableStateOf<String?>(null) }
    var confirming by remember { mutableStateOf<UserLab?>(null) }
    MyLabsSyncError(myLabs)
    problem?.let { Txt(it.resolve(), Type.caption, Ink.bad) }
    if (myLabs.labs.isEmpty()) {
        if (myLabs.syncing) LoadingLine(stringResource(Res.string.studio_loading))
        else if (problem == null && myLabs.error == null)
            EmptyState(
                Illustration.LibraryCreated,
                stringResource(Res.string.studio_nothing_saved),
                compact = true,
                title = stringResource(Res.string.studio_drawer_empty_title),
            )
    }
    myLabs.labs.forEach { lab ->
        key(lab.id) {
            val open = lab.id == session.savedId
            Column(
                Modifier.fillMaxWidth().studioPanel(if (open) Ink.brandLight else Ink.canvasWarm),
                verticalArrangement = Arrangement.spacedBy(Space.sm),
            ) {
                SavedLabRow(
                    lab,
                    statuses[lab.id],
                    workshops.firstOrNull { it.id == lab.field }?.title.orEmpty(),
                    locked = locked,
                    current = open,
                    onOpen = { onOpen(lab) },
                    onMenu = { menuFor = if (menuFor == lab.id) null else lab.id },
                )
                if (menuFor == lab.id)
                    SavedLabMenu(
                        locked,
                        onPlay = { onPlay(lab.labId) },
                        onEdit = { onOpen(lab) },
                        onDelete = { confirming = lab },
                    )
            }
        }
    }
    confirming?.let { lab ->
        DeleteDialog(
            unsavedChanges = lab.id == session.savedId && session.unsaved,
            onKeep = { confirming = null },
            onDelete = {
                confirming = null
                menuFor = null
                onDelete(lab)
            },
        )
    }
}

/**
 * One saved lab: its picture, title, workshop and status chips (as in the Library's Mine), which
 * open it, and the button for its menu. [catalogTitle] is its workshop's title in the catalog,
 * blank when the catalog doesn't list it.
 */
@Composable
private fun SavedLabRow(
    lab: UserLab,
    status: MineEntry?,
    catalogTitle: String,
    locked: Boolean,
    current: Boolean,
    onOpen: () -> Unit,
    onMenu: () -> Unit,
) {
    val look = WorkshopLook.forField(lab.field)
    val image = rememberLabPicture(lab.picture)
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        Row(
            Modifier.weight(1f)
                .heightIn(min = Dim.touch)
                .clickable(enabled = !locked, role = Role.Button, onClick = onOpen),
            horizontalArrangement = Arrangement.spacedBy(Space.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ArtThumb(look, Modifier.size(THUMB), picture = image)
            Column(Modifier.weight(1f)) {
                Txt(savedLabTitle(lab), Type.bodyStrong)
                if (current)
                    Txt(
                        stringResource(Res.string.studio_current_lab),
                        Type.captionStrong,
                        Ink.brandDark,
                    )
                val workshop = look.title(catalogTitle)
                if (workshop.isNotEmpty()) Txt(workshop, Type.caption, Ink.muted)
                status?.let { MineChips(it.status, it.olderVersionShared) }
            }
        }
        CircleButton(
            stringResource(Res.string.studio_lab_actions),
            Glyph.More,
            onMenu,
            fill = Ink.surfaceMuted,
            size = Dim.touch,
        )
    }
}

/** What can be done with a saved lab: play it, open it for changes, or delete it. */
@Composable
private fun SavedLabMenu(
    locked: Boolean,
    onPlay: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
        QuietButton(
            stringResource(Res.string.studio_play),
            onPlay,
            Modifier.weight(1f),
            enabled = !locked,
        )
        QuietButton(
            stringResource(Res.string.studio_edit),
            onEdit,
            Modifier.weight(1f),
            enabled = !locked,
        )
    }
    if (!locked)
        LinkButton(
            stringResource(Res.string.studio_delete),
            onDelete,
            color = Ink.bad,
            style = Type.captionStrong,
        )
}

/** Asks before a saved lab is deleted, and says so when it is open with changes not saved. */
@Composable
private fun DeleteDialog(
    unsavedChanges: Boolean,
    onKeep: () -> Unit,
    onDelete: () -> Unit,
) {
    WorkshopDialog(
        stringResource(
            if (unsavedChanges) Res.string.studio_delete_open_unsaved
            else Res.string.studio_delete_question
        ),
        onKeep,
    ) {
        DialogActions(
            primary = stringResource(Res.string.studio_delete),
            onPrimary = onDelete,
            secondary = stringResource(Res.string.studio_keep_working),
            onSecondary = onKeep,
            destructive = true,
        )
    }
}

/** A saved lab's picture in its row. */
private val THUMB = 52.dp

/**
 * Why My labs could not sync, shown the same on Home and in Lab Studio. In `brandDark` rather than
 * `bad`: a list that could not refresh is not a failed action.
 */
@Composable
fun MyLabsSyncError(myLabs: MyLabsState) {
    myLabs.error?.let { Txt(it.resolve(), Type.caption, Ink.brandDark) }
}
