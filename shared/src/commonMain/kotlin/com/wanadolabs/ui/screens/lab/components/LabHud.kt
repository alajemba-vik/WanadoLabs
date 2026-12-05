package com.wanadolabs.ui.screens.lab.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.wanadolabs.ui.components.CircleButton
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.PushButton
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.screens.lab.LabUi
import com.wanadolabs.ui.theme.Border
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type

@Composable
internal fun LabToolbar(
    title: String,
    ui: LabUi,
    onBack: () -> Unit,
    onMore: () -> Unit,
    zoomedIn: Boolean,
    onZoomOut: () -> Unit,
    roomy: Boolean,
    onZoomIn: () -> Unit = {},
    onZoomStepOut: () -> Unit = {},
    arranging: Boolean = false,
    onDone: () -> Unit = {},
) {
    // One quiet dark rail in the lab's chrome colour: Back, the title with a segment per step, then
    // the tools.
    val rail = RoundedCornerShape(Dim.radiusMd)
    val railColor = Ink.night
    val light = Ink.paper
    val secondary = Ink.surfaceLine
    Box(
        Modifier.fillMaxWidth().padding(horizontal = Space.sm, vertical = Space.xs),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.fillMaxWidth()
                .overBench()
                .clip(rail)
                .background(railColor)
                .border(Border.hairline, Ink.nightLine.copy(alpha = .7f), rail)
                .padding(horizontal = Space.xxs, vertical = Space.xxs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.xxs),
        ) {
            CircleButton(
                "Back",
                Glyph.Back,
                onBack,
                fill = railColor,
                color = light,
                size = Dim.touch,
            )
            Column(
                Modifier.weight(1f).padding(horizontal = Space.xs),
                verticalArrangement = Arrangement.spacedBy(Space.xxs),
            ) {
                if (arranging) {
                    // While arranging, the bar says what is going on and how, instead of the lab's
                    // progress.
                    Txt("Arrange workspace", Type.button, light, maxLines = 1)
                    Txt(
                        "Drag a panel to move it, its corner to resize it",
                        Type.caption,
                        secondary,
                        maxLines = 2,
                    )
                } else {
                    Txt(title, Type.button, light, maxLines = 2)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Space.sm),
                    ) {
                        val total = ui.totalSteps.coerceAtLeast(1)
                        val current = if (ui.completed) total else (ui.step + 1).coerceIn(1, total)
                        Txt(
                            if (ui.completed) "Complete" else "$current / $total",
                            Type.caption,
                            secondary,
                            maxLines = 1,
                        )
                        StepTrack(ui.step, total, ui.completed, Modifier.weight(1f))
                    }
                }
            }
            if (arranging) {
                PushButton("Done", onDone, fillOnCompact = false)
                return@Row
            }
            if (roomy) {
                CircleButton(
                    "Zoom in",
                    Glyph.ZoomIn,
                    onZoomIn,
                    fill = railColor,
                    color = light,
                    size = Dim.touch,
                )
                CircleButton(
                    "Zoom out",
                    Glyph.ZoomOut,
                    onZoomStepOut,
                    fill = railColor,
                    color = light,
                    size = Dim.touch,
                )
                CircleButton(
                    "Fit workbench",
                    Glyph.Frame,
                    onZoomOut,
                    fill = railColor,
                    color = light,
                    size = Dim.touch,
                )
            } else if (zoomedIn) {
                CircleButton(
                    "Fit workbench",
                    Glyph.Frame,
                    onZoomOut,
                    fill = railColor,
                    color = light,
                    size = Dim.touch,
                )
            }
            CircleButton(
                "Lab options",
                Glyph.More,
                onMore,
                fill = railColor,
                color = light,
                size = Dim.touch,
            )
        }
    }
}

/**
 * Where the learner is in the lab: one short segment per step, done ones filled, the current one
 * lit. A lab with many steps falls back to a continuous bar.
 */
