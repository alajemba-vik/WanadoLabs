package com.wanadolabs.ui.bench

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.dp
import com.wanadolabs.core.scene.Part
import com.wanadolabs.ui.screens.lab.LabSession
import com.wanadolabs.ui.theme.Motion

/**
 * One part as it appears right now: where each connector is on screen, at what scale, and its
 * outline.
 */
class PartView(
    val part: Part,
    val pins: Map<String, Offset>,
    val s: Float,
    val inTray: Boolean,
    val bounds: Rect,
)

/**
 * Works out where every part is on screen: in a socket, resting, in the tray, or following the
 * pointer.
 */
internal fun buildViews(vm: LabSession, t: Tray, dp: Float, drag: DragState): List<PartView> {
    val cam = vm.camera
    val scene = vm.runner.scene
    val out = ArrayList<PartView>()
    val inTray = homes(vm)
    // The first time the cabinet overflows, open it at the first drawer that holds something.
    if (!drag.trayPrimed && inTray.isNotEmpty()) {
        drag.trayPrimed = true
        val first = inTray.indexOfFirst { it.inTray }
        if (first > 0) drag.trayScroll = (first * t.slot).coerceIn(0f, t.maxScroll(inTray.size))
    }
    // How big a part may be drawn in its slot: wide and short along the bottom, narrower down the
    // side.
    drag.trayScroll = drag.trayScroll.coerceIn(0f, t.maxScroll(inTray.size))
    val fitW = if (t.side) t.thickness - 24 * dp else t.slot - 16 * dp
    // Leaves a strip at the bottom of each compartment for the part's printed name.
    val fitH = if (t.side) t.slot - 36 * dp else t.thickness - 38 * dp
    val grab = drag.grab
    // Loose lead ends move like real wire: they lag behind and settle rather than teleporting.
    val dt = if (drag.trailTime < 0f) 0f else (vm.time - drag.trailTime).coerceIn(0f, .1f)
    drag.trailTime = vm.time
    val follow = if (Motion.reduced) 1f else 1f - kotlin.math.exp(-dt * 9f)
    for (p in scene.parts) {
        val type = vm.field.partTypes[p.type]
        val pins = LinkedHashMap<String, Offset>()
        var s = cam.scale
        var tray = false
        val heldWhole =
            (grab as? Grab.Whole)?.takeIf { it.part === p && drag.moved && !drag.trayScrolling }
        val heldPin =
            (grab as? Grab.Pin)?.takeIf { it.part === p && drag.moved && !drag.trayScrolling }
        if (heldWhole != null) {
            val natural = vm.renderer.naturalPins(p)
            val anchor = natural[heldWhole.anchorPin] ?: continue
            val origin = drag.pos + heldWhole.anchorOffset
            s = cam.scale * 1.06f
            for ((name, mm) in natural) pins[name] =
                origin +
                    Offset(((mm.x - anchor.x) * s).toFloat(), ((mm.y - anchor.y) * s).toFloat())
            // Remember where the ends are in the hand, so on release they settle from here, not
            // from where they lay before.
            for ((name, at) in pins) drag.trail[p.id + "." + name] = at
        } else if (p.inTray && heldPin == null) {
            tray = true
            drag.trail.keys.removeAll { it.startsWith(p.id + ".") }
            val i = inTray.indexOf(p)
            val natural = vm.renderer.naturalPins(p)
            val unitPins = natural.mapValues { (_, mm) -> Offset(mm.x.toFloat(), mm.y.toFloat()) }
            val footprint = vm.renderer.bounds(p, unitPins, 1f, null)
            s =
                minOf(
                    4.4f * t.dp,
                    fitW / footprint.width.coerceAtLeast(1f),
                    fitH / footprint.height.coerceAtLeast(1f),
                )
            val slotCenter = t.slotCenter(i, inTray.size, drag.trayScroll)
            for ((name, point) in unitPins) pins[name] = slotCenter + (point - footprint.center) * s
        } else {
            for (name in type?.pins ?: emptyList()) {
                val socket = p.pins[name]
                pins[name] =
                    when {
                        // The end in the hand. Its place is remembered so it does not jump back to
                        // where it lay before when let go.
                        heldPin != null && heldPin.pin == name ->
                            drag.pos.also { drag.trail[p.id + "." + name] = it }
                        // Remember plugged-in ends too, so a lead pulled out starts swinging from
                        // its hole.
                        socket != null ->
                            vm.field
                                .socketPos(scene.workspace, socket)
                                ?.let { cam.toPx(it) }
                                ?.also { drag.trail[p.id + "." + name] = it } ?: continue
                        else -> {
                            // A loose end. While another end of this part is in your hand it hangs
                            // below that end,
                            // the way a lead dangles from a clip you're holding; otherwise it rests
                            // on the table.
                            val natural = vm.renderer.naturalPins(p)
                            val held =
                                (grab as? Grab.Pin)?.takeIf {
                                    it.part === p && drag.moved && !drag.trayScrolling
                                }
                            // An end lying on the bench stays where it was put down.
                            val lying = p.loose[name]
                            // A wire picked up off the bench comes along whole; one with an end
                            // still plugged in stretches from it.
                            val target =
                                if (
                                    held != null &&
                                        (lying == null || p.pins.values.all { it == null }) &&
                                        natural[name] != null &&
                                        natural[held.pin] != null
                                ) {
                                    val a = natural.getValue(held.pin)
                                    val b = natural.getValue(name)
                                    drag.pos +
                                        Offset(
                                            ((b.x - a.x) * cam.scale * .6).toFloat(),
                                            ((b.y - a.y) * cam.scale * .4).toFloat() +
                                                10f * cam.scale,
                                        )
                                } else cam.toPx(lying ?: vm.renderer.restPin(p, name, scene))
                            val key = p.id + "." + name
                            val was = drag.trail[key] ?: if (held != null) drag.pos else target
                            (was + (target - was) * follow).also { drag.trail[key] = it }
                        }
                    }
            }
        }
        out.add(PartView(p, pins, s, tray, vm.renderer.bounds(p, pins, s, if (tray) null else cam)))
    }
    return out
}
