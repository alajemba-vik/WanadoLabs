package com.wanadolabs

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.unit.dp
import com.russhwolf.settings.MapSettings
import com.wanadolabs.core.field.Field
import com.wanadolabs.core.field.PowerCommand
import com.wanadolabs.core.field.isInstrument
import com.wanadolabs.core.json.get
import com.wanadolabs.core.json.int
import com.wanadolabs.core.json.num
import com.wanadolabs.core.json.str
import com.wanadolabs.core.json.strings
import com.wanadolabs.core.lab.LabSpec
import com.wanadolabs.core.lab.Variant
import com.wanadolabs.core.scene.Part
import com.wanadolabs.data.local.PreferencesManager
import com.wanadolabs.data.model.LabInfo
import com.wanadolabs.data.repository.ProgressRepositoryImpl
import com.wanadolabs.fields.electronics.BenchCalibration
import com.wanadolabs.fields.electronics.ElectronicsPart
import com.wanadolabs.fields.electronics.MeterJack
import com.wanadolabs.fields.electronics.MeterMode
import com.wanadolabs.fields.electronics.PartKey
import com.wanadolabs.ui.bench.BenchPointer
import com.wanadolabs.ui.bench.DragState
import com.wanadolabs.ui.bench.FieldRenderer
import com.wanadolabs.ui.bench.Grab
import com.wanadolabs.ui.bench.PartView
import com.wanadolabs.ui.bench.TURN_SPAN
import com.wanadolabs.ui.bench.Tray
import com.wanadolabs.ui.bench.TrayDock
import com.wanadolabs.ui.bench.buildViews
import com.wanadolabs.ui.bench.hit
import com.wanadolabs.ui.bench.homes
import com.wanadolabs.ui.bench.trayDockFor
import com.wanadolabs.ui.screens.lab.LabSession
import com.wanadolabs.ui.screens.lab.setViewport
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.serialization.json.JsonElement
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin
import org.koin.dsl.module

/**
 * Plays a lab's recorded solution the way a learner with a mouse would: every part is pressed where
 * it is drawn and not covered by another, carried to its socket and let go, through the bench's own
 * pointer handling. A part that can't be taken where it shows, or that lands anywhere but where it
 * was aimed, fails the run.
 */
