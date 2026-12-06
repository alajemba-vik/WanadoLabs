package com.wanadolabs.ui.screens.lab.components

import com.wanadolabs.core.lab.Instrument
import com.wanadolabs.core.sim.numberFact
import com.wanadolabs.fields.electronics.ElectronicsFacts
import com.wanadolabs.fields.electronics.MeterMode
import com.wanadolabs.fields.electronics.Pin
import com.wanadolabs.fields.electronics.sim.CircuitSolver
import com.wanadolabs.fields.hardware.PcFacts
import com.wanadolabs.fields.hardware.PcStatus
import com.wanadolabs.fields.hardware.PsuStatus
import com.wanadolabs.ui.components.UiText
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
import wanadolabs.shared.generated.resources.readout_psu_tight
import wanadolabs.shared.generated.resources.readout_rgb_status
import wanadolabs.shared.generated.resources.readout_short
import wanadolabs.shared.generated.resources.readout_thermal_shutdown
import wanadolabs.shared.generated.resources.readout_total_supply

/*
 * What the lab's reading strip says, worked out from the lab's facts. No drawing here: the gauges
 * and the strip turn it into pictures and words.
 */

/** The kinds of instrument a lab can show over the bench, by the [type] its lab file names. */
internal enum class InstrumentKind(val type: String) {
    /** A multimeter part on the bench, not a strip: it draws its own reading. */
    MULTIMETER("multimeter"),
    PC_MONITOR("pcmon"),
    RGB("rgb"),
    /** The current through the lab's fact. Any type this app does not know reads as one too. */
    AMMETER("ammeter");

    companion object {
        fun of(type: String): InstrumentKind = entries.firstOrNull { it.type == type } ?: AMMETER
    }
}

internal val Instrument.kind: InstrumentKind
    get() = InstrumentKind.of(type)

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
 * What the strip shows: [value] in [unit], and a [status] line: one of the app's own lines or, for
 * a PC, the words on its screen.
 */
internal data class Readout(
    val value: String,
    val unit: String,
    val status: UiText,
    val signal: Signal,
)

/**
 * The instrument's [name]: the lab's own label, or the app's name for its kind when the lab gives
 * none. Labs say whether a reading is simulated or [estimated].
 */
internal class InstrumentTitle(val name: UiText, val estimated: Boolean)