@Composable
private fun StepTrack(step: Int, total: Int, completed: Boolean, modifier: Modifier) {
    val count = total.coerceAtLeast(1)
    val fraction = if (completed) 1f else step.toFloat().div(count).coerceIn(0f, 1f)
    val track = Ink.nightLine
    if (count > 12) {
        Box(
            modifier
                .height(4.dp)
                .progressSemantics(fraction)
                .clip(RoundedCornerShape(Dim.radiusSm))
                .background(track)
        ) {
            Box(Modifier.fillMaxWidth(fraction).height(4.dp).background(Ink.glow))
        }
        return
    }
    Row(
        modifier.progressSemantics(fraction),
        horizontalArrangement = Arrangement.spacedBy(Space.xxs),
    ) {
        repeat(count) { i ->
            val color =
                when {
                    completed || i < step -> Ink.mint
                    i == step -> Ink.glow
                    else -> track
                }
            Box(
                Modifier.weight(1f)
                    .height(4.dp)
                    .clip(RoundedCornerShape(Dim.radiusSm))
                    .background(color)
            )
        }
    }
}

/**
 * Chrome laid over the bench takes the touches that land on it. Without this, a drag on any part of
 * a card that has no handler of its own (its padding, a title, a pinned question) fell through and
 * panned the bench.
 */
internal fun Modifier.overBench(): Modifier =
    pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }

/**
 * Lets a piece of the lab's chrome (the reading strip) be dragged anywhere over the bench. [shift]
 * is how far it has moved from where the layout puts it. It always stays whole inside the safe
 * area, however far it is dragged or however the screen turns, and stays exactly where it is let
 * go.
 */
@androidx.compose.runtime.Composable
internal fun Modifier.movable(
    shift: androidx.compose.ui.geometry.Offset,
    onEnd: () -> Unit = {},
    onShift: (androidx.compose.ui.geometry.Offset) -> Unit,
): Modifier {
    val end = androidx.compose.runtime.rememberUpdatedState(onEnd)
    val home =
        androidx.compose.runtime.remember {
            androidx.compose.runtime.mutableStateOf(androidx.compose.ui.geometry.Rect.Zero)
        }
    val room =
        androidx.compose.runtime.remember {
            androidx.compose.runtime.mutableStateOf(androidx.compose.ui.geometry.Rect.Zero)
        }
    val current = androidx.compose.runtime.rememberUpdatedState(shift)
    val set = androidx.compose.runtime.rememberUpdatedState(onShift)
    val held = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val insets = androidx.compose.foundation.layout.WindowInsets.safeDrawing
    val density = androidx.compose.ui.platform.LocalDensity.current
    val margin = with(density) { Space.sm.toPx() }
    fun clamp(o: androidx.compose.ui.geometry.Offset): androidx.compose.ui.geometry.Offset {
        val h = home.value
        val r = room.value
        if (h.isEmpty || r.isEmpty) return o
        val x = o.x.coerceIn(r.left - h.left, kotlin.math.max(r.left - h.left, r.right - h.right))
        val y = o.y.coerceIn(r.top - h.top, kotlin.math.max(r.top - h.top, r.bottom - h.bottom))
        return androidx.compose.ui.geometry.Offset(x, y)
    }
    return this
        // Measured before the offset, so this is where the layout puts it, not where it was dragged
        // to.
        .onGloballyPositioned { c ->
            home.value = c.boundsInRoot()
            val size = c.findRootCoordinates().size
            room.value =
                androidx.compose.ui.geometry.Rect(
                    insets.getLeft(density, androidx.compose.ui.unit.LayoutDirection.Ltr) + margin,
                    insets.getTop(density) + margin,
                    size.width -
                        insets.getRight(density, androidx.compose.ui.unit.LayoutDirection.Ltr) -
                        margin,
                    size.height - insets.getBottom(density) - margin,
                )
        }
        .offset {
            clamp(current.value).let {
                androidx.compose.ui.unit.IntOffset(it.x.toInt(), it.y.toInt())
            }
        }
        .pointerInput(Unit) {
            // Tracked here during the drag: the state passed in only catches up at the next
            // recomposition,
            // which can come after several pointer events.
            var at = androidx.compose.ui.geometry.Offset.Zero
            detectDragGestures(
                onDragStart = {
                    held.value = true
                    at = clamp(current.value)
                },
                onDragEnd = {
                    held.value = false
                    end.value()
                },
                onDragCancel = {
                    held.value = false
                    end.value()
                },
            ) { change, delta ->
                change.consume()
                at = clamp(at + delta)
                set.value(at)
            }
        }
        .semantics {
            customActions =
                listOf(
                    androidx.compose.ui.semantics.CustomAccessibilityAction(
                        "Put the reading back in its place"
                    ) {
                        set.value(androidx.compose.ui.geometry.Offset.Zero)
                        end.value()
                        true
                    }
                )
        }
}

