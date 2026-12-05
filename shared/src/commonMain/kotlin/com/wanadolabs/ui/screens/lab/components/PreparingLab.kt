package com.wanadolabs.ui.screens.lab.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.wanadolabs.ui.components.PushButton
import com.wanadolabs.ui.components.QuietButton
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopProgress
import com.wanadolabs.ui.mascot.Mascot
import com.wanadolabs.ui.mascot.MascotPose
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import com.wanadolabs.utils.megabytes
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.action_back
import wanadolabs.shared.generated.resources.preparing_cancel
import wanadolabs.shared.generated.resources.preparing_downloading
import wanadolabs.shared.generated.resources.preparing_failed
import wanadolabs.shared.generated.resources.preparing_getting_ready
import wanadolabs.shared.generated.resources.preparing_offline
import wanadolabs.shared.generated.resources.preparing_progress
import wanadolabs.shared.generated.resources.preparing_try_again

/**
 * What a lab shows before it opens. Usually a moment; when its pack is not on the device yet, a
 * download with its size and progress, which can be cancelled, and retried (resuming) if it fails.
 * [error] says why the lab could not be opened, or is null while it is still opening.
 */
@Composable
internal fun PreparingLab(
    error: String?,
    done: Long,
    total: Long,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().padding(Space.xxl),
        verticalArrangement = Arrangement.spacedBy(Space.md, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Mascot(if (error == null) MascotPose.Focus else MascotPose.Burned, PUFF)
        val textColumn = Modifier.widthIn(max = TEXT_WIDTH).fillMaxWidth()
        @Composable
        fun Line(
            text: String,
            style: TextStyle,
            color: Color,
        ) = Txt(text, style, color, textColumn, align = TextAlign.Center)
        when {
            error != null -> {
                Line(stringResource(Res.string.preparing_failed), Type.title, Ink.ink)
                Line(error, Type.body, Ink.ink2)
                Column(textColumn, verticalArrangement = Arrangement.spacedBy(Space.md)) {
                    PushButton(
                        stringResource(Res.string.preparing_try_again),
                        onRetry,
                        Modifier.fillMaxWidth(),
                    )
                    QuietButton(
                        stringResource(Res.string.action_back),
                        onCancel,
                        Modifier.fillMaxWidth(),
                    )
                }
            }
            total > 0 -> {
                Line(stringResource(Res.string.preparing_downloading), Type.title, Ink.ink)
                Line(stringResource(Res.string.preparing_offline), Type.body, Ink.ink2)
                WorkshopProgress(done.toFloat() / total, textColumn)
                Line(
                    stringResource(
                        Res.string.preparing_progress,
                        megabytes(done),
                        megabytes(total),
                    ),
                    Type.caption,
                    Ink.ink2,
                )
                QuietButton(stringResource(Res.string.preparing_cancel), onCancel, textColumn)
            }
            else -> Line(stringResource(Res.string.preparing_getting_ready), Type.body, Ink.ink)
        }
    }
}

private val PUFF = 96.dp
private val TEXT_WIDTH = 360.dp
