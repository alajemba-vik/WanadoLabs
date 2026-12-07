package com.wanadolabs.core.lab

import com.wanadolabs.core.field.ActionKind
import com.wanadolabs.core.field.Field
import com.wanadolabs.core.field.PartSpecKey
import com.wanadolabs.core.field.PowerCommand
import com.wanadolabs.core.field.STATUS_FACT_SUFFIX
import com.wanadolabs.core.json.get
import com.wanadolabs.core.json.int
import com.wanadolabs.core.json.num
import com.wanadolabs.core.json.str
import com.wanadolabs.core.json.strings
import com.wanadolabs.core.scene.RectMm
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.serialization.json.JsonElement

/**
 * Checks a lab file before it is opened, and can replay its recorded solution to prove it is
 * completable.
 */
object LabCheck {
    /** How far a step's focus may stick out of the overview, in millimetres, for rounding. */
    private const val FOCUS_SLACK = 0.01

    /** A "wait" in a solution is played in ticks this long. */
    private val WAIT_TICK = 50.milliseconds

    /** Every problem with [lab] as a sentence; empty when it is fine to open. */
    fun validate(lab: LabSpec, field: Field): List<String> {
        val errors = ArrayList<String>()
        if (lab.field != field.id)
            errors.add("Lab field '${lab.field}' does not match '${field.id}'")
        checkParts(lab, field, errors)
        if (lab.steps.map { it.id }.toSet().size != lab.steps.size) errors.add("Duplicate step ids")
        for (step in lab.steps) checkStep(step, lab, field, errors)
        if (errors.isNotEmpty()) return errors
        try {
            for (version in lab.versions) checkStart(lab, field, version, errors)
        } catch (error: LabFormatException) {
            errors.add(error.message ?: "Bad lab file")
        }
        return errors
    }

    private fun checkParts(lab: LabSpec, field: Field, errors: MutableList<String>) {
        val ids = HashSet<String>()
        val startingParts = lab.preplaced + lab.tray
        for (spec in startingParts + lab.variants.flatMap { it.parts }) {
            val type = spec[PartSpecKey.TYPE].str()
            if (field.partTypes[type] == null) {
                errors.add("Unknown part type '$type'")
                continue
            }
            val id = spec[PartSpecKey.ID].str("")
            if (id.isNotEmpty() && spec in startingParts && !ids.add(id))
                errors.add("Duplicate part id '$id'")
        }
    }

    /** How a problem names [step], so every checker's messages read alike. */
    fun nameOf(step: StepSpec): String = "Step '${step.id}'"

    private fun checkStep(step: StepSpec, lab: LabSpec, field: Field, errors: MutableList<String>) {
        val name = nameOf(step)
        if (step.kind !in StepKind.all) errors.add("$name has unknown kind '${step.kind}'")
        if (step.kind == StepKind.DO && step.done == null) errors.add("$name has no doneWhen")
        if (
            step.kind == StepKind.PREDICT &&
                (step.options.size < 2 || step.answer?.let { it in step.options.indices } != true)
        )
            errors.add("$name needs options and a valid answer")
        if (step.kind == StepKind.PICK && step.rounds.isEmpty()) errors.add("$name has no rounds")
        val focus = step.focus
        val overview = lab.overview
        if (focus != null && overview != null && !focus.within(overview))
            errors.add("$name focus is outside the overview")
        if (step.pointAt.isNotEmpty() && !field.socketExists(lab.workspace, step.pointAt))
            errors.add("$name points at missing socket '${step.pointAt}'")
        if (step.pointNext.isNotEmpty() && !field.socketExists(lab.workspace, step.pointNext))
            errors.add("$name points next at missing socket '${step.pointNext}'")
        if (step.pointNext.isNotEmpty() && step.pointAt.isEmpty())
            errors.add("$name has a \"pointNext\" but no \"pointAt\"")
    }

    private fun RectMm.within(outer: RectMm) =
        x >= outer.x - FOCUS_SLACK &&
            y >= outer.y - FOCUS_SLACK &&
            x + w <= outer.x + outer.w + FOCUS_SLACK &&
            y + h <= outer.y + outer.h + FOCUS_SLACK

