package com.wanadolabs.studio

import com.wanadolabs.core.field.Field
import com.wanadolabs.core.json.parseJson
import com.wanadolabs.core.json.toJson
import com.wanadolabs.core.lab.LabActivity
import com.wanadolabs.core.lab.LabRunner
import com.wanadolabs.core.lab.LabSpec
import com.wanadolabs.core.lab.parseLab
import com.wanadolabs.data.model.inPathOrder
import com.wanadolabs.data.remote.networkResult
import com.wanadolabs.data.repository.ContentRepository

/**
 * Builds the system prompt for one field from what the app itself knows, so new fields need no
 * extra writing.
 */
object StudioPrompt {
    suspend fun build(content: ContentRepository, field: Field, fieldTitle: String): String {
        val info = content.catalog?.field(field.id)
        val examples = ArrayList<Pair<String, LabSpec>>()
        // An example that can't be downloaded or read is left out; the others still teach the
        // format.
        for (lab in info?.labs.orEmpty().inPathOrder()) {
            // Cancelling Lab Studio still stops the download.
            networkResult { content.ensure(lab.pack) }
            val text = content.text(lab.pack, lab.file) ?: continue
            runCatching { examples.add(text to parseLab(text)) }
        }
        val partTexts = content.partTexts(field.id)
        val reactions = content.reactions(field.id)

        // Facts: run every example (every variant) and record what the simulator reports, with a
        // sample value.
        val facts = HashMap<String, MutableSet<String>>()
        for ((_, spec) in examples) {
            val variants =
                if (spec.variants.isEmpty()) listOf(-1) else spec.variants.indices.toList()
            // A variant whose start fails adds no samples; the checker reports it if it matters.
            for (variant in variants) runCatching {
                val runner = LabRunner(spec, field)
                runner.start(variant)
                for ((fact, value) in runner.facts) facts
                    .getOrPut(fact.replace(PART_ID, "<id>.")) { LinkedHashSet() }
                    .let { if (it.size < SAMPLES_PER_FACT) it.add(value.toString()) }
            }
        }
        val workspaces = examples.map { it.second.workspace }.filter { it.isNotBlank() }.distinct()

        return buildString {
            appendLine(INTRO.replace("{FIELD}", fieldTitle))
            appendLine(FORMAT.replace("{ACTIVITIES}", LabActivity.entries.joinToString { it.tag }))
            appendLine("# The $fieldTitle field (id \"${field.id}\")")
            appendLine()
            appendLine("## Part types")
            appendLine(
                "Only these types exist. `pins` are the connector names used in part specs and solution ops. A part with free pins places each connector separately (\"pin\" op); other parts move as one piece (\"place\" op with \"at\" = the socket for their first pin)."
            )
            for ((id, type) in field.partTypes) {
                val text = partTexts[id]
                appendLine(
                    "- `$id`${text?.let { " (${it.name}: ${it.short})" } ?: ""}: pins ${type.pins}, ${if (type.freePins) "free pins" else "moves as one piece"}, actions ${type.actions.map { it.name.lowercase() }}${if (type.sharesSockets) ", may share sockets" else ""}"
                )
            }
            appendLine()
            for (workspace in workspaces) {
                appendLine("## Sockets in workspace \"$workspace\"")
                appendLine("Sockets listed on one line are permanently joined (same strip).")
                field
                    .allSockets(workspace)
                    .groupBy { field.socketGroup(it) }
                    .values
                    .forEach { appendLine(it.joinToString(" ")) }
                appendLine()
            }
            appendLine(
                "## Facts the simulator reports (with sample values seen in the example labs)"
            )
            appendLine(
                "Use only these in conditions, reactions and the instrument. `<id>` stands for a part id such as led1."
            )
            for ((fact, samples) in facts.entries.sortedBy { it.key }) appendLine(
                "- $fact: ${samples.joinToString(", ")}"
            )
            appendLine()
            if (reactions.isNotEmpty()) {
                appendLine(
                    "## Default reactions already built in (a lab's own \"reactions\" override these)"
                )
                reactions.entries.take(MAX_REACTIONS).forEach {
                    appendLine("- ${it.key}: ${it.value}")
                }
                appendLine()
            }
            appendLine("# Example labs (all working, all pass the checker; copy their patterns)")
            for ((text, spec) in examples) {
                appendLine("## ${spec.title} (${spec.activity})")
                appendLine("```json")
                appendLine(runCatching { parseJson(text).toJson() }.getOrDefault(text))
                appendLine("```")
            }
        }
    }

