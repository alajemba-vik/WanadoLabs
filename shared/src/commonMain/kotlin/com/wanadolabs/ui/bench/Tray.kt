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

// The organiser's measurements, in dp.

/** The gap kept between the organiser and the edges of the bench. */
private const val EDGE_GAP = 4f

/** The room the organiser keeps before its first drawer and after its last. */
internal const val END_ROOM = 6f

/** How much shallower than its thickness the organiser is drawn. */
private const val DEPTH_INSET = 8f

/** How deep an organiser with no drawers at all is drawn. */
private const val EMPTY_DEPTH = 54f

/** How far below the top bar a moved organiser must stay. */
private const val BELOW_TOP_BAR = 16f

/** A part sits this far above its drawer's middle, clear of the printed name. */
private const val LABEL_ROOM = 10f

/** How far (dp) a page button sits in from the organiser's end, and its radius. */
internal const val PAGER_INSET = 18f
internal const val PAGER_RADIUS = 13f

/** How near (dp) a press must be to a page button to take it: a fingertip. */
private const val PAGER_REACH = 22f

/** Which way is into the organiser from its resize corner (bottom right). */
internal val CORNER_INWARD = Offset(-1f, -1f)

/**
 * A phone held sideways is short and wide: there the parts rack runs down the right side so the
 * bench keeps its full height. Tablets in landscape have the height to keep it along the bottom.
 */
internal fun trayOnSide(width: Dp, height: Dp): Boolean =
    width > height && height < SIDEWAYS_PHONE_HEIGHT

/**
 * Which way the parts organiser runs: along the bottom (scrolling sideways) or upright at the end
 * (scrolling up and down), and where it sits until the learner moves it; once moved, it keeps the
 * way it runs wherever it is put.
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
        min(
            (length - 2 * END_ROOM * dp).coerceAtLeast(0f),
            max(1, count) * slot + 2 * END_ROOM * dp,
        )

    fun rackDepth(count: Int) =
        if (count == 0) min(thickness - DEPTH_INSET * dp, EMPTY_DEPTH * dp)
        else thickness - DEPTH_INSET * dp

    private fun rackSize(count: Int) =
        if (side) Size(rackDepth(count), rackLength(count))
        else Size(rackLength(count), rackDepth(count))

    /** Home: centred along the bottom, or down the right below the top bar. */
    fun home(count: Int): Offset {
        val depth = rackDepth(count)
        val rackLength = rackLength(count)
        return if (side)
            Offset(size.width - depth - EDGE_GAP * dp, lead + (length - rackLength) / 2)
        else Offset(inset + (length - rackLength) / 2, size.height - depth - EDGE_GAP * dp)
    }

    /** Keeps a top-left corner so the whole organiser stays on the bench and below the top bar. */
    fun clamp(corner: Offset, count: Int): Offset {
        val rack = rackSize(count)
        return Offset(
            corner.x.coerceIn(
                inset + EDGE_GAP * dp,
                max(inset + EDGE_GAP * dp, size.width - rack.width - EDGE_GAP * dp),
            ),
            corner.y.coerceIn(
                lead + BELOW_TOP_BAR * dp,
                max(lead + BELOW_TOP_BAR * dp, size.height - rack.height - EDGE_GAP * dp),
            ),
        )
    }

    fun rackOrigin(count: Int): Offset = at?.let { clamp(it, count) } ?: home(count)

    fun rackBounds(count: Int): Rect = Rect(rackOrigin(count), rackSize(count))

    fun contains(point: Offset, count: Int) = count > 0 && rackBounds(count).contains(point)

    /** Over the organiser, with a little slack, so a part let go at its edge still goes in. */
    fun canDrop(point: Offset, count: Int) =
        rackBounds(count).inflate(EDGE_GAP * dp).contains(point)

    /** A drag inside the organiser that runs more along it than across it. */
    fun isScroll(pos: Offset, down: Offset, count: Int) =
        maxScroll(count) > 0f &&
            contains(pos, count) &&
            abs(along(pos) - along(down)) > abs(cross(pos) - cross(down))

    fun maxScroll(count: Int) =
        max(0f, count * slot - (rackLength(count) - 2 * END_ROOM * dp).coerceAtLeast(0f))

    fun scrolled(atDown: Float, pos: Offset, down: Offset, count: Int) =
        (atDown - (along(pos) - along(down))).coerceIn(0f, maxScroll(count))

    /** How far one page button moves the drawers: a screenful, less one drawer kept in view. */
    fun page(count: Int) = max(slot, rackLength(count) - 2 * END_ROOM * dp - slot)

    /** Whether there are drawers out of sight [forward] (further along) or back. */
    fun hasMore(count: Int, scroll: Float, forward: Boolean) =
        if (forward) scroll < maxScroll(count) - 1f else scroll > 1f

    /** Where the page button for the drawers out of sight [forward] or back sits. */
    fun pager(count: Int, forward: Boolean): Offset {
        val rack = rackBounds(count)
        val from = PAGER_INSET * dp
        return if (side) Offset(rack.center.x, if (forward) rack.bottom - from else rack.top + from)
        else Offset(if (forward) rack.right - from else rack.left + from, rack.center.y)
    }

    /** The page button under [point], if one shows: true forward, false back, null for none. */
    fun pagerAt(point: Offset, count: Int, scroll: Float): Boolean? =
        listOf(true, false).firstOrNull { forward ->
            hasMore(count, scroll, forward) &&
                (point - pager(count, forward)).getDistance() <= PAGER_REACH * dp
        }

    /** The carrying handle, on the edge that faces the bench. */
    fun grip(count: Int): Offset {
        val rack = rackBounds(count)
        return if (side) Offset(rack.left - EDGE_GAP * dp, rack.center.y)
        else Offset(rack.center.x, rack.top - EDGE_GAP * dp)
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

    fun onCorner(point: Offset, count: Int): Boolean =
        count > 0 && (point - (corner(count) + CORNER_INWARD * (6 * dp))).getDistance() <= 18 * dp

    /**
     * How much a drag on the corner from [down] to [pos] grows the organiser: out and down grows
     * it.
     */
    fun grow(down: Offset, pos: Offset): Float = ((pos.x - down.x) + (pos.y - down.y)) / 2f

    /** Where the first drawer starts along the organiser, after scrolling. */
    private fun start(count: Int, scroll: Float): Float =
        END_ROOM * dp - scroll.coerceIn(0f, maxScroll(count))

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
        return if (side) Offset(rack.center.x, rack.top + along - LABEL_ROOM * dp)
        else Offset(rack.left + along, rack.center.y - LABEL_ROOM * dp)
    }

    /** Drawer [index]'s well, inset from its neighbours and the organiser's rim. */
    fun pocket(index: Int, count: Int, scroll: Float): Rect {
        val center = slotCenter(index, count, scroll)
        val rack = rackBounds(count)
        return if (side)
            Rect(
                Offset(rack.left + 5 * dp, center.y + LABEL_ROOM * dp - slot / 2 + 3 * dp),
                Size((rack.width - 10 * dp).coerceAtLeast(0f), slot - 6 * dp),
            )
        else
            Rect(
                Offset(center.x - slot / 2 + 3 * dp, rack.top + 5 * dp),
                Size(slot - 6 * dp, (rack.height - 10 * dp).coerceAtLeast(0f)),
            )
    }
}
