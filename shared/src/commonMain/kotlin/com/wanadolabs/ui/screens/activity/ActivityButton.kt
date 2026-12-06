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
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.social_activity
import wanadolabs.shared.generated.resources.social_unread

/**
 * The bell that opens Activity, with a dot while something is unread. The count is read again every
 * [COUNT_EVERY] while the bell is on screen; there is no push to say so sooner.
 */
@Composable
fun ActivityButton(onOpen: () -> Unit, model: ActivityViewModel = koinViewModel()) {
    val state by model.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) {
        while (true) {
            model.count()
            delay(COUNT_EVERY)
        }
    }
    val label =
        if (state.unread > 0)
            pluralStringResource(Res.plurals.social_unread, state.unread, state.unread)
        else stringResource(Res.string.social_activity)
    Box {
        CircleButton(label, Glyph.Bell, onOpen, fill = Ink.surfaceMuted, outlined = true)
        if (state.unread > 0)
            Box(Modifier.align(Alignment.TopEnd).size(UNREAD_DOT).background(Ink.bad, CircleShape))
    }
}

private val COUNT_EVERY = 30.seconds

/** The dot on the bell. */
private val UNREAD_DOT = 10.dp
