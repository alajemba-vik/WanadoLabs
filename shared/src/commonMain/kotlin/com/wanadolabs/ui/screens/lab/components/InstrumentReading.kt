package com.wanadolabs.ui.screens.lab.components

import com.wanadolabs.core.lab.Instrument
import com.wanadolabs.fields.electronics.ElectronicsFacts
import com.wanadolabs.fields.electronics.MeterMode
import com.wanadolabs.fields.electronics.Pin
import com.wanadolabs.fields.hardware.PcFacts
import com.wanadolabs.fields.hardware.PcStatus
import com.wanadolabs.utils.fixed
import kotlin.math.sqrt
import org.jetbrains.compose.resources.StringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.readout_channel_blue
import wanadolabs.shared.generated.resources.readout_channel_green
import wanadolabs.shared.generated.resources.readout_channel_red
import wanadolabs.shared.generated.resources.readout_high
import wanadolabs.shared.generated.resources.readout_in_range
import wanadolabs.shared.generated.resources.readout_low
import wanadolabs.shared.generated.resources.readout_name_current
import wanadolabs.shared.generated.resources.readout_name_pcmon
import wanadolabs.shared.generated.resources.readout_name_rgb
import wanadolabs.shared.generated.resources.readout_no_current
import wanadolabs.shared.generated.resources.readout_overload
import wanadolabs.shared.generated.resources.readout_pc_not_running
import wanadolabs.shared.generated.resources.readout_pc_off
import wanadolabs.shared.generated.resources.readout_rgb_status
import wanadolabs.shared.generated.resources.readout_short
import wanadolabs.shared.generated.resources.readout_thermal_shutdown
import wanadolabs.shared.generated.resources.readout_total_supply

/*
 * What the lab's reading strip says, worked out from the lab's facts. No drawing here: the gauges
 * and the strip turn it into pictures and words.
 */

/** The kinds of instrument a lab can show over the bench. */
internal object InstrumentType {
    /** A multimeter part on the bench, not a strip: it draws its own reading. */
    const val MULTIMETER = "multimeter"
    const val PC_MONITOR = "pcmon"
    const val RGB = "rgb"
}

/** How the reading feels: nothing yet, a value, the goal reached, or something wrong. */
internal enum class Signal {
    Idle,
    Reading,
    Ready,
    Warning,
}

/** One band of a gauge: fine, getting close, too far. */
internal enum class Band {
    Good,
    Caution,
    Danger,
}

/**
 * What the strip shows: [value] in [unit], and a [status] line. The status is one of the app's own
 * lines, or, for a PC, the words on its [screen] when [status] is null.
 */
internal data class Readout(
    val value: String,
    val unit: String,
    val status: StringResource?,
    val signal: Signal,
    val screen: String = "",
)

/**
 * The instrument's name: the lab's own [label], or a [default] name when the lab gives none. Labs
 * say whether a reading is simulated or [estimated].
 */
internal class InstrumentTitle(
    val label: String,
    val default: StringResource?,
    val estimated: Boolean,
)

internal fun Instrument.title(): InstrumentTitle {
    if (label.isBlank())
        return InstrumentTitle(
            "",
            when (type) {
                InstrumentType.PC_MONITOR -> Res.string.readout_name_pcmon
                InstrumentType.RGB -> Res.string.readout_name_rgb
                else -> Res.string.readout_name_current
            },
            estimated = false,
        )
    return InstrumentTitle(
        label.removePrefix("$SIMULATED ").removePrefix("$ESTIMATED "),
        null,
        estimated = label.substringBefore(' ') == ESTIMATED,
    )
}

/** The three channels of an RGB LED's reading, each named by its anode [pin]. */
internal enum class Channel(val pin: String, val label: StringResource) {
    Red(Pin.RED, Res.string.readout_channel_red),
    Green(Pin.GREEN, Res.string.readout_channel_green),
    Blue(Pin.BLUE, Res.string.readout_channel_blue),
}

/** The value the instrument watches, from the lab's facts. */
internal fun Instrument.current(facts: Map<String, Any>): Double =
    (facts[fact] as? Number)?.toDouble() ?: 0.0

/** The current through one channel of an RGB LED, in mA. */
internal fun Instrument.channel(facts: Map<String, Any>, channel: Channel): Double =
    (facts[ElectronicsFacts.milliamps(ElectronicsFacts.channel(fact, channel.pin))] as? Number)
        ?.toDouble() ?: 0.0

/** True when the reading should show where the current sits among the safe bands. */
internal fun Instrument.showsCurrentRange(facts: Map<String, Any>): Boolean =
    type != InstrumentType.PC_MONITOR &&
        fact != ElectronicsFacts.BATTERY_MA &&
        !ElectronicsFacts.shorted(facts)

/** What the strip reads for [instrument] given the lab's [facts]. */
internal fun reading(
    instrument: Instrument,
    facts: Map<String, Any>,
    completed: Boolean,
): Readout =
    when (instrument.type) {
        InstrumentType.PC_MONITOR -> pcReading(instrument, facts, completed)
        // The RGB strip shows its three channels instead of one value.
        InstrumentType.RGB -> Readout("", "", Res.string.readout_rgb_status, Signal.Reading)
        else -> currentReading(instrument, facts)
    }

