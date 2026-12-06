package com.wanadolabs.ui.screens.lab

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import com.wanadolabs.ui.screens.lab.components.CoachOverlay
import com.wanadolabs.ui.screens.lab.components.LabConfirmation
import com.wanadolabs.ui.screens.lab.components.LabOptions
import com.wanadolabs.ui.screens.lab.components.LabPrompt
import com.wanadolabs.ui.screens.lab.components.PartSpotlight
import com.wanadolabs.ui.screens.lab.components.ResultSheet
import com.wanadolabs.ui.theme.Motion
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay

/**
 * What the lab screen itself has open over the lab: the lab's options, a question before restarting
 * or leaving, and whether focus mode has slimmed the top bar. A part's spotlight, the result and
 * Puff-Puff's tips belong to the session. The back button peels these off from the top (see
 * LabBench).
 */
internal class LabLayers {
    var optionsOpen by mutableStateOf(false)
    var focusMode by mutableStateOf(false)
    var prompt by mutableStateOf<LabPrompt?>(null)
}

/**
 * Everything over the lab besides its floating panels: a part's spotlight, the result, a question
 * before restarting or leaving, the lab's options, and Puff-Puff's tip, from the bottom up.
 */
@Composable
internal fun LabOverlays(
    session: LabSession,
    ui: LabUi,
    layers: LabLayers,
    finish: LabFinish,
    loadImage: suspend (String) -> ImageBitmap?,
    chromeBottom: Dp,
    onBack: () -> Unit,
    onOpenLab: (String) -> Unit,
    onGoHome: () -> Unit,
) {
    // An inspection is a focused mode, not a card layered beneath the toolbar. It intentionally
    // dims the app chrome as well as the bench, leaving only the subject and its explanation
    // active.
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (session.detailOpen)
            PartSpotlight(
                session,
                WindowInsets.safeDrawing.asPaddingValues().calculateEndPadding(LayoutDirection.Ltr),
                loadImage,
            )
    }
    // The result waits a moment after the last step, so the finished build is seen first.
    var celebrate by remember(ui.completed) { mutableStateOf(false) }
    val still = Motion.reduced
    LaunchedEffect(ui.completed, still) {
        if (ui.completed) {
            if (!still) delay(RESULT_DELAY)
            celebrate = true
        }
    }
    if (session.resultOpen && celebrate)
        ResultSheet(
            session,
            ui,
            finish,
            onFinish = {
                when (finish) {
                    is LabFinish.NextLab -> onOpenLab(finish.lab.id)
                    is LabFinish.NextSocial -> onOpenLab(finish.id)
                    LabFinish.Home -> onGoHome()
                    LabFinish.BackToWorkshop,
                    LabFinish.BackToStudio,
                    is LabFinish.BackToSocial -> onBack()
                }
            },
            veilTop = chromeBottom,
        )
    val prompt = layers.prompt
    when {
        prompt != null ->
            LabConfirmation(prompt, cancel = { layers.prompt = null }) {
                layers.prompt = null
                layers.optionsOpen = false
                when (prompt) {
                    LabPrompt.Restart -> session.restart()
                    LabPrompt.Leave -> onBack()
                }
            }
        layers.optionsOpen ->
            LabOptions(
                session,
                layers.focusMode,
                onFocusModeChange = { layers.focusMode = it },
                close = { layers.optionsOpen = false },
                onRestart = { layers.prompt = LabPrompt.Restart },
            )
    }
    session.coach?.let {
        CoachOverlay(it, session::dismissCoach)
    }
}

private val RESULT_DELAY = 360.milliseconds
