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
    var cx = 20f
    var cy = 27f
    var scale = 4f
    private var tcx = cx
    private var tcy = cy
    private var tscale = scale
    /** Screen position of the camera centre, in pixels. */
    var ox = 0f
    var oy = 0f
    // The floor sits well below 1 px per mm so a large bench can always be zoomed out to fit,
    // rather
    // than being clipped with no way back. A breadboard hole pitch is 2.54 mm; at the maximum a
    // single hole fills a large part of a phone screen.
    var minScale = 0.3f
    var maxScale = 160f

    fun toPx(x: Double, y: Double) =
        Offset(((x - cx) * scale + ox).toFloat(), ((y - cy) * scale + oy).toFloat())

    fun toPx(p: PointMm) = toPx(p.x, p.y)

    /** A bench rectangle (a board, a reference card) as it lies on screen. */
    fun toPx(r: RectMm) = Rect(toPx(r.x, r.y), Size(r.w.toFloat() * scale, r.h.toFloat() * scale))

    fun toMm(p: Offset) =
        PointMm(((p.x - ox) / scale + cx).toDouble(), ((p.y - oy) / scale + cy).toDouble())

    fun fit(
        r: RectMm,
        width: Float,
        height: Float,
        pad: Float,
        snap: Boolean = false,
        cap: Float = maxScale,
    ) {
        if (width <= 0 || height <= 0) return
        tscale =
            min((width - 2 * pad) / r.w.toFloat(), (height - 2 * pad) / r.h.toFloat())
                .coerceIn(minScale, maxOf(minScale, minOf(cap, maxScale)))
        tcx = (r.x + r.w / 2).toFloat()
        tcy = (r.y + r.h / 2).toFloat()
        if (snap) jumpToTarget()
    }

    /**
     * Like [fit], but centres [r] in a region of the view (screen pixels) instead of the middle, so
     * the rest of the screen stays free, e.g. for a part's description beside it.
     */
    fun fitInto(
        r: RectMm,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        pad: Float,
        snap: Boolean = false,
    ) {
        if (width <= 0 || height <= 0) return
        tscale =
            min((width - 2 * pad) / r.w.toFloat(), (height - 2 * pad) / r.h.toFloat())
                .coerceIn(minScale, maxScale)
        tcx = (r.x + r.w / 2).toFloat() - ((left + width / 2) - ox) / tscale
        tcy = (r.y + r.h / 2).toFloat() - ((top + height / 2) - oy) / tscale
        if (snap) jumpToTarget()
    }

    /**
     * Zooms smoothly by [factor] around the middle of the view, for the zoom buttons and keyboard.
     */
    fun zoomStep(factor: Float) {
        tscale = (tscale * factor).coerceIn(minScale, maxScale)
    }

    /** The zoom the camera is heading for. */
    val targetScale: Float
        get() = tscale

    fun step(dtSec: Float) {
        val k = 1f - exp(-dtSec * 7f)
        cx += (tcx - cx) * k
        cy += (tcy - cy) * k
        scale += (tscale - scale) * k
    }

    fun panBy(d: Offset) {
        cx -= d.x / scale
        cy -= d.y / scale
        targetHere()
    }

    fun zoomBy(factor: Float, around: Offset) {
        // A pinch's two fingers can briefly land on (or very near) the same pixel, which makes
        // calculateZoom() return 0, Infinity or NaN. Multiplied into scale, a NaN spreads through
        // every later zoom and pan and freezes the whole bench, so bad factors are rejected here.
        if (!factor.isFinite() || factor <= 0f) return
        val before = toMm(around)
        val next = (scale * factor).coerceIn(minScale, maxScale)
        if (!next.isFinite()) return
        scale = next
        val after = toMm(around)
        cx += (before.x - after.x).toFloat()
        cy += (before.y - after.y).toFloat()
        targetHere()
    }

    private fun jumpToTarget() {
        cx = tcx
        cy = tcy
        scale = tscale
    }

    /** Stops any easing: the camera stays where a direct pan or pinch left it. */
    private fun targetHere() {
        tcx = cx
        tcy = cy
        tscale = scale
    }

    fun copyFrom(c: Camera) {
        cx = c.cx
        cy = c.cy
        scale = c.scale
        ox = c.ox
        oy = c.oy
    }
}
