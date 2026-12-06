package com.wanadolabs.ui.screens.lab

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wanadolabs.ui.bench.TrayDock
import com.wanadolabs.ui.bench.trayDockFor
import com.wanadolabs.ui.bench.trayOnSide
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Space

/**
 * Where the lab's chrome goes for one size of screen: how big the guide card may be and where its
 * home is, and how much of the bench the camera must keep clear of it. Worked out from the room
 * below the safe area ([width] by [height]); none of it depends on where the learner has moved a
 * panel, so moving one never moves the equipment. [extraRoom] is set while the card holds more than
 * the step's words: a question's answers, or a hint the learner asked for.
 */
internal data class LabLayout(
    val width: Dp,
    val height: Dp,
    val extraRoom: Boolean,
    val hasStorage: Boolean,
) {
    /** A phone-width bench: the guide sits along the bottom instead of down the side. */
    val narrow = width < NARROW_WIDTH
    /** Wide enough for the zoom buttons to sit in the top bar all the time. */
    val toolbarRoomy = width >= ROOMY_TOOLBAR_WIDTH
    /** A phone held sideways: the parts rack runs down the right and the guide down the left. */
    val sideways = trayOnSide(width, height)
    /** The organiser's home is along the bottom, so the guide's home sits above it. */
    private val trayAtBottom = hasStorage && trayDockFor(width, height) == TrayDock.Bottom
    private val sideGuide = minOf(SIDE_GUIDE_MAX, width * SIDE_GUIDE_SHARE)

    /**
     * The guide's height along the bottom. A question needs room for its answers and the
     * explanation that follows, and an open hint room to be read without scrolling; a desktop has
     * the room.
     */
    private val guideHeight =
        ((height - (if (trayAtBottom) Dim.tray else 0.dp) - GUIDE_CLEARANCE) *
                ((if (narrow) GUIDE_SHARE_NARROW else GUIDE_SHARE_WIDE) +
                    (if (extraRoom) GUIDE_SHARE_EXTRA else 0f)))
            .coerceAtLeast(GUIDE_MIN_HEIGHT)

    val maxCardWidth: Dp =
        when {
            sideways -> sideGuide
            narrow -> NARROW_GUIDE_WIDTH
            else -> DESKTOP_GUIDE_WIDTH
        }

    val maxCardHeight: Dp =
        if (sideways) (height - GUIDE_MARGIN * 2).coerceAtLeast(SIDE_GUIDE_MIN_HEIGHT)
        else guideHeight

    /** The card's home sits clear of the organiser's home; once moved, it may overlap anything. */
    val homeLift: Dp = if (trayAtBottom) Dim.tray + Space.sm else 0.dp

    /** The strip along the bottom the camera keeps clear while the guide is open there. */
    fun guideBottomReserved(guideOpen: Boolean): Dp =
        if (!sideways && narrow && guideOpen) guideHeight + GUIDE_MARGIN else 0.dp

    /** The strip down the side the camera keeps clear while the guide is open there. */
    fun sideGuideWidth(guideOpen: Boolean): Dp =
        when {
            guideOpen && sideways -> sideGuide + GUIDE_MARGIN * 2
            guideOpen && !narrow -> DESKTOP_GUIDE_WIDTH + GUIDE_MARGIN * 2
            else -> 0.dp
        }

    private companion object {
        /** A phone-width bench is narrower than this. */
        val NARROW_WIDTH = 680.dp
        /** A bench this wide keeps the zoom buttons in the top bar. */
        val ROOMY_TOOLBAR_WIDTH = 560.dp
        /** Width of the guide panel on a wide screen; the bench keeps this strip clear. */
        val DESKTOP_GUIDE_WIDTH = 380.dp
        val NARROW_GUIDE_WIDTH = 440.dp
        /** On a phone held sideways the guide takes this share of the width, up to the most. */
        val SIDE_GUIDE_MAX = 280.dp
        const val SIDE_GUIDE_SHARE = .34f
        val SIDE_GUIDE_MIN_HEIGHT = 120.dp
        /** The top bar and its margins, which the guide's share of the height leaves out. */
        val GUIDE_CLEARANCE = 96.dp
        val GUIDE_MIN_HEIGHT = 82.dp
        /**
         * The share of the height the guide may take along the bottom, and the extra for answers or
         * an open hint.
         */
        const val GUIDE_SHARE_NARROW = .37f
        const val GUIDE_SHARE_WIDE = .62f
        const val GUIDE_SHARE_EXTRA = .10f
    }
}

/** The guide card keeps this clear of the edges of the bench, wherever it is moved. */
internal val GUIDE_MARGIN = Space.md
