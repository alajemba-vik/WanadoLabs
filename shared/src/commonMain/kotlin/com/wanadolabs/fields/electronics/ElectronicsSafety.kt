package com.wanadolabs.fields.electronics

import com.wanadolabs.core.field.ActionKind
import com.wanadolabs.core.field.BenchChange
import com.wanadolabs.core.field.BenchPower
import com.wanadolabs.core.field.BenchSafety
import com.wanadolabs.core.field.SafetyProblem
import com.wanadolabs.core.field.SupplyKind
import com.wanadolabs.core.field.SupplyState
import com.wanadolabs.core.scene.Part
import com.wanadolabs.core.scene.Scene
import com.wanadolabs.fields.electronics.sim.Nets

/** A battery clip is the isolation point; opening a circuit switch is not isolation. */
internal object ElectronicsSafety : BenchSafety {
    override fun power(scene: Scene): BenchPower =
        BenchPower(
            SupplyKind.BATTERY,
            if (connected(scene)) SupplyState.CONNECTED else SupplyState.ISOLATED,
        )

    override fun check(
        scene: Scene,
        part: Part,
        change: BenchChange,
    ): SafetyProblem? {
        val live = connected(scene)
        if (
            part.type == ElectronicsPart.CONNECTOR &&
                change is BenchChange.Pin &&
                change.name == Pin.CAP
        ) {
            if (change.socket == null) return null
            if (part.pins[Pin.RED] == null || part.pins[Pin.BLACK] == null)
                return SafetyProblem.WIRE_BEFORE_BATTERY
            if (scene.parts.any(::continuityInUse)) return SafetyProblem.METER_POWER_OFF
            return null
        }
        if (!live) return null
        if (part.type == ElectronicsPart.METER) return meterChange(part, change)
        if (
            part.type == ElectronicsPart.CONNECTOR &&
                change is BenchChange.Rest &&
                change.pins == setOf(Pin.CAP)
        )
            return null
        if (change is BenchChange.Control && change.action != ActionKind.FLIP) return null
        if (change is BenchChange.Control && part.pins.values.none { it != null }) return null
        if (
            (change is BenchChange.Rest || change == BenchChange.Store) &&
                part.pins.values.none { it != null }
        )
            return null
        return SafetyProblem.DISCONNECT_BATTERY
    }

    private fun connected(scene: Scene): Boolean = Nets.connectorOn(scene)

    private fun continuityInUse(part: Part): Boolean =
        part.type == ElectronicsPart.METER &&
            MeterMode.of(part.texts[PartKey.MODE]) == MeterMode.CONTINUITY &&
            part.pins.values.any { it != null }

    /**
     * The meter on a live bench. Its probes move freely while it is off or reading volts, which is
     * what a voltmeter is for. Current and continuity are set up with the battery off: their probes
     * don't move, and the dial doesn't turn to or from them while a probe touches the circuit.
     * Turning to OFF is always allowed, and the dial turns freely with both probes off the circuit.
     * The red lead's plug follows the same rule into or out of a current socket.
     */
    private fun meterChange(part: Part, change: BenchChange): SafetyProblem? {
        val label = part.texts[PartKey.MODE]
        val mode = MeterMode.of(label)
        if (change is BenchChange.Control && change.action == ActionKind.CONNECT) {
            // The red lead moves into or out of a current socket only with the probes off a live
            // circuit, as the dial does to or from a current range.
            val from = MeterJack.of(part.texts[PartKey.JACK])
            val to = MeterJack.at(change.value)
            val touching = part.pins.values.any { it != null }
            return if (touching && from != to && (from.current || to.current))
                SafetyProblem.METER_POWER_OFF
            else null
        }
        if (change is BenchChange.Control) {
            val next =
                when (change.action) {
                    ActionKind.TURN -> MeterMode.at(change.value)
                    ActionKind.TOGGLE -> MeterMode.after(label)
                    else -> return null
                }
            val touching = part.pins.values.any { it != null }
            return if (
                touching &&
                    next != mode &&
                    next != MeterMode.OFF &&
                    (guarded(mode) || guarded(next))
            )
                SafetyProblem.METER_POWER_OFF
            else null
        }
        if (change == BenchChange.Repair) return SafetyProblem.DISCONNECT_BATTERY
        return if (guarded(mode)) SafetyProblem.METER_POWER_OFF else null
    }

    /** The ranges set up only with the battery off. */
    private fun guarded(mode: MeterMode): Boolean =
        mode == MeterMode.MILLIAMPS || mode == MeterMode.CONTINUITY
}
