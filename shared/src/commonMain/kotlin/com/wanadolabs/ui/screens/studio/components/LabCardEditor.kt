package com.wanadolabs.ui.screens.studio.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.dp
import com.wanadolabs.data.pictureFrom
import com.wanadolabs.data.rememberPicturePicker
import com.wanadolabs.studio.AiPreset
import com.wanadolabs.ui.components.ArtThumb
import com.wanadolabs.ui.components.LinkButton
import com.wanadolabs.ui.components.QuietButton
import com.wanadolabs.ui.components.TextInput
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopLook
import com.wanadolabs.ui.components.resolve
import com.wanadolabs.ui.screens.studio.AiConnection
import com.wanadolabs.ui.screens.studio.StudioSession
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.studio_add_photo
import wanadolabs.shared.generated.resources.studio_cant_draw
import wanadolabs.shared.generated.resources.studio_cant_draw_unset
import wanadolabs.shared.generated.resources.studio_change
import wanadolabs.shared.generated.resources.studio_change_photo
import wanadolabs.shared.generated.resources.studio_description
import wanadolabs.shared.generated.resources.studio_description_hint
import wanadolabs.shared.generated.resources.studio_draw_ai
import wanadolabs.shared.generated.resources.studio_drawing
import wanadolabs.shared.generated.resources.studio_drawn_by
import wanadolabs.shared.generated.resources.studio_picture
import wanadolabs.shared.generated.resources.studio_picture_model
import wanadolabs.shared.generated.resources.studio_picture_model_hint
import wanadolabs.shared.generated.resources.studio_remove_picture
import wanadolabs.shared.generated.resources.studio_title

/**
 * The lab's card, made the person's own: a picture (a photo from the device, or one drawn by their
 * AI through [onDraw]), a title and a short description. The card on Home and Profile shows exactly
 * this. Nothing changes while it is not [enabled].
 */
@Composable
fun LabCardEditor(
    session: StudioSession,
    onDraw: () -> Unit,
    enabled: Boolean,
) {
    val image = remember(session.picture) { pictureFrom(session.picture) }
    PictureRow(session, image, onDraw, enabled)
    if (enabled) PictureSource(session.connection)
    session.pictureError?.let { Txt(it.resolve(), Type.caption, Ink.bad) }
    TextInput(
        stringResource(Res.string.studio_title),
        session.title,
        session::rename,
        Modifier.fillMaxWidth(),
        placeholder = session.lab?.spec?.title.orEmpty(),
        enabled = enabled,
    )
    TextInput(
        stringResource(Res.string.studio_description),
        session.blurb,
        session::describe,
        Modifier.fillMaxWidth(),
        minLines = 4,
        maxLines = 12,
        placeholder = stringResource(Res.string.studio_description_hint),
        enabled = enabled,
    )
}

/**
 * The card picture beside its actions: a photo, a drawing by the AI, or no picture. A photo is
 * offered to the lab that was on screen when the picker opened, which drops it if that has changed.
 */
@Composable
private fun PictureRow(
    session: StudioSession,
    image: ImageBitmap?,
    onDraw: () -> Unit,
    enabled: Boolean,
) {
    var pickedFor by remember { mutableStateOf(session.resultRevision) }
    val pick = rememberPicturePicker { session.usePicture(it, pickedFor) }
    Row(
        horizontalArrangement = Arrangement.spacedBy(Space.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ArtThumb(
            WorkshopLook.forField(session.fieldId),
            Modifier.size(PICTURE_W, PICTURE_H),
            picture = image,
            pictureLabel = stringResource(Res.string.studio_picture),
            inset = Space.sm,
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            QuietButton(
                stringResource(
                    if (image == null) Res.string.studio_add_photo
                    else Res.string.studio_change_photo
                ),
                {
                    pickedFor = session.resultRevision
                    pick()
                },
                Modifier.fillMaxWidth(),
                enabled = enabled,
            )
            if (session.connection.settings.canDraw)
                QuietButton(
                    stringResource(
                        if (session.drawing) Res.string.studio_drawing
                        else Res.string.studio_draw_ai
                    ),
                    onDraw,
                    Modifier.fillMaxWidth(),
                    enabled = enabled && session.connection.pictureModel.isNotBlank(),
                )
            if (image != null && enabled)
                LinkButton(
                    stringResource(Res.string.studio_remove_picture),
                    { session.removePicture() },
                    color = Ink.bad,
                    style = Type.caption,
                )
        }
    }
}

/**
 * Where a drawn picture would come from: why this AI can't draw, the picture model to type, or the
 * model in use with a way to change it.
 */
@Composable
private fun PictureSource(connection: AiConnection) {
    var changingModel by remember { mutableStateOf(false) }
    val settings = connection.settings
    when {
        !settings.canDraw ->
            Txt(
                if (!settings.ready) stringResource(Res.string.studio_cant_draw_unset)
                else
                    stringResource(
                        Res.string.studio_cant_draw,
                        stringResource(settings.preset.providerName),
                    ),
                Type.caption,
                Ink.ink2,
            )
        // WanadoLabs AI's picture model is fixed: nothing to type or change.
        settings.preset == AiPreset.WANADOLABS -> Unit
        changingModel || connection.pictureModel.isBlank() ->
            TextInput(
                stringResource(Res.string.studio_picture_model),
                connection.pictureModel,
                { connection.pictureModel = it.trim() },
                Modifier.fillMaxWidth(),
                placeholder =
                    stringResource(
                        Res.string.studio_picture_model_hint,
                        stringResource(settings.preset.label),
                    ),
            )
        else ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Txt(
                    stringResource(Res.string.studio_drawn_by, connection.pictureModel),
                    Type.caption,
                    Ink.ink2,
                    Modifier.weight(1f),
                    maxLines = 1,
                )
                LinkButton(
                    stringResource(Res.string.studio_change),
                    { changingModel = true },
                    style = Type.caption,
                )
            }
    }
}

/** The card picture's own size. */
private val PICTURE_W = 112.dp
private val PICTURE_H = 92.dp
