package com.wanadolabs.fields.hardware

import com.wanadolabs.core.field.ActionKind
import com.wanadolabs.core.field.BenchChange
import com.wanadolabs.core.field.BenchPower
import com.wanadolabs.core.field.BenchSafety
import com.wanadolabs.core.field.PowerCommand
import com.wanadolabs.core.field.SafetyProblem
import com.wanadolabs.core.field.SupplyKind
import com.wanadolabs.core.field.SupplyState
import com.wanadolabs.core.scene.Part
import com.wanadolabs.core.scene.Scene

/** The mains connection is independent of the case button and the PSU rocker. */
internal object HardwareSafety : BenchSafety {
    override fun prepare(scene: Scene) {
        scene.externalPowerConnected = installedSupply(scene)
    }

    override fun power(scene: Scene): BenchPower =
        BenchPower(
            SupplyKind.MAINS,
            when {
                !scene.externalPowerConnected -> SupplyState.ISOLATED
                running(scene) -> SupplyState.RUNNING
                else -> SupplyState.CONNECTED
            },
        )

    override fun check(
        scene: Scene,
        part: Part,
        change: BenchChange,
    ): SafetyProblem? {
        if (!scene.externalPowerConnected) return null
        if (change is BenchChange.Control) {
            if (
                part.type == PcPart.PSU &&
                    change.action == ActionKind.TOGGLE &&
                    part.flag(PcKey.ON) &&
                    running(scene)
            )
                return SafetyProblem.SHUT_DOWN_PC
            if (change.action != ActionKind.FLIP) return null
            if (part.pins.values.none { it != null }) return null
        }
        if (
            (change is BenchChange.Rest || change == BenchChange.Store) &&
                part.pins.values.none { it != null }
        )
            return null
        return if (running(scene)) SafetyProblem.SHUT_DOWN_PC else SafetyProblem.DISCONNECT_MAINS
    }

    override fun command(scene: Scene, command: PowerCommand): SafetyProblem? {
        when (command) {
            PowerCommand.SHUT_DOWN -> {
                scene.parts
                    .filter { it.type == PcPart.POWER }
                    .forEach {
                        it.numbers[PcKey.ON] = 0.0
                    }
            }
            PowerCommand.DISCONNECT -> {
                if (running(scene)) return SafetyProblem.SHUT_DOWN_PC
                scene.externalPowerConnected = false
            }
            PowerCommand.CONNECT -> {
                if (!installedSupply(scene)) return SafetyProblem.INSTALL_PSU
                scene.externalPowerConnected = true
            }
        }
        return null
    }

    private fun installedSupply(scene: Scene): Boolean =
        scene.parts.any {
            it.type == PcPart.PSU && !it.inTray && Case.PSU_BAY in it.pins.values
        }

    private fun running(scene: Scene): Boolean =
        scene.externalPowerConnected &&
            scene.parts.any { it.type == PcPart.POWER && it.flag(PcKey.ON) }
}
