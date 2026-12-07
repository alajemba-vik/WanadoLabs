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
import com.wanadolabs.ui.components.Pill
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
import wanadolabs.shared.generated.resources.lab_outdated_tag
import wanadolabs.shared.generated.resources.lab_outdated_title
import wanadolabs.shared.generated.resources.preparing_cancel
import wanadolabs.shared.generated.resources.preparing_downloading
import wanadolabs.shared.generated.resources.preparing_failed
import wanadolabs.shared.generated.resources.preparing_getting_ready
import wanadolabs.shared.generated.resources.preparing_offline
import wanadolabs.shared.generated.resources.preparing_progress
import wanadolabs.shared.generated.resources.preparing_try_again
import wanadolabs.shared.generated.resources.social_edit_lab

/**
 * What a lab shows before it opens. Usually a moment; when its pack is not on the device yet, a
 * download with its size and progress, which can be cancelled, and retried (resuming) if it fails.
 * [error] says why the lab could not be opened, or is null while it is still opening. Without
 * [onRetry] (a lab that isn't there, where trying again can't help) the only way is back.
 */
@Composable
internal fun PreparingLab(
    error: String?,
    done: Long,
    total: Long,
    onCancel: () -> Unit,
    onRetry: (() -> Unit)?,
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
                Line(stringResource(Res.string.preparing_failed), Type.title, Ink.paper)
                Line(error, Type.body, BENCH_TEXT_SOFT)
                Column(textColumn, verticalArrangement = Arrangement.spacedBy(Space.md)) {
                    if (onRetry == null)
                        PushButton(
                            stringResource(Res.string.action_back),
                            onCancel,
                            Modifier.fillMaxWidth(),
                        )
                    else {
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
            }
            total > 0 -> {
                Line(stringResource(Res.string.preparing_downloading), Type.title, Ink.paper)
                Line(stringResource(Res.string.preparing_offline), Type.body, BENCH_TEXT_SOFT)
                WorkshopProgress(done.toFloat() / total, textColumn)
                Line(
                    stringResource(
                        Res.string.preparing_progress,
                        megabytes(done),
                        megabytes(total),
                    ),
                    Type.caption,
                    BENCH_TEXT_SOFT,
                )
                QuietButton(stringResource(Res.string.preparing_cancel), onCancel, textColumn)
            }
            else -> Line(stringResource(Res.string.preparing_getting_ready), Type.body, Ink.paper)
        }
    }
}

/**
 * A lab or challenge made for an older version, which this version can't play: labelled as such,
 * with [message] saying which and a way back, but no retry, since trying again can't help. The
 * learner's own Lab Studio lab also offers [onEdit], to bring it up to date in Lab Studio.
 */
@Composable
internal fun OutdatedLab(message: String, onBack: () -> Unit, onEdit: (() -> Unit)? = null) {
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().padding(Space.xxl),
        verticalArrangement = Arrangement.spacedBy(Space.md, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val textColumn = Modifier.widthIn(max = TEXT_WIDTH).fillMaxWidth()
        Mascot(MascotPose.Thinking, PUFF)
        Pill(stringResource(Res.string.lab_outdated_tag))
        Txt(
            stringResource(Res.string.lab_outdated_title),
            Type.title,
            Ink.paper,
            textColumn,
            align = TextAlign.Center,
        )
        Txt(message, Type.body, BENCH_TEXT_SOFT, textColumn, align = TextAlign.Center)
        if (onEdit != null) {
            PushButton(stringResource(Res.string.social_edit_lab), onEdit, textColumn)
            QuietButton(stringResource(Res.string.action_back), onBack, textColumn)
        } else PushButton(stringResource(Res.string.action_back), onBack, textColumn)
    }
}

private val PUFF = 96.dp

/** Secondary text on the dark bench: the bench's light ink, a little quieter than the title. */
private val BENCH_TEXT_SOFT = Ink.paper.copy(alpha = 0.78f)
private val TEXT_WIDTH = 360.dp
