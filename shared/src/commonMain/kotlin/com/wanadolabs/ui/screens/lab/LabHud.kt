package com.wanadolabs.ui.screens.lab

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.wanadolabs.ui.components.CircleButton
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopProgress
import com.wanadolabs.ui.theme.Border
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import com.wanadolabs.ui.theme.raisedShadow

/** A floating piece of lab chrome: the warm surface with a hairline and a soft lift off the mat. */
private fun Modifier.hud(shape: Shape): Modifier =
    overBench().raisedShadow(shape).clip(shape).background(Ink.surface).border(Border.hairline, Ink.line.copy(alpha = .7f), shape)

/**
 * The lab's top bar as three floating pieces rather than one wide slab: Back on its own, the title with
 * one segment per step, and the tools grouped in a capsule. The mat shows between them, so the bench
 * reads as the main surface and the chrome as things resting above it.
 */
@Composable
internal fun LabToolbar(
    title: String, ui: LabUi, onBack: () -> Unit, onMore: () -> Unit,
    zoomedIn: Boolean, onZoomOut: () -> Unit, onRestart: () -> Unit, roomy: Boolean,
    onZoomIn: () -> Unit = {}, onZoomStepOut: () -> Unit = {}
) {
    // Space.hud below the safe area keeps the bar clear of the Dynamic Island / notch rather than touching it.
    Box(Modifier.fillMaxWidth().padding(start = Space.md, end = Space.md, top = Space.hud, bottom = Space.xs), contentAlignment = Alignment.Center) {
        Row(
            Modifier.widthIn(max = 760.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.sm)
        ) {
            Box(Modifier.hud(CircleShape)) { CircleButton("Back", Glyph.Back, onBack, fill = Ink.surface, size = Dim.touch) }
            val capsule = RoundedCornerShape(Dim.radiusLg)
            Column(
                Modifier.weight(1f).hud(capsule).padding(horizontal = Space.md, vertical = Space.sm),
                verticalArrangement = Arrangement.spacedBy(Space.xs)
            ) {
                Txt(title, Type.bodyStrong, Ink.ink, maxLines = 2)
                StepTrack(ui.step, ui.totalSteps, ui.completed, Modifier.fillMaxWidth())
            }
            Row(
                Modifier.hud(capsule).padding(Space.xxs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.xxs)
            ) {
                if (roomy) {
                    // With room to spare, zoom sits beside the title, as in a maps app.
                    CircleButton("Zoom in", Glyph.ZoomIn, onZoomIn, fill = Ink.surface, size = Dim.touch)
                    CircleButton("Zoom out", Glyph.ZoomOut, onZoomStepOut, fill = Ink.surface, size = Dim.touch)
                } else if (zoomedIn) CircleButton("Show the whole bench", Glyph.ZoomOut, onZoomOut, fill = Ink.surface, size = Dim.touch)
                if (roomy && !ui.completed) CircleButton("Restart lab", Glyph.Restart, onRestart, fill = Ink.surface, size = Dim.touch)
                CircleButton("Lab options", Glyph.More, onMore, fill = Ink.surface, size = Dim.touch)
            }
        }
    }
}

/**
 * Where the learner is in the lab: one short segment per step, done ones filled, the current one lit.
 * A lab with many steps falls back to a continuous bar.
 */
@Composable
private fun StepTrack(step: Int, total: Int, completed: Boolean, modifier: Modifier) {
    val fraction = if (completed) 1f else step.toFloat() / total.coerceAtLeast(1)
    if (total !in 2..12) { WorkshopProgress(fraction, modifier); return }
    Row(modifier.progressSemantics(fraction), horizontalArrangement = Arrangement.spacedBy(Space.xxs)) {
        for (i in 0 until total) {
            val color = when {
                completed || i < step -> Ink.forest
                i == step -> Ink.glow
                else -> Ink.line
            }
            Box(Modifier.weight(1f).height(5.dp).clip(RoundedCornerShape(Dim.radiusSm)).background(color))
        }
    }
}

/**
 * Chrome laid over the bench takes the touches that land on it. Without this, a drag on any part of a card
 * that has no handler of its own (its padding, a title, a pinned question) fell through and panned the bench.
 */
internal fun Modifier.overBench(): Modifier = pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }

/**
 * Lets a piece of the lab's chrome (the reading strip) be dragged anywhere over the bench. [shift] is how far
 * it has moved from where the layout puts it. It always stays whole inside the safe area, however far it is
 * dragged or however the screen turns, and lifts a touch while it is held.
 */
@androidx.compose.runtime.Composable
internal fun Modifier.movable(shift: androidx.compose.ui.geometry.Offset, onShift: (androidx.compose.ui.geometry.Offset) -> Unit): Modifier {
    val home = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    val room = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    val current = androidx.compose.runtime.rememberUpdatedState(shift)
    val set = androidx.compose.runtime.rememberUpdatedState(onShift)
    val held = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val lift = androidx.compose.animation.core.animateFloatAsState(if (held.value && !com.wanadolabs.ui.theme.Motion.reduced) 1.03f else 1f)
    val insets = androidx.compose.foundation.layout.WindowInsets.safeDrawing
    val density = androidx.compose.ui.platform.LocalDensity.current
    val margin = with(density) { Space.sm.toPx() }
    fun clamp(o: androidx.compose.ui.geometry.Offset): androidx.compose.ui.geometry.Offset {
        val h = home.value; val r = room.value
        if (h.isEmpty || r.isEmpty) return o
        val x = o.x.coerceIn(r.left - h.left, kotlin.math.max(r.left - h.left, r.right - h.right))
        val y = o.y.coerceIn(r.top - h.top, kotlin.math.max(r.top - h.top, r.bottom - h.bottom))
        return androidx.compose.ui.geometry.Offset(x, y)
    }
    return this
        // Measured before the offset, so this is where the layout puts it, not where it was dragged to.
        .onGloballyPositioned { c ->
            home.value = c.boundsInRoot()
            val size = c.findRootCoordinates().size
            room.value = androidx.compose.ui.geometry.Rect(
                insets.getLeft(density, androidx.compose.ui.unit.LayoutDirection.Ltr) + margin, insets.getTop(density) + margin,
                size.width - insets.getRight(density, androidx.compose.ui.unit.LayoutDirection.Ltr) - margin, size.height - insets.getBottom(density) - margin
            )
        }
        .offset { clamp(current.value).let { androidx.compose.ui.unit.IntOffset(it.x.toInt(), it.y.toInt()) } }
        .graphicsLayer { scaleX = lift.value; scaleY = lift.value }
        .pointerInput(Unit) {
            // Tracked here during the drag: the state passed in only catches up at the next recomposition,
            // which can come after several pointer events.
            var at = androidx.compose.ui.geometry.Offset.Zero
            detectDragGestures(
                onDragStart = { held.value = true; at = clamp(current.value) },
                onDragEnd = { held.value = false },
                onDragCancel = { held.value = false }
            ) { change, delta -> change.consume(); at = clamp(at + delta); set.value(at) }
        }
        .semantics {
            customActions = listOf(androidx.compose.ui.semantics.CustomAccessibilityAction("Put the reading back in its place") {
                set.value(androidx.compose.ui.geometry.Offset.Zero); true
            })
        }
}
