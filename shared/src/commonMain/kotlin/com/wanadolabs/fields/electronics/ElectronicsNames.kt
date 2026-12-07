package com.wanadolabs.fields.electronics

import com.wanadolabs.core.field.DAMAGE_MARK
import com.wanadolabs.core.scene.Part
import kotlin.math.roundToInt

/*
 * The names the Electronics field shares with its lab files: part types, pin names, the keys of a
 * part's values, the multimeter's modes, and the facts and events the solver reports. Each is
 * written once, here.
 */

/** The part types, as lab files name them. */
object ElectronicsPart {
    const val BATTERY = "battery"
    const val CONNECTOR = "connector"
    const val JUMPER = "jumper"
    const val RESISTOR = "resistor"
    const val LED = "led"
    const val SWITCH = "switch"
    const val BUTTON = "button"
    const val POT = "pot"
    const val RGB = "rgb"
    const val METER = "meter"
}

/** Pin names. The snap connector's and the multimeter's leads are named for their colour. */
object Pin {
    const val A = "a"
    const val B = "b"
    const val ANODE = "anode"
    const val CATHODE = "cathode"
    const val P1 = "p1"
    const val P2 = "p2"
    const val P3 = "p3"
    const val A1 = "a1"
    const val A2 = "a2"
    const val B1 = "b1"
    const val B2 = "b2"
    const val CAP = "cap"
    const val RED = "red"
    const val BLACK = "black"
    const val GREEN = "green"
    const val BLUE = "blue"

    /** An RGB LED's legs, left to right; the cathode is shared. */
    val RGB = listOf(RED, CATHODE, GREEN, BLUE)

    /** An RGB LED's colour channels, each an anode pin. */
    val RGB_CHANNELS = listOf(RED, GREEN, BLUE)

    /** A slide switch's or potentiometer's legs, left to right: [P2] is the common or wiper. */
    val THREE_LEGS = listOf(P1, P2, P3)
}

/**
 * The LED colours a lab file can ask for, by [label], with each one's forward voltage. An unknown
 * name falls back to [DEFAULT], as a lab file that names no colour does.
 */
enum class LedColor(val label: String, val forwardVolts: Double) {
    RED("red", 2.0),
    YELLOW("yellow", 2.1),
    GREEN("green", 2.1),
    BLUE("blue", 3.0),
    WHITE("white", 3.0);

    companion object {
        val DEFAULT = RED

        fun of(label: String?): LedColor = entries.firstOrNull { it.label == label } ?: DEFAULT
    }
}

/** Jumper wire insulation colours, by [label]. An unknown name falls back to [DEFAULT]. */
enum class WireColor(val label: String) {
    YELLOW("yellow"),
    GREEN("green"),
    WHITE("white"),
    BLACK("black"),
    RED("red");

    companion object {
        val DEFAULT = YELLOW

        fun of(label: String?): WireColor = entries.firstOrNull { it.label == label } ?: DEFAULT
    }
}

/** Keys of a part's values (`numbers` and `texts`) that the field, solver and renderer all read. */
object PartKey {
    const val OHMS = "ohms"
    const val COLOR = "color"
    /** A potentiometer's wiper position, 0 to 1. */
    const val POSITION = "p"
    /** A slide switch's side: 0 joins p1 and p2, 1 joins p2 and p3. */
    const val SWITCH_SIDE = "pos"
    const val PRESSED = "pressed"
    const val FLIPPED = "flip"
    const val DEAD = DAMAGE_MARK

    /**
     * "dead" for a plain LED, "dead.red" and so on for one RGB channel. The lab runner finds a
     * broken part by a value whose name starts with "dead", so the channel goes after it.
     */
    fun dead(channel: String?) = if (channel == null) DEAD else "$DEAD.$channel"

    /** How long an LED has been over its maximum current, in milliseconds. */
    const val BURN_MS = "burnMs"
    /** The highest current an overdriven LED reached, and that as a multiple of its rating. */
    const val PEAK_MA = "peakmA"
    const val PEAK_TIMES = "peakTimes"

    /** [key] for a plain LED, "red.[key]" and so on for one RGB channel. */
    fun ofChannel(key: String, channel: String?) = if (channel == null) key else "$channel.$key"

    const val MODE = "mode"
    /** The meter socket the red lead is plugged into: a [MeterJack] label; VΩ when unset. */
    const val JACK = "jack"
    /** The mA socket's fuse has blown. */
    const val DEAD_FUSE = "deadFuse"
    /** The 10A socket's own fuse has blown. */
    const val DEAD_FUSE_10A = "deadFuse10A"

    /** The blown flag of the fuse behind current socket [jack]; each socket has its own. */
    fun deadFuse(jack: MeterJack) = if (jack == MeterJack.AMPS) DEAD_FUSE_10A else DEAD_FUSE

    /** A connector spec that starts "on" is already snapped onto the battery. */
    const val ON = "on"
}

/**
 * The multimeter's working dial positions, in the order a click on the knob steps through them.
 * [label] is what lab files store, and a turn's value is the position's index here, so a new range
 * goes at the end. [VOLTS] is the 20 V range; [VOLTS_2] is the 2 V range, which reads small
 * voltages to the millivolt and shows OVER above 2 V.
 */