internal fun Instrument.title(): InstrumentTitle {
    if (label.isBlank()) {
        val name =
            when (kind) {
                InstrumentKind.PC_MONITOR -> Res.string.readout_name_pcmon
                InstrumentKind.RGB -> Res.string.readout_name_rgb
                else -> Res.string.readout_name_current
            }
        return InstrumentTitle(UiText.Resource(name), estimated = false)
    }
    return InstrumentTitle(
        UiText.Plain(
            label.removePrefix("$SIMULATED ").removePrefix("$ESTIMATED ").replaceFirstChar {
                it.uppercaseChar()
            }
        ),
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
internal fun Instrument.current(facts: Map<String, Any>): Double = facts.numberFact(fact) ?: 0.0

/** The current through one channel of an RGB LED, in mA. */
internal fun Instrument.channel(facts: Map<String, Any>, channel: Channel): Double =
    facts.numberFact(ElectronicsFacts.milliamps(ElectronicsFacts.channel(fact, channel.pin))) ?: 0.0

/** True when the reading should show where the current sits among the safe bands. */
internal fun Instrument.showsCurrentRange(facts: Map<String, Any>): Boolean =
    kind != InstrumentKind.PC_MONITOR &&
        fact != ElectronicsFacts.BATTERY_MA &&
        !ElectronicsFacts.shorted(facts)

/** What the strip reads for [instrument] given the lab's [facts]. */
internal fun reading(
    instrument: Instrument,
    facts: Map<String, Any>,
    completed: Boolean,
): Readout =
    when (instrument.kind) {
        InstrumentKind.PC_MONITOR -> pcReading(instrument, facts, completed)
        // The RGB strip shows its three channels instead of one value.
        InstrumentKind.RGB -> Readout("", "", status(Res.string.readout_rgb_status), Signal.Reading)
        else -> currentReading(instrument, facts)
    }

private fun status(line: StringResource): UiText = UiText.Resource(line)

private fun pcReading(
    instrument: Instrument,
    facts: Map<String, Any>,
    completed: Boolean,
): Readout {
    val value = instrument.current(facts)
    val gauge = PcGauge.of(instrument.fact)
    val number = fixed(value * (gauge?.shownTimes ?: 1.0), 0)
    val unit = gauge?.unit.orEmpty()
    val status = facts[PcFacts.STATUS]
    val screen = (facts[PcFacts.SCREEN] as? String).orEmpty()
    // A supply close to its limit is said on the line, so a learner sees it while chasing FPS.
    val tight = status == PcStatus.BOOTS.name && facts[PcFacts.PSU_STATUS] == PsuStatus.TIGHT.name
    val signal =
        when {
            tight && !completed -> Signal.Warning
            status == PcStatus.BOOTS.name || completed -> Signal.Ready
            status == PcStatus.OFF.name || screen.isEmpty() -> Signal.Idle
            else -> Signal.Warning
        }
    val temperature = gauge == PcGauge.TEMPERATURE
    val running = facts[PcFacts.RUNNING]
    val line =
        when {
            temperature && running != true && value >= SHUTDOWN_C ->
                status(Res.string.readout_thermal_shutdown)
            temperature && running == false -> status(Res.string.readout_pc_not_running)
            screen.isBlank() -> status(Res.string.readout_pc_off)
            tight ->
                UiText.Resource(
                    Res.string.readout_psu_tight,
                    "${fixed((facts.numberFact(PcFacts.PSU_LOAD) ?: 0.0) * PERCENT, 0)}%",
                )
            else -> UiText.Plain(screen)
        }
    return Readout(number, unit, line, signal)
}

private fun currentReading(instrument: Instrument, facts: Map<String, Any>): Readout {
    val current = instrument.current(facts)
    val short = ElectronicsFacts.shorted(facts)
    val (line, signal) =
        when {
            short -> Res.string.readout_short to Signal.Warning
            instrument.fact == ElectronicsFacts.BATTERY_MA && current > CircuitSolver.TRACE_MA ->
                Res.string.readout_total_supply to Signal.Reading
            current > OVERLOAD_MA -> Res.string.readout_overload to Signal.Warning
            current > HIGH_MA -> Res.string.readout_high to Signal.Warning
            current >= IN_RANGE_MA -> Res.string.readout_in_range to Signal.Ready
            current > CircuitSolver.TRACE_MA -> Res.string.readout_low to Signal.Reading
            else -> Res.string.readout_no_current to Signal.Idle
        }
    return if (short) Readout("—", "", status(line), signal)
    else Readout(fixed(current, 1), MA, status(line), signal)
}

/*
 * The current scale: off, low, the safe 10 to 20 mA band, high, too much. The same bands Puff-Puff
 * talks about. The scale is a square root, so the low end, where most of the learning happens, gets
 * the most room.
 */

internal const val IN_RANGE_MA = 10.0
internal const val HIGH_MA = 20.0
internal const val OVERLOAD_MA = 30.0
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
internal fun dialFor(instrument: Instrument): DialScale? = PcGauge.of(instrument.fact)?.dial

/**
 * What a PC monitor watches, known by the end of its fact's name: the [unit] it is shown in (the
 * value [shownTimes] over), and its dial with the bands Puff-Puff talks about.
 */
private enum class PcGauge(
    val factSuffix: String,
    val unit: String,
    val shownTimes: Double,
    val dial: DialScale,
) {
    TEMPERATURE(
        "temp",
        "°C",
        1.0,
        DialScale(
            20.0,
            100.0,
            listOf(
                DialZone(20.0, 60.0, Band.Good),
                DialZone(60.0, 85.0, Band.Caution),
                DialZone(85.0, 100.0, Band.Danger),
            ),
        ),
    ),
    FPS(
        "fps",
        "FPS",
        1.0,
        DialScale(
            0.0,
            200.0,
            listOf(
                DialZone(0.0, 30.0, Band.Danger),
                DialZone(30.0, 60.0, Band.Caution),
                DialZone(60.0, 200.0, Band.Good),
            ),
        ),
    ),
    /** A share of the PC's capacity, shown as a percentage. */
    LOAD(
        "load",
        "%",
        100.0,
        DialScale(
            0.0,
            1.2,
            listOf(
                DialZone(0.0, .8, Band.Good),
                DialZone(.8, 1.0, Band.Caution),
                DialZone(1.0, 1.2, Band.Danger),
            ),
        ),
    );

    companion object {
        fun of(fact: String): PcGauge? = entries.firstOrNull { fact.endsWith(it.factSuffix) }
    }
}

/** The unit of every current reading, as the multimeter's dial writes it. */
internal val MA = MeterMode.MILLIAMPS.label
private const val SIMULATED = "Simulated"
private const val ESTIMATED = "Estimated"
/** A PC shuts itself down at this temperature. */
private const val SHUTDOWN_C = 95

/** A share (0 to 1) shown as a percentage. */
private const val PERCENT = 100.0
