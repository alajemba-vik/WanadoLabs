package com.wanadolabs.ui.screens.lab

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.wanadolabs.core.lab.LabRunner
import com.wanadolabs.core.lab.LabSpec
import com.wanadolabs.core.scene.RectMm
import com.wanadolabs.ui.bench.Camera
import com.wanadolabs.ui.bench.FieldRenderer
import com.wanadolabs.ui.theme.Motion

/**
 * Decides what the bench camera frames: the whole lab when it opens, each step's work as the lab
 * goes on, the learner's own zoom, and a part under the spotlight. It frames inside the clear part
 * of the screen (the viewport), which LabScreen reports as the chrome around the bench changes.
 */
internal class CameraDirector(
    private val camera: Camera,
    private val lab: LabSpec,
    private val renderer: FieldRenderer,
    private val runner: LabRunner,
) {
    /**
     * True while the camera is zoomed well in past the whole-bench view, so the top bar offers to
     * zoom out.
     */
    var zoomedIn by mutableStateOf(false)
        private set

    /**
     * For a part's spotlight: true puts the part on the left and its description on the right,
     * false part above, text below.
     */
    var spotlightBeside by mutableStateOf(true)
        private set

    private var viewWidth = 0f
    private var viewHeight = 0f
    private var viewLeft = 0f
    private var viewTop = 0f
    private var padding = 0f
    /** The camera's scale showing the whole lab; 0 until the viewport is known. */
    private var overviewScale = 0f
    /**
     * The step the camera last framed, so a step is framed only once; null when it has not framed
     * the current one (the lab just opened, the overview is showing, or the screen changed).
     */
    private var framed: FramedStep? = null
    /** True until the learner or the lab moves the camera off the opening view of the whole lab. */
    private var entryOverview = true
    /**
     * The part in the spotlight, in bench space. Screen rectangles are only valid for the viewport
     * that produced them, so keeping this lets the spotlight be reframed correctly after rotation.
     */
    private var spotlightPart: RectMm? = null
    /** The learner's camera moves ([Camera.moves]) when the director last framed the bench. */
    private var movesAtFraming = 0

    /**
     * The step the lab is on now, as the camera frames it: finishing the lab counts as a new one.
     */
    private val currentStep: FramedStep
        get() = FramedStep(runner.stepIndex, runner.completed)

    /** Back to the opening view, as when the lab starts again. */
    fun reset() {
        spotlightPart = null
        framed = null
        entryOverview = true
    }

    /**
     * The clear part of the full-screen bench, in pixels: [left]/[top] skip the safe area and the
     * top bar.
     */
    fun setViewport(
        width: Float,
        height: Float,
        padding: Float,
        left: Float,
        top: Float,
    ) {
        if (width == viewWidth && height == viewHeight && left == viewLeft && top == viewTop) return
        viewWidth = width
        viewHeight = height
        viewLeft = left
        viewTop = top
        this.padding = padding
        camera.ox = left + width / 2
        camera.oy = top + height / 2
        noteOverviewScale()
        framed = null
        when {
            spotlightPart != null -> {
                // Rotation changes both the room on the bench and whether the description sits
                // beside or below the part. Never reuse the old screen-space framing.
                entryOverview = false
                frameSpotlight(snap = true)
                framed = currentStep
            }
            entryOverview -> camera.fit(overviewRect(), viewWidth, viewHeight, padding, snap = true)
            // The learner zoomed or panned since: a panel opening or closing keeps their view.
            camera.moves != movesAtFraming -> framed = currentStep
            else -> refocus(snap = true)
        }
    }

    /** Frames the current step's work, once per step, unless the lab is still on its overview. */
    fun refocus(snap: Boolean = false) {
        if (entryOverview) return
        val step = currentStep
        if (step == framed || viewWidth <= 0f) return
        framed = step
        val focus = focusRect()
        // A step whose work is already in full view keeps the camera still: moving it then (as when
        // a probe lands and the reading step begins) only shifts what the learner is looking at.
        if (!snap && inView(focus)) {
            movesAtFraming = camera.moves
            return
        }
        camera.fit(
            focus,
            viewWidth,
            viewHeight,
            padding,
            snap || Motion.reduced,
            cap = stepZoomCap(),
        )
        movesAtFraming = camera.moves
    }

    /** Frames the current step now, whatever the camera was doing. */
    fun focusTask() {
        entryOverview = false
        framed = null
        refocus()
    }

    /**
     * Button and wheel zoom: the same as a pinch, for people who cannot pinch and for mice and
     * trackpads.
     */
    fun zoomIn() {
        entryOverview = false
        camera.zoomStep(ZOOM_STEP)
    }

    fun zoomOut() {
        entryOverview = false
        camera.zoomStep(1f / ZOOM_STEP)
    }

    /** The whole lab at a glance. Ends any spotlight. */
    fun showOverview() {
        spotlightPart = null
        entryOverview = true
        if (viewWidth > 0f)
            camera.fit(
                overviewRect(withLoose = true),
                viewWidth,
                viewHeight,
                padding,
                snap = Motion.reduced,
            )
        framed = null
    }

    /**
     * Zooms in on the part drawn at [screenRect], leaving room beside it (or below it on a tall
     * screen) for its description.
     */
    fun spotlight(screenRect: Rect) {
        val topLeft = camera.toMm(screenRect.topLeft)
        val bottomRight = camera.toMm(screenRect.bottomRight)
        val w = (bottomRight.x - topLeft.x).coerceAtLeast(SPOTLIGHT_MIN_MM)
        val h = (bottomRight.y - topLeft.y).coerceAtLeast(SPOTLIGHT_MIN_MM)
        spotlightPart =
            RectMm(
                topLeft.x - w * SPOTLIGHT_MARGIN,
                topLeft.y - h * SPOTLIGHT_MARGIN,
                w * (1 + 2 * SPOTLIGHT_MARGIN),
                h * (1 + 2 * SPOTLIGHT_MARGIN),
            )
        // Mark this step as already framed, so the per-frame refocus doesn't pull the camera away.
        entryOverview = false
        framed = currentStep
        frameSpotlight(snap = Motion.reduced)
    }

    /**
     * Ends the spotlight but stays zoomed in; the top bar's zoom-out returns to the whole bench.
     */
    fun endSpotlight() {
        spotlightPart = null
    }

    /** Moves the camera on by [seconds] of the session's clock. */
    fun step(seconds: Float) {
        camera.step(seconds)
        val zoomed = overviewScale > 0f && camera.targetScale > overviewScale * ZOOMED_IN_PAST
        if (zoomed != zoomedIn) zoomedIn = zoomed
    }

    /** Frames the spotlit part in its share of the viewport for the current shape of screen. */
    private fun frameSpotlight(snap: Boolean) {
        val part = spotlightPart ?: return
        spotlightBeside = viewWidth > viewHeight * BESIDE_ASPECT
        val w = if (spotlightBeside) viewWidth * Spotlight.PART_SHARE else viewWidth
        val h = if (spotlightBeside) viewHeight else viewHeight * Spotlight.PART_SHARE
        camera.fitInto(part, viewLeft, viewTop, w, h, padding, snap || Motion.reduced)
    }

    /** The lab's own overview, or the whole workspace when the lab sets none. */
    private val overviewBounds: RectMm
        get() = lab.overview ?: renderer.workspaceBounds

    private fun noteOverviewScale() {
        val bounds = keptTo(overviewBounds)
        if (viewWidth > 0f && viewHeight > 0f)
            overviewScale =
                minOf(
                    (viewWidth - 2 * padding) / bounds.w.toFloat(),
                    (viewHeight - 2 * padding) / bounds.h.toFloat(),
                )
    }

    /**
     * The whole lab at a glance, with its circuit diagram when it has one and every part on the
     * bench, wherever it was put down (a snap laid below the board), so Fit bench brings it back. A
     * narrow view keeps to [FieldRenderer.narrowViewBounds]; [withLoose] (Fit bench) still takes in
     * any part or cable end lying loose outside it.
     */
    private fun overviewRect(withLoose: Boolean = false): RectMm {
        val lab = if (lab.card != null) overviewBounds.union(renderer.cardRect) else overviewBounds
        val kept = keptTo(partsOnBench()?.let { lab.union(it) } ?: lab)
        if (!withLoose) return kept
        return partsOnBench(looseOnly = true)?.let { kept.union(it) } ?: kept
    }

    /**
     * [rect] cut to the renderer's [FieldRenderer.narrowViewBounds] while the view is not clearly
     * wider than tall; unchanged otherwise, or when the two do not overlap.
     */
    private fun keptTo(rect: RectMm): RectMm {
        val limit = renderer.narrowViewBounds ?: return rect
        if (viewWidth >= viewHeight * WIDE_ASPECT) return rect
        val x0 = maxOf(rect.x, limit.x)
        val y0 = maxOf(rect.y, limit.y)
        val x1 = minOf(rect.x + rect.w, limit.x + limit.w)
        val y1 = minOf(rect.y + rect.h, limit.y + limit.h)
        return if (x1 > x0 && y1 > y0) RectMm(x0, y0, x1 - x0, y1 - y0) else rect
    }

    /**
     * Where every part out of the tray lies, in bench millimetres; null when there are none. With
     * [looseOnly], only movable parts with a connector out of its socket (put down on the bench, a
     * cable end left lying).
     */
    private fun partsOnBench(looseOnly: Boolean = false): RectMm? {
        val scene = runner.scene
        val field = runner.field
        val mm =
            Camera().apply {
                cx = 0f
                cy = 0f
                scale = 1f
            }
        var all: RectMm? = null
        for (part in scene.parts) {
            if (part.inTray) continue
            if (
                looseOnly &&
                    (part.fixed || part.pins.isEmpty() || part.pins.values.none { it == null })
            )
                continue
            val pins = LinkedHashMap<String, Offset>()
            for (name in field.partTypes[part.type]?.pins.orEmpty()) {
                val at =
                    part.pins[name]?.let { field.socketPos(scene.workspace, it) }
                        ?: part.restingAt[name]
                        ?: renderer.restPin(part, name, scene)
                pins[name] = mm.toPx(at)
            }
            val box = renderer.bounds(part, pins, 1f, mm, false)
            if (box.isEmpty || !box.width.isFinite() || !box.height.isFinite()) continue
            val rect =
                RectMm(
                    box.left.toDouble(),
                    box.top.toDouble(),
                    box.width.toDouble(),
                    box.height.toDouble(),
                )
            all = all?.union(rect) ?: rect
        }
        return all
    }

    private fun focusRect(): RectMm {
        val work =
            (if (runner.completed) lab.overview else runner.currentStep?.focus ?: lab.overview)
                ?: renderer.workspaceBounds
        // A lab's reference card (the circuit to build, the colour code) is its instructions: every
        // step's framing keeps it in view.
        val withCard = if (lab.card != null) work.union(renderer.cardRect) else work
        // Keep what must stay readable (the meter's display) inside the frame.
        val keep = renderer.keepInView(runner.scene) ?: return keptTo(withCard)
        return keptTo(withCard.union(keep))
    }

    /** True when all of [rect] is inside the viewport as the camera shows it now. */
    private fun inView(rect: RectMm): Boolean {
        val topLeft = camera.toMm(Offset(viewLeft + padding, viewTop + padding))
        val bottomRight =
            camera.toMm(Offset(viewLeft + viewWidth - padding, viewTop + viewHeight - padding))
        return rect.x >= topLeft.x &&
            rect.y >= topLeft.y &&
            rect.x + rect.w <= bottomRight.x &&
            rect.y + rect.h <= bottomRight.y
    }

    /**
     * How far a step may zoom in on its own. Close enough to see the holes it is about, never so
     * close that the learner loses where they are on the bench: zooming further is theirs to
     * choose.
     */
    private fun stepZoomCap(): Float =
        if (overviewScale > 0f) overviewScale * STEP_ZOOM_CAP else Float.MAX_VALUE

    private fun RectMm.union(other: RectMm): RectMm {
        val x0 = minOf(x, other.x)
        val y0 = minOf(y, other.y)
        return RectMm(
            x0,
            y0,
            maxOf(x + w, other.x + other.w) - x0,
            maxOf(y + h, other.y + other.h) - y0,
        )
    }

    /** A step as the camera frames it. */
    private data class FramedStep(val index: Int, val completed: Boolean)

    private companion object {
        /** One press of zoom in or out. */
        const val ZOOM_STEP = 1.5f
        /** How much closer than the overview a step may frame on its own. */
        const val STEP_ZOOM_CAP = 2.6f
        /** How much closer than the overview counts as zoomed in. */
        const val ZOOMED_IN_PAST = 1.25f
        /** The smallest part the spotlight frames, and the margin around it as a share. */
        const val SPOTLIGHT_MIN_MM = 4.0
        const val SPOTLIGHT_MARGIN = .12
        /**
         * A viewport this much wider than tall frames past the renderer's narrow-view bounds (the
         * PC's monitor beside its case).
         */
        const val WIDE_ASPECT = 1.2f
        /** A viewport this much wider than tall puts the description beside the part. */
        const val BESIDE_ASPECT = 1.05f
    }
}

/**
 * How a part's spotlight shares the screen. The camera frames the part in [PART_SHARE] of the
 * viewport; the description starts at [CARD_START], leaving a gap so it never covers the part.
 */
internal object Spotlight {
    const val PART_SHARE = .48f
    const val CARD_START = .55f
}
