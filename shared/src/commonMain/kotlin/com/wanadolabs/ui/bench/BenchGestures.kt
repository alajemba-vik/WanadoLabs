package com.wanadolabs.ui.bench

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import com.wanadolabs.ui.screens.lab.LabSession
import com.wanadolabs.ui.screens.lab.arranging
import com.wanadolabs.ui.screens.lab.endTurn
import kotlin.math.exp

// Pointer input on the bench: the wheel zooms, and a press, drag, pinch or release goes to a
// BenchPointer, which turns it into lab actions. Distances below are in dp.

/**
 * One wheel step scrolls the rack this far. Steps are capped so a free-spinning wheel can't fling.
 */
private const val WHEEL_SCROLL = 18f
private const val WHEEL_CAP = 10f
private const val WHEEL_ZOOM = 0.12f

/** Mouse wheel and trackpad pinch (which browsers report as a wheel) zoom around the pointer. */
internal fun Modifier.benchWheel(
    session: LabSession,
    drag: DragState,
    trayFor: (Size) -> Tray,
    dp: Float,
): Modifier =
    pointerInput(session) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent()
                if (event.type != PointerEventType.Scroll) continue
                // Arranging the workspace leaves the camera exactly where it is.
                if (session.arranging) continue
                val change = event.changes.firstOrNull() ?: continue
                val dy = change.scrollDelta.y
                val dx = change.scrollDelta.x
                val storage = trayFor(Size(size.width.toFloat(), size.height.toFloat()))
                val count = homes(session).size
                if (storage.contains(change.position, count)) {
                    val delta = if (storage.side || dx == 0f) dy else dx
                    if (delta.isFinite()) {
                        drag.trayScroll =
                            (drag.trayScroll +
                                    delta.coerceIn(-WHEEL_CAP, WHEEL_CAP) * WHEEL_SCROLL * dp)
                                .coerceIn(0f, storage.maxScroll(count))
                        change.consume()
                    }
                } else if (dy != 0f && dy.isFinite()) {
                    session.camera.zoomBy(
                        exp(-dy.coerceIn(-WHEEL_CAP, WHEEL_CAP) * WHEEL_ZOOM),
                        change.position,
                    )
                    change.consume()
                }
            }
        }
    }

/** Touches, mouse drags and pinches on the bench, from the first press to the last release. */
internal fun Modifier.benchGestures(
    session: LabSession,
    drag: DragState,
    trayFor: (Size) -> Tray,
    dp: Float,
    haptics: HapticFeedback,
): Modifier =
    pointerInput(session) {
        awaitEachGesture {
            try {
                val firstDown = awaitFirstDown(requireUnconsumed = false)
                val tray = trayFor(Size(size.width.toFloat(), size.height.toFloat()))
                val pointer = BenchPointer(session, drag, dp, haptics)
                pointer.press(firstDown.position, tray, firstDown.type == PointerType.Touch)
                session.bench.gestureHeld = true
                session.bench.gesture++
                if (session.arranging && drag.grab == null) {
                    // The experiment is set aside while arranging: a touch on the bench does
                    // nothing.
                    do {
                        val event = awaitPointerEvent()
                        event.changes.forEach { it.consume() }
                    } while (event.changes.any { it.pressed })
                    return@awaitEachGesture
                }
                var multi = false
                while (true) {
                    val event = awaitPointerEvent()
                    val pressed = event.changes.filter { it.pressed }
                    if (pressed.isEmpty()) break
                    if (pressed.size >= 2) {
                        session.bench.puffGazeTarget = null
                        multi = true
                        pointer.pinch()
                        session.camera.zoomBy(event.calculateZoom(), event.calculateCentroid())
                        session.camera.panBy(event.calculatePan())
                    } else if (!multi) pointer.move(pressed.first().position, tray)
                    event.changes.forEach { it.consume() }
                }
                pointer.release(tray)
            } finally {
                // However the gesture ends (released, cancelled), Puff-Puff looks ahead again and
                // the camera may frame the step again.
                session.bench.puffGazeTarget = null
                session.bench.gestureHeld = false
                // A cancelled gesture never leaves the steps waiting for a dial or a lead.
                session.endTurn()
            }
        }
    }
