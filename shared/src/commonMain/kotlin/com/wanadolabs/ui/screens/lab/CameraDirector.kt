package com.wanadolabs.ui.screens.lab

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import com.wanadolabs.core.lab.LabRunner
import com.wanadolabs.core.lab.LabSpec
import com.wanadolabs.core.lab.StepKind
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

    private var viewW = 0f
    private var viewH = 0f
    private var viewLeft = 0f
    private var viewTop = 0f
    private var pad = 0f
    private var overviewScale = 0f
    /** The step (or the overview) the camera last framed, so a step is framed only once. */
    private var lastFocusKey = ""
    /** True until the learner or the lab moves the camera off the opening view of the whole lab. */
    private var entryOverview = true
    /**
     * The part in the spotlight, in bench space. Screen rectangles are only valid for the viewport
     * that produced them, so keeping this lets the spotlight be reframed correctly after rotation.
     */
    private var spotlightPart: RectMm? = null

    private val stepKey: String
        get() = "${runner.stepIndex}/${runner.completed}"

    /** Back to the opening view, as when the lab starts again. */
    fun reset() {
        spotlightPart = null
        lastFocusKey = ""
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
        if (width == viewW && height == viewH && left == viewLeft && top == viewTop) return
        viewW = width
        viewH = height
        viewLeft = left
        viewTop = top
        pad = padding
        camera.ox = left + width / 2
        camera.oy = top + height / 2
        noteOverviewScale()
        lastFocusKey = ""
        if (spotlightPart != null) {
            // Rotation changes both the room on the bench and whether the description sits beside
            // or below the part. Never reuse the old screen-space framing.
            entryOverview = false
            frameSpotlight(snap = true)
            lastFocusKey = stepKey
        } else if (entryOverview) {
            camera.fit(overviewRect(), viewW, viewH, pad, snap = true)
            lastFocusKey = OVERVIEW
        } else refocus(snap = true)
    }

    /** Frames the current step's work, once per step, unless the lab is still on its overview. */
    fun refocus(snap: Boolean = false) {
        if (entryOverview) return
        val key = stepKey
        if (key == lastFocusKey || viewW <= 0f) return
        lastFocusKey = key
        camera.fit(focusRect(), viewW, viewH, pad, snap || Motion.reduced, cap = stepZoomCap())
    }

    /** Frames the current step now, whatever the camera was doing. */
    fun focusTask() {
        entryOverview = false
        lastFocusKey = ""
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
        if (viewW > 0f) camera.fit(overviewRect(), viewW, viewH, pad, snap = Motion.reduced)
        lastFocusKey = OVERVIEW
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
        lastFocusKey = stepKey
        frameSpotlight(snap = Motion.reduced)
    }

    /**
     * Ends the spotlight but stays zoomed in; the top bar's zoom-out returns to the whole bench.
     */
    fun endSpotlight() {
        spotlightPart = null
    }

    fun step(dtSec: Float) {
        camera.step(dtSec)
        val zoomed = overviewScale > 0f && camera.targetScale > overviewScale * ZOOMED_IN_PAST
        if (zoomed != zoomedIn) zoomedIn = zoomed
    }

    /** Frames the spotlit part in its share of the viewport for the current shape of screen. */
    private fun frameSpotlight(snap: Boolean) {
        val part = spotlightPart ?: return
        spotlightBeside = viewW > viewH * BESIDE_ASPECT
        val w = if (spotlightBeside) viewW * Spotlight.PART_SHARE else viewW
        val h = if (spotlightBeside) viewH else viewH * Spotlight.PART_SHARE
        camera.fitInto(part, viewLeft, viewTop, w, h, pad, snap || Motion.reduced)
    }

    /** The lab's own overview, or the whole workspace when the lab sets none. */
    private val overviewBounds: RectMm
        get() = lab.overview ?: renderer.workspaceBounds

    private fun noteOverviewScale() {
        val bounds = overviewBounds
        if (viewW > 0f && viewH > 0f)
            overviewScale =
                minOf(
                    (viewW - 2 * pad) / bounds.w.toFloat(),
                    (viewH - 2 * pad) / bounds.h.toFloat(),
                )
    }

    /** The whole lab at a glance, with its circuit diagram when it has one. */
    private fun overviewRect(): RectMm =
        if (lab.card != null) overviewBounds.union(renderer.cardRect) else overviewBounds

    private fun focusRect(): RectMm {
        val work =
            (if (runner.completed) lab.overview else runner.currentStep?.focus ?: lab.overview)
                ?: renderer.workspaceBounds
        // A question about the circuit diagram needs the diagram in view.
        val withCard =
            if (lab.card != null && runner.currentStep?.kind == StepKind.PICK)
                work.union(renderer.cardRect)
            else work
        // Keep what must stay readable (the meter's display) inside the frame.
        val keep = renderer.keepInView(runner.scene) ?: return withCard
        return withCard.union(keep)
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

    private companion object {
        const val OVERVIEW = "overview"
        /** One press of zoom in or out. */
        const val ZOOM_STEP = 1.5f
        /** How much closer than the overview a step may frame on its own. */
        const val STEP_ZOOM_CAP = 2.6f
        /** How much closer than the overview counts as zoomed in. */
        const val ZOOMED_IN_PAST = 1.25f
        /** The smallest part the spotlight frames, and the margin around it as a share. */
        const val SPOTLIGHT_MIN_MM = 4.0
        const val SPOTLIGHT_MARGIN = .12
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
