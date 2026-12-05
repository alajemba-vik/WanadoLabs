package com.wanadolabs.ui.bench

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import com.wanadolabs.core.field.ActionKind
import com.wanadolabs.core.scene.Part
import com.wanadolabs.ui.screens.lab.LabSession
import kotlin.math.max

// How touches become lab actions: what a touch landed on, carrying a part, putting it down,
// plugging it in.
internal sealed interface Grab {
    class Whole(
        val part: Part,
        val anchorPin: String,
        val anchorOffset: Offset,
        val fromTray: Boolean,
    ) : Grab

    class Pin(val part: Part, val pin: String, val fromTray: Boolean) : Grab

    class Turn(val part: Part, val start: Double) : Grab

    class Press(val part: Part) : Grab

    class Fixed(val part: Part) : Grab

    object Pan : Grab

    object TrayPan : Grab

    /** The rack itself, carried by its handle to another edge of the bench. */
    object TrayMove : Grab

    /**
     * The rack's outer corner, dragged to make the rack (and the parts in it) bigger or smaller.
     */
    object TrayResize : Grab
}

internal class DragState {
    var grab: Grab? = null
    var pos = Offset.Zero
    var moved = false
    var touch = false
    var candidate: String? = null
    var candidatePins: Collection<String> = emptyList()
    var trayScroll = 0f
    var trayScrollAtDown = 0f
    var trayScrolling = false
    var trayPrimed = false
    /** Where the organiser's corner was when it was picked up by its handle. */
    var trayAtDown = Offset.Zero
    /** The rack's scale when a resize began. */
    var scaleAtDown = 1f
    var placement: Grab? = null
    var placementStep: Int = -1
    var snap: PlacementSnap? = null
    /**
     * Where each loose lead end is drawn, keyed "partId.pin". They chase their target so wires
     * swing and settle.
     */
    val trail = HashMap<String, Offset>()
    var trailTime = -1f
}

internal data class PlacementSnap(val part: Part, val sockets: List<String>, val at: Float)

internal fun Grab?.partForPlacement(): Part? =
    when (this) {
        is Grab.Whole -> part
        is Grab.Pin -> part
        else -> null
    }

/**
 * Puts a carried part back in the cabinet, but only in a drawer for its own kind, as in a shared
 * workshop where the next person looks for resistors in the resistor drawer. A wrong drawer is
 * refused with a word from Puff-Puff, and the part stays where it was. Returns true when the part
 * went in.
 */
internal fun putAway(vm: LabSession, part: Part, t: Tray, drag: DragState): Boolean {
    val hs = homes(vm)
    val target = hs.getOrNull(t.slotAt(drag.pos, hs.size, drag.trayScroll))
    if (target == null || target.type == part.type || hs.none { it.type == part.type }) {
        vm.toTray(part.id)
        return true
    }
    vm.notice(
        "That drawer is for ${drawerName(target.type)}. Put ${drawerName(part.type)} back with the ${drawerName(part.type)}.",
        "bad",
    )
    return false
}

/** Lays a one-piece part down on the bench where it was dropped, keeping its shape. */
internal fun restWhole(vm: LabSession, g: Grab.Whole, at: Offset) {
    val cam = vm.camera
    val natural = vm.renderer.naturalPins(g.part)
    val anchor = natural[g.anchorPin] ?: return
    val origin = at + g.anchorOffset
    val spots = natural.mapValues { (_, mm) ->
        cam.toMm(
            origin +
                Offset(
                    ((mm.x - anchor.x) * cam.scale).toFloat(),
                    ((mm.y - anchor.y) * cam.scale).toFloat(),
                )
        )
    }
    vm.rest(g.part.id, spots)
}

/**
 * Lays a lead end down where it was dropped. A wire carried whole (from the cabinet, or picked up
 * off the bench) is laid down whole; a wire with another end still plugged in keeps that end where
 * it is.
 */
