package com.wanadolabs.fields.electronics

import com.wanadolabs.core.field.ActionKind
import com.wanadolabs.core.field.ActionKind.*
import com.wanadolabs.core.field.BenchSafety
import com.wanadolabs.core.field.Field
import com.wanadolabs.core.field.PartType
import com.wanadolabs.core.field.StatusScale
import com.wanadolabs.core.field.buildPart
import com.wanadolabs.core.json.boolean
import com.wanadolabs.core.scene.Part
import com.wanadolabs.core.scene.PointMm
import com.wanadolabs.core.scene.Scene
import com.wanadolabs.core.sim.SimResult
import com.wanadolabs.core.sim.Simulator
import com.wanadolabs.core.sim.numberFact
import com.wanadolabs.fields.electronics.ElectronicsPart as Type
import com.wanadolabs.fields.electronics.sim.Breadboard
import com.wanadolabs.fields.electronics.sim.CircuitSolver
import com.wanadolabs.fields.electronics.sim.Nets
import com.wanadolabs.fields.electronics.sim.netOf
import com.wanadolabs.utils.ohmsLabel
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.DurationUnit
import kotlinx.serialization.json.JsonElement

/** The Electronics field: breadboard circuits. Registers its parts and its solver with the core. */
object ElectronicsField : Field {
    /** The workshop's catalogue id, as lab files and Lab Studio name it. */
    const val ID = "electronics"

    override val id = ID
    override val simulator: Simulator = CircuitSolver
    override val safety: BenchSafety = ElectronicsSafety

    /**
     * A short is the worst news, then a burning or reversed LED or a bypassed resistor; a dim LED
     * is the mildest.
     */
    override val statusScale =
        StatusScale(
            bySeverity =
                listOf(
                        CircuitStatus.SHORT,
                        LedStatus.BURNING,
                        LedStatus.REVERSED,
                        ResistorStatus.BYPASSED,
                        LedStatus.OVER,
                        LedStatus.GOOD,
                        LedStatus.DIM,
                        LedStatus.FAINT,
                    )
                    .map { it.name },
            mistakes =
                setOf(
                    CircuitStatus.SHORT.name,
                    LedStatus.BURNING.name,
                    LedStatus.REVERSED.name,
                    ResistorStatus.BYPASSED.name,
                ),
            good = setOf(LedStatus.GOOD.name),
        )

    /** How long an LED survives above its maximum current before it burns out. */
    val BURN_TIME = 550.milliseconds
    /** The multimeter's mA input fuse. */
    const val FUSE_MA = 400.0

    override val partTypes: Map<String, PartType> =
        listOf(
                PartType(Type.BATTERY, emptyList(), false, setOf(SELECT)),
                PartType(
                    Type.CONNECTOR,
                    listOf(Pin.CAP, Pin.RED, Pin.BLACK),
                    true,
                    setOf(CONNECT, SELECT),
                ),
                PartType(Type.JUMPER, listOf(Pin.A, Pin.B), true, setOf(CONNECT, SELECT)),
                PartType(Type.RESISTOR, listOf(Pin.A, Pin.B), false, setOf(PLACE, SELECT)),
                PartType(
                    Type.LED,
                    listOf(Pin.ANODE, Pin.CATHODE),
                    false,
                    setOf(PLACE, FLIP, SELECT),
                ),
                PartType(Type.SWITCH, Pin.THREE_LEGS, false, setOf(PLACE, TOGGLE, SELECT)),
                PartType(
                    Type.BUTTON,
                    listOf(Pin.A1, Pin.A2, Pin.B1, Pin.B2),
                    false,
                    setOf(PLACE, PRESS, SELECT),
                ),
                PartType(Type.POT, Pin.THREE_LEGS, false, setOf(PLACE, TURN, SELECT)),
                PartType(Type.RGB, Pin.RGB, false, setOf(PLACE, SELECT)),
                PartType(
                    Type.METER,
                    listOf(Pin.RED, Pin.BLACK),
                    true,
                    setOf(PROBE, TURN, SELECT),
                    sharesSockets = true,
                    instrument = true,
                ),
            )
            .associateBy { it.id }

    override fun socketExists(workspace: String, socket: String): Boolean {
        val name = Breadboard.normalise(socket)
        return name == Breadboard.BATTERY || Breadboard.exists(name)
    }

    override fun allSockets(workspace: String): List<String> = Breadboard.all()

    override fun socketPos(workspace: String, socket: String): PointMm? = Breadboard.pos(socket)

    override fun socketGroup(socket: String): String = Breadboard.group(socket)

    /** The same column above and below the centre gap: strips "U12" and "L12". */
    override fun acrossGap(socket: String, other: String): Boolean {
        val halves = setOf(Breadboard.group(socket), Breadboard.group(other))
        return halves.size == 2 &&
            halves.map { it.drop(1) }.toSet().size == 1 &&
            halves.map { it.first() }.toSet() == setOf(UPPER_STRIP, LOWER_STRIP)
    }

