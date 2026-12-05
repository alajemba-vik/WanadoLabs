package com.wanadolabs.core.lab

import com.wanadolabs.core.field.ActionKind
import com.wanadolabs.core.field.Field
import com.wanadolabs.core.json.get
import com.wanadolabs.core.json.int
import com.wanadolabs.core.json.items
import com.wanadolabs.core.json.num
import com.wanadolabs.core.json.str
import com.wanadolabs.core.json.strings
import kotlinx.serialization.json.JsonElement

/**
 * Checks a lab file before it is opened, and can replay its recorded solution to prove it is
 * completable.
 */
object LabCheck {

    fun validate(lab: LabSpec, field: Field): List<String> {
        val errors = ArrayList<String>()
        if (lab.field != field.id)
            errors.add("Lab field '${lab.field}' does not match '${field.id}'")
        val ids = HashSet<String>()
        for (spec in lab.preplaced + lab.tray + lab.variants.flatMap { it.parts }) {
            val type = spec["type"].str()
            if (field.partTypes[type] == null) {
                errors.add("Unknown part type '$type'")
                continue
            }
            val id = spec["id"].str("")
            if (id.isNotEmpty() && spec in lab.preplaced + lab.tray && !ids.add(id))
                errors.add("Duplicate part id '$id'")
        }
        if (lab.steps.map { it.id }.toSet().size != lab.steps.size) errors.add("Duplicate step ids")
        for (s in lab.steps) {
            if (s.kind !in KINDS) errors.add("Step '${s.id}' has unknown kind '${s.kind}'")
            if (s.kind == "do" && s.done == null) errors.add("Step '${s.id}' has no doneWhen")
            if (s.kind == "predict" && (s.options.size < 2 || s.answer !in s.options.indices))
                errors.add("Step '${s.id}' needs options and a valid answer")
            if (s.kind == "pick" && s.rounds.isEmpty()) errors.add("Step '${s.id}' has no rounds")
            val f = s.focus
            val o = lab.overview
            if (
                f != null &&
                    o != null &&
                    (f.x < o.x - 0.01 ||
                        f.y < o.y - 0.01 ||
                        f.x + f.w > o.x + o.w + 0.01 ||
                        f.y + f.h > o.y + o.h + 0.01)
            )
                errors.add("Step '${s.id}' focus is outside the overview")
            if (s.pointAt.isNotEmpty() && !field.socketExists(lab.workspace, s.pointAt))
                errors.add("Step '${s.id}' points at missing socket '${s.pointAt}'")
        }
        if (errors.isNotEmpty()) return errors
        try {
            for (v in listOf(-1) + lab.variants.indices) {
                if (v == -1 && lab.variants.isNotEmpty()) continue
                val r = LabRunner(lab, field)
                r.start(v)
                val seen = HashMap<String, String>()
                for (p in r.scene.parts) {
                    val shares = field.partTypes[p.type]?.sharesSockets == true
                    for ((pin, socket) in p.pins) {
                        if (socket == null) continue
                        if (!field.socketExists(lab.workspace, socket))
                            errors.add("${p.id}.$pin is in missing socket '$socket'")
                        else if (!shares)
                            seen.put(socket, p.id)?.let { other ->
                                if (other != p.id)
                                    errors.add("Socket '$socket' holds both $other and ${p.id}")
                            }
                    }
                }
                for (name in lab.factNames) if (name !in r.facts && !name.startsWith("probe."))
                    errors.add("Fact '$name' is never produced")
            }
        } catch (e: LabFormatException) {
            errors.add(e.message ?: "Bad lab file")
        }
        return errors
    }

    /**
     * Replays the lab's solution block. Returns null on success or a description of what went
     * wrong.
     */
    fun runSolution(
        lab: LabSpec,
        field: Field,
        reactions: Map<String, String> = emptyMap(),
        variant: Int = -1,
    ): String? {
        if (lab.solution.isEmpty()) return "No solution block"
        val r = LabRunner(lab, field, reactions)
        r.start(variant)
        val ops =
            if (variant >= 0 && lab.solution.firstOrNull()?.get("variants") != null)
                lab.solution.first()["variants"]!!.items[variant].items
            else lab.solution
        for ((n, op) in ops.withIndex()) {
            val ok = apply(r, op)
            if (!ok)
                return "Solution step ${n + 1} failed: $op (at lab step ${r.stepIndex}, facts ${r.facts.filterKeys { it.endsWith("status") || it.endsWith("mA") || it.startsWith("meter") }})"
        }
        if (!r.completed)
            return "Solution ran but the goal was not met (lab step ${r.stepIndex} of ${lab.steps.size}; facts ${r.facts.filterKeys { it.endsWith("status") || it.endsWith("mA") || it.startsWith("meter") || it.endsWith("brightness") }})"
        return null
    }

    private fun apply(r: LabRunner, op: JsonElement): Boolean {
        op["place"]?.let {
            return r.place(it.str(), op["at"].str())
        }
        op["pin"]?.let {
            val l = it.strings()
            return r.setPin(l[0], l[1], l.getOrNull(2))
        }
        op["remove"]?.let {
            return r.toTray(it.str())
        }
        op["toggle"]?.let {
            return r.act(it.str(), ActionKind.TOGGLE)
        }
        op["press"]?.let {
            return r.act(it.str(), ActionKind.PRESS, op["down"].num(1.0))
        }
        op["turn"]?.let {
            return r.act(it.str(), ActionKind.TURN, op["to"].num())
        }
        op["flip"]?.let {
            return r.act(it.str(), ActionKind.FLIP)
        }
        op["answer"]?.let {
            r.answer(it.int())
            return true
        }
        op["next"]?.let {
            return r.next()
        }
        op["pick"]?.let {
            return r.pick(it.str())
        }
        op["tap"]?.let {
            return r.tapSocket(it.str()) != null
        }
        op["wait"]?.let {
            var left = it.num()
            while (left > 0) {
                r.tick(50.0)
                left -= 50
            }
            return true
        }
        op["recover"]?.let {
            val o = r.recoverOptions().getOrNull(it.int()) ?: return false
            return r.recover(o)
        }
        return false
    }

    private val KINDS = setOf("do", "say", "predict", "pick", "probe")
}
