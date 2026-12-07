package com.wanadolabs.ui.bench

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import com.wanadolabs.core.field.isInstrument
import com.wanadolabs.core.scene.Part
import com.wanadolabs.ui.screens.lab.LabSession
import com.wanadolabs.ui.screens.lab.arranging
import com.wanadolabs.ui.screens.lab.pickHighlight
import com.wanadolabs.ui.theme.Fonts
import com.wanadolabs.ui.theme.Ink

/** Whether the lab has a parts cabinet at all. */
internal fun hasPartsStorage(session: LabSession): Boolean = homes(session).isNotEmpty()

/**
 * The parts cabinet: a drawer for every part that began the lab in it, and for anything put away
 * since, grouped by kind (all resistors together, then LEDs, then wires...) the way a workshop
 * sorts its stock.
 */
internal fun homes(session: LabSession): List<Part> {
    val parts =
        session.runner.scene.parts.filter {
            !it.fixed &&
                !session.field.isInstrument(it) &&
                (it.inTray || session.runner.startedInTray(it.id))
        }
    // Kinds the lab started with keep their place; a kind put away later gets new drawers at the
    // end, so nothing already in the cabinet moves.
    val rank = LinkedHashMap<String, Int>()
    parts
        .filter { session.runner.startedInTray(it.id) }
        .forEach { rank.getOrPut(it.type) { rank.size } }
    parts.forEach { rank.getOrPut(it.type) { rank.size } }
    return parts.sortedBy { rank.getValue(it.type) }
}

/**
 * Whether [part] may go into [drawer], one of [homes]: a drawer for its own kind, or any drawer
 * when none is for its kind.
 */
internal fun fitsDrawer(homes: List<Part>, drawer: Part, part: Part): Boolean =
    drawer.type == part.type || homes.none { it.type == part.type }

/** The organiser's colours: a dark moulded case, or a lighter grey mat. */
private class RackColors(style: RackStyle) {
    val body =
        when (style) {
            RackStyle.Case -> Color(0xFF393342)
            RackStyle.Mat -> Color(0xFF686272)
        }
    val well = Color(0xFF6D627A)
    val rim = Color(0xFFACA0B6)
    val text = Color(0xFFF5EDF9)
}

/**
 * The parts organiser with its drawers and the parts in them. While a part is carried over it, the
 * organiser shows whether the drawer under the finger is the right one for that part.
 */
internal fun DrawScope.drawPartsRack(
    session: LabSession,
    parts: List<PartView>,
    tray: Tray,
    drag: DragState,
    ctx: RenderCtx,
) {
    val dp = ctx.density
    val homes = homes(session)
    val count = homes.size
    val carried =
        drag.grab.partForPlacement()?.takeIf {
            drag.moved && !drag.trayScrolling && !it.inTray && !session.field.isInstrument(it)
        }
    if (count == 0 && carried == null) return
    val rack = tray.rackBounds(count)
    if (rack.width <= 2 * dp || rack.height <= 2 * dp) return
    val returning = carried != null && tray.canDrop(drag.pos, count)
    val target =
        if (returning && count > 0) homes[tray.slotAt(drag.pos, count, drag.trayScroll)] else null
    val fits = carried != null && (target == null || fitsDrawer(homes, target, carried))
    val colors = RackColors(tray.style)
    drawRackCase(
        rack,
        tray.style,
        colors,
        edge = if (!returning) null else if (fits) Ink.mint else Ink.bad,
        dp,
    )
    clipRect(rack.left + dp, rack.top + dp, rack.right - dp, rack.bottom - dp) {
        homes.forEachIndexed { index, home ->
            val pocket = tray.pocket(index, count, drag.trayScroll)
            if (!pocket.overlaps(rack)) return@forEachIndexed
            val empty = !home.inTray || home === carried
            val lit =
                home === target || home.id == session.selected || home.id == session.pickHighlight
            val edge =
                when {
                    home === target && !fits -> Ink.bad
                    lit -> Ink.mint
                    else -> colors.rim.copy(alpha = .45f)
                }
            if (tray.style == RackStyle.Mat)
                drawStagingArea(pocket, index, tray.side, edge, lit, empty, colors, dp)
            else drawWell(pocket, edge, colors, dp)
            if (!session.lab.hideValues || session.namesOn)
                drawDrawerLabel(
                    session,
                    home,
                    pocket,
                    parts.firstOrNull { it.part === home }?.bounds,
                    empty,
                    colors,
                    ctx,
                    tray.dp,
                )
        }
        with(session.renderer) {
            for (view in parts) drawPart(
                view.part,
                view.pins,
                view.pxPerMm,
                session.camera,
                true,
                ctx,
            )
        }
    }
    if (carried == null && count > 0) drawHandle(tray.grip(count), tray.side, colors, dp)
    if (session.arranging && count > 0)
        drawResizeGrip(tray, count, drag.grab === Grab.TrayResize, colors, dp)
    if (count > 0) drawOverflow(tray, count, rack, drag.trayScroll, colors, dp)
}

