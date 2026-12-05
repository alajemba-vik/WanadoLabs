package com.wanadolabs.ui.screens.lab.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.wanadolabs.ui.theme.Border
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import kotlin.math.max
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.guide_bigger
import wanadolabs.shared.generated.resources.guide_resize
import wanadolabs.shared.generated.resources.guide_smaller
import wanadolabs.shared.generated.resources.readout_bigger
import wanadolabs.shared.generated.resources.readout_resize
import wanadolabs.shared.generated.resources.readout_smaller

/*
 * How the learner arranges the panels over the bench: moving them, resizing them, and bringing the
 * one they touch to the front. Shared by the guide card and the reading; the parts organiser is
 * drawn, moved and resized by the bench itself.
 */

/**
 * One step of a resize button or a screen reader's "bigger" action. Keyboard and screen-reader
 * resizing uses the same step everywhere.
 */
private const val RESIZE_STEP = 1.15f

/** The factor for one resize step bigger or smaller. */
internal fun resizeStep(bigger: Boolean): Float = if (bigger) RESIZE_STEP else 1f / RESIZE_STEP

/** The panels a [ResizeGrip] can resize, and what screen readers hear for each. */
internal enum class Resizable(
    val resize: StringResource,
    val bigger: StringResource,
    val smaller: StringResource,
) {
    Guide(Res.string.guide_resize, Res.string.guide_bigger, Res.string.guide_smaller),
    Reading(Res.string.readout_resize, Res.string.readout_bigger, Res.string.readout_smaller),
}

/**
 * What a [ResizeGrip] does: follow a drag ([onDrag], by how far the finger moved), take one step
 * bigger or smaller ([onStep]) and save when the gesture ends ([onEnd]).
 */
internal class ResizeHandlers(
    val onDrag: (Offset) -> Unit,
    val onStep: (bigger: Boolean) -> Unit,
    val onEnd: () -> Unit,
)

/**
 * Chrome laid over the bench takes the touches that land on it. Without this, a drag on any part of
 * a card that has no handler of its own (its padding, a title, a pinned question) fell through and
 * panned the bench.
 */
internal fun Modifier.overBench(): Modifier =
    pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }

/**
 * Brings a panel to the front as soon as it is touched, without taking the touch: buttons, drags
 * and scrolls inside it work as usual, and no other panel moves.
 */
internal fun Modifier.bringsToFront(onFront: () -> Unit): Modifier =
    pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.type == PointerEventType.Press) onFront()
            }
        }
    }

/**
 * Lets a piece of the lab's chrome (the reading strip) be dragged anywhere over the bench. [shift]
 * is how far it has moved from where the layout puts it. It always stays whole inside the safe
 * area, however far it is dragged or however the screen turns, and stays exactly where it is let
 * go. Screen readers get [resetLabel], an action that puts it back.
 */
@Composable
internal fun Modifier.movable(
    shift: Offset,
    resetLabel: String,
    onEnd: () -> Unit = {},
    onShift: (Offset) -> Unit,
): Modifier {
    val end = rememberUpdatedState(onEnd)
    val home = remember { mutableStateOf(Rect.Zero) }
    val room = remember { mutableStateOf(Rect.Zero) }
    val current = rememberUpdatedState(shift)
    val shiftTo = rememberUpdatedState(onShift)
    val insets = WindowInsets.safeDrawing
    val density = LocalDensity.current
    val margin = with(density) { Space.sm.toPx() }
    fun clamp(wanted: Offset): Offset {
        val from = home.value
        val within = room.value
        if (from.isEmpty || within.isEmpty) return wanted
        val x =
            wanted.x.coerceIn(
                within.left - from.left,
                max(within.left - from.left, within.right - from.right),
            )
        val y =
            wanted.y.coerceIn(
                within.top - from.top,
                max(within.top - from.top, within.bottom - from.bottom),
            )
        return Offset(x, y)
    }
    return this
        // Measured before the offset, so this is where the layout puts it, not where it was
        // dragged to.
        .onGloballyPositioned { coordinates ->
            home.value = coordinates.boundsInRoot()
            val size = coordinates.findRootCoordinates().size
            room.value =
                Rect(
                    insets.getLeft(density, LayoutDirection.Ltr) + margin,
                    insets.getTop(density) + margin,
                    size.width - insets.getRight(density, LayoutDirection.Ltr) - margin,
                    size.height - insets.getBottom(density) - margin,
                )
        }
        .offset { clamp(current.value).let { IntOffset(it.x.toInt(), it.y.toInt()) } }
        .pointerInput(Unit) {
            // Tracked here during the drag: the state passed in only catches up at the next
            // recomposition, which can come after several pointer events.
            var at = Offset.Zero
            detectDragGestures(
                onDragStart = { at = clamp(current.value) },
                onDragEnd = { end.value() },
                onDragCancel = { end.value() },
            ) { change, delta ->
                change.consume()
                at = clamp(at + delta)
                shiftTo.value(at)
            }
        }
        .semantics {
            customActions =
                listOf(
                    CustomAccessibilityAction(resetLabel) {
                        shiftTo.value(Offset.Zero)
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
    what: Resizable,
    color: Color,
    handlers: ResizeHandlers,
    modifier: Modifier = Modifier,
    size: Dp = Dim.touch,
    inset: Dp = Space.xs,
) {
    val drag = rememberUpdatedState(handlers.onDrag)
    val end = rememberUpdatedState(handlers.onEnd)
    val resize = stringResource(what.resize)
    val bigger = stringResource(what.bigger)
    val smaller = stringResource(what.smaller)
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
                contentDescription = resize
                customActions =
                    listOf(
                        CustomAccessibilityAction(bigger) {
                            handlers.onStep(true)
                            true
                        },
                        CustomAccessibilityAction(smaller) {
                            handlers.onStep(false)
                            true
                        },
                    )
            },
        contentAlignment = Alignment.BottomEnd,
    ) {
        Canvas(Modifier.padding(inset).size(GRIP_STROKES)) {
            val w = this.size.width
            val stroke = GRIP_STROKE.toPx()
            // A long stroke across the corner and a short one inside it.
            for (length in listOf(1f, .5f)) drawLine(
                color,
                Offset(w * (1f - length), w),
                Offset(w, w * (1f - length)),
                stroke,
                StrokeCap.Round,
            )
        }
    }
}

/**
 * The edge a panel shows while the workspace is being arranged, so it reads as something that can
 * be adjusted.
 */
internal fun Modifier.arrangeOutline(shape: Shape): Modifier =
    border(Border.outline, Ink.handle, shape)

/** [arrangeOutline] laid over a panel that keeps its own border. */
@Composable
internal fun ArrangeOutline(shape: Shape, modifier: Modifier = Modifier) {
    Box(modifier.arrangeOutline(shape))
}

/** The size of a resize grip's two strokes, and their width. */
private val GRIP_STROKES = 14.dp
private val GRIP_STROKE = 1.6.dp