    /** Only the snap connector's cap goes on the battery; everything else goes in the board. */
    override fun pinAllowed(
        part: Part,
        pin: String,
        socket: String,
    ): Boolean {
        val onBattery = Breadboard.normalise(socket) == Breadboard.BATTERY
        return if (part.type == Type.CONNECTOR && pin == Pin.CAP) onBattery else !onBattery
    }

    /**
     * Where each pin of a part dropped on [anchor] lands: along the anchor's row, one hole apart (a
     * resistor spans five). A push button straddles the centre channel from row E.
     */
    override fun pinsFor(
        part: Part,
        anchor: String,
        workspace: String,
    ): Map<String, String>? {
        val start = Breadboard.normalise(anchor)
        val startRow = Breadboard.parse(start)?.first
        fun holeAt(columns: Int): String? =
            if (columns != 0) Breadboard.shift(start, columns)
            else start.takeIf { Breadboard.exists(it) && startRow !in Breadboard.RAILS }
        fun along(pins: List<String>, step: Int = 1): Map<String, String>? {
            val out = LinkedHashMap<String, String>()
            for ((i, pin) in pins.withIndex()) out[pin] = holeAt(i * step) ?: return null
            return out
        }
        return when (part.type) {
            Type.RESISTOR -> along(listOf(Pin.A, Pin.B), RESISTOR_SPAN)
            Type.LED -> along(ledPins(part))
            Type.SWITCH,
            Type.POT -> along(Pin.THREE_LEGS)
            Type.RGB -> along(Pin.RGB)
            Type.BUTTON -> {
                val (row, col) = Breadboard.parse(start) ?: return null
                // The rows either side of the centre channel.
                val above = Breadboard.UPPER.last()
                val below = Breadboard.LOWER.first()
                val right = col + BUTTON_SPAN
                if (row != above || right > Breadboard.COLUMNS) return null
                linkedMapOf(
                    Pin.A1 to Breadboard.name(above, col),
                    Pin.A2 to Breadboard.name(below, col),
                    Pin.B1 to Breadboard.name(above, right),
                    Pin.B2 to Breadboard.name(below, right),
                )
            }
            else -> null
        }
    }

    /** An LED's pins left to right: flipping it swaps which leg is on the left. */
    fun ledPins(part: Part): List<String> =
        if (part.flag(PartKey.FLIPPED)) listOf(Pin.CATHODE, Pin.ANODE)
        else listOf(Pin.ANODE, Pin.CATHODE)

    override fun newPart(
        id: String,
        type: String,
        spec: JsonElement,
    ): Part =
        buildPart(
            id,
            type,
            spec,
            Breadboard.TYPE,
            pinValue = Breadboard::normalise,
            special = { part, key, value ->
                (key == PartKey.ON && type == Type.CONNECTOR).also { claimed ->
                    if (claimed && value.boolean == true) part.pins[Pin.CAP] = Breadboard.BATTERY
                }
            },
        ) {
            when (type) {
                Type.RESISTOR -> numbers[PartKey.OHMS] = DEFAULT_OHMS
                Type.LED -> texts[PartKey.COLOR] = LedColor.DEFAULT.label
                Type.POT -> {
                    numbers[PartKey.OHMS] = DEFAULT_POT_OHMS
                    numbers[PartKey.POSITION] = DEFAULT_POT_POSITION
                }
                Type.SWITCH -> numbers[PartKey.SWITCH_SIDE] = 0.0
                Type.BUTTON -> numbers[PartKey.PRESSED] = 0.0
                Type.METER -> texts[PartKey.MODE] = MeterMode.OFF.label
                Type.BATTERY -> fixed = true
                Type.JUMPER -> texts[PartKey.COLOR] = WireColor.DEFAULT.label
            }
        }

    override fun act(
        part: Part,
        action: ActionKind,
        value: Double,
    ): Boolean {
        when (part.type to action) {
            Type.SWITCH to TOGGLE -> part.toggle(PartKey.SWITCH_SIDE)
            Type.BUTTON to PRESS -> part.numbers[PartKey.PRESSED] = if (value != 0.0) 1.0 else 0.0
            Type.POT to TURN -> part.numbers[PartKey.POSITION] = value.coerceIn(0.0, 1.0)
            Type.LED to FLIP -> {
                part.toggle(PartKey.FLIPPED)
                val anode = part.pins[Pin.ANODE]
                part.pins[Pin.ANODE] = part.pins[Pin.CATHODE]
                part.pins[Pin.CATHODE] = anode
            }
            Type.METER to TURN -> {
                val modes = MeterMode.entries
                part.texts[PartKey.MODE] =
                    modes[value.roundToInt().coerceIn(0, modes.lastIndex)].label
            }
            Type.METER to TOGGLE -> {
                val modes = MeterMode.entries
                // An unknown mode counts as before OFF, so the next press turns the dial to OFF.
                val label = part.texts[PartKey.MODE] ?: MeterMode.OFF.label
                val next = (modes.indexOfFirst { it.label == label } + 1) % modes.size
                part.texts[PartKey.MODE] = modes[next].label
            }
            else -> return false
        }
        return true
    }

