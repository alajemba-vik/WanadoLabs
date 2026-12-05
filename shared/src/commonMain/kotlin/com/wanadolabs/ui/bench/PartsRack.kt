package com.wanadolabs.ui.bench

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wanadolabs.core.scene.Part
import com.wanadolabs.ui.screens.lab.LabSession
import com.wanadolabs.ui.theme.Fonts
import com.wanadolabs.ui.theme.Ink
import kotlin.math.min

/**
 * The parts cabinet: a drawer for every part that began the lab in it, and for anything put away
 * since, grouped by kind (all resistors together, then LEDs, then wires...) the way a workshop
 * sorts its stock.
 */
internal fun hasPartsStorage(vm: LabSession): Boolean = homes(vm).isNotEmpty()

internal fun homes(vm: LabSession): List<Part> {
    val parts =
        vm.runner.scene.parts.filter {
            !it.fixed && it.type != "meter" && (it.inTray || vm.runner.startedInTray(it.id))
        }
    // Kinds the lab started with keep their place; a kind put away later gets new drawers at the
    // end,
    // so nothing already in the cabinet moves.
    val rank = LinkedHashMap<String, Int>()
    parts.filter { vm.runner.startedInTray(it.id) }.forEach { rank.getOrPut(it.type) { rank.size } }
    parts.forEach { rank.getOrPut(it.type) { rank.size } }
    return parts.sortedBy { rank.getValue(it.type) }
}

/** What a drawer of [type] holds, as it would be written on its label. */
internal fun drawerName(type: String): String =
    when (type) {
        "resistor" -> "resistors"
        "led" -> "LEDs"
        "rgb" -> "RGB LEDs"
        "jumper" -> "jumper wires"
        "connector" -> "battery snaps"
        "switch" -> "switches"
        "button" -> "push buttons"
        "pot" -> "potentiometers"
        "cpu" -> "processors"
        "ram" -> "memory sticks"
        "gpu" -> "graphics cards"
        "cable" -> "cables"
        "fan" -> "fans"
        "paste" -> "thermal paste"
        "cooler" -> "coolers"
        "ssd" -> "drives"
        "psu" -> "power supplies"
        else -> type + "s"
    }