private fun pcReading(
    instrument: Instrument,
    facts: Map<String, Any>,
    completed: Boolean,
): Readout {
    val value = instrument.current(facts)
    val (number, unit) =
        when {
            instrument.fact.endsWith(TEMP) -> fixed(value, 0) to "°C"
            instrument.fact.endsWith(FPS) -> fixed(value, 0) to "FPS"
            instrument.fact.endsWith(LOAD) -> fixed(value * 100, 0) to "%"
            else -> fixed(value, 0) to ""
        }
    val status = facts[PcFacts.STATUS]
    val screen = (facts[PcFacts.SCREEN] as? String).orEmpty()
    val signal =
        when {
            status == PcStatus.BOOTS.name || completed -> Signal.Ready
            status == PcStatus.OFF.name || screen.isEmpty() -> Signal.Idle
            else -> Signal.Warning
        }
    val temperature = instrument.fact.endsWith(TEMP)
    val running = facts[PcFacts.RUNNING]
    return when {
        temperature && running != true && value >= SHUTDOWN_C ->
            Readout(number, unit, Res.string.readout_thermal_shutdown, signal)
        temperature && running == false ->
            Readout(number, unit, Res.string.readout_pc_not_running, signal)
        screen.isBlank() -> Readout(number, unit, Res.string.readout_pc_off, signal)
        else -> Readout(number, unit, null, signal, screen)
    }
}

private fun currentReading(instrument: Instrument, facts: Map<String, Any>): Readout {
    val current = instrument.current(facts)
    val short = ElectronicsFacts.shorted(facts)
    val (status, signal) =
        when {
            short -> Res.string.readout_short to Signal.Warning
            instrument.fact == ElectronicsFacts.BATTERY_MA && current > TRACE_MA ->
                Res.string.readout_total_supply to Signal.Reading
            current > OVERLOAD_MA -> Res.string.readout_overload to Signal.Warning
            current > HIGH_MA -> Res.string.readout_high to Signal.Warning
            current >= IN_RANGE_MA -> Res.string.readout_in_range to Signal.Ready
            current > TRACE_MA -> Res.string.readout_low to Signal.Reading
            else -> Res.string.readout_no_current to Signal.Idle
        }
    return if (short) Readout("—", "", status, signal)
    else Readout(fixed(current, 1), MA, status, signal)
}

/*
 * The current scale: off, low, the safe 10 to 20 mA band, high, too much. The same bands Puff-Puff
 * talks about. The scale is a square root, so the low end, where most of the learning happens, gets
 * the most room.
 */

internal const val IN_RANGE_MA = 10.0
internal const val HIGH_MA = 20.0
internal const val OVERLOAD_MA = 30.0
/** Below this a circuit is treated as carrying no current at all. */
private const val TRACE_MA = .05
/** The top of the current scale. */
private const val SCALE_MA = 80.0

/** Where [mA] sits along the current scale, from 0 to 1. */
internal fun currentPosition(mA: Double): Float = sqrt((mA / SCALE_MA).coerceIn(0.0, 1.0)).toFloat()

/** The full scale of an RGB channel's bar, in mA. */
internal const val CHANNEL_FULL_MA = 20.0

/** One coloured band on a dial, from [from] to [to] in the reading's own unit. */
internal data class DialZone(
    val from: Double,
    val to: Double,
    val band: Band,
)

/**
 * The scale of a PC reading: its range and the bands Puff-Puff talks about (cool, warm, hot; smooth
 * or choppy).
 */
internal data class DialScale(
    val min: Double,
    val max: Double,
    val zones: List<DialZone>,
) {
    /** Where [value] sits on the scale, from 0 to 1. */
    fun fraction(value: Double): Float = ((value - min) / (max - min)).coerceIn(0.0, 1.0).toFloat()
}

/** The dial for a PC reading, or null when it has none. */
internal fun dialFor(instrument: Instrument): DialScale? =
    when {
        instrument.fact.endsWith(TEMP) ->
            DialScale(
                20.0,
                100.0,
                listOf(
                    DialZone(20.0, 60.0, Band.Good),
                    DialZone(60.0, 85.0, Band.Caution),
                    DialZone(85.0, 100.0, Band.Danger),
                ),
            )
        instrument.fact.endsWith(FPS) ->
            DialScale(
                0.0,
                200.0,
                listOf(
                    DialZone(0.0, 30.0, Band.Danger),
                    DialZone(30.0, 60.0, Band.Caution),
                    DialZone(60.0, 200.0, Band.Good),
                ),
            )
        instrument.fact.endsWith(LOAD) ->
            DialScale(
                0.0,
                1.2,
                listOf(
                    DialZone(0.0, .8, Band.Good),
                    DialZone(.8, 1.0, Band.Caution),
                    DialZone(1.0, 1.2, Band.Danger),
                ),
            )
        else -> null
    }

/** The unit of every current reading, as the multimeter's dial writes it. */
internal val MA = MeterMode.MILLIAMPS.label
private const val SIMULATED = "Simulated"
private const val ESTIMATED = "Estimated"
private const val TEMP = "temp"
private const val FPS = "fps"
private const val LOAD = "load"
/** A PC shuts itself down at this temperature. */
private const val SHUTDOWN_C = 95
