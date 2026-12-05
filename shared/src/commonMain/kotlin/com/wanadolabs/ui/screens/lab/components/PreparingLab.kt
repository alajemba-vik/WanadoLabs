package com.wanadolabs.ui.screens.lab.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.wanadolabs.ui.components.PushButton
import com.wanadolabs.ui.components.QuietButton
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopProgress
import com.wanadolabs.ui.mascot.Mascot
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import com.wanadolabs.utils.megabytes

/**
 * What a mission shows before it opens. Usually a moment; when its pack is not on the device yet, a
 * download with its size and progress, which can be cancelled, and retried (resuming) if it fails.
 */
@Composable
internal fun PreparingLab(
    error: String,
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
        Mascot(if (error.isEmpty()) "focus" else "burned", 96.dp)
        val w = Modifier.widthIn(max = 360.dp).fillMaxWidth()
        when {
            error.isNotEmpty() -> {
                Txt("Couldn't open this lab", Type.title, Ink.ink, w, align = TextAlign.Center)
                Txt(error, Type.body, Ink.ink2, w, align = TextAlign.Center)
                Column(w, verticalArrangement = Arrangement.spacedBy(Space.md)) {
                    PushButton("Try again", onRetry, Modifier.fillMaxWidth())
                    QuietButton("Back", onCancel, Modifier.fillMaxWidth())
                }
            }
            total > 0 -> {
                Txt("Downloading lab materials", Type.title, Ink.ink, w, align = TextAlign.Center)
                Txt(
                    "This lab will be available offline after the download.",
                    Type.body,
                    Ink.ink2,
                    w,
                    align = TextAlign.Center,
                )
                WorkshopProgress(done.toFloat() / total, w)
                Txt(
                    "${megabytes(done)} of ${megabytes(total)}",
                    Type.caption,
                    Ink.ink2,
                    w,
                    align = TextAlign.Center,
                )
                QuietButton("Cancel", onCancel, w)
            }
            else -> Txt("Getting the lab ready…", Type.body, Ink.ink, w, align = TextAlign.Center)
        }
    }
}
