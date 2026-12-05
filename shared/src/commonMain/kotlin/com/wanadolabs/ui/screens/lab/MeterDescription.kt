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
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.meter_bench
import wanadolabs.shared.generated.resources.meter_change_mode
import wanadolabs.shared.generated.resources.meter_continuity
import wanadolabs.shared.generated.resources.meter_fuse
import wanadolabs.shared.generated.resources.meter_milliamps
import wanadolabs.shared.generated.resources.meter_no_continuity
import wanadolabs.shared.generated.resources.meter_off
import wanadolabs.shared.generated.resources.meter_overload
import wanadolabs.shared.generated.resources.meter_power
import wanadolabs.shared.generated.resources.meter_volts

/**
 * What a screen reader hears for the multimeter's display: one of the app's lines, with the
 * display's [value] filled in where the line has a place for it.
 */
internal data class MeterLine(val words: StringResource, val value: String = "")

/**
 * Reads the multimeter's display aloud, as a sighted learner would read it: an error message, or
 * the value with its unit in the dial's [mode]. [continuity] is true while it beeps.
 */
internal fun meterLine(
    mode: Any?,
    value: Any?,
    continuity: Boolean,
): MeterLine {
    val shown = value?.toString().orEmpty()
    return when (shown) {
        "FUSE" -> MeterLine(Res.string.meter_fuse)
        "PWR" -> MeterLine(Res.string.meter_power)
        "OVER" -> MeterLine(Res.string.meter_overload)
        else ->
            when (mode) {
                "V" -> MeterLine(Res.string.meter_volts, shown)
                "mA" -> MeterLine(Res.string.meter_milliamps, shown)
                "CONT" ->
                    if (continuity) MeterLine(Res.string.meter_continuity, shown)
                    else MeterLine(Res.string.meter_no_continuity)
                else -> MeterLine(Res.string.meter_off)
            }
    }
}

/**
 * The facts the multimeter publishes about itself: see [METER_MODE], [METER_TEXT], [METER_BEEP].
 */
internal fun Part.meterFact(name: String) = "$id.$name"

/** The dial's mode, the words on its display, and whether it beeps for continuity. */
internal const val METER_MODE = "mode"
internal const val METER_TEXT = "text"
internal const val METER_BEEP = "beep"

/**
 * The bench's description for screen readers while a multimeter is on it: what its display reads,
 * and an action to turn its dial, since the dial cannot be tapped without seeing it.
 */
@Composable
internal fun Modifier.meterAccess(
    session: LabSession,
    meter: Part?,
    facts: Map<String, Any>,
    continuity: Boolean,
): Modifier {
    if (meter == null) return this
    val line =
        meterLine(
            facts[meter.meterFact(METER_MODE)],
            facts[meter.meterFact(METER_TEXT)],
            continuity,
        )
    val reading = stringResource(line.words, line.value)
    val description = stringResource(Res.string.meter_bench, reading)
    val changeMode = stringResource(Res.string.meter_change_mode)
    val haptics = LocalHapticFeedback.current
    return semantics {
        contentDescription = description
        customActions =
            listOf(
                CustomAccessibilityAction(changeMode) {
                    session.act(meter.id, ActionKind.TOGGLE)
                    if (session.hapticsOn)
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    true
                }
            )
    }
}
