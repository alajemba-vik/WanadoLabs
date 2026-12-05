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
            Mascot(MascotPose.BURNED, 110.dp)
            Message(
                "Connect once to download your first labs",
                "After that they work without a connection.",
            )
            PushButton("Try again", onRetry, Modifier.widthIn(min = 200.dp, max = 360.dp))
        } else {
            Mascot(MascotPose.FOCUS, 110.dp)
            Message("Setting up the workshop…", "")
        }
    }
}

@Composable
private fun Message(title: String, text: String) {
    Txt(title, Type.displayLg, Ink.paper, Modifier.widthIn(max = 440.dp), align = TextAlign.Center)
    if (text.isNotEmpty())
        Txt(text, Type.body, Ink.paper, Modifier.widthIn(max = 440.dp), align = TextAlign.Center)
}
