package com.wanadolabs.ui.bench

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/** Width of the parts rack when it runs down the right side of the bench. */
internal val TRAY_SIDE_WIDTH = 116.dp

/** Below this height a landscape screen is a phone held sideways. */
private val SIDEWAYS_PHONE_HEIGHT = 480.dp

/**
 * A phone held sideways is short and wide: there the parts rack runs down the right side so the
 * bench keeps its full height. Tablets in landscape have the height to keep it along the bottom.
 */
internal fun trayOnSide(width: Dp, height: Dp): Boolean =
    width > height && height < SIDEWAYS_PHONE_HEIGHT

/**
 * Which way the parts organiser runs: along (Bottom, scrolling sideways) or upright (End, scrolling
 * up and down), and where it sits until the learner moves it. It is not a dock: the organiser can
 * be put anywhere.
 */
enum class TrayDock {
    Bottom,
    End,
}

/**
 * The organiser's shape on this screen: upright down the right on a phone held sideways, otherwise
 * along the bottom.
 */
internal fun trayDockFor(width: Dp, height: Dp): TrayDock =
    if (trayOnSide(width, height)) TrayDock.End else TrayDock.Bottom

/** How a field's parts organiser looks. */
enum class RackStyle {
    /** A dark moulded case of small drawers, lit from above, for components. */
    Case,
    /** A flat grey staging mat with roomy printed places, for big parts such as PC hardware. */
    Mat,
}

/**
 * The parts organiser's geometry, and the one source of truth for it: where it is drawn, which
 * drawer a point is over, where each part rests, how far it scrolls and where a part goes back to
 * are all worked out here from [rackBounds], so moving the organiser moves its contents and their
 * touch targets with it.
 *
 * [size] is the bench inside the safe area, [lead] the height kept clear for the top bar and
 * [inset] the safe area on the left. [at] is where the learner put the organiser's top-left corner;
 * null keeps it home.
 */
