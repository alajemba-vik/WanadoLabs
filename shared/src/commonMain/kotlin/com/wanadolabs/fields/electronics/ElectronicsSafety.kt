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
import kotlin.math.roundToInt

/** A battery clip is the isolation point; opening a circuit switch is not isolation. */
internal object ElectronicsSafety : BenchSafety {
    override fun power(scene: Scene): BenchPower =
        BenchPower(
            SupplyKind.BATTERY,
            if (connected(scene)) SupplyState.CONNECTED else SupplyState.ISOLATED,
        )

    override fun check(scene: Scene, part: Part, change: BenchChange): SafetyProblem? {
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

    private fun meterChange(part: Part, change: BenchChange): SafetyProblem? {
        val mode = MeterMode.of(part.texts[PartKey.MODE])
        if (change is BenchChange.Control) {
            val next =
                when (change.action) {
                    ActionKind.TURN ->
                        MeterMode.entries[
                                change.value.roundToInt().coerceIn(0, MeterMode.entries.lastIndex)]
                    ActionKind.TOGGLE ->
                        MeterMode.entries[(mode.ordinal + 1) % MeterMode.entries.size]
                    else -> mode
                }
            return if (
                next != mode &&
                    (mode == MeterMode.CONTINUITY ||
                        mode == MeterMode.MILLIAMPS ||
                        next == MeterMode.CONTINUITY ||
                        next == MeterMode.MILLIAMPS)
            )
                SafetyProblem.METER_POWER_OFF
            else null
        }
        if (change == BenchChange.Repair) return SafetyProblem.DISCONNECT_BATTERY
        if (mode == MeterMode.VOLTS) return null
        return SafetyProblem.METER_POWER_OFF
    }
}
