package com.wanadolabs.ui.screens.activity

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wanadolabs.ui.components.CircleButton
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.theme.Ink
import kotlin.time.Duration.Companion.seconds
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import wanadolabs.shared.generated.resources.*

/** Only a confirmed unread count produces a notification dot. */
@Composable
fun ActivityButton(onOpen: () -> Unit, model: ActivityViewModel = koinViewModel()) {
    val state by model.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) {
        while (true) {
            model.count()
            kotlinx.coroutines.delay(30.seconds)
        }
    }
    val label =
        if (state.unread > 0) stringResource(Res.string.social_unread, state.unread)
        else stringResource(Res.string.social_activity)
    Box {
        CircleButton(label, Glyph.Bell, onOpen, fill = Ink.surfaceMuted, outlined = true)
        if (state.unread > 0)
            Box(Modifier.align(Alignment.TopEnd).size(10.dp).background(Ink.bad, CircleShape))
    }
}