/**
 * The organiser's body: a moulded case is lit from above, a mat has a dashed edge. Its rim turns
 * mint or red while a part is held over it.
 */
private fun DrawScope.drawRackCase(
    rack: Rect,
    style: RackStyle,
    colors: RackColors,
    edge: Color?,
    dp: Float,
) {
    val corner = CornerRadius(8 * dp)
    val moulded = style == RackStyle.Case
    if (moulded) softShadow(rack.topLeft, rack.size, 8 * dp, 3f, dp)
    drawRoundRect(colors.body, rack.topLeft, rack.size, corner)
    if (moulded)
        drawRoundRect(
            Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = .09f),
                    Color.Transparent,
                    Color.Black.copy(alpha = .16f),
                ),
                rack.top,
                rack.bottom,
            ),
            rack.topLeft,
            rack.size,
            corner,
        )
    drawRoundRect(
        edge ?: colors.rim.copy(alpha = .7f),
        rack.topLeft,
        rack.size,
        corner,
        style =
            Stroke(
                dp,
                pathEffect =
                    if (!moulded && edge == null)
                        PathEffect.dashPathEffect(floatArrayOf(5 * dp, 4 * dp))
                    else null,
            ),
    )
}

/**
 * A flat, antistatic staging surface with printed placement guides, not individual buttons: a line
 * between neighbours, and a dashed outline round an empty or lit place.
 */
private fun DrawScope.drawStagingArea(
    pocket: Rect,
    index: Int,
    side: Boolean,
    edge: Color,
    lit: Boolean,
    empty: Boolean,
    colors: RackColors,
    dp: Float,
) {
    if (index > 0) {
        val end = if (side) Offset(pocket.right, pocket.top) else Offset(pocket.left, pocket.bottom)
        drawLine(colors.rim.copy(alpha = .4f), pocket.topLeft, end, dp)
    }
    if (lit || empty)
        drawRoundRect(
            edge,
            pocket.topLeft,
            pocket.size,
            CornerRadius(3 * dp),
            style =
                Stroke(
                    dp,
                    pathEffect =
                        if (empty) PathEffect.dashPathEffect(floatArrayOf(4 * dp, 4 * dp))
                        else null,
                ),
        )
}

/** A recessed moulded well, with a shaded upper wall and a light lower lip. */
private fun DrawScope.drawWell(pocket: Rect, edge: Color, colors: RackColors, dp: Float) {
    val radius = CornerRadius(5 * dp)
    drawRoundRect(colors.well, pocket.topLeft, pocket.size, radius)
    drawRoundRect(
        Brush.verticalGradient(
            listOf(Color.Black.copy(alpha = .35f), Color.Transparent),
            pocket.top,
            pocket.top + 9 * dp,
        ),
        pocket.topLeft,
        pocket.size,
        radius,
    )
    drawRoundRect(edge, pocket.topLeft, pocket.size, radius, style = Stroke(dp))
    drawLine(
        colors.rim.copy(alpha = .35f),
        Offset(pocket.left + 5 * dp, pocket.bottom - dp),
        Offset(pocket.right - 5 * dp, pocket.bottom - dp),
        dp,
    )
}

/**
 * The drawer's printed label, faded while the drawer is empty. It is printed at the organiser's
 * scale ([dp] pixels per dp) and follows the system's text size up to [LABEL_MAX_TEXT_SCALE]; a
 * name that still doesn't fit on two lines between the part's picture ([picture], null when the
 * drawer is empty) and the drawer's lip is set smaller, so it never covers the part.
 */
private fun DrawScope.drawDrawerLabel(
    session: LabSession,
    home: Part,
    pocket: Rect,
    picture: Rect?,
    empty: Boolean,
    colors: RackColors,
    ctx: RenderCtx,
    dp: Float,
) {
    val name = session.renderer.drawerLabel(home, session.lab.hideValues)
    val bottom = pocket.bottom - 3 * dp
    val room =
        maxOf(
            bottom - (picture?.bottom ?: (bottom - EMPTY_LABEL_ROOM * dp)),
            LABEL_MIN_ROOM * dp,
        )
    val constraints = Constraints(maxWidth = (pocket.width - 8 * dp).toInt().coerceAtLeast(1))
    // Measured in pixels: one "sp" here is one pixel, the size already scaled above.
    val pixels = Density(1f)
    var size = LABEL_SIZE * dp * fontScale.coerceAtMost(LABEL_MAX_TEXT_SCALE)
    val smallest = LABEL_SIZE * LABEL_MIN_SHRINK * dp
    fun measure(px: Float) =
        ctx.measurer.measure(
            name,
            TextStyle(
                color = colors.text.copy(alpha = if (empty) .48f else 1f),
                fontSize = px.sp,
                lineHeight = (px * LABEL_LINE).sp,
                fontFamily = Fonts.body,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
            ),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            constraints = constraints,
            density = pixels,
        )
    var label = measure(size)
    while ((label.hasVisualOverflow || label.size.height > room) && size > smallest) {
        size = maxOf(size * .9f, smallest)
        label = measure(size)
    }
    drawText(
        label,
        topLeft = Offset(pocket.center.x - label.size.width / 2f, bottom - label.size.height),
    )
}

