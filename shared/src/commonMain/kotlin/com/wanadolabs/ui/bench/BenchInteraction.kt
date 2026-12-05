package com.wanadolabs.ui.bench

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.wanadolabs.core.field.ActionKind
import com.wanadolabs.core.field.isInstrument
import com.wanadolabs.core.lab.FeedbackKind
import com.wanadolabs.core.lab.StepKind
import com.wanadolabs.core.scene.Part
import com.wanadolabs.core.scene.PointMm
import com.wanadolabs.ui.components.UiText
import com.wanadolabs.ui.screens.lab.LabSession
import kotlin.math.max
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.labsession_wrong_drawer

// How touches become lab actions: what a touch landed on, carrying a part, putting it down,
// plugging it in. Distances are in dp unless named otherwise.

/** What the lab selects when the board itself is tapped. */
internal const val BOARD_SELECTION = "breadboard"

/** How near a touch must be to a lead end, or a tap to a hole while testing holes. */
private const val PIN_REACH = 26f
private const val PROBE_REACH = 18f

/**
 * A meter probe still hanging at the meter is held by its handle, this many mm back from the tip.
 */
private const val PROBE_HANDLE_MM = 24f

/** Every part is at least this wide to touch, and has this much margin round it. */
private const val FINGERTIP = 44f
private const val BENCH_MARGIN = 6f
private const val TRAY_MARGIN = 10f

/** Held by its body, a lead picks up its nearest end if that end is within this distance. */
private const val LEAD_BODY_REACH = 90f

/** A wire laid down whole lies this many mm below where its held end was let go. */
private const val LAID_DOWN_DROP_MM = 6.0

/** What a press took hold of. */
internal sealed interface Grab {
    /** A one-piece part, held at [anchorOffset] from its [anchorPin]. */
    class Whole(
        val part: Part,
        val anchorPin: String,
        val anchorOffset: Offset,
        val fromTray: Boolean,
    ) : Grab

    /** One end of a lead or probe. */
    class Pin(val part: Part, val pin: String, val fromTray: Boolean) : Grab

    /** A dial, turned from its position [start] (0 to 1). */
    class Turn(val part: Part, val start: Double) : Grab

    /** A push button, held down until the press ends. */
    class Press(val part: Part) : Grab

    /** A part that cannot be moved, such as the battery or the meter's body. */
    class Fixed(val part: Part) : Grab

    /** The bench itself. */
    object Pan : Grab

    /** The parts rack's contents, scrolled. */
    object TrayPan : Grab

    /** The rack itself, carried by its handle to another edge of the bench. */
    object TrayMove : Grab

    /**
     * The rack's outer corner, dragged to make the rack (and the parts in it) bigger or smaller.
     */
    object TrayResize : Grab
}

/** What the current gesture is doing, and what the bench remembers between gestures. */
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

/** A part that just went into [sockets] at time [at], for the burst drawn there. */
internal data class PlacementSnap(val part: Part, val sockets: List<String>, val at: Float)

/** The part a grab carries to a socket, or null for grabs that don't carry anything. */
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
internal fun putAway(vm: LabSession, part: Part, tray: Tray, drag: DragState): Boolean {
    val homes = homes(vm)
    val target = homes.getOrNull(tray.slotAt(drag.pos, homes.size, drag.trayScroll))
    if (target == null || target.type == part.type || homes.none { it.type == part.type }) {
        vm.toTray(part.id)
        return true
    }
    vm.notice(
        UiText.Resource(
            Res.string.labsession_wrong_drawer,
            vm.renderer.drawerName(target.type),
            vm.renderer.drawerName(part.type),
        ),
        FeedbackKind.BAD,
    )
    return false
}

/** Lays a one-piece part down on the bench where it was dropped, keeping its shape. */
internal fun restWhole(vm: LabSession, held: Grab.Whole, at: Offset) {
    val cam = vm.camera
    val natural = vm.renderer.naturalPins(held.part)
    val anchor = natural[held.anchorPin] ?: return
    val origin = at + held.anchorOffset
    val spots = natural.mapValues { (_, mm) ->
        cam.toMm(
            origin +
                Offset(
                    ((mm.x - anchor.x) * cam.scale).toFloat(),
                    ((mm.y - anchor.y) * cam.scale).toFloat(),
                )
        )
    }
    vm.rest(held.part.id, spots)
}

