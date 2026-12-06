package com.wanadolabs.fields.electronics.render

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.wanadolabs.core.scene.Part
import com.wanadolabs.fields.electronics.BenchCalibration as Cal
import com.wanadolabs.fields.electronics.ElectronicsPart as Type
import com.wanadolabs.fields.electronics.Pin
import com.wanadolabs.ui.bench.Camera
import com.wanadolabs.ui.bench.distanceToSegment

/*
 * Where each electronics part is touchable: its drawing, not a box round it. A jumper is touched
 * along its wire, an LED on its dome and legs, a probe along its handle.
 */

/** How many straight pieces a wire's curve is checked as. */
private const val CURVE_PIECES = 12

/** Half the width of a probe's handle, in mm, as MeterDrawing draws it. */
private const val PROBE_HALF_WIDTH = 2.1f

/** Half the width of a leg, and of a snap lead, in mm. */
private const val LEG_HALF_WIDTH = 0.6f
private const val SNAP_LEAD_HALF_WIDTH = 0.75f

/** Half the side of a trimmer's body, in mm. */
private const val POT_HALF_SIDE = 4.75f

/** Whether [at] is on [part] as the bench draws it; see FieldRenderer.touches. */
internal fun touchesPart(
    part: Part,
    pins: Map<String, Offset>,
    s: Float,
    cam: Camera,
    at: Offset,
    slop: Float,
    box: Rect,
): Boolean =
    when (part.type) {
        Type.METER ->
            box.inflate(slop).contains(at) || probeUnder(part, pins, s, cam, at, slop) != null
        Type.JUMPER -> {
            val a = pins[Pin.A]
            val b = pins[Pin.B]
            a != null &&
                b != null &&
                nearCurve(arc(a, b, s), at, Cal.JUMPER_WIDTH.toFloat() * s / 2 + slop)
        }
        Type.CONNECTOR -> connectorUnder(pins, s, at, slop)
        Type.RESISTOR -> {
            val a = pins[Pin.A]
            val b = pins[Pin.B]
            a != null &&
                b != null &&
                distanceToSegment(at, a, b) <= Cal.RESISTOR_DIAMETER.toFloat() * s / 2 + slop
        }
        Type.LED -> {
            val anode = pins[Pin.ANODE]
            val cathode = pins[Pin.CATHODE]
            if (anode == null || cathode == null) false
            else if (part.isLying()) box.inflate(slop).contains(at)
            else {
                val dome = ledDome(anode, cathode, s, inTray = false)
                (dome - at).getDistance() <= Cal.LED_RADIUS.toFloat() * s + slop ||
                    legsUnder(listOf(anode, cathode), dome, s, at, slop)
            }
        }
        Type.POT -> {
            val wiper = pins[Pin.P2]
            if (wiper == null) false
            else {
                val c = wiper + Offset(0f, -Cal.POT_LIFT.toFloat() * s)
                val half = POT_HALF_SIDE * s + slop
                Rect(c.x - half, c.y - half, c.x + half, c.y + half).contains(at) ||
                    legsUnder(pins.values, c, s, at, slop)
            }
        }
        else -> box.inflate(slop).contains(at)
    }

/** The meter probe whose handle [at] is on, or null. */
internal fun probeUnder(
    part: Part,
    pins: Map<String, Offset>,
    s: Float,
    cam: Camera,
    at: Offset,
    slop: Float,
): String? =
    listOf(Pin.RED, Pin.BLACK)
        .mapNotNull { pin ->
            val tip = pins[pin] ?: return@mapNotNull null
            val handleEnd = probeHandleEnd(part, pin, tip, cam, s)
            pin to distanceToSegment(at, tip, handleEnd)
        }
        .filter { it.second <= PROBE_HALF_WIDTH * s + slop }
        .minByOrNull { it.second }
        ?.first

private fun connectorUnder(
    pins: Map<String, Offset>,
    s: Float,
    at: Offset,
    slop: Float,
): Boolean {
    val cap = pins[Pin.CAP] ?: return false
    val w = Cal.SNAP_W.toFloat() * s
    val h = Cal.SNAP_H.toFloat() * s
    if (Rect(cap.x - w / 2, cap.y - h / 2, cap.x + w / 2, cap.y + h / 2).inflate(slop).contains(at))
        return true
    for ((pin, y) in listOf(Pin.RED to -.2f, Pin.BLACK to .2f)) {
        val end = pins[pin] ?: continue
        if (
            nearCurve(
                snapLead(cap + Offset(w * .3f, h * y), end),
                at,
                SNAP_LEAD_HALF_WIDTH * s + slop,
            )
        )
            return true
    }
    return false
}

private fun legsUnder(
    feet: Collection<Offset>,
    top: Offset,
    s: Float,
    at: Offset,
    slop: Float,
): Boolean = feet.any { distanceToSegment(at, it, top) <= LEG_HALF_WIDTH * s + slop }

/** Whether [at] is within [reach] of [curve]. */
private fun nearCurve(curve: Curve, at: Offset, reach: Float): Boolean {
    var last = curve.start
    for (i in 1..CURVE_PIECES) {
        val t = i.toFloat() / CURVE_PIECES
        val u = 1f - t
        val next =
            curve.start * (u * u * u) +
                curve.c1 * (3 * u * u * t) +
                curve.c2 * (3 * u * t * t) +
                curve.end * (t * t * t)
        if (distanceToSegment(at, last, next) <= reach) return true
        last = next
    }
    return false
}
