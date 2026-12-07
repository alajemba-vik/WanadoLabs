package com.wanadolabs.ui.screens.lab

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import com.wanadolabs.core.field.ActionKind
import com.wanadolabs.core.scene.Part
import com.wanadolabs.fields.electronics.ElectronicsFacts
import com.wanadolabs.fields.electronics.ElectronicsPart
import com.wanadolabs.fields.electronics.MeterJack
import com.wanadolabs.fields.electronics.MeterMode
import com.wanadolabs.fields.electronics.MeterText
import com.wanadolabs.fields.electronics.PartKey
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.meter_bench
import wanadolabs.shared.generated.resources.meter_change_mode
import wanadolabs.shared.generated.resources.meter_continuity
import wanadolabs.shared.generated.resources.meter_fuse
import wanadolabs.shared.generated.resources.meter_milliamps
import wanadolabs.shared.generated.resources.meter_move_lead
import wanadolabs.shared.generated.resources.meter_no_continuity
import wanadolabs.shared.generated.resources.meter_off
import wanadolabs.shared.generated.resources.meter_overload
import wanadolabs.shared.generated.resources.meter_power
import wanadolabs.shared.generated.resources.meter_volts
import wanadolabs.shared.generated.resources.meter_volts_overload

/*
 * The multimeter on the bench, for the lab screen: whether one is out, whether it beeps, and what a
 * screen reader hears for it.
 */

/** The multimeter out on the bench (not in the organiser), if there is one. */
internal fun LabSession.meterOnBench(): Part? =
    runner.scene.parts.firstOrNull { it.type == ElectronicsPart.METER && !it.inTray }

/** True while [meter] beeps: its probes have found continuity. */
internal fun Map<String, Any>.meterBeeps(meter: Part): Boolean =
    this[ElectronicsFacts.meterBeep(meter.id)] == true

/**
 * What a screen reader hears for the multimeter's display: one of the app's lines, with the
 * display's [value] filled in where the line has a place for it.
 */
internal data class MeterLine(val words: StringResource, val value: String = "")

/**
 * Reads the multimeter's display aloud, as a sighted learner would read it: an error message, or
 * the [shown] value with its unit in the dial's [mode]. [continuity] is true while it beeps.
 */
internal fun meterLine(
    mode: MeterMode,
    shown: String,
    continuity: Boolean,
): MeterLine =
    when (shown) {
        MeterText.FUSE -> MeterLine(Res.string.meter_fuse)
        MeterText.POWERED -> MeterLine(Res.string.meter_power)
        MeterText.OVER ->
            MeterLine(
                if (mode.volts) Res.string.meter_volts_overload else Res.string.meter_overload
            )
        else ->
            when (mode) {
                MeterMode.VOLTS,
                MeterMode.VOLTS_2 -> MeterLine(Res.string.meter_volts, shown)
                MeterMode.MILLIAMPS -> MeterLine(Res.string.meter_milliamps, shown)
                MeterMode.CONTINUITY ->
                    if (continuity) MeterLine(Res.string.meter_continuity, shown)
                    else MeterLine(Res.string.meter_no_continuity)
                MeterMode.OFF -> MeterLine(Res.string.meter_off)
            }
    }

/**
 * The bench's description for screen readers: the parts on it and in its rack, and while a
 * multimeter is on it, what its display reads and an action to turn its dial, since the dial cannot
 * be tapped without seeing it.
 */
@Composable
internal fun Modifier.meterAccess(
    session: LabSession,
    meter: Part?,
    facts: Map<String, Any>,
    continuity: Boolean,
): Modifier {
    val bench = benchDescription(session)
    if (meter == null) return semantics { contentDescription = bench }
    val line =
        meterLine(
            MeterMode.of(facts[ElectronicsFacts.meterMode(meter.id)] as? String),
            facts[ElectronicsFacts.meterText(meter.id)]?.toString().orEmpty(),
            continuity,
        )
    val reading = stringResource(line.words, line.value)
    val description = stringResource(Res.string.meter_bench, bench, reading)
    val changeMode = stringResource(Res.string.meter_change_mode)
    val jack = MeterJack.of(meter.texts[PartKey.JACK])
    val moveLead = stringResource(Res.string.meter_move_lead, jack.label)
    val haptics = LocalHapticFeedback.current
    fun tick() {
        if (session.hapticsOn) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
    }
    return semantics {
        contentDescription = description
        customActions =
            listOf(
                CustomAccessibilityAction(changeMode) {
                    session.act(meter.id, ActionKind.TOGGLE)
                    tick()
                    true
                },
                // The sockets cannot be tapped without seeing them either: VΩ, mA, 10A, round.
                CustomAccessibilityAction(moveLead) {
                    val next = MeterJack.entries[(jack.ordinal + 1) % MeterJack.entries.size]
                    session.act(meter.id, ActionKind.CONNECT, next.ordinal.toDouble())
                    tick()
                    true
                },
            )
    }
}