internal class BenchHand(
    lab: LabSpec,
    field: Field,
    renderer: FieldRenderer,
    reactions: Map<String, String>,
    version: Variant,
    /** Pixels per dp: 1 for an ordinary monitor, 2 for a laptop's retina screen. */
    private val dp: Float = 1f,
    private val screen: Size = Size(1440f, 900f),
) {
    private val prefs = PreferencesManager(MapSettings())
    val session =
        LabSession(
            LabInfo(id = "drag-test"),
            lab,
            field,
            renderer,
            reactions,
            emptyMap(),
            emptyMap(),
            ProgressRepositoryImpl(prefs, { _, _ -> }, { 1L }),
            prefs,
            startingVariant = version,
        )
    private val drag = DragState()
    private val haptics =
        object : HapticFeedback {
            override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {}
        }
    private val topBar = 56f * dp
    private val tray: Tray
        get() {
            val dock = trayDockFor((screen.width / dp).dp, (screen.height / dp).dp)
            val thickness = (if (dock == TrayDock.Bottom) TRAY_DP else SIDE_TRAY_DP) * dp
            return Tray(
                screen,
                dock,
                thickness,
                dp,
                lead = topBar,
                style = session.renderer.rackStyle,
            )
        }

    init {
        // The bench reads the learner's reduced-motion setting through Koin.
        if (GlobalContext.getOrNull() == null)
            startKoin { modules(module { single { PreferencesManager(MapSettings()) } }) }
        val work = tray.work
        session.setViewport(work.width, work.height - topBar, 16f * dp, 0f, topBar)
        settle()
    }

    /** What a press at [at] would take hold of now. */
    fun grabAt(at: Offset): Grab =
        hit(session, buildViews(session, tray, dp, drag).filter { !it.inTray }, at, dp)

    /** Drags [partId]'s [pin] to [socket] as a learner would; returns what went wrong, or null. */
    fun plugEnd(partId: String, pin: String, socket: String): String? =
        plug(part(partId), pin, socket)

    /**
     * Pulls [partId]'s [pin] out of its hole, carries it away and back, and lets go over the hole
     * it came from; returns what went wrong, or null.
     */
    fun liftAndReturn(partId: String, pin: String): String? {
        val target = part(partId)
        val socket = target.pins[pin] ?: return "${target.id}.$pin is not plugged in"
        val home = socketPx(socket)
        val start =
            takeHold(target, pin) { it is Grab.Pin && it.part === target && it.pin == pin }
                ?: return "can't take hold of ${target.id}.$pin"
        carry(press(start), start, freeSpot(), back = home)
        settle()
        return null
    }

    /** Presses at [from], drags to [to] in small mouse moves, and lets go. */
    fun dragBetween(from: Offset, to: Offset) {
        carry(press(from), from, to)
        settle()
    }

    /**
     * Takes [partId] out of its drawer and lets go at [at], wherever that is; [beforeDrag] runs
     * once the part is in the hand, as something else (the camera) might move then.
     */
    fun dropFromTray(partId: String, at: () -> Offset, beforeDrag: () -> Unit = {}) {
        val target = part(partId)
        val start = checkNotNull(trayPoint(target)) { "can't see $partId in the tray" }
        val pointer = press(start)
        session.bench.gestureHeld = true
        beforeDrag()
        val goal = at()
        for (i in 1..MOVES) {
            pointer.move(start + (goal - start) * (i.toFloat() / MOVES), tray)
            session.tick(16.milliseconds)
        }
        pointer.release(tray)
        session.bench.gestureHeld = false
        settle()
    }

    /**
     * Takes [partId] out of its drawer, carries it to [at] and, before letting go, returns how it
     * is drawn in the hand there.
     */
    fun heldFromTray(partId: String, at: Offset): PartView {
        val target = part(partId)
        val start = checkNotNull(trayPoint(target)) { "can't see $partId in the tray" }
        val pointer = press(start)
        for (i in 1..MOVES) pointer.move(start + (at - start) * (i.toFloat() / MOVES), tray)
        val held = buildViews(session, tray, dp, drag).first { it.part === target }
        pointer.release(tray)
        settle()
        return held
    }

    /** Where [socket] is drawn on screen now. */
    fun socketOnScreen(socket: String): Offset =
        session.camera.toPx(
            checkNotNull(session.field.socketPos(session.runner.scene.workspace, socket))
        )

    /** Where the bench point [mm] is on screen now, bringing its socket into view first. */
    fun onScreen(socket: String, dxMm: Double = 0.0, dyMm: Double = 0.0): Offset =
        socketPx(socket) +
            Offset((dxMm * session.camera.scale).toFloat(), (dyMm * session.camera.scale).toFloat())

    /** Takes [partId] out of the tray as a learner does, and lets it go at [at]. */
    fun dropFromTray(partId: String, at: Offset): String? {
        val target = part(partId)
        val start = trayPoint(target) ?: return "can't see ${target.id} in the tray"
        carry(press(start), start, at)
        settle()
        return null
    }

    /** Somewhere on the bench with nothing on it. */
    fun emptySpot(): Offset = freeSpot()

    /** Every part on the bench as drawn now. */
    fun views(): List<PartView> = buildViews(session, tray, dp, drag).filter { !it.inTray }

    /**
     * Plays the first [steps] of a solution (all of it by default); returns what went wrong, or
     * null when the lab is complete (or, for part of a solution, when every step went through).
     */
    fun play(solution: List<JsonElement>, steps: Int = solution.size): String? {
        for ((index, op) in solution.take(steps).withIndex()) {
            val problem =
                try {
                    apply(op)
                } catch (error: IllegalStateException) {
                    error.message
                }
            if (problem != null)
                return "Solution step ${index + 1} $op: $problem (lab step " +
                    "${session.runner.stepIndex})"
            settle()
        }
        return if (steps < solution.size || session.runner.completed) null
        else "Played every step but the lab is not complete (step ${session.runner.stepIndex})"
    }

    private fun apply(op: JsonElement): String? {
        val runner = session.runner
        op["power"]?.let { value ->
            val command = PowerCommand.entries.first { it.tag == value.str() }
            return if (session.power(command)) null else "power refused"
        }
        op["place"]?.let {
            return place(part(it.str()), op["at"].str())
        }
        op["pin"]?.let {
            val names = it.strings()
            return plug(part(names[0]), names[1], names.getOrNull(2))
        }
        op["remove"]?.let {
            return putAway(part(it.str()))
        }
        op["toggle"]?.let {
            return toggle(part(it.str()))
        }
        op["turn"]?.let {
            return turn(part(it.str()), op["to"].num())
        }
        op["plug"]?.let {
            return plugLead(part(it.str()), op["to"].num())
        }
        op["press"]?.let {
            val target = part(it.str())
            takeHold(target) { grab -> grab is Grab.Press && grab.part === target }
                ?: return "can't press ${target.id}"
            session.act(target.id, com.wanadolabs.core.field.ActionKind.PRESS, op["down"].num(1.0))
            return null
        }
        op["flip"]?.let {
            val target = part(it.str())
            if (!target.inTray) {
                session.act(target.id, com.wanadolabs.core.field.ActionKind.FLIP)
                return null
            }
            val at = trayPoint(target) ?: return "can't see ${target.id} in the tray"
            tap(at)
            return null
        }
        op["answer"]?.let {
            val step = runner.stepIndex
            session.answer(step, it.int())
            if (runner.predictionAnswered) session.continueStep(step)
            return null
        }
        op["next"]?.let {
            val step = runner.stepIndex
            session.continueStep(step)
            return if (runner.stepIndex != step) null else "Continue did nothing"
        }
        op["pick"]?.let {
            session.pick(it.str())
            return null
        }
        op["tap"]?.let {
            session.tapSocket(it.str())
            return null
        }
        op["wait"]?.let {
            var left = it.num()
            while (left > 0) {
                session.tick(50.milliseconds)
                left -= 50
            }
            return null
        }
        op["recover"]?.let {
            session.recover(it.int())
            return null
        }
        return "unknown step"
    }

    private fun part(id: String): Part = checkNotNull(session.runner.scene.part(id)) { "no $id" }

    /**
     * Where [socket] is on screen. One out of sight (behind the tray, off an edge) is brought into
     * view the way a learner would: the zoom-out button, which shows the whole bench.
     */
    private fun socketPx(socket: String): Offset {
        val mm =
            checkNotNull(session.field.socketPos(session.runner.scene.workspace, socket)) {
                "no socket $socket"
            }
        if (!inSight(session.camera.toPx(mm))) {
            session.showOverview()
            settle()
        }
        return session.camera.toPx(mm)
    }

    fun inSight(at: Offset): Boolean =
        at.x in 0f..screen.width &&
            at.y in topBar..screen.height &&
            !tray.contains(at, homes(session).size)

    private fun place(target: Part, anchor: String): String? {
        val start =
            if (target.inTray) trayPoint(target) ?: return "can't see ${target.id} in the tray"
            else
                takeHold(target) { it is Grab.Whole && it.part === target }
                    ?: return "can't take hold of ${target.id} on the bench"
        val pointer = press(start)
        val grab = drag.grab as? Grab.Whole ?: return "pressing ${target.id} took ${drag.grab}"
        carry(pointer, start, socketPx(anchor) - grab.anchorOffset)
        val expected = checkNotNull(session.runner.fit(target.id, anchor) ?: currentPins(target))
        return if (target.pins == expected) null
        else "${target.id} landed in ${target.pins}, aimed at $expected"
    }

    private fun currentPins(target: Part): Map<String, String?>? =
        target.pins.takeIf { it.values.all { socket -> socket != null } }

    /** Moves [target]'s [pin] to [socket]; every other end must stay where it was. */
    private fun plug(target: Part, pin: String, socket: String?): String? {
        val others = target.pins.filterKeys { it != pin }.filterValues { it != null }
        val problem = carryEnd(target, pin, socket)
        val moved = others.filter { (name, was) -> target.pins[name] != was }
        return problem
            ?: if (moved.isEmpty()) null
            else "moving ${target.id}.$pin also pulled out ${moved.keys} (now ${target.pins})"
    }

    private fun carryEnd(target: Part, pin: String, socket: String?): String? {
        if (target.inTray) {
            val start = trayPoint(target) ?: return "can't see ${target.id} in the tray"
            val pointer = press(start)
            val grab = drag.grab as? Grab.Pin ?: return "pressing ${target.id} took ${drag.grab}"
            // The tray hands over the first end; a different end means putting it down first.
            val goal = if (grab.pin == pin && socket != null) socketPx(socket) else freeSpot()
            carry(pointer, start, goal)
            if (grab.pin == pin && socket != null)
                return if (target.pins[pin] == socket) null
                else "${target.id}.$pin went to ${target.pins[pin]}, aimed at $socket"
            settle()
            // A cable's fixed end went into its source by itself.
            if (socket != null && target.pins[pin] == socket) return null
        }
        if (socket != null && target.pins[pin] == socket) return null
        val start =
            takeHold(target, pin) { it is Grab.Pin && it.part === target && it.pin == pin }
                ?: return "can't take hold of ${target.id}.$pin"
        carry(press(start), start, if (socket != null) socketPx(socket) else freeSpot())
        return if (target.pins[pin] == socket) null
        else "${target.id}.$pin went to ${target.pins[pin]}, aimed at $socket"
    }

    private fun putAway(target: Part): String? {
        val start =
            takeHold(target) { (it is Grab.Whole || it is Grab.Pin) && grabbed(it) === target }
                ?: return "can't take hold of ${target.id}"
        val homes = homes(session)
        val index = homes.indexOf(target)
        val slot =
            if (index >= 0) tray.slotCenter(index, homes.size, drag.trayScroll)
            else tray.rackBounds(homes.size).center
        carry(press(start), start, slot)
        return if (target.inTray) null else "${target.id} didn't go back in the tray"
    }

    private fun toggle(target: Part): String? {
        val before = target.numbers.toMap() to target.texts.toMap()
        val start =
            takeHold(target) { grab ->
                if (target.fixed || session.field.isInstrument(target))
                    grab is Grab.Fixed &&
                        grab.part === target &&
                        session.renderer.hitsFixedDial(target, lastProbe, session.camera)
                else grab is Grab.Whole && grab.part === target
            } ?: return "can't take hold of ${target.id} to switch it"
        tap(start)
        return if (before != (target.numbers.toMap() to target.texts.toMap())) null
        else "tapping ${target.id} changed nothing"
    }

    /** Taps the meter's socket [to] (0 VΩ, 1 mA, 2 10A), which moves the red lead's plug there. */
    private fun plugLead(target: Part, to: Double): String? {
        val jack = MeterJack.at(to)
        val socket =
            when (jack) {
                MeterJack.VOLTS_OHMS -> BenchCalibration.METER_SOCKET_RED
                MeterJack.MILLIAMPS -> BenchCalibration.METER_SOCKET_MA
                MeterJack.AMPS -> BenchCalibration.METER_SOCKET_10A
            }
        val at = session.camera.toPx(socket)
        if (grabAt(at).let { it !is Grab.Fixed || it.part !== target })
            return "the meter's ${jack.label} socket is covered"
        tap(at)
        settle()
        return if (MeterJack.of(target.texts[PartKey.JACK]) == jack) null
        else "tapping the ${jack.label} socket left the red lead in ${target.texts[PartKey.JACK]}"
    }

    private fun turn(target: Part, to: Double): String? {
        if (target.type == ElectronicsPart.METER) {
            // The knob itself clicks one position round per tap.
            val knob = session.camera.toPx(BenchCalibration.METER_DIAL)
            if (grabAt(knob).let { it !is Grab.Fixed || it.part !== target })
                return "the meter's knob is covered"
            repeat(MeterMode.entries.size) {
                if (MeterMode.of(target.texts[PartKey.MODE]).ordinal == to.roundToInt()) return null
                tap(knob)
                settle()
            }
            return "the dial never reached position $to"
        }
        val start =
            takeHold(target) { it is Grab.Turn && it.part === target }
                ?: return "can't take hold of ${target.id}'s dial"
        val pointer = press(start)
        val from = (drag.grab as Grab.Turn).start
        val sweep = Offset(if (to < from) -SWEEP * dp else SWEEP * dp, 0f)
        // The dial turns from where the press became a drag, as a learner watching it sees.
        val begun = start + sweep / 2f
        pointer.move(begun, tray)
        val end = begun + Offset(((to - from) * TURN_SPAN * dp).toFloat(), 0f)
        // A small turn goes past and comes back, as a hand does.
        carry(pointer, begun, end + sweep, end)
        val now = session.field.dialPosition(target)
        return if (abs(now - to) < DIAL_SLACK) null else "${target.id} turned to $now, not $to"
    }

    private fun grabbed(grab: Grab): Part? =
        when (grab) {
            is Grab.Whole -> grab.part
            is Grab.Pin -> grab.part
            is Grab.Turn -> grab.part
            is Grab.Press -> grab.part
            is Grab.Fixed -> grab.part
            else -> null
        }

    /** The last point [takeHold] tried, for checks that need it. */
    private var lastProbe = Offset.Zero

    /**
     * A point on [target] as drawn, where a press takes what [wanted] accepts: its pin if asked
     * for, otherwise as near its middle as can be found uncovered.
     */
    /**
     * Where a learner would press to take [target]: for one of its ends ([pin]), only where that
     * end is drawn; for the whole part, its drawn middle first. A part that can only be taken from
     * some odd corner of its outline would pass a looser search but not a learner.
     */
    private fun takeHold(
        target: Part,
        pin: String? = null,
        wanted: (Grab) -> Boolean,
    ): Offset? {
        val views = buildViews(session, tray, dp, drag).filter { !it.inTray }
        val view = views.firstOrNull { it.part === target } ?: return null
        val end = pin?.let { view.pins[it] }
        // An end hidden under another movable part drawn on top of it (a jumper end under an LED)
        // is taken by its wire instead; under the battery or the meter's body it must not be.
        val hidden =
            end != null &&
                hit(session, views, end, dp).let { grab ->
                    val other = grabbed(grab)
                    other != null && other !== target && !other.fixed
                }
        val candidates = if (end != null && !hidden) around(end) else pressPoints(view)
        for (at in candidates) {
            lastProbe = at
            if (tray.contains(at, homes(session).size)) continue
            if (wanted(hit(session, views, at, dp))) return at
        }
        return null
    }

    /** Points within a fingertip of [point], the point itself first. */
    private fun around(point: Offset): List<Offset> {
        val near = ArrayList<Offset>()
        for (r in listOf(0f, 3f, 6f)) for (k in 0 until 8) {
            val angle = k * Math.PI / 4
            near.add(
                point +
                    Offset(
                        (r * dp * kotlin.math.cos(angle)).toFloat(),
                        (r * dp * kotlin.math.sin(angle)).toFloat(),
                    )
            )
        }
        return near
    }

    /** Points to try on a part: its drawn middle, each end, then a grid over its outline. */
    private fun pressPoints(view: PartView): List<Offset> {
        val box = view.bounds
        val grid = ArrayList<Offset>()
        for (i in 0..GRID) for (j in 0..GRID) grid.add(
            Offset(
                box.left + box.width * i / GRID,
                box.top + box.height * j / GRID,
            )
        )
        val near = ArrayList<Offset>()
        for (pin in view.pins.values) for (r in listOf(0f, 3f, 6f)) for (k in 0 until 8) {
            val angle = k * Math.PI / 4
            near.add(
                pin +
                    Offset(
                        (r * dp * kotlin.math.cos(angle)).toFloat(),
                        (r * dp * kotlin.math.sin(angle)).toFloat(),
                    )
            )
        }
        return listOf(box.center) + near + grid.sortedBy { (it - box.center).getDistance() }
    }

    /** The middle of [target]'s drawer, scrolling the tray to it first. */
    private fun trayPoint(target: Part): Offset? {
        val homes = homes(session)
        val index = homes.indexOf(target).takeIf { it >= 0 } ?: return null
        drag.trayScroll = (index * tray.slot).coerceIn(0f, tray.maxScroll(homes.size))
        val view =
            buildViews(session, tray, dp, drag).firstOrNull { it.inTray && it.part === target }
                ?: return null
        return view.bounds.center
    }

    /** A bit of empty bench in sight, where a part can be put down and picked up again. */
    private fun freeSpot(): Offset {
        val rack = tray.rackBounds(homes(session).size)
        val step = FREE_STEP * dp
        var y = topBar + step
        while (y < screen.height - step) {
            var x = step
            while (x < screen.width - step) {
                val at = Offset(x, y)
                val clear = Rect(at.x - step, at.y - step, at.x + step, at.y + step)
                if (!clear.overlaps(rack) && grabAt(at) == Grab.Pan) return at
                x += step
            }
            y += step
        }
        error("no empty bench in sight")
    }

    private fun press(at: Offset): BenchPointer =
        BenchPointer(session, drag, dp, haptics).also { it.press(at, tray, touch = false) }

    private fun tap(at: Offset) {
        press(at).release(tray)
    }

    /** Drags from [from] to [to] in small moves, as a mouse does, and lets go. */
    private fun carry(
        pointer: BenchPointer,
        from: Offset,
        to: Offset,
        back: Offset? = null,
    ) {
        session.bench.gestureHeld = true
        for (i in 1..MOVES) {
            pointer.move(from + (to - from) * (i.toFloat() / MOVES), tray)
            session.tick(16.milliseconds)
        }
        if (back != null) pointer.move(back, tray)
        pointer.release(tray)
        session.bench.gestureHeld = false
    }

    /** Lets the camera come to rest, as the learner waits for it before the next move. */
    fun settle() {
        repeat(SETTLE_FRAMES) { session.tick(16.milliseconds) }
    }

    private companion object {
        const val TRAY_DP = 80f
        const val SIDE_TRAY_DP = 116f
        const val GRID = 8
        const val MOVES = 12
        const val SETTLE_FRAMES = 40
        const val DIAL_SLACK = 0.03
        const val SWEEP = 30f
        const val FREE_STEP = 40f
    }
}