    /** A part id at the start of a fact name, such as `led1.` in `led1.lit`. */
    private val PART_ID = Regex("^[a-z]+[0-9]+\\.")
    private const val SAMPLES_PER_FACT = 6
    private const val MAX_REACTIONS = 60

    private val INTRO =
        """
        You write lab files for WanadoLabs, a hands-on learning app for children aged about 8 to 14. In a lab the
        child builds and fixes real things on a simulated bench, guided by Puff-Puff, a friendly pufferfish
        mascot. You are writing a lab for the {FIELD} field.

        How to answer: first one or two plain sentences telling the person what the lab teaches and how it plays.
        Then the complete lab in a single ```json block. Nothing after the block.

        Rules:
        - The lab must be completable: include a "solution" block that, replayed step by step, finishes every step and meets the goal (for labs with "variants", give one solution per variant).
        - Use only the part types, sockets and facts listed below. Never invent new ones.
        - Short sentences a child can read. Warm, encouraging, never scary. Name real parts correctly.
        - The bench is a simulation. Never tell the child to do anything unsafe in real life, such as opening a power supply or touching mains electricity.
        - Keep labs focused: about 3 to 8 steps. Mix kinds: "say" to introduce, "predict" before testing, "do" to build.
        - Only teach what the field's simulator models; if the request asks for something it cannot show, make the closest lab it can and say so in your opening sentences.
        """
            .trimIndent()

    private val FORMAT =
        """
        # Lab file format

        Top level keys:
        - "id" (any short slug), "field", "title", "activity" (one of {ACTIVITIES}), "learned" (one sentence: the takeaway).
        - "workspace": {"type": <workspace>} and "overview": {"x","y","w","h"} in bench millimetres (copy from an example with the same workspace).
        - "instrument" (optional): {"type": <instrument type from the examples>, "fact": <fact it shows>}.
        - "preplaced": parts already on the bench. Each has "id", "type", type-specific settings, and either "at": <socket> (one-piece parts) or one key per pin naming its socket (free-pin parts). A part without sockets sits in the tray area.
        - "tray": parts the child can drag in. Same shape, without sockets. Give an "id" if steps or the solution refer to it.
        - "steps": in order. Every step has "id", "kind", "label" (2-3 words). Kinds:
          - "say": Puff-Puff talks, child taps on. Fields: "say".
          - "do": wait until "doneWhen" (a condition) is true. Fields: "say", optional "focus" (rect inside overview), optional "pointAt" (a socket).
          - "predict": a question before testing. Fields: "ask", "options" (2-4 strings), "answer" (index), "why".
          - "pick": tap the right parts. Fields: "rounds": [{"say","correct":[part ids],"wrong","highlight"}].
          - "probe": tap sockets to test them (see examples if used).
        - "goal": a condition plus "label" (short) and optional "say". The lab completes when all steps are done and the goal holds.
        - Optional: "hints" (list of strings), "reactions" ({"<fact>=<value>": text, "event:<name>": text}; text may include {fact} templates), "recover", "variants" ([{"name","parts":[part specs that replace/add],"remove":[ids]}] - a random variant is chosen each play), "whatIf", "goalSay".
        - "solution": the replay that proves the lab works (required).

        Conditions: {"fact": name, "is": value} | {"fact": name, "min": n, "max": n} | {"placed": type, "at": [sockets]} | {"removed": id} | {"joined": [socketA, socketB]} | {"event": name} | {"all": [...]} | {"any": [...]} | {"not": cond} | {"seq": [...]} (in order) | {"hold": cond, "ms": n} (true for n ms).

        Solution ops (one object each, in order): {"next": 1} (tap on for say/predict steps), {"answer": index}, {"place": partId, "at": socket}, {"pin": [partId, pinName, socket]}, {"remove": partId}, {"toggle": partId}, {"press": partId, "down": 1}, {"turn": partId, "to": value}, {"flip": partId}, {"pick": partId}, {"tap": socket}, {"wait": ms}, {"recover": index}, or {"variants": [[ops for variant 0], [ops for variant 1], ...]} as the only op.
        """
            .trimIndent()
}