/** A drawer label's text size (dp at the organiser's scale) and its line height, as a multiple. */
private const val LABEL_SIZE = 10f
private const val LABEL_LINE = 1.1f

/** The largest system text size a drawer label follows; bigger would crowd out the part. */
private const val LABEL_MAX_TEXT_SCALE = 1.3f

/** How small a long name may be set to fit its drawer, as a share of [LABEL_SIZE]. */
private const val LABEL_MIN_SHRINK = .7f

/** The label's room (dp) in an empty drawer, and the least it is ever given. */
private const val EMPTY_LABEL_ROOM = 24f
private const val LABEL_MIN_ROOM = 12f

/** The carrying handle. Visible enough to be found; its touch area (onGrip) is a full fingertip. */
private fun DrawScope.drawHandle(grip: Offset, side: Boolean, colors: RackColors, dp: Float) {
    val tab = if (side) Size(14 * dp, 40 * dp) else Size(40 * dp, 14 * dp)
    val bar = if (side) Size(3 * dp, 20 * dp) else Size(20 * dp, 3 * dp)
    drawRoundRect(
        colors.body,
        grip - Offset(tab.width / 2, tab.height / 2),
        tab,
        CornerRadius(4 * dp),
    )
    drawRoundRect(colors.rim, grip - Offset(bar.width / 2, bar.height / 2), bar, CornerRadius(dp))
}

/**
 * While arranging: a subtle outline says the organiser can be adjusted, and its corner can resize.
 */
private fun DrawScope.drawResizeGrip(
    tray: Tray,
    count: Int,
    active: Boolean,
    colors: RackColors,
    dp: Float,
) {
    val rack = tray.rackBounds(count)
    drawRoundRect(
        Ink.handle,
        rack.topLeft,
        rack.size,
        CornerRadius(8 * dp),
        style = Stroke(1.5f * dp),
    )
    val corner = tray.corner(count)
    val inward = CORNER_INWARD
    val across = Offset(inward.y, -inward.x)
    for (inset in listOf(5f, 10f)) {
        val mid = corner + inward * (inset * dp)
        val length = (12f - inset * .6f) * dp
        drawLine(
            if (active) Ink.mint else colors.rim,
            mid - across * (length / 2),
            mid + across * (length / 2),
            1.6f * dp,
            StrokeCap.Round,
        )
    }
}

/**
 * When the drawers don't all fit: on each end with more out of sight, the drawers fade into the
 * organiser and a round button with a chevron pages along, so it is plain there is more.
 */
private fun DrawScope.drawOverflow(
    tray: Tray,
    count: Int,
    rack: Rect,
    scroll: Float,
    colors: RackColors,
    dp: Float,
) {
    for (forward in listOf(true, false)) {
        if (!tray.hasMore(count, scroll, forward)) continue
        val fade = FADE_LENGTH * dp
        val clear = colors.body.copy(alpha = 0f)
        val (from, to) =
            when {
                tray.side && forward -> Offset(0f, rack.bottom - fade) to Offset(0f, rack.bottom)
                tray.side -> Offset(0f, rack.top + fade) to Offset(0f, rack.top)
                forward -> Offset(rack.right - fade, 0f) to Offset(rack.right, 0f)
                else -> Offset(rack.left + fade, 0f) to Offset(rack.left, 0f)
            }
        val band =
            when {
                tray.side && forward -> Rect(rack.left, rack.bottom - fade, rack.right, rack.bottom)
                tray.side -> Rect(rack.left, rack.top, rack.right, rack.top + fade)
                forward -> Rect(rack.right - fade, rack.top, rack.right, rack.bottom)
                else -> Rect(rack.left, rack.top, rack.left + fade, rack.bottom)
            }
        drawRect(
            Brush.linearGradient(listOf(clear, colors.body), from, to),
            band.topLeft,
            band.size,
        )
        val center = tray.pager(count, forward)
        val radius = PAGER_RADIUS * dp
        drawCircle(colors.body, radius, center)
        drawCircle(colors.rim, radius, center, style = Stroke(1.2f * dp))
        // The chevron points the way the hidden drawers lie.
        val way =
            when {
                tray.side -> Offset(0f, if (forward) 1f else -1f)
                else -> Offset(if (forward) 1f else -1f, 0f)
            }
        val across = Offset(-way.y, way.x)
        val tip = center + way * (3.5f * dp)
        val back = center - way * (2.5f * dp)
        drawLine(colors.text, back + across * (5f * dp), tip, 1.8f * dp, StrokeCap.Round)
        drawLine(colors.text, back - across * (5f * dp), tip, 1.8f * dp, StrokeCap.Round)
    }
}

/** How far (dp) the drawers fade into the organiser's end where more are out of sight. */
private const val FADE_LENGTH = 34f
