package com.wanadolabs.ui.screens.studio.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.wanadolabs.AppConfig
import com.wanadolabs.data.model.UserLab
import com.wanadolabs.data.model.WorkshopInfo
import com.wanadolabs.data.model.labId
import com.wanadolabs.data.pictureFrom
import com.wanadolabs.ui.components.*
import com.wanadolabs.ui.screens.studio.MyLabsState
import com.wanadolabs.ui.screens.studio.StudioSession
import com.wanadolabs.ui.theme.*
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.*

@Composable
fun StudioMyLabs(
    session: StudioSession,
    myLabs: MyLabsState,
    workshops: List<WorkshopInfo>,
    onDelete: (UserLab) -> Unit,
    onOpenLab: (String) -> Unit,
    onOpenAccount: () -> Unit,
    onEdit: (UserLab) -> Unit,
    locked: Boolean,
    deleteMessage: UiText?,
) {
    if (!AppConfig.accountsEnabled) return
    var menu by remember { mutableStateOf<String?>(null) }
    var confirming by remember { mutableStateOf<String?>(null) }
    if (!myLabs.signedIn) {
        Txt(stringResource(Res.string.studio_sign_in_keep), Type.body, Ink.ink2)
        QuietButton(
            stringResource(Res.string.studio_sign_in_or_create),
            onOpenAccount,
            Modifier.fillMaxWidth(),
            enabled = !locked,
        )
        return
    }
    MyLabsSyncError(myLabs)
    deleteMessage?.let { Txt(it.resolve(), Type.caption, Ink.bad) }
    if (myLabs.labs.isEmpty())
        Txt(
            stringResource(
                if (myLabs.syncing) Res.string.studio_loading else Res.string.studio_nothing_saved
            ),
            Type.body,
            Ink.ink2,
        )
    myLabs.labs.forEach { lab ->
        key(lab.id) {
            val look = WorkshopLook.forField(lab.field)
            val image = remember(lab.picture) { pictureFrom(lab.picture) }
            val open = lab.id == session.savedId
            Column(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(Dim.radiusMd))
                    .background(if (open) Ink.brandLight else Ink.surface)
                    .padding(Space.sm),
                verticalArrangement = Arrangement.spacedBy(Space.xs),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        Modifier.weight(1f).heightIn(min = Dim.touch).clickable(
                            enabled = !locked,
                            role = Role.Button,
                        ) {
                            onEdit(lab)
                        },
                        horizontalArrangement = Arrangement.spacedBy(Space.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ArtThumb(look, Modifier.size(52.dp), picture = image, inset = Space.xs)
                        Column(Modifier.weight(1f)) {
                            Txt(savedLabTitle(lab), Type.bodyStrong)
                            Txt(
                                look.title(
                                    workshops.firstOrNull { it.id == lab.field }?.title.orEmpty()
                                ),
                                Type.caption,
                                Ink.muted,
                            )
                        }
                    }
                    CircleButton(
                        stringResource(Res.string.studio_workspace_lab_actions),
                        Glyph.More,
                        {
                            menu = if (menu == lab.id) null else lab.id
                            confirming = null
                        },
                        fill = Ink.surfaceMuted,
                        size = Dim.touch,
                    )
                }
                if (menu == lab.id) {
                    if (confirming == lab.id) {
                        Txt(
                            stringResource(
                                if (open && session.unsaved)
                                    Res.string.studio_workspace_delete_draft
                                else Res.string.studio_workspace_delete_body
                            ),
                            Type.caption,
                            Ink.ink2,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                            LinkButton(
                                stringResource(Res.string.studio_workspace_keep),
                                { confirming = null },
                                Modifier.weight(1f),
                                style = Type.captionStrong,
                            )
                            QuietButton(
                                stringResource(Res.string.studio_delete),
                                {
                                    confirming = null
                                    menu = null
                                    onDelete(lab)
                                },
                                Modifier.weight(1f),
                                enabled = !locked,
                                fillOnCompact = false,
                            )
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                            QuietButton(
                                stringResource(Res.string.studio_play),
                                { onOpenLab(lab.labId) },
                                Modifier.weight(1f),
                                enabled = !locked,
                                fillOnCompact = false,
                            )
                            QuietButton(
                                stringResource(Res.string.studio_edit),
                                { onEdit(lab) },
                                Modifier.weight(1f),
                                enabled = !locked,
                                fillOnCompact = false,
                            )
                        }
                        if (!locked)
                            LinkButton(
                                stringResource(Res.string.studio_delete),
                                { confirming = lab.id },
                                color = Ink.bad,
                                style = Type.captionStrong,
                            )
                    }
                }
            }
        }
    }
}

@Composable
fun MyLabsSyncError(myLabs: MyLabsState) {
    myLabs.error?.let { Txt(it.resolve(), Type.caption, Ink.brandDark) }
}
