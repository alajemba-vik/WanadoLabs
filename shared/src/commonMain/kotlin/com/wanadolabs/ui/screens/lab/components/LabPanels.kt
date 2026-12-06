package com.wanadolabs.ui.screens.lab.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import com.wanadolabs.ui.components.ActionRow
import com.wanadolabs.ui.components.DialogActions
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.GlyphIcon
import com.wanadolabs.ui.components.HairlineDivider
import com.wanadolabs.ui.components.IconTile
import com.wanadolabs.ui.components.ListGroup
import com.wanadolabs.ui.components.SwitchRow
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopDialog
import com.wanadolabs.ui.screens.lab.LabSession
import com.wanadolabs.ui.screens.lab.canUndo
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.action_keep_building
import wanadolabs.shared.generated.resources.action_leave
import wanadolabs.shared.generated.resources.action_restart
import wanadolabs.shared.generated.resources.camera_current_step
import wanadolabs.shared.generated.resources.camera_fit_bench
import wanadolabs.shared.generated.resources.camera_zoom_in
import wanadolabs.shared.generated.resources.camera_zoom_out
import wanadolabs.shared.generated.resources.lab_leave_body
import wanadolabs.shared.generated.resources.lab_leave_title
import wanadolabs.shared.generated.resources.lab_options_arrange
import wanadolabs.shared.generated.resources.lab_options_camera
import wanadolabs.shared.generated.resources.lab_options_display
import wanadolabs.shared.generated.resources.lab_options_focus_mode
import wanadolabs.shared.generated.resources.lab_options_reset_layout
import wanadolabs.shared.generated.resources.lab_options_this_lab
import wanadolabs.shared.generated.resources.lab_options_title
import wanadolabs.shared.generated.resources.lab_restart
import wanadolabs.shared.generated.resources.lab_restart_body
import wanadolabs.shared.generated.resources.lab_restart_title
import wanadolabs.shared.generated.resources.lab_undo
import wanadolabs.shared.generated.resources.pref_label_components

/**
 * A question before throwing work away: its [title], its [body], and the button that goes ahead
 * ([confirm]). The safe choice, keep building, is the other button.
 */
internal enum class LabPrompt(
    val title: StringResource,
    val body: StringResource,
    val confirm: StringResource,
) {
    Restart(Res.string.lab_restart_title, Res.string.lab_restart_body, Res.string.action_restart),
    Leave(Res.string.lab_leave_title, Res.string.lab_leave_body, Res.string.action_leave),
}

/** Lab options: how the lab is shown, the camera, and starting the lab again ([onRestart]). */
@Composable
internal fun LabOptions(
    session: LabSession,
    focusMode: Boolean,
    onFocusModeChange: (Boolean) -> Unit,
    close: () -> Unit,
    onRestart: () -> Unit,
) {
    fun andClose(action: () -> Unit): () -> Unit = {
        action()
        close()
    }
    WorkshopDialog(stringResource(Res.string.lab_options_title), onClose = close) {
        ListGroup(stringResource(Res.string.lab_options_display)) {
            SwitchRow(
                stringResource(Res.string.lab_options_focus_mode),
                focusMode,
                { onFocusModeChange(!focusMode) },
            )
            HairlineDivider()
            SwitchRow(
                stringResource(Res.string.pref_label_components),
                session.namesOn,
                session::toggleNames,
            )
            HairlineDivider()
            // Resizing is a deliberate, occasional job, so it has its own mode rather than handles
            // on every panel.
            OptionAction(
                Res.string.lab_options_arrange,
                Glyph.Frame,
                andClose(session.workspace::startArranging),
            )
            // Puts the guide, the reading and the organiser back in their places. The experiment
            // is not touched.
            if (session.workspace.moved) {
                HairlineDivider()
                OptionAction(
                    Res.string.lab_options_reset_layout,
                    Glyph.Restart,
                    andClose(session.workspace::reset),
                )
            }
        }
        ListGroup(stringResource(Res.string.lab_options_camera)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                CameraControl(
                    Res.string.camera_zoom_in,
                    Glyph.ZoomIn,
                    andClose(session.director::zoomIn),
                )
                CameraControl(
                    Res.string.camera_zoom_out,
                    Glyph.ZoomOut,
                    andClose(session.director::zoomOut),
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                CameraControl(
                    Res.string.camera_fit_bench,
                    Glyph.Expand,
                    andClose(session::showOverview),
                )
                CameraControl(
                    Res.string.camera_current_step,
                    Glyph.Frame,
                    andClose(session.director::focusTask),
                )
            }
        }
        ListGroup(stringResource(Res.string.lab_options_this_lab)) {
            // Leaving is the back button's job, which every lab screen shows; the menu only acts
            // on the lab itself.
            if (session.canUndo) {
                OptionAction(Res.string.lab_undo, Glyph.Undo, andClose(session::undo))
                HairlineDivider()
            }
            OptionAction(Res.string.lab_restart, Glyph.Restart, onRestart)
        }
    }
}

@Composable
internal fun LabConfirmation(
    prompt: LabPrompt,
    cancel: () -> Unit,
    confirm: () -> Unit,
) {
    WorkshopDialog(stringResource(prompt.title), onClose = cancel) {
        Txt(stringResource(prompt.body), Type.body, Ink.ink2)
        // The safe choice is the main button; the one that throws work away is the quiet one, so
        // a hurried tap keeps the build.
        DialogActions(
            primary = stringResource(Res.string.action_keep_building),
            onPrimary = cancel,
            secondary = stringResource(prompt.confirm),
            onSecondary = confirm,
        )
    }
}

@Composable
private fun OptionAction(
    title: StringResource,
    glyph: Glyph,
    onClick: () -> Unit,
) {
    ActionRow(stringResource(title), onClick, leading = { IconTile(glyph, Ink.brand) })
}

/** One of the four camera buttons: an icon over its name, sharing a row with its neighbour. */
@Composable
private fun RowScope.CameraControl(
    title: StringResource,
    glyph: Glyph,
    action: () -> Unit,
) {
    Column(
        Modifier.weight(1f)
            .heightIn(min = Dim.row)
            .clip(RoundedCornerShape(Dim.radiusSm))
            .clickable(role = Role.Button, onClick = action)
            .padding(Space.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.xs),
    ) {
        GlyphIcon(glyph, Dim.icon, Ink.brand)
        Txt(stringResource(title), Type.caption, Ink.ink, align = TextAlign.Center)
    }
}
