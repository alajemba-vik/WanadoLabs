package com.wanadolabs.ui.bench

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.wanadolabs.core.scene.Part
import com.wanadolabs.ui.screens.lab.LabSession
import com.wanadolabs.ui.theme.Motion
import kotlin.math.exp

/** A part in the hand is drawn this much bigger, as if lifted towards the eye. */
private const val LIFTED = 1.06f

/** The largest scale, in pixels per millimetre per dp, at which a part is drawn in its drawer. */
private const val TRAY_SCALE_CAP = 4.4f

/** How quickly a loose lead end catches up with where it should be, per second. */
private const val TRAIL_RATE = 9f

/** The longest frame (seconds) a lead end's catching up is worked out over, so it never leaps. */
private const val TRAIL_STEP_CAP = .1f

/**
 * A lead dangling from the end in the hand: how much of its length shows across and down, and how
 * far (mm) it sags below the hand.
 */
private const val DANGLE_ACROSS = .6
private const val DANGLE_DOWN = .4
private const val DANGLE_SAG_MM = 10f

/**
 * The room (dp) a drawer leaves round its part: across and along an upright organiser, and along
 * and across one at the bottom, where the printed name takes the lower strip.
 */
private const val UPRIGHT_ROOM_ACROSS = 24
private const val UPRIGHT_ROOM_ALONG = 36
private const val BOTTOM_ROOM_ALONG = 16
private const val BOTTOM_ROOM_ACROSS = 38

/**
 * One part as it appears right now: where each connector is on screen, at what scale ([pxPerMm],
 * pixels per millimetre), and its outline.
 */
class PartView(
    val part: Part,
    val pins: Map<String, Offset>,
    val pxPerMm: Float,
    val inTray: Boolean,
    val bounds: Rect,
)

/**
 * Works out where every part is on screen: in a socket, resting, in the tray, or following the
 * pointer.
 */
internal fun buildViews(
    session: LabSession,
    tray: Tray,
    dp: Float,
    drag: DragState,
): List<PartView> {
    val inTray = homes(session)
    openAtFirstFullDrawer(drag, tray, inTray)
    drag.trayScroll = drag.trayScroll.coerceIn(0f, tray.maxScroll(inTray.size))
    // Loose lead ends move like real wire: they lag behind and settle rather than teleporting.
    val elapsed = drag.trailTime?.let { (session.time - it).coerceIn(0f, TRAIL_STEP_CAP) } ?: 0f
    drag.trailTime = session.time
    val follow = if (Motion.reduced) 1f else 1f - exp(-elapsed * TRAIL_RATE)
    val carrying = drag.moved && !drag.trayScrolling
    val views = ArrayList<PartView>()
    for (part in session.runner.scene.parts) {
        val heldWhole = (drag.grab as? Grab.Whole)?.takeIf { carrying && it.part === part }
        val heldLead = (drag.grab as? Grab.Pin)?.takeIf { carrying && it.part === part }
        val view =
            when {
                heldWhole != null -> wholeInHand(session, part, heldWhole, drag) ?: continue
                part.inTray && heldLead == null -> inDrawer(session, part, tray, dp, drag, inTray)
                else -> onBench(session, part, heldLead, drag, follow)
            }
        views.add(view)
    }
    return views
}

/** The first time the cabinet overflows, it opens at the first drawer that holds something. */
private fun openAtFirstFullDrawer(drag: DragState, tray: Tray, homes: List<Part>) {
    if (drag.trayPrimed || homes.isEmpty()) return
    drag.trayPrimed = true
    val first = homes.indexOfFirst { it.inTray }
    if (first > 0) drag.trayScroll = (first * tray.slot).coerceIn(0f, tray.maxScroll(homes.size))
}

/** A one-piece part carried by [held]: its shape hangs off the finger, slightly enlarged. */
private fun wholeInHand(
    session: LabSession,
    part: Part,
    held: Grab.Whole,
    drag: DragState,
): PartView? {
    val cam = session.camera
    val natural = session.renderer.naturalPins(part)
    val anchor = natural[held.anchorPin] ?: return null
    val origin = drag.pos + held.anchorOffset
    val scale = cam.scale * LIFTED
    val pins = LinkedHashMap<String, Offset>()
    for ((name, mm) in natural) pins[name] =
        origin +
            Offset(((mm.x - anchor.x) * scale).toFloat(), ((mm.y - anchor.y) * scale).toFloat())
    // Remember where the ends are in the hand, so on release they settle from here, not from where
    // they lay before.
    for ((name, at) in pins) drag.trail[trailKey(part, name)] = at
    return PartView(
        part,
        pins,
        scale,
        false,
        session.renderer.bounds(part, pins, scale, cam, false),
    )
}