enum class MeterMode(val label: String) {
    OFF("OFF"),
    VOLTS("V"),
    MILLIAMPS("mA"),
    CONTINUITY("CONT"),
    VOLTS_2("2V");

    /** True on either volts range. */
    val volts: Boolean
        get() = this == VOLTS || this == VOLTS_2

    companion object {
        fun of(label: String?): MeterMode = entries.firstOrNull { it.label == label } ?: OFF

        /**
         * Where one click of the dial turns it from [label]: the next position round, back to OFF
         * after the last. An unknown label counts as before OFF, so the click turns it to OFF.
         */
        fun after(label: String?): MeterMode {
            val now = entries.firstOrNull { it.label == label } ?: return OFF
            return entries[(now.ordinal + 1) % entries.size]
        }

        /** The position a turn to [value] (a dial index, as lab files give it) lands on. */
        fun at(value: Double): MeterMode =
            entries[value.roundToInt().coerceIn(0, entries.lastIndex)]
    }
}

/**
 * The meter's sockets the red lead can be plugged into, in the order a lab's "plug" value counts
 * them; the black lead stays in COM. Volts and continuity read through VΩ. A current socket joins
 * the probes through the meter's shunt, almost a bare wire, whatever the dial says.
 */
enum class MeterJack(val label: String) {
    VOLTS_OHMS("VΩ"),
    MILLIAMPS("mA"),
    AMPS("10A");

    /** True for a current socket (mA or 10A). */
    val current: Boolean
        get() = this != VOLTS_OHMS

    companion object {
        fun of(label: String?): MeterJack = entries.firstOrNull { it.label == label } ?: VOLTS_OHMS

        /**
         * Where [meter]'s red lead is. A meter whose lab sets its "jack" (or once the learner moves
         * the lead) keeps it where it was put. One whose lab never does, as in labs made before the
         * lead could move, has it follow the dial into mA and out again, so those labs still read
         * current as they did.
         */
        fun of(meter: Part): MeterJack {
            val label = meter.texts[PartKey.JACK]
            if (label != null) return of(label)
            return if (MeterMode.of(meter.texts[PartKey.MODE]) == MeterMode.MILLIAMPS) MILLIAMPS
            else VOLTS_OHMS
        }

        /** The socket a plug to [value] (an index, as lab files give it) lands in. */
        fun at(value: Double): MeterJack =
            entries[value.roundToInt().coerceIn(0, entries.lastIndex)]
    }
}

/** What an LED (or one RGB channel) is doing, from dead to lit. */
enum class LedStatus {
    BURNED,
    BURNING,
    OVER,
    GOOD,
    DIM,
    FAINT,
    REVERSED,
    /** Something joins both legs, so the current goes round it and it stays dark. */
    BRIDGED,
    OFF,
}

/**
 * Whether a resistor is in the circuit, or bypassed: something joins both its legs, so the current
 * goes round it instead of through it.
 */
enum class ResistorStatus {
    IN_CIRCUIT,
    BYPASSED,
}

/** Whether the battery is shorted, feeding a closed circuit, or not. */
enum class CircuitStatus {
    SHORT,
    OK,
    OPEN,
}

/** The multimeter's state as a lab reads it. */
enum class MeterStatus {
    OFF,
    FUSE,
    PWR,
    NEG,
    BEEP,
    /** On mA with both probes placed, but the red lead is not in the mA socket: it reads 0. */
    LEAD,
    OK,
}

/** The multimeter's display when it shows a word rather than a number. */
object MeterText {
    const val FUSE = "FUSE"
    const val OVER = "OVER"
    const val POWERED = "PWR"
    /** "Open loop": nothing connects the probes. */
    const val OPEN = "OL"
    const val IDLE = "0.00"

    /** The words that warn rather than read: the display is tinted while one shows. */
    val WARNINGS = setOf(FUSE, OVER, POWERED)
}

/** Fact and event names. Per-part facts are keyed by the part's id (or "id.channel"). */
object ElectronicsFacts {
    const val BATTERY_MA = "battery.mA"
    const val CIRCUIT_STATUS = "circuit.status"
    /** Event: the multimeter's fuse blew. */
    const val FUSE_BLOWN = "fuse.blown"

    fun status(key: String) = "$key.status"

    fun milliamps(key: String) = "$key.mA"

    fun brightness(key: String) = "$key.brightness"

    fun watts(key: String) = "$key.watts"

    fun overheating(key: String) = "$key.overheating"

    fun ohms(key: String) = "$key.ohms"

    fun meterMode(key: String) = "$key.mode"

    /** The [MeterJack] label of the socket the meter's red lead is in. */
    fun meterJack(key: String) = "$key.jack"

    fun meterValue(key: String) = "$key.value"

    fun meterRawMilliamps(key: String) = "$key.rawmA"

    fun meterText(key: String) = "$key.text"

    fun meterBeep(key: String) = "$key.beep"

    /** Event: the LED or channel [key] burned out. */
    fun burned(key: String) = "$key.burned"

    /** Whether [facts] say the battery is shorted. */
    fun shorted(facts: Map<String, Any>) = facts[CIRCUIT_STATUS] == CircuitStatus.SHORT.name

    /** The key of one RGB LED channel. */
    fun channel(partId: String, channel: String) = "$partId.$channel"
}