/**
 * Lays a lead end down where it was dropped. A wire carried whole (from the cabinet, or picked up
 * off the bench) is laid down whole; a wire with another end still plugged in keeps that end where
 * it is.
 */
internal fun restLead(vm: LabSession, held: Grab.Pin, at: Offset) {
    val here = vm.camera.toMm(at)
    val spots = LinkedHashMap<String, PointMm>()
    spots[held.pin] = here
    if (held.part.inTray || held.part.pins.values.all { it == null }) {
        val natural = vm.renderer.naturalPins(held.part)
        val heldEnd = natural[held.pin]
        if (heldEnd != null)
            for ((name, mm) in natural) if (name != held.pin) {
                spots[name] =
                    PointMm(
                        here.x + (mm.x - heldEnd.x),
                        here.y + (mm.y - heldEnd.y) + LAID_DOWN_DROP_MM,
                    )
            }
    }
    vm.rest(held.part.id, spots)
}

/**
 * The part tapped to be placed next, while it is still selected, unchanged and on the same step;
 * otherwise null.
 */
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
        is Grab.Whole -> nearestFit(vm, grab.part, at, reach)
        is Grab.Pin -> nearestLeadSocket(vm, grab, at, reach)
        else -> null
    }

/** The nearest socket within [reach] where a one-piece part fits. */
internal fun nearestFit(vm: LabSession, part: Part, at: Offset, reach: Float): String? =
    nearestSocket(vm, at, reach) { vm.runner.fit(part.id, it) != null }

/**
 * The nearest socket within [reach] that a lead end may go into, including any the field offers
 * that lead beyond its holes (a battery clip also fits the battery).
 */
internal fun nearestLeadSocket(vm: LabSession, lead: Grab.Pin, at: Offset, reach: Float): String? =
    nearestSocket(
        vm,
        at,
        reach,
        extra = vm.field.extraSockets(lead.part, lead.pin),
    ) {
        vm.runner.canSetPin(lead.part.id, lead.pin, it)
    }

/** Puts the carried part into [socket]. Returns what to show, or null when the lab refused it. */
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

/** The socket nearest [at] on screen, within [within] pixels, that [ok] accepts. */
internal fun nearestSocket(
    vm: LabSession,
    at: Offset,
    within: Float,
    extra: List<String> = emptyList(),
    ok: (String) -> Boolean,
): String? {
    val workspace = vm.runner.scene.workspace
    var best: String? = null
    var bestDistance = within
    for (socket in vm.field.allSockets(workspace) + extra) {
        val pos = vm.field.socketPos(workspace, socket) ?: continue
        val distance = (vm.camera.toPx(pos) - at).getDistance()
        if (distance < bestDistance && ok(socket)) {
            bestDistance = distance
            best = socket
        }
    }
    return best
}