    /**
     * Runs time-based damage: an LED (or RGB channel) that stays above its maximum current for
     * [BURN_TIME] burns out, and a meter on mA blows its fuse above [FUSE_MA].
     */
    override fun tick(
        scene: Scene,
        result: SimResult,
        elapsed: Duration,
    ): List<String> {
        val events = ArrayList<String>()
        for (part in scene.parts) {
            when (part.type) {
                Type.LED -> burn(part, part.id, null, result, elapsed)?.let(events::add)
                Type.RGB ->
                    for (channel in Pin.RGB_CHANNELS) {
                        val key = ElectronicsFacts.channel(part.id, channel)
                        burn(part, key, channel, result, elapsed)?.let(events::add)
                    }
                Type.METER -> {
                    val rawMilliamps = number(result, ElectronicsFacts.meterRawMilliamps(part.id))
                    if (
                        MeterMode.of(part.texts[PartKey.MODE]) == MeterMode.MILLIAMPS &&
                            !part.flag(PartKey.DEAD_FUSE) &&
                            abs(rawMilliamps) > FUSE_MA
                    ) {
                        part.numbers[PartKey.DEAD_FUSE] = 1.0
                        events.add(ElectronicsFacts.FUSE_BLOWN)
                    }
                }
            }
        }
        return events
    }

    /**
     * Adds [elapsed] to how long the LED [factKey] has been burning, and kills it once that reaches
     * [BURN_TIME]. An RGB [channel] keeps its values under "<channel>.", a plain LED (no channel)
     * at the top level. Returns the "burned" event, if it just burned out.
     */
    private fun burn(
        part: Part,
        factKey: String,
        channel: String?,
        result: SimResult,
        elapsed: Duration,
    ): String? {
        val burnKey = PartKey.ofChannel(PartKey.BURN_MS, channel)
        val peakKey = PartKey.ofChannel(PartKey.PEAK_MA, channel)
        if (result.facts[ElectronicsFacts.status(factKey)] != LedStatus.BURNING.name) {
            if ((part.numbers[burnKey] ?: 0.0) != 0.0) part.numbers[burnKey] = 0.0
            return null
        }
        val milliamps = number(result, ElectronicsFacts.milliamps(factKey))
        val peak = max(part.numbers[peakKey] ?: 0.0, milliamps)
        part.numbers[peakKey] = peak
        part.numbers[PartKey.ofChannel(PartKey.PEAK_TIMES, channel)] = peak / CircuitSolver.RATED_MA
        // A part keeps only numbers, so the time so far is stored in milliseconds.
        val burning = (part.numbers[burnKey] ?: 0.0).milliseconds + elapsed
        part.numbers[burnKey] = burning.toDouble(DurationUnit.MILLISECONDS)
        if (burning < BURN_TIME) return null
        part.numbers[PartKey.dead(channel)] = 1.0
        part.numbers[burnKey] = 0.0
        return ElectronicsFacts.burned(factKey)
    }

    /** A numeric fact the solver reported, or 0 if it reported none. */
    private fun number(result: SimResult, key: String): Double = result.facts.numberFact(key) ?: 0.0

    /** The snap connector's cap also goes on the battery, which is not a breadboard hole. */
    override fun extraSockets(part: Part, pin: String): List<String> =
        if (part.type == Type.CONNECTOR && pin == Pin.CAP) listOf(Breadboard.BATTERY)
        else emptyList()

    /** A potentiometer's wiper. */
    override fun dialPosition(part: Part): Double =
        part.numbers[PartKey.POSITION] ?: DEFAULT_POT_POSITION

    override fun joined(
        scene: Scene,
        from: String,
        to: String,
    ): Boolean {
        val nets = Nets.build(scene)
        return nets.netOf(from) == nets.netOf(to)
    }

    /** A hole is live when it is joined to the battery's positive terminal. */
    override fun isLive(scene: Scene, socket: String): Boolean =
        joined(scene, socket, Breadboard.BATTERY_PLUS)

    override fun label(part: Part): String =
        when (part.type) {
            Type.RESISTOR -> ohmsLabel(part.numbers[PartKey.OHMS] ?: 0.0) + " resistor"
            Type.LED -> "LED"
            Type.RGB -> "RGB LED"
            Type.POT -> "potentiometer"
            Type.CONNECTOR -> "snap connector"
            Type.JUMPER -> "jumper wire"
            Type.METER -> "multimeter"
            Type.BATTERY -> "9 V battery"
            Type.BUTTON -> "push button"
            else -> part.type
        }

    /** Holes between a resistor's legs, as it is bent to fit a breadboard. */
    internal const val RESISTOR_SPAN = 5

    /** Holes between a push button's left and right legs. */
    internal const val BUTTON_SPAN = 2

    /** How [Breadboard.group] names a column's strip above and below the centre gap. */
    private const val UPPER_STRIP = 'U'
    private const val LOWER_STRIP = 'L'
}
