package com.wanadolabs.ui.bench

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import com.wanadolabs.core.scene.PointMm
import com.wanadolabs.core.scene.RectMm
import kotlin.math.exp
import kotlin.math.min

/**
 * Maps bench millimetres to screen pixels. Eases toward its target so zooms and pans are smooth.
 */
class Camera {
    /** The bench point at the centre of the view, in millimetres. */
    var cx = 20f
    var cy = 27f
    /** Pixels per millimetre. */
    var scale = 4f
    private var targetCx = cx
    private var targetCy = cy
    /** The zoom the camera is heading for. */
    var targetScale = scale
        private set

    /**
     * Counts the learner's own pans and zooms, so the lab can tell its framing from theirs and
     * leave theirs alone.
     */
    var moves = 0
        private set

    /** Screen position of the camera centre, in pixels. */
    var ox = 0f
    var oy = 0f

    fun toPx(x: Double, y: Double) =
        Offset(((x - cx) * scale + ox).toFloat(), ((y - cy) * scale + oy).toFloat())

    fun toPx(point: PointMm) = toPx(point.x, point.y)

    /** A bench rectangle (a board, a reference card) as it lies on screen. */
    fun toPx(rect: RectMm) =
        Rect(toPx(rect.x, rect.y), Size(rect.w.toFloat() * scale, rect.h.toFloat() * scale))

    fun toMm(point: Offset) =
        PointMm(((point.x - ox) / scale + cx).toDouble(), ((point.y - oy) / scale + cy).toDouble())

    /** Frames [rect] in a view [width] by [height] pixels, with [pad] pixels round it. */
    fun fit(
        rect: RectMm,
        width: Float,
        height: Float,
        pad: Float,
        snap: Boolean = false,
        cap: Float = MAX_SCALE,
    ) {
        if (width <= 0 || height <= 0) return
        targetScale =
            scaleToFit(rect, width, height, pad)
                .coerceIn(MIN_SCALE, maxOf(MIN_SCALE, minOf(cap, MAX_SCALE)))
        targetCx = (rect.x + rect.w / 2).toFloat()
        targetCy = (rect.y + rect.h / 2).toFloat()
        if (snap) jumpToTarget()
    }

    /**
     * Like [fit], but centres [rect] in a region of the view (screen pixels) instead of the middle,
     * so the rest of the screen stays free, e.g. for a part's description beside it.
     */
    fun fitInto(
        rect: RectMm,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        pad: Float,
        snap: Boolean = false,
    ) {
        if (width <= 0 || height <= 0) return
        targetScale = scaleToFit(rect, width, height, pad).coerceIn(MIN_SCALE, MAX_SCALE)
        targetCx = (rect.x + rect.w / 2).toFloat() - ((left + width / 2) - ox) / targetScale
        targetCy = (rect.y + rect.h / 2).toFloat() - ((top + height / 2) - oy) / targetScale
        if (snap) jumpToTarget()
    }

    /** The scale at which [rect] fills a view [width] by [height] pixels, less [pad] round it. */
    private fun scaleToFit(rect: RectMm, width: Float, height: Float, pad: Float): Float =
        min((width - 2 * pad) / rect.w.toFloat(), (height - 2 * pad) / rect.h.toFloat())

    /**
     * Zooms smoothly by [factor] around the middle of the view, for the zoom buttons and keyboard.
     */
    fun zoomStep(factor: Float) {
        moves++
        targetScale = (targetScale * factor).coerceIn(MIN_SCALE, MAX_SCALE)
    }

    /**
     * Eases towards the target by one frame. [elapsedSec] is the frame time in seconds, a Float
     * because it feeds straight into the easing curve.
     */
    fun step(elapsedSec: Float) {
        val ease = 1f - exp(-elapsedSec * EASE_RATE)
        cx += (targetCx - cx) * ease
        cy += (targetCy - cy) * ease
        scale += (targetScale - scale) * ease
    }

    fun panBy(delta: Offset) {
        moves++
        cx -= delta.x / scale
        cy -= delta.y / scale
        targetHere()
    }

    fun zoomBy(factor: Float, around: Offset) {
        // A pinch's two fingers can briefly land on (or very near) the same pixel, which makes
        // calculateZoom() return 0, Infinity or NaN. Multiplied into scale, a NaN spreads through
        // every later zoom and pan and freezes the whole bench, so bad factors are rejected here.
        if (!factor.isFinite() || factor <= 0f) return
        moves++
        val before = toMm(around)
        val next = (scale * factor).coerceIn(MIN_SCALE, MAX_SCALE)
        if (!next.isFinite()) return
        scale = next
        val after = toMm(around)
        cx += (before.x - after.x).toFloat()
        cy += (before.y - after.y).toFloat()
        targetHere()
    }

    private fun jumpToTarget() {
        cx = targetCx
        cy = targetCy
        scale = targetScale
    }

    /** Stops any easing: the camera stays where a direct pan or pinch left it. */
    private fun targetHere() {
        targetCx = cx
        targetCy = cy
        targetScale = scale
    }

    fun copyFrom(other: Camera) {
        cx = other.cx
        cy = other.cy
        scale = other.scale
        ox = other.ox
        oy = other.oy
    }

    private companion object {
        // The floor sits well below 1 px per mm so a large bench can always be zoomed out to fit,
        // rather than being clipped with no way back. A breadboard hole pitch is 2.54 mm; at the
        // maximum a single hole fills a large part of a phone screen.
        const val MIN_SCALE = 0.3f
        const val MAX_SCALE = 160f

        /** How quickly the camera closes on its target, per second. */
        const val EASE_RATE = 7f
    }
}