internal class Tray(
    val size: Size,
    val dock: TrayDock,
    val thickness: Float,
    val dp: Float,
    val lead: Float = 0f,
    val inset: Float = 0f,
    val style: RackStyle = RackStyle.Case,
    val at: Offset? = null,
) {
    /** For callers that still say whether the organiser holds PC hardware. */
    @Deprecated(
        "Pass the renderer's rackStyle",
        ReplaceWith("Tray(size, dock, thickness, dp, lead, inset, style, at)"),
    )
    constructor(
        size: Size,
        dock: TrayDock,
        thickness: Float,
        dp: Float,
        lead: Float = 0f,
        inset: Float = 0f,
        hardware: Boolean,
        at: Offset? = null,
    ) : this(
        size,
        dock,
        thickness,
        dp,
        lead,
        inset,
        if (hardware) RackStyle.Mat else RackStyle.Case,
        at,
    )

    val side
        get() = dock != TrayDock.Bottom

    /** One drawer's length along the organiser; a mat's parts are bigger and get more room. */
    val slot =
        when (style) {
            RackStyle.Mat -> if (side) 88 else 132
            RackStyle.Case -> if (side) 74 else 94
        } * dp

    /** The most room the organiser can have along its length. */
    val length
        get() = (if (side) size.height - lead else size.width - inset).coerceAtLeast(0f)

    /**
     * The bench left for the experiment when the organiser is at home, for the camera's first
     * framing.
     */
    val work
        get() =
            if (side) Size((size.width - thickness).coerceAtLeast(0f), size.height)
            else Size(size.width, (size.height - thickness).coerceAtLeast(0f))

    /** Position along the organiser's length; only differences and [slotAt] use it. */
    fun along(point: Offset) = if (side) point.y else point.x

    fun cross(point: Offset) = if (side) point.x else point.y

    fun rackLength(count: Int) =
        min((length - 12 * dp).coerceAtLeast(0f), max(1, count) * slot + 12 * dp)

    fun rackDepth(count: Int) =
        if (count == 0) min(thickness - 8 * dp, 54 * dp) else thickness - 8 * dp

    private fun rackSize(count: Int) =
        if (side) Size(rackDepth(count), rackLength(count))
        else Size(rackLength(count), rackDepth(count))

    /** Home: centred along the bottom, or down the right below the top bar. */
    fun home(count: Int): Offset {
        val depth = rackDepth(count)
        val rackLength = rackLength(count)
        return if (side) Offset(size.width - depth - 4 * dp, lead + (length - rackLength) / 2)
        else Offset(inset + (length - rackLength) / 2, size.height - depth - 4 * dp)
    }

    /** Keeps a top-left corner so the whole organiser stays on the bench and below the top bar. */
    fun clamp(corner: Offset, count: Int): Offset {
        val rack = rackSize(count)
        return Offset(
            corner.x.coerceIn(
                inset + 4 * dp,
                max(inset + 4 * dp, size.width - rack.width - 4 * dp),
            ),
            corner.y.coerceIn(
                lead + 16 * dp,
                max(lead + 16 * dp, size.height - rack.height - 4 * dp),
            ),
        )
    }

    fun rackOrigin(count: Int): Offset = at?.let { clamp(it, count) } ?: home(count)

    fun rackBounds(count: Int): Rect = Rect(rackOrigin(count), rackSize(count))

    fun contains(point: Offset, count: Int) = count > 0 && rackBounds(count).contains(point)

    /** Over the organiser, with a little slack, so a part let go at its edge still goes in. */
    fun canDrop(point: Offset, count: Int) = rackBounds(count).inflate(4 * dp).contains(point)

    /** A drag inside the organiser that runs more along it than across it. */
    fun isScroll(pos: Offset, down: Offset, count: Int) =
        maxScroll(count) > 0f &&
            contains(pos, count) &&
            abs(along(pos) - along(down)) > abs(cross(pos) - cross(down))

    fun maxScroll(count: Int) =
        max(0f, count * slot - (rackLength(count) - 12 * dp).coerceAtLeast(0f))

    fun scrolled(atDown: Float, pos: Offset, down: Offset, count: Int) =
        (atDown - (along(pos) - along(down))).coerceIn(0f, maxScroll(count))

    /** The carrying handle, on the edge that faces the bench. */
    fun grip(count: Int): Offset {
        val rack = rackBounds(count)
        return if (side) Offset(rack.left - 4 * dp, rack.center.y)
        else Offset(rack.center.x, rack.top - 4 * dp)
    }

    /** A fingertip-sized area round the handle, longer along the edge than across it. */
    fun onGrip(point: Offset, count: Int): Boolean {
        val grip = grip(count)
        val dx = abs(point.x - grip.x)
        val dy = abs(point.y - grip.y)
        return if (side) dx <= 22 * dp && dy <= 32 * dp else dx <= 32 * dp && dy <= 22 * dp
    }

    /** The resize corner: bottom right, as on the guide card and the reading. */
    fun corner(count: Int): Offset = rackBounds(count).bottomRight

    fun cornerInward(): Offset = Offset(-1f, -1f)

    fun onCorner(point: Offset, count: Int): Boolean =
        count > 0 && (point - (corner(count) + cornerInward() * (6 * dp))).getDistance() <= 18 * dp

    /**
     * How much a drag on the corner from [down] to [pos] grows the organiser: out and down grows
     * it.
     */
    fun grow(down: Offset, pos: Offset): Float = ((pos.x - down.x) + (pos.y - down.y)) / 2f

    /** Where the first drawer starts along the organiser, after scrolling. */
    private fun start(count: Int, scroll: Float): Float =
        6 * dp - scroll.coerceIn(0f, maxScroll(count))

    /** The drawer under [point]: the nearest one when the point is beyond either end. */
    fun slotAt(point: Offset, count: Int, scroll: Float): Int {
        val rack = rackBounds(count)
        val along = if (side) point.y - rack.top else point.x - rack.left
        return floor((along - start(count, scroll)) / slot).toInt().coerceIn(0, max(0, count - 1))
    }

    /** Where drawer [index]'s part sits: a little above the middle, clear of its printed name. */
    fun slotCenter(index: Int, count: Int, scroll: Float): Offset {
        val along = start(count, scroll) + slot * (index + .5f)
        val rack = rackBounds(count)
        return if (side) Offset(rack.center.x, rack.top + along - 10 * dp)
        else Offset(rack.left + along, rack.center.y - 10 * dp)
    }

    /** Drawer [index]'s well, inset from its neighbours and the organiser's rim. */
    fun pocket(index: Int, count: Int, scroll: Float): Rect {
        val center = slotCenter(index, count, scroll)
        val rack = rackBounds(count)
        return if (side)
            Rect(
                Offset(rack.left + 5 * dp, center.y + 10 * dp - slot / 2 + 3 * dp),
                Size((rack.width - 10 * dp).coerceAtLeast(0f), slot - 6 * dp),
            )
        else
            Rect(
                Offset(center.x - slot / 2 + 3 * dp, rack.top + 5 * dp),
                Size(slot - 6 * dp, (rack.height - 10 * dp).coerceAtLeast(0f)),
            )
    }
}
