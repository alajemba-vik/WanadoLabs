package com.wanadolabs.ui.bench

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Width of the parts rack when it runs down the right side of the bench. */
internal val TRAY_SIDE_WIDTH = 116.dp

/**
 * A phone held sideways is short and wide: there the parts rack runs down the right side so the
 * bench keeps its full height. Tablets in landscape have the height to keep it along the bottom.
 */
internal fun trayOnSide(width: Dp, height: Dp): Boolean = width > height && height < 480.dp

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
    val hardware: Boolean = false,
    val at: Offset? = null,
) {
    val side
        get() = dock != TrayDock.Bottom

    val slot =
        (if (hardware) {
            if (side) 88 else 132
        } else {
            if (side) 74 else 94
        }) * dp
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
    fun along(p: Offset) = if (side) p.y else p.x

    fun cross(p: Offset) = if (side) p.x else p.y

    fun rackLength(count: Int) =
        min((length - 12 * dp).coerceAtLeast(0f), max(1, count) * slot + 12 * dp)

    fun rackDepth(count: Int) =
        if (count == 0) min(thickness - 8 * dp, 54 * dp) else thickness - 8 * dp

    private fun rackSize(count: Int) =
        if (side) Size(rackDepth(count), rackLength(count))
        else Size(rackLength(count), rackDepth(count))

    /** Home: centred along the bottom, or down the right below the top bar. */
    fun home(count: Int): Offset {
        val d = rackDepth(count)
        val l = rackLength(count)
        return if (side) Offset(size.width - d - 4 * dp, lead + (length - l) / 2)
        else Offset(inset + (length - l) / 2, size.height - d - 4 * dp)
    }

    /** Keeps a top-left corner so the whole organiser stays on the bench and below the top bar. */
    fun clamp(o: Offset, count: Int): Offset {
        val r = rackSize(count)
        return Offset(
            o.x.coerceIn(inset + 4 * dp, max(inset + 4 * dp, size.width - r.width - 4 * dp)),
            o.y.coerceIn(lead + 16 * dp, max(lead + 16 * dp, size.height - r.height - 4 * dp)),
        )
    }

    fun rackOrigin(count: Int): Offset = at?.let { clamp(it, count) } ?: home(count)

    fun rackBounds(count: Int): Rect = Rect(rackOrigin(count), rackSize(count))

    fun contains(p: Offset, count: Int) = count > 0 && rackBounds(count).contains(p)

    fun canDrop(p: Offset, count: Int) = rackBounds(count).inflate(4 * dp).contains(p)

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
        val r = rackBounds(count)
        return if (side) Offset(r.left - 4 * dp, r.center.y) else Offset(r.center.x, r.top - 4 * dp)
    }

    fun onGrip(p: Offset, count: Int): Boolean {
        val g = grip(count)
        val dx = abs(p.x - g.x)
        val dy = abs(p.y - g.y)
        return if (side) dx <= 22 * dp && dy <= 32 * dp else dx <= 32 * dp && dy <= 22 * dp
    }

    /** The resize corner: bottom right, as on the guide card and the reading. */
    fun corner(count: Int): Offset = rackBounds(count).bottomRight

    fun cornerInward(): Offset = Offset(-1f, -1f)

    fun onCorner(p: Offset, count: Int): Boolean =
        count > 0 && (p - (corner(count) + cornerInward() * (6 * dp))).getDistance() <= 18 * dp

    /**
     * How much a drag on the corner from [down] to [pos] grows the organiser: out and down grows
     * it.
     */
    fun grow(down: Offset, pos: Offset): Float = ((pos.x - down.x) + (pos.y - down.y)) / 2f

    private fun start(count: Int, scroll: Float): Float =
        6 * dp - scroll.coerceIn(0f, maxScroll(count))

    fun slotAt(p: Offset, count: Int, scroll: Float): Int {
        val r = rackBounds(count)
        val a = if (side) p.y - r.top else p.x - r.left
        return kotlin.math
            .floor((a - start(count, scroll)) / slot)
            .toInt()
            .coerceIn(0, max(0, count - 1))
    }

    fun slotCenter(i: Int, count: Int, scroll: Float): Offset {
        val a = start(count, scroll) + slot * (i + .5f)
        val r = rackBounds(count)
        return if (side) Offset(r.center.x, r.top + a - 10 * dp)
        else Offset(r.left + a, r.center.y - 10 * dp)
    }

    fun pocket(i: Int, count: Int, scroll: Float): Rect {
        val c = slotCenter(i, count, scroll)
        val r = rackBounds(count)
        return if (side)
            Rect(
                Offset(r.left + 5 * dp, c.y + 10 * dp - slot / 2 + 3 * dp),
                Size((r.width - 10 * dp).coerceAtLeast(0f), slot - 6 * dp),
            )
        else
            Rect(
                Offset(c.x - slot / 2 + 3 * dp, r.top + 5 * dp),
                Size(slot - 6 * dp, (r.height - 10 * dp).coerceAtLeast(0f)),
            )
    }
}