internal fun restLead(vm: LabSession, g: Grab.Pin, at: Offset) {
    val cam = vm.camera
    val here = cam.toMm(at)
    val spots = LinkedHashMap<String, com.wanadolabs.core.scene.PointMm>()
    spots[g.pin] = here
    if (g.part.inTray || g.part.pins.values.all { it == null }) {
        val natural = vm.renderer.naturalPins(g.part)
        val a = natural[g.pin]
        if (a != null)
            for ((name, mm) in natural) if (name != g.pin) {
                spots[name] =
                    com.wanadolabs.core.scene.PointMm(
                        here.x + (mm.x - a.x),
                        here.y + (mm.y - a.y) + 6.0,
                    )
            }
    }
    vm.rest(g.part.id, spots)
}

internal fun DragState.currentPlacement(vm: LabSession): Grab? {
    val part = placement.partForPlacement() ?: return null
    return placement.takeIf {
        vm.selected == part.id &&
            vm.runner.scene.part(part.id) === part &&
            vm.runner.stepIndex == placementStep
    }
}

internal fun placementSocket(vm: LabSession, grab: Grab, at: Offset, reach: Float): String? =
    when (grab) {
        is Grab.Whole -> nearestSocket(vm, at, reach) { vm.runner.fit(grab.part.id, it) != null }
        is Grab.Pin ->
            nearestSocket(
                vm,
                at,
                reach,
                extra = if (grab.pin == "cap") listOf("BAT") else emptyList(),
            ) {
                vm.runner.canSetPin(grab.part.id, grab.pin, it)
            }
        else -> null
    }

internal fun commitPlacement(vm: LabSession, grab: Grab, socket: String): PlacementSnap? {
    val part = grab.partForPlacement() ?: return null
    val sockets =
        when (grab) {
            is Grab.Whole -> {
                val fit = vm.runner.fit(part.id, socket) ?: return null
                if (!vm.place(part.id, socket)) return null
                fit.values.distinct()
            }
            is Grab.Pin -> {
                if (!vm.setPin(part.id, grab.pin, socket)) return null
                listOf(socket)
            }
            else -> return null
        }
    return PlacementSnap(part, sockets, vm.time)
}

internal fun nearestSocket(
    vm: LabSession,
    at: Offset,
    within: Float,
    extra: List<String> = emptyList(),
    ok: (String) -> Boolean,
): String? {
    val ws = vm.runner.scene.workspace
    var best: String? = null
    var bestD = within
    for (socket in vm.field.allSockets(ws) + extra) {
        val pos = vm.field.socketPos(ws, socket) ?: continue
        val d = (vm.camera.toPx(pos) - at).getDistance()
        if (d < bestD && ok(socket)) {
            bestD = d
            best = socket
        }
    }
    return best
}