internal fun DrawScope.drawPartsRack(
    vm: LabSession,
    parts: List<PartView>,
    t: Tray,
    drag: DragState,
    ctx: RenderCtx,
) {
    val dp = ctx.density
    val hs = homes(vm)
    val count = hs.size
    val carried =
        drag.grab.partForPlacement()?.takeIf {
            drag.moved && !drag.trayScrolling && !it.inTray && it.type != "meter"
        }
    if (count == 0 && carried == null) return
    val r = t.rackBounds(count)
    if (r.width <= 2 * dp || r.height <= 2 * dp) return
    val returning = carried != null && t.canDrop(drag.pos, count)
    val target =
        if (returning && count > 0) hs[t.slotAt(drag.pos, count, drag.trayScroll)] else null
    val fits =
        carried != null &&
            (target == null || target.type == carried.type || hs.none { it.type == carried.type })
    val body = if (t.hardware) Color(0xFF686272) else Color(0xFF393342)
    val well = Color(0xFF6D627A)
    val rim = Color(0xFFACA0B6)
    val textColor = Color(0xFFF5EDF9)
    val corner = CornerRadius(8 * dp)
    if (!t.hardware) softShadow(r.topLeft, r.size, 8 * dp, 3f, dp)
    drawRoundRect(body, r.topLeft, r.size, corner)
    if (!t.hardware)
        drawRoundRect(
            Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = .09f),
                    Color.Transparent,
                    Color.Black.copy(alpha = .16f),
                ),
                r.top,
                r.bottom,
            ),
            r.topLeft,
            r.size,
            corner,
        )
    drawRoundRect(
        if (returning) {
            if (fits) Ink.mint else Ink.bad
        } else rim.copy(alpha = .7f),
        r.topLeft,
        r.size,
        corner,
        style =
            Stroke(
                dp,
                pathEffect =
                    if (t.hardware && !returning)
                        PathEffect.dashPathEffect(floatArrayOf(5 * dp, 4 * dp))
                    else null,
            ),
    )
    clipRect(r.left + dp, r.top + dp, r.right - dp, r.bottom - dp) {
        hs.forEachIndexed { i, home ->
            val pocket = t.pocket(i, count, drag.trayScroll)
            if (!pocket.overlaps(r)) return@forEachIndexed
            val empty = !home.inTray || home === carried
            val lit = home === target || home.id == vm.selected || home.id == vm.pickHighlight
            val edge =
                if (home === target && !fits) Ink.bad
                else if (lit) Ink.mint else rim.copy(alpha = .45f)
            if (t.hardware) {
                // A flat, antistatic staging surface with printed placement guides, not individual
                // buttons.
                if (i > 0) {
                    if (t.side)
                        drawLine(
                            rim.copy(alpha = .4f),
                            Offset(pocket.left, pocket.top),
                            Offset(pocket.right, pocket.top),
                            dp,
                        )
                    else
                        drawLine(
                            rim.copy(alpha = .4f),
                            pocket.topLeft,
                            Offset(pocket.left, pocket.bottom),
                            dp,
                        )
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
                                    if (empty)
                                        PathEffect.dashPathEffect(floatArrayOf(4 * dp, 4 * dp))
                                    else null,
                            ),
                    )
            } else {
                // Recessed moulded wells, with a shaded upper wall and a light lower lip.
                val radius = CornerRadius(5 * dp)
                drawRoundRect(well, pocket.topLeft, pocket.size, radius)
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
                    rim.copy(alpha = .35f),
                    Offset(pocket.left + 5 * dp, pocket.bottom - dp),
                    Offset(pocket.right - 5 * dp, pocket.bottom - dp),
                    dp,
                )
            }
            if (!vm.lab.hideValues || vm.namesOn) {
                val name =
                    vm.renderer.tagName(home, vm.lab.hideValues).removePrefix("Resistor ").ifEmpty {
                        "Resistor"
                    }
                val label =
                    ctx.measurer.measure(
                        name,
                        TextStyle(
                            color = textColor.copy(alpha = if (empty) .48f else 1f),
                            fontSize = 10.sp,
                            lineHeight = 11.sp,
                            fontFamily = Fonts.body,
                            fontWeight = FontWeight.Medium,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        ),
                        maxLines = 2,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        constraints =
                            androidx.compose.ui.unit.Constraints(
                                maxWidth = (pocket.width - 8 * dp).toInt().coerceAtLeast(1)
                            ),
                    )
                drawText(
                    label,
                    topLeft =
                        Offset(
                            pocket.center.x - label.size.width / 2f,
                            pocket.bottom - label.size.height - 3 * dp,
                        ),
                )
            }
        }
        with(vm.renderer) { for (v in parts) drawPart(v.part, v.pins, v.s, null, ctx) }
    }
    if (carried == null && count > 0) {
        val g = t.grip(count)
        // Visible enough to be found; the touch area around it (onGrip) is a full fingertip.
        val tab = if (t.side) Size(14 * dp, 40 * dp) else Size(40 * dp, 14 * dp)
        val bar = if (t.side) Size(3 * dp, 20 * dp) else Size(20 * dp, 3 * dp)
        drawRoundRect(body, g - Offset(tab.width / 2, tab.height / 2), tab, CornerRadius(4 * dp))
        drawRoundRect(rim, g - Offset(bar.width / 2, bar.height / 2), bar, CornerRadius(dp))
    }
    // While arranging: a subtle outline says the organiser can be adjusted, and its corner shows
    // the resize grip.
    if (vm.arranging && count > 0) {
        drawRoundRect(
            Ink.handle,
            r.topLeft,
            r.size,
            CornerRadius(8 * dp),
            style = Stroke(1.5f * dp),
        )
        val c = t.corner(count)
        val inward = t.cornerInward()
        val across = Offset(inward.y, -inward.x)
        val lit = drag.grab === Grab.TrayResize
        for (d in listOf(5f, 10f)) {
            val mid = c + inward * (d * dp)
            val len = (12f - d * .6f) * dp
            drawLine(
                if (lit) Ink.mint else rim,
                mid - across * (len / 2),
                mid + across * (len / 2),
                1.6f * dp,
                StrokeCap.Round,
            )
        }
    }
    val scrollLimit = t.maxScroll(count)
    if (scrollLimit > 0f) {
        val track = ((if (t.side) r.height else r.width) - 12 * dp).coerceAtLeast(1f)
        val thumb = (track * track / (count * t.slot)).coerceIn(min(16 * dp, track), track)
        val at = 6 * dp + (track - thumb) * (drag.trayScroll / scrollLimit).coerceIn(0f, 1f)
        if (t.side)
            drawRoundRect(
                rim,
                Offset(r.right - 3 * dp, r.top + at),
                Size(2 * dp, thumb),
                CornerRadius(dp),
            )
        else
            drawRoundRect(
                rim,
                Offset(r.left + at, r.bottom - 3 * dp),
                Size(thumb, 2 * dp),
                CornerRadius(dp),
            )
    }
}
