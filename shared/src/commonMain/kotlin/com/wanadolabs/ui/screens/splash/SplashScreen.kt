package com.wanadolabs.ui.screens.splash

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.wanadolabs.ui.components.PushButton
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.mascot.Mascot
import com.wanadolabs.ui.mascot.MascotPose
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.splash_loading
import wanadolabs.shared.generated.resources.splash_offline_body
import wanadolabs.shared.generated.resources.splash_offline_title
import wanadolabs.shared.generated.resources.splash_try_again

/** While the workshop gets ready, or when the first labs can't be downloaded yet. */
@Composable
fun SplashScreen(phase: ContentPhase, onRetry: () -> Unit) {
    // The background fills the display; the message stays clear of the notch and system bars.
    Column(
        Modifier.fillMaxSize().background(Ink.ink).safeDrawingPadding().padding(Space.xxl),
        verticalArrangement = Arrangement.spacedBy(Space.md, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (phase == ContentPhase.OFFLINE) {
            Mascot(MascotPose.BURNED, PUFF)
            Message(
                stringResource(Res.string.splash_offline_title),
                stringResource(Res.string.splash_offline_body),
            )
            PushButton(
                stringResource(Res.string.splash_try_again),
                onRetry,
                Modifier.widthIn(min = BUTTON_MIN_WIDTH, max = BUTTON_MAX_WIDTH),
            )
        } else {
            Mascot(MascotPose.FOCUS, PUFF)
            Message(stringResource(Res.string.splash_loading))
        }
    }
}

/** A centred title on the dark page, and a line below it when there is more to say. */
@Composable
private fun Message(title: String, text: String = "") {
    val width = Modifier.widthIn(max = MESSAGE_WIDTH)
    Txt(title, Type.displayLg, Ink.paper, width, align = TextAlign.Center)
    if (text.isNotEmpty()) Txt(text, Type.body, Ink.paper, width, align = TextAlign.Center)
}

private val PUFF = 110.dp
private val BUTTON_MIN_WIDTH = 200.dp
private val BUTTON_MAX_WIDTH = 360.dp
private val MESSAGE_WIDTH = 440.dp