/** Decides what a touch has landed on. Connectors win over bodies; bodies win over the bench. */
internal fun hit(vm: LabSession, views: List<PartView>, at: Offset, dp: Float): Grab {
    val reach = 26 * dp
    var best: Grab? = null
    var bestD = Float.MAX_VALUE
    for (v in views.asReversed()) {
        val type = vm.field.partTypes[v.part.type] ?: continue
        if (v.part.fixed || v.inTray || !type.freePins) continue
        for ((name, pos) in v.pins) {
            // A meter probe hanging at the meter is held by its handle, which runs about two
            // centimetres back
            // from the tip. Once it touches the circuit it gets the usual reach, so it can't steal
            // touches
            // meant for the parts around it.
            val pinReach =
                if (v.part.type == "meter" && v.part.pins[name] == null)
                    max(reach, 24f * vm.camera.scale)
                else reach
            val d = (pos - at).getDistance()
            if (d < pinReach && d < bestD) {
                bestD = d
                best = Grab.Pin(v.part, name, false)
            }
        }
    }
    if (best != null) return best
    for (v in views.asReversed()) {
        val type = vm.field.partTypes[v.part.type] ?: continue
        // Every part is at least a fingertip (44dp) wide to touch, however far the bench is zoomed
        // out:
        // a placed LED is a few pixels on a phone, and a miss pans the whole bench instead.
        val base = if (v.inTray) 10 * dp else 6 * dp
        val box =
            Rect(
                v.bounds.left - maxOf(base, (44 * dp - v.bounds.width) / 2),
                v.bounds.top - maxOf(base, (44 * dp - v.bounds.height) / 2),
                v.bounds.right + maxOf(base, (44 * dp - v.bounds.width) / 2),
                v.bounds.bottom + maxOf(base, (44 * dp - v.bounds.height) / 2),
            )
        if (v.bounds.isEmpty || !box.contains(at)) continue
        if (v.part.fixed || v.part.type == "meter") return Grab.Fixed(v.part)
        if (v.inTray) {
            return if (type.freePins) Grab.Pin(v.part, type.pins.first(), true)
            else Grab.Whole(v.part, type.pins.first(), Offset.Zero, true)
        }
        // A lead or probe held by its body (a probe's handle, a wire's middle) picks up its nearest
        // end,
        // the way a hand would, instead of letting the touch fall through to the bench.
        if (type.freePins) {
            val near = v.pins.minByOrNull { (_, pos) -> (pos - at).getDistance() } ?: continue
            if ((near.value - at).getDistance() > 90 * dp) continue
            return Grab.Pin(v.part, near.key, false)
        }
        if (ActionKind.TURN in type.actions) return Grab.Turn(v.part, v.part.num["p"] ?: 0.5)
        if (ActionKind.PRESS in type.actions) return Grab.Press(v.part)
        val first = type.pins.first()
        return Grab.Whole(v.part, first, (v.pins[first] ?: at) - at, false)
    }
    return Grab.Pan
}

internal fun tap(vm: LabSession, grab: Grab?, at: Offset, t: Tray, dp: Float): Boolean {
    val step = vm.runner.currentStep
    val part =
        when (grab) {
            is Grab.Whole -> grab.part
            is Grab.Pin -> grab.part
            is Grab.Turn -> grab.part
            is Grab.Fixed -> grab.part
            else -> null
        }
    if (step?.kind == "pick" && !vm.runner.completed) {
        val symbol =
            vm.lab.card?.let { c ->
                vm.renderer
                    .cardTargets(c, cardRect(vm, vm.camera))
                    .firstOrNull { it.second.contains(at) }
                    ?.first
            }
        (symbol ?: part?.id)?.let { vm.pick(it) }
        return false
    }
    if (grab is Grab.Fixed && vm.renderer.hitsFixedDial(grab.part, at, vm.camera)) {
        vm.act(grab.part.id, ActionKind.TOGGLE)
        return true
    }
    // While testing holes, a tap tests the hole under it, even where a wire's end overlaps that
    // hole.
    val probed =
        if (step?.kind == "probe" && !vm.runner.completed && !t.contains(at, homes(vm).size))
            nearestSocket(vm, at, 18 * dp) { true }
        else null
    when {
        probed != null && grab !is Grab.Fixed && grab !is Grab.Press -> vm.tapSocket(probed)
        grab is Grab.Whole &&
            ActionKind.TOGGLE in (vm.field.partTypes[grab.part.type]?.actions ?: emptySet()) &&
            !grab.fromTray -> vm.act(grab.part.id, ActionKind.TOGGLE)
        grab is Grab.Whole &&
            grab.fromTray &&
            ActionKind.FLIP in (vm.field.partTypes[grab.part.type]?.actions ?: emptySet()) ->
            vm.act(grab.part.id, ActionKind.FLIP)
        part != null -> vm.select(part.id)
        grab is Grab.Press -> {}
        else -> {
            val b = vm.renderer.workspaceBounds
            val board =
                Rect(
                    vm.camera.toPx(b.x, b.y),
                    Size(b.w.toFloat() * vm.camera.scale, b.h.toFloat() * vm.camera.scale),
                )
            if (board.contains(at)) vm.select("breadboard") else vm.select(null)
        }
    }
    return false
}