/** Decides what a touch has landed on. Connectors win over bodies; bodies win over the bench. */
internal fun hit(vm: LabSession, views: List<PartView>, at: Offset, dp: Float): Grab {
    val reach = PIN_REACH * dp
    var best: Grab? = null
    var bestDistance = Float.MAX_VALUE
    for (view in views.asReversed()) {
        val type = vm.field.partTypes[view.part.type] ?: continue
        if (view.part.fixed || view.inTray || !type.freePins) continue
        for ((name, pos) in view.pins) {
            // A meter probe hanging at the meter is held by its handle, which runs about two
            // centimetres back from the tip. Once it touches the circuit it gets the usual reach,
            // so it can't steal touches meant for the parts around it.
            val pinReach =
                if (vm.field.isInstrument(view.part) && view.part.pins[name] == null)
                    max(reach, PROBE_HANDLE_MM * vm.camera.scale)
                else reach
            val distance = (pos - at).getDistance()
            if (distance < pinReach && distance < bestDistance) {
                bestDistance = distance
                best = Grab.Pin(view.part, name, false)
            }
        }
    }
    if (best != null) return best
    for (view in views.asReversed()) {
        val type = vm.field.partTypes[view.part.type] ?: continue
        // Every part is at least a fingertip (44dp) wide to touch, however far the bench is zoomed
        // out: a placed LED is a few pixels on a phone, and a miss pans the whole bench instead.
        val base = (if (view.inTray) TRAY_MARGIN else BENCH_MARGIN) * dp
        val padX = maxOf(base, (FINGERTIP * dp - view.bounds.width) / 2)
        val padY = maxOf(base, (FINGERTIP * dp - view.bounds.height) / 2)
        val box =
            Rect(
                view.bounds.left - padX,
                view.bounds.top - padY,
                view.bounds.right + padX,
                view.bounds.bottom + padY,
            )
        if (view.bounds.isEmpty || !box.contains(at)) continue
        if (view.part.fixed || vm.field.isInstrument(view.part)) return Grab.Fixed(view.part)
        if (view.inTray) {
            return if (type.freePins) Grab.Pin(view.part, type.pins.first(), true)
            else Grab.Whole(view.part, type.pins.first(), Offset.Zero, true)
        }
        // A lead or probe held by its body (a probe's handle, a wire's middle) picks up its nearest
        // end, the way a hand would, instead of letting the touch fall through to the bench.
        if (type.freePins) {
            val near = view.pins.minByOrNull { (_, pos) -> (pos - at).getDistance() } ?: continue
            if ((near.value - at).getDistance() > LEAD_BODY_REACH * dp) continue
            return Grab.Pin(view.part, near.key, false)
        }
        if (ActionKind.TURN in type.actions)
            return Grab.Turn(view.part, vm.field.dialPosition(view.part))
        if (ActionKind.PRESS in type.actions) return Grab.Press(view.part)
        val first = type.pins.first()
        return Grab.Whole(view.part, first, (view.pins[first] ?: at) - at, false)
    }
    return Grab.Pan
}

/**
 * A tap on what [grab] hit: answers a pick step, tests a hole, flips a switch, or selects a part or
 * the board. Returns true when it clicked a fixed part's dial, for a haptic tick.
 */
internal fun tap(vm: LabSession, grab: Grab?, at: Offset, tray: Tray, dp: Float): Boolean {
    val step = vm.runner.currentStep
    val part =
        when (grab) {
            is Grab.Whole -> grab.part
            is Grab.Pin -> grab.part
            is Grab.Turn -> grab.part
            is Grab.Fixed -> grab.part
            else -> null
        }
    if (step?.kind == StepKind.PICK && !vm.runner.completed) {
        val symbol =
            vm.lab.card?.let { card ->
                vm.renderer
                    .cardTargets(card, vm.camera.toPx(vm.renderer.cardRect))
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
    // While testing holes, a tap tests the hole under it, even where a wire's end overlaps it.
    val probed =
        if (
            step?.kind == StepKind.PROBE &&
                !vm.runner.completed &&
                !tray.contains(at, homes(vm).size)
        )
            nearestSocket(vm, at, PROBE_REACH * dp) { true }
        else null
    val actions = part?.let { vm.field.partTypes[it.type]?.actions }.orEmpty()
    when {
        probed != null && grab !is Grab.Fixed && grab !is Grab.Press -> vm.tapSocket(probed)
        // A switch on the bench flips when tapped; a part in its drawer turns over instead.
        grab is Grab.Whole && !grab.fromTray && ActionKind.TOGGLE in actions ->
            vm.act(grab.part.id, ActionKind.TOGGLE)
        grab is Grab.Whole && grab.fromTray && ActionKind.FLIP in actions ->
            vm.act(grab.part.id, ActionKind.FLIP)
        part != null -> vm.select(part.id)
        grab is Grab.Press -> {}
        else ->
            vm.select(
                if (vm.camera.toPx(vm.renderer.workspaceBounds).contains(at)) BOARD_SELECTION
                else null
            )
    }
    return false
}