    /** Starts the lab as [version]: every part must sit in a real socket, one part per socket. */
    private fun checkStart(
        lab: LabSpec,
        field: Field,
        version: Variant,
        errors: MutableList<String>,
    ) {
        val runner = LabRunner(lab, field)
        runner.start(version)
        val owners = HashMap<String, String>()
        for (part in runner.scene.parts) {
            val shares = field.partTypes[part.type]?.sharesSockets == true
            for ((pin, socket) in part.pins) {
                if (socket == null) continue
                if (!field.socketExists(lab.workspace, socket))
                    errors.add("${part.id}.$pin is in missing socket '$socket'")
                else if (!shares)
                    owners.put(socket, part.id)?.let { other ->
                        if (other != part.id)
                            errors.add("Socket '$socket' holds both $other and ${part.id}")
                    }
            }
        }
        for (name in lab.factNames) if (name !in runner.facts && !name.startsWith(PROBE_FACTS))
            errors.add("Fact '$name' is never produced")
    }

    /**
     * Replays the recorded solution of one of the lab's [versions][LabSpec.versions]. Returns null
     * on success or a description of what went wrong. [finished] sees the run once it completed.
     */
    fun runSolution(
        lab: LabSpec,
        field: Field,
        reactions: Map<String, String> = emptyMap(),
        version: Variant = lab.versions.first(),
        finished: (LabRunner) -> Unit = {},
    ): String? {
        if (version.solution.isEmpty()) return "No solution block"
        val runner = LabRunner(lab, field, reactions)
        runner.start(version)
        for ((index, op) in version.solution.withIndex()) {
            if (!apply(runner, op))
                return "Solution step ${index + 1} failed: $op " +
                    "(at lab step ${runner.stepIndex}, facts ${keyFacts(runner)})"
        }
        if (!runner.completed)
            return "Solution ran but the goal was not met " +
                "(lab step ${runner.stepIndex} of ${lab.steps.size}; " +
                "facts ${keyFacts(runner, withBrightness = true)})"
        finished(runner)
        return null
    }

    /**
     * The facts worth showing when a solution goes wrong: statuses, and the electronics readings a
     * lab author looks at first (currents, the meter and, when the goal failed, brightness).
     */
    private fun keyFacts(runner: LabRunner, withBrightness: Boolean = false) =
        runner.facts.filterKeys {
            it.endsWith(STATUS_FACT_SUFFIX) ||
                it.endsWith("mA") ||
                it.startsWith("meter") ||
                (withBrightness && it.endsWith("brightness"))
        }

    /** Plays one recorded solution step. Returns false when the lab refused it. */
    private fun apply(runner: LabRunner, op: JsonElement): Boolean {
        op["power"]?.let { value ->
            val command = PowerCommand.entries.firstOrNull { it.tag == value.str() } ?: return false
            return runner.power(command)
        }
        op["place"]?.let {
            return runner.place(it.str(), op["at"].str())
        }
        op["pin"]?.let {
            // [part, pin, socket]; no socket lifts the pin.
            val names = it.strings()
            return runner.setPin(names[0], names[1], names.getOrNull(2))
        }
        op["remove"]?.let {
            return runner.toTray(it.str())
        }
        op["toggle"]?.let {
            return runner.act(it.str(), ActionKind.TOGGLE)
        }
        op["press"]?.let {
            return runner.act(it.str(), ActionKind.PRESS, op["down"].num(1.0))
        }
        op["turn"]?.let {
            return runner.act(it.str(), ActionKind.TURN, op["to"].num())
        }
        op["flip"]?.let {
            return runner.act(it.str(), ActionKind.FLIP)
        }
        op["plug"]?.let {
            return runner.act(it.str(), ActionKind.CONNECT, op["to"].num())
        }
        op["answer"]?.let {
            runner.answer(it.int())
            return true
        }
        op["next"]?.let {
            return runner.next()
        }
        op["pick"]?.let {
            return runner.pick(it.str())
        }
        op["tap"]?.let {
            return runner.tapSocket(it.str()) != null
        }
        op["wait"]?.let {
            var left = it.num().milliseconds
            while (left > Duration.ZERO) {
                runner.tick(WAIT_TICK)
                left -= WAIT_TICK
            }
            return true
        }
        op["recover"]?.let {
            val option = runner.recoverOptions().getOrNull(it.int()) ?: return false
            return runner.recover(option)
        }
        return false
    }
}