/**
 * The corner grip that makes a piece of lab chrome bigger or smaller: two short diagonal strokes in
 * the bottom-right corner, as on a window, inside a full touch target. Drag it out to grow, in to
 * shrink. Screen readers get "bigger" and "smaller" actions in place of the drag.
 */
@Composable
internal fun ResizeGrip(
    what: String,
    color: androidx.compose.ui.graphics.Color,
    onDrag: (androidx.compose.ui.geometry.Offset) -> Unit,
    onStep: (bigger: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    onEnd: () -> Unit = {},
    size: androidx.compose.ui.unit.Dp = Dim.touch,
    inset: androidx.compose.ui.unit.Dp = Space.xs,
) {
    val drag = androidx.compose.runtime.rememberUpdatedState(onDrag)
    val end = androidx.compose.runtime.rememberUpdatedState(onEnd)
    Box(
        modifier
            .size(size)
            .pointerInput(Unit) {
                detectDragGestures(onDragEnd = { end.value() }, onDragCancel = { end.value() }) {
                    change,
                    delta ->
                    change.consume()
                    drag.value(delta)
                }
            }
            .semantics {
                contentDescription = "Resize the $what"
                customActions =
                    listOf(
                        androidx.compose.ui.semantics.CustomAccessibilityAction(
                            "Make the $what bigger"
                        ) {
                            onStep(true)
                            true
                        },
                        androidx.compose.ui.semantics.CustomAccessibilityAction(
                            "Make the $what smaller"
                        ) {
                            onStep(false)
                            true
                        },
                    )
            },
        contentAlignment = Alignment.BottomEnd,
    ) {
        androidx.compose.foundation.Canvas(Modifier.padding(inset).size(14.dp)) {
            val w = this.size.width
            val stroke = 1.6.dp.toPx()
            for (k in listOf(1f, .5f)) drawLine(
                color,
                androidx.compose.ui.geometry.Offset(w * (1f - k), w),
                androidx.compose.ui.geometry.Offset(w, w * (1f - k)),
                stroke,
                androidx.compose.ui.graphics.StrokeCap.Round,
            )
        }
    }
}

/**
 * Brings a panel to the front as soon as it is touched, without taking the touch: buttons, drags
 * and scrolls inside it work as usual, and no other panel moves.
 */
internal fun Modifier.bringsToFront(onFront: () -> Unit): Modifier =
    pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val event =
                    awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                if (event.type == androidx.compose.ui.input.pointer.PointerEventType.Press)
                    onFront()
            }
        }
    }

/**
 * The subtle edge a panel shows while the workspace is being arranged, so it reads as something
 * that can be adjusted.
 */
@Composable
internal fun ArrangeOutline(
    shape: androidx.compose.ui.graphics.Shape,
    modifier: Modifier = Modifier,
) {
    Box(modifier.border(Border.outline, Ink.handle, shape))
}
