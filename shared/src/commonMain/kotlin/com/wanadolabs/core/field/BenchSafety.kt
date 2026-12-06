package com.wanadolabs.core.field

import com.wanadolabs.core.scene.Part
import com.wanadolabs.core.scene.Scene

/** Physical modifications and operating controls have different safety requirements. */
sealed interface BenchChange {
    data object Place : BenchChange

    data class Pin(val name: String, val socket: String?) : BenchChange

    data class Rest(val pins: Set<String>) : BenchChange

    data object Store : BenchChange

    data class Control(val action: ActionKind, val value: Double) : BenchChange

    data object Repair : BenchChange
}

/** The supply state is distinct from whether a circuit happens to be conducting. */
enum class SupplyState {
    ISOLATED,
    CONNECTED,
    RUNNING,
}

/** The kind of supply a workshop actually models. */
enum class SupplyKind {
    BATTERY,
    MAINS,
}

/** A snapshot for the learner and lab conditions, not a real-world safety certification. */
data class BenchPower(val kind: SupplyKind, val state: SupplyState)

/** Explicit operations on the simulated PC mains connection. */
enum class PowerCommand(val tag: String) {
    SHUT_DOWN("shutdown"),
    DISCONNECT("disconnect"),
    CONNECT("connect"),
}

/** A refused operation, worded by the UI rather than the scientific engine. */
enum class SafetyProblem {
    DISCONNECT_BATTERY,
    WIRE_BEFORE_BATTERY,
    METER_POWER_OFF,
    SHUT_DOWN_PC,
    DISCONNECT_MAINS,
    INSTALL_PSU,
    UNSUPPORTED_POWER_CONTROL,
}

/** A field owns the rules for the equipment it simulates. */
interface BenchSafety {
    /** Initialises a fresh scene after its starting parts have been laid out. */
    fun prepare(scene: Scene) {}

    /** Reports the actual simulated source state. */
    fun power(scene: Scene): BenchPower

    /** Returns a typed reason to refuse a change, or null when it is allowed. */
    fun check(
        scene: Scene,
        part: Part,
        change: BenchChange,
    ): SafetyProblem?

    /** Changes a separate external power connection when the field models one. */
    fun command(scene: Scene, command: PowerCommand): SafetyProblem? =
        SafetyProblem.UNSUPPORTED_POWER_CONTROL
}

/** Facts shared by the curriculum, validator and authoring prompt. */
object SafetyFacts {
    const val POWER = "safety.power"
    const val ISOLATED = "safety.isolated"
}
