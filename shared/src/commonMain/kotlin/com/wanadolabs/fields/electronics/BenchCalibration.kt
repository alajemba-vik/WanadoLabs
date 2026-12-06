package com.wanadolabs.fields.electronics

import com.wanadolabs.core.scene.PointMm
import com.wanadolabs.core.scene.RectMm

/**
 * Every tunable drawing number for the electronics bench, in millimetres unless it says otherwise.
 * Adjust by eye here, nowhere else.
 */
object BenchCalibration {
    val METER_BODY = RectMm(92.0, -38.0, 64.0, 128.0)
    val METER_LCD = RectMm(98.0, -31.0, 52.0, 22.0)
    val METER_DIAL = PointMm(124.0, 30.0)
    const val METER_DIAL_RADIUS = 17.0
    /** How far outside the dial a tap still turns it. */
    const val METER_DIAL_TOUCH_MARGIN = 5.0
    // The jack row sits high enough that the FUSED labels under the current jacks stay on the
    // black face, as on a real meter.
    val METER_SOCKET_10A = PointMm(101.5, 75.0)
    val METER_SOCKET_MA = PointMm(115.5, 75.0)
    val METER_SOCKET_BLACK = PointMm(129.5, 75.0)
    val METER_SOCKET_RED = PointMm(143.5, 75.0)
    val PROBE_REST_RED = PointMm(146.0, 98.0)
    // Each probe hangs straight down from its own socket, so the black lead no longer crosses the
    // fused inputs.
    val PROBE_REST_BLACK = PointMm(131.5, 98.0)
    const val PROBE_HANDLE_LENGTH = 26.0

    val CARD = RectMm(88.0, 3.0, 40.0, 48.0)
    val CHIP = PointMm(70.0, 12.0)

    const val RESISTOR_LENGTH = 6.3
    const val RESISTOR_DIAMETER = 2.3
    const val LED_RADIUS = 2.9
    /** The thickness of a jumper wire's insulation, and of a component's tinned leg. */
    const val JUMPER_WIDTH = 1.3
    const val LEG_WIDTH = 0.55
    /** How far a jumper bows, as a fraction of its length. */
    const val JUMPER_LIFT = 0.22
    /** The battery snap's moulded body. */
    const val SNAP_W = 25.0
    const val SNAP_H = 9.0

    /** How far above its holes an LED's dome is drawn, so its two legs show. */
    const val LED_LIFT = 3.8
    /** How far above its middle leg a potentiometer's body sits. */
    const val POT_LIFT = 3.2
}
