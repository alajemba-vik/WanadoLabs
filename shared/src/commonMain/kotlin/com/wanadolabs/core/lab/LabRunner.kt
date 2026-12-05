package com.wanadolabs.core.lab

import com.wanadolabs.core.field.ActionKind
import com.wanadolabs.core.field.Field
import com.wanadolabs.core.json.boolean
import com.wanadolabs.core.json.get
import com.wanadolabs.core.json.str
import com.wanadolabs.core.scene.Part
import com.wanadolabs.core.scene.PointMm
import com.wanadolabs.core.scene.Scene
import com.wanadolabs.core.sim.SimResult
import com.wanadolabs.utils.fixed
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlin.random.Random
import kotlinx.serialization.json.JsonElement

/**
 * Runs one lab: owns the scene, applies the learner's actions, asks the field's simulator what
 * happened, chooses what the coach says, and decides when steps and the goal are done. No UI and no
 * field-specific code.
 */
class LabRunner(
    val lab: LabSpec,
    val field: Field,
    private val defaultReactions: Map<String, String> = emptyMap(),
    /**
     * The bench UI pauses after a quiz answer; the validator keeps its efficient immediate advance.
     */
    private val deferPredictionAdvance: Boolean = false,
) {

    val scene = Scene(lab.workspace)
    var result: SimResult = SimResult(emptyMap())
        private set

    var facts: Map<String, Any> = emptyMap()
        private set

    var stepIndex = 0
        private set

    var roundIndex = 0
        private set

    var completed = false
        private set

    var mistakes = 0
        private set

    var destroyed = 0
        private set

    var hintsUsed = 0
        private set

    var predictWrong = 0
        private set

    /** A prediction stays visible with its feedback until the learner deliberately continues. */
    var predictionAnswered = false
        private set

    var variantName = ""
        private set

    /** The coach's latest reaction. [messageSeq] goes up every time it changes. */
    var message = ""
        private set

    var messageKind = ""
        private set

    var messageSeq = 0
        private set

    val pendingEvents = ArrayList<String>()

    private val initial = LinkedHashMap<String, Part>()
    private val eventsAll = LinkedHashSet<String>()
    private val stepState = LinkedHashMap<Int, Double>()
    private val hintsUsedByStep = LinkedHashMap<Int, Int>()
    private val goalState = LinkedHashMap<Int, Double>()
    private val probeLive = LinkedHashSet<String>()
    private val probeDead = LinkedHashSet<String>()
    /**
     * The option chosen for each answered prediction, by step index, so the question can be
     * reviewed later.
     */
    private val predictChoices = LinkedHashMap<Int, Int>()
    private var prevStatus: Map<String, String> = emptyMap()
    private var started = false

    val currentStep: StepSpec?
        get() = lab.steps.getOrNull(stepIndex)

    val stepsDone: Boolean
        get() = stepIndex >= lab.steps.size

    val instruction: String
        get() {
            // Every step done but the goal not met yet (a part one hole off, so the LED stays
            // dark): never go
            // quiet, or the learner is left with no idea what is missing.
            val s =
                currentStep
                    ?: return if (completed) ""
                    else
                        lab.goalSay.ifBlank {
                            "Almost there: the bench isn't showing \"${lab.goalLabel}\" yet. Check where your last part went against the step, then adjust it."
                        }
            return if (s.kind == "pick") s.rounds.getOrNull(roundIndex)?.say ?: s.say else s.say
        }

    val stars: Int
        get() =
            if (!completed) 0
            else
                1 +
                    (if (destroyed == 0) 1 else 0) +
                    (if (hintsUsed == 0 && predictWrong == 0) 1 else 0)

    fun start(
        variant: Int = if (lab.variants.isEmpty()) -1 else Random.nextInt(lab.variants.size)
    ) {
        scene.parts.clear()
        initial.clear()
        eventsAll.clear()
        stepState.clear()
        goalState.clear()
        hintsUsedByStep.clear()
        probeLive.clear()
        probeDead.clear()
        predictChoices.clear()
        pendingEvents.clear()
        stepIndex = 0
        roundIndex = 0
        completed = false
        mistakes = 0
        destroyed = 0
        hintsUsed = 0
        predictWrong = 0
        predictionAnswered = false
        message = ""
        messageKind = ""
        started = false
        var auto = 0
        fun add(spec: JsonElement, inTray: Boolean) {
            val type = spec["type"].str()
            if (field.partTypes[type] == null)
                throw LabFormatException("Unknown part type '$type' in ${lab.id}")
            val id = spec["id"].str("").ifEmpty { type + (++auto) }
            val p = field.newPart(id, type, spec)
            if (inTray) {
                p.inTray = true
                for (k in p.pins.keys.toList()) p.pins[k] = null
            } else p.inTray = false
            scene.parts.removeAll { it.id == id }
            scene.parts.add(p)
        }
        lab.preplaced.forEach { add(it, false) }
        lab.tray.forEach { add(it, true) }
        val v = lab.variants.getOrNull(variant)
        variantName = v?.name ?: ""
        if (v != null) {
            scene.parts.removeAll { it.id in v.remove }
            v.parts.forEach { add(it, it["tray"]?.boolean == true) }
        }
        for (p in scene.parts) initial[p.id] = p.copy()
        update(0.0)
        prevStatus = statusFacts()
        started = true
    }

    // ---- Learner actions -------------------------------------------------------------------

    /**
     * Where a one-piece part's connectors would land at [anchor], or null if it does not fit there.
     */
    fun fit(partId: String, anchor: String): Map<String, String>? {
        val p = scene.part(partId) ?: return null
        if (p.fixed) return null
        val pins = field.pinsFor(p, anchor, scene.workspace) ?: return null
        val taken = scene.occupancy { field.partTypes[it.type]?.sharesSockets == true }
        for (socket in pins.values) {
            if (!field.socketExists(scene.workspace, socket)) return null
            val owner = taken[socket]
            if (owner != null && !owner.startsWith("$partId.")) return null
        }
        return pins
    }

    /** Places a part that moves as one piece. Returns false if it does not fit there. */
    fun place(partId: String, anchor: String): Boolean {
        val pins = fit(partId, anchor) ?: return false
        val p = scene.part(partId)!!
        for ((pin, socket) in pins) p.pins[pin] = socket
        p.inTray = false
        p.loose.clear()
        update(0.0)
        return true
    }

    /**
     * Puts a part down on the bench, out of any socket, with each connector at the given spot
     * (millimetres). Connectors not listed stay where they are. Returns false for a part that
     * cannot be moved.
     */
    fun rest(partId: String, at: Map<String, PointMm>): Boolean {
        val p = scene.part(partId) ?: return false
        if (p.fixed) return false
        for ((pin, mm) in at) if (pin in p.pins) {
            p.pins[pin] = null
            p.loose[pin] = mm
        }
        p.inTray = false
        update(0.0)
        return true
    }

    /** Whether one free connector (a wire end, a probe) may go into [socket]. */
    fun canSetPin(partId: String, pin: String, socket: String): Boolean {
        val p = scene.part(partId) ?: return false
        val type = field.partTypes[p.type] ?: return false
        if (p.fixed || !type.freePins || pin !in p.pins) return false
        if (!field.socketExists(scene.workspace, socket) || !field.pinAllowed(p, pin, socket))
            return false
        if (!type.sharesSockets) {
            val owner = scene.occupancy { field.partTypes[it.type]?.sharesSockets == true }[socket]
            if (owner != null && owner != "$partId.$pin") return false
        }
        return true
    }

    /** Moves one free connector. Pass null to lift it. */
    fun setPin(partId: String, pin: String, socket: String?): Boolean {
        val p = scene.part(partId) ?: return false
        if (socket != null && !canSetPin(partId, pin, socket)) return false
        if (socket == null && (p.fixed || pin !in p.pins)) return false
        p.pins[pin] = socket
        if (socket != null) p.loose.remove(pin)
        p.inTray = false
        update(0.0)
        return true
    }

    fun toTray(partId: String): Boolean {
        val p = scene.part(partId) ?: return false
        if (p.fixed) return false
        for (k in p.pins.keys.toList()) p.pins[k] = null
        p.loose.clear()
        p.inTray = true
        update(0.0)
        return true
    }

    fun act(partId: String, action: ActionKind, value: Double = 1.0): Boolean {
        val p = scene.part(partId) ?: return false
        if (!field.act(p, action, value)) return false
        update(0.0)
        return true
    }

    /**
     * Submitting a listed prediction shows its explanation; the learner chooses when to continue.
     */
    fun answer(option: Int): Boolean {
        val s = currentStep ?: return false
        if (s.kind != "predict" || predictionAnswered || option !in s.options.indices) return false
        val right = option == s.answer
        predictChoices[stepIndex] = option
        if (!right) {
            predictWrong++
            mistakes++
        }
        say((if (right) "Right. " else "Not quite. ") + s.why, if (right) "good" else "bad")
        predictionAnswered = deferPredictionAdvance
        if (!deferPredictionAdvance) advance()
        update(0.0)
        return right
    }

    /** Continues past a say step. */
    fun next(): Boolean {
        if (currentStep?.kind !in listOf("say", "predict")) return false
        if (currentStep?.kind == "predict" && (!deferPredictionAdvance || !predictionAnswered))
            return false
        advance()
        update(0.0)
        return true
    }

    /**
     * Taps a candidate in a pick step. [target] is a part id or a card item such as "symbol:led".
     */
    fun pick(target: String): Boolean {
        val s = currentStep ?: return false
        if (s.kind != "pick") return false
        val round = s.rounds.getOrNull(roundIndex) ?: return false
        if (target in round.correct) {
            roundIndex++
            say(
                "Yes. " +
                    (scene.part(target)?.let { "That is the " + field.label(it) + "." } ?: ""),
                "good",
            )
            if (roundIndex >= s.rounds.size) advance()
            update(0.0)
            return true
        }
        mistakes++
        val picked = scene.part(target)?.let { field.label(it) } ?: target.substringAfter(':')
        say(
            round.wrong.ifEmpty { "That is the {picked}. Try again." }.replace("{picked}", picked),
            "bad",
        )
        return false
    }

    /**
     * Taps a socket in a probe step. Returns whether it is live, or null if the tap did not count.
     */
    fun tapSocket(socket: String): Boolean? {
        val s = currentStep ?: return null
        if (s.kind != "probe" || !field.socketExists(scene.workspace, socket)) return null
        if (s.filter.isNotEmpty() && !socket.endsWith(":" + s.filter)) {
            say("Stay in column ${s.filter} for now.", "info")
            return null
        }
        val live = field.probe(scene, socket)["live"] == true
        if (live) probeLive.add(socket) else probeDead.add(socket)
        update(0.0)
        return live
    }

    /** Returns a hint for this exact task, never a spoiler for a later task. */
    fun hint(): String {
        val hints = currentStep?.hints?.takeIf { it.isNotEmpty() } ?: lab.hints
        val usedHere = hintsUsedByStep[stepIndex] ?: 0
        hintsUsed++
        hintsUsedByStep[stepIndex] = usedHere + 1
        return hints.getOrNull(usedHere) ?: hints.lastOrNull() ?: instruction
    }

    fun hintsForCurrentStep(): List<String> =
        currentStep?.hints?.takeIf { it.isNotEmpty() } ?: lab.hints

    fun hintsUsedForCurrentStep(): Int =
        (hintsUsedByStep[stepIndex] ?: 0).coerceAtMost(hintsForCurrentStep().size)

    val testedSockets: Set<String>
        get() = probeLive + probeDead

    /** Tested sockets that turned out to be live, so a dead result is never shown as a pass. */
    val liveSockets: Set<String>
        get() = probeLive

    /**
     * The option the learner chose for the prediction at [step], or null if it has not been
     * answered.
     */
    fun predictionChoice(step: Int): Int? = predictChoices[step]

    fun recoverOptions(): List<Recover> =
        lab.recover.filter { it.after in eventsAll && isDamaged(it.replace) }

    fun recover(option: Recover): Boolean {
        val fresh = initial[option.replace] ?: return false
        val p = scene.part(option.replace) ?: return false
        p.num.clear()
        p.num.putAll(fresh.num)
        p.str.clear()
        p.str.putAll(fresh.str)
        eventsAll.remove(option.after)
        update(0.0)
        return true
    }

    fun tick(dtMs: Double) {
        if (started && !completed) update(dtMs) else if (started) refresh(dtMs)
    }

    // ---- Internals -------------------------------------------------------------------------

    private fun isDamaged(id: String): Boolean =
        scene.part(id)?.num?.keys?.any { it.startsWith("dead") } == true

    /** Whether a part began this lab in the parts tray (so it has a drawer to go back to). */
    fun startedInTray(partId: String): Boolean = initial[partId]?.inTray == true

    /**
     * A remark from Puff-Puff about something on the bench that is not part of a step (a wrong
     * drawer, a tidy bench).
     */
    fun tell(text: String, kind: String) = say(text, kind)

    private fun say(text: String, kind: String) {
        message = text.trim()
        messageKind = kind
        messageSeq++
    }

    private fun advance() {
        stepIndex++
        roundIndex = 0
        predictionAnswered = false
        stepState.clear()
    }

    private fun refresh(dtMs: Double) {
        result = field.simulator.solve(scene)
        val events = field.tick(scene, result, dtMs)
        if (events.isNotEmpty()) result = field.simulator.solve(scene)
        val f = LinkedHashMap<String, Any>(result.facts)
        for (p in scene.parts) {
            f[p.id + ".placed"] = p.placed()
            for ((k, v) in p.num) f[p.id + "." + k] = v
            for ((pin, socket) in p.pins) f[p.id + ".at." + pin] =
                if (socket == null) "" else field.socketGroup(socket)
        }
        f["probe.live"] = probeLive.size.toDouble()
        f["probe.dead"] = probeDead.size.toDouble()
        facts = f
        for (e in events) {
            eventsAll.add(e)
            pendingEvents.add(e)
            destroyed++
            mistakes++
            reactTo("event:$e", e.substringBeforeLast('.'), "bad")
        }
    }

    private fun update(dtMs: Double) {
        refresh(dtMs)
        if (started) reactToChanges()
        val ctx = { state: MutableMap<Int, Double> ->
            CondContext(facts, scene, field, eventsAll, state, dtMs)
        }
        var guard = 0
        while (!stepsDone && guard++ < 8) {
            val s = currentStep!!
            val done =
                when (s.kind) {
                    "do" -> s.done?.eval(ctx(stepState)) ?: false
                    "probe" -> probeLive.size >= s.needLive && probeDead.size >= s.needDead
                    else -> false
                }
            if (!done) break
            advance()
        }
        if (!completed && stepsDone && (lab.goal?.eval(ctx(goalState)) ?: true)) {
            completed = true
            pendingEvents.add("lab.completed")
        } else if (!completed && !stepsDone) {
            // Keep sequence and hold goals tracking while steps are still running.
            lab.goal?.let { g -> if (g is Cond.Seq || g is Cond.Hold) g.eval(ctx(goalState)) }
        }
    }

    private fun statusFacts(): Map<String, String> =
        facts
            .filter { it.key.endsWith(".status") && it.value is String }
            .mapValues { it.value as String }

    private fun reactToChanges() {
        val now = statusFacts()
        var best: Pair<String, String>? = null
        var bestRank = Int.MAX_VALUE
        for ((k, v) in now) {
            if (prevStatus[k] == v) continue
            val rank = SEVERITY.indexOf(v).let { if (it < 0) SEVERITY.size else it }
            if (findReaction("$k=$v") != null && rank < bestRank) {
                best = k to v
                bestRank = rank
            }
            if (v in MISTAKES) mistakes++
        }
        prevStatus = now
        best?.let { (k, v) ->
            reactTo(
                "$k=$v",
                k.substringBeforeLast('.'),
                if (v in MISTAKES) "bad" else if (v == "GOOD") "good" else "info",
            )
        }
    }

    private fun findReaction(key: String): String? {
        val wild =
            key.substringBefore('=').let { name ->
                val prefix = if (name.startsWith("event:")) "event:" else ""
                prefix +
                    "*." +
                    name.substringAfterLast('.') +
                    if (key.contains('=')) "=" + key.substringAfter('=') else ""
            }
        for (source in listOf(lab.reactions, defaultReactions)) {
            source[key]?.let {
                return it
            }
            source[wild]?.let {
                return it
            }
        }
        return null
    }

    private fun reactTo(key: String, owner: String, kind: String) {
        val text = findReaction(key) ?: return
        if (text.isEmpty()) return
        say(fill(text, owner.removePrefix("event:")), kind)
    }

    private fun fill(text: String, owner: String): String {
        val out = StringBuilder()
        var i = 0
        while (i < text.length) {
            val c = text[i]
            val end = if (c == '{') text.indexOf('}', i) else -1
            if (end > 0) {
                val name = text.substring(i + 1, end)
                val v = facts["$owner.$name"] ?: facts[name]
                out.append(
                    when (v) {
                        null -> "{$name}"
                        is Number -> short(v.toDouble())
                        else -> v.toString()
                    }
                )
                i = end + 1
            } else {
                out.append(c)
                i++
            }
        }
        return out.toString()
    }

    private fun short(v: Double): String =
        if (abs(v - v.roundToLong()) < 0.05) v.roundToLong().toString() else fixed(v, 1)

    companion object {
        private val SEVERITY =
            listOf("SHORT", "BURNING", "REVERSED", "OVER", "GOOD", "DIM", "FAINT")
        private val MISTAKES = setOf("SHORT", "BURNING", "REVERSED")
    }
}