/** A part in its drawer, scaled to fit and leaving a strip at the bottom for its printed name. */
private fun inDrawer(
    session: LabSession,
    part: Part,
    tray: Tray,
    dp: Float,
    drag: DragState,
    homes: List<Part>,
): PartView {
    drag.trail.keys.removeAll { it.startsWith(part.id + ".") }
    // Wide and short along the bottom, narrower down the side.
    val fitW =
        if (tray.side) tray.thickness - UPRIGHT_ROOM_ACROSS * dp
        else tray.slot - BOTTOM_ROOM_ALONG * dp
    val fitH =
        if (tray.side) tray.slot - UPRIGHT_ROOM_ALONG * dp
        else tray.thickness - BOTTOM_ROOM_ACROSS * dp
    val unitPins =
        session.renderer.trayPins(part).mapValues { (_, mm) ->
            Offset(mm.x.toFloat(), mm.y.toFloat())
        }
    val footprint = session.renderer.bounds(part, unitPins, 1f, session.camera, true)
    val scale =
        minOf(
            TRAY_SCALE_CAP * tray.dp * session.renderer.trayZoom(part),
            fitW / footprint.width.coerceAtLeast(1f),
            fitH / footprint.height.coerceAtLeast(1f),
        )
    val slotCenter = tray.slotCenter(homes.indexOf(part), homes.size, drag.trayScroll)
    val pins = LinkedHashMap<String, Offset>()
    for ((name, point) in unitPins) pins[name] = slotCenter + (point - footprint.center) * scale
    return PartView(
        part,
        pins,
        scale,
        true,
        session.renderer.bounds(part, pins, scale, session.camera, true),
    )
}

/** A part on the bench: each end in its socket, in the hand, or lying loose. */
private fun onBench(
    session: LabSession,
    part: Part,
    heldLead: Grab.Pin?,
    drag: DragState,
    follow: Float,
): PartView {
    val cam = session.camera
    val scene = session.runner.scene
    val pins = LinkedHashMap<String, Offset>()
    for (name in session.field.partTypes[part.type]?.pins.orEmpty()) {
        val socket = part.pins[name]
        val key = trailKey(part, name)
        pins[name] =
            when {
                // The end in the hand. Its place is remembered so it does not jump back to where it
                // lay before when let go.
                heldLead != null && heldLead.pin == name -> drag.pos.also { drag.trail[key] = it }
                // Remember plugged-in ends too, so a lead pulled out starts swinging from its hole.
                socket != null ->
                    session.field
                        .socketPos(scene.workspace, socket)
                        ?.let { cam.toPx(it) }
                        ?.also { drag.trail[key] = it } ?: continue
                else -> {
                    val target = looseEndTarget(session, part, name, heldLead, drag)
                    val was = drag.trail[key] ?: if (heldLead != null) drag.pos else target
                    (was + (target - was) * follow).also { drag.trail[key] = it }
                }
            }
    }
    return PartView(
        part,
        pins,
        cam.scale,
        false,
        session.renderer.bounds(part, pins, cam.scale, cam, false),
    )
}

/**
 * Where a loose end is heading. While another end of this part is in the hand it hangs below that
 * end, the way a lead dangles from a clip you're holding; otherwise it rests on the table, where it
 * was put down.
 */
private fun looseEndTarget(
    session: LabSession,
    part: Part,
    name: String,
    heldLead: Grab.Pin?,
    drag: DragState,
): Offset {
    val cam = session.camera
    val natural = session.renderer.naturalPins(part)
    val lying = part.restingAt[name]
    // A wire picked up off the bench comes along whole; one with an end still plugged in stretches
    // from it.
    val heldEnd = heldLead?.let { natural[it.pin] }
    val thisEnd = natural[name]
    if (
        heldEnd != null && thisEnd != null && (lying == null || part.pins.values.all { it == null })
    )
        return drag.pos +
            Offset(
                ((thisEnd.x - heldEnd.x) * cam.scale * DANGLE_ACROSS).toFloat(),
                ((thisEnd.y - heldEnd.y) * cam.scale * DANGLE_DOWN).toFloat() +
                    DANGLE_SAG_MM * cam.scale,
            )
    return cam.toPx(lying ?: session.renderer.restPin(part, name, session.runner.scene))
}

/** Lead-end trail positions are keyed "partId.pin". */
private fun trailKey(part: Part, pin: String) = part.id + "." + pin
