package com.wanadolabs.ui.screens.studio.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.wanadolabs.ui.components.CardHeader
import com.wanadolabs.ui.components.sidePanelWidth
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Motion
import com.wanadolabs.ui.theme.Space
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.action_close

/**
 * A sheet that slides in from the start edge over Lab Studio, holding My labs: [title] with a close
 * button, then [content], which scrolls. A tap beside it, the close button or Back slides it away
 * before [onClose]; with reduced motion it appears and goes without sliding.
 */
@Composable
fun StudioDrawer(
    title: String,
    onClose: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shown = remember { Animatable(if (Motion.reduced) 1f else 0f) }
    val scope = rememberCoroutineScope()
    var closing by remember { mutableStateOf(false) }
    val close: () -> Unit = {
        if (!closing) {
            closing = true
            scope.launch {
                shown.animateTo(0f, Motion.tween(SLIDE_OUT))
                onClose()
            }
        }
    }
    LaunchedEffect(Unit) { shown.animateTo(1f, Motion.tween(SLIDE_IN)) }
    // Hidden, the drawer sits just past the start edge: the left, or the right in a right-to-left
    // language.
    val away = if (LocalLayoutDirection.current == LayoutDirection.Ltr) -1f else 1f
    Dialog(close, DialogProperties(usePlatformDefaultWidth = false)) {
        BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            DrawerRow(title, sidePanelWidth(maxWidth), away, shown.value, close, content)
        }
    }
}

/** The sheet, [width] wide and [shown] of the way in, and the strip beside it that closes it. */
@Composable
private fun DrawerRow(
    title: String,
    width: Dp,
    away: Float,
    shown: Float,
    close: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Row(Modifier.fillMaxSize()) {
        Column(
            Modifier.padding(Space.sm)
                .width(width)
                .fillMaxHeight()
                .graphicsLayer { translationX = away * size.width * (1f - shown) }
                .clip(RoundedCornerShape(Dim.radiusLg))
                .background(Ink.paper)
                .padding(Space.card),
            verticalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            CardHeader(title, close)
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Space.md),
                content = content,
            )
        }
        val closeLabel = stringResource(Res.string.action_close)
        // The rest of the window, dimmed by the dialog: a tap there closes the drawer.
        Spacer(
            Modifier.weight(1f)
                .fillMaxHeight()
                .clickable(null, null, role = Role.Button, onClick = close)
                .semantics { contentDescription = closeLabel }
        )
    }
}

private val SLIDE_IN = 240.milliseconds
private val SLIDE_OUT = 180.milliseconds
