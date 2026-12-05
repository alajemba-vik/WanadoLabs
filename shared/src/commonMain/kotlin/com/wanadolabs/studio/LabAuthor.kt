package com.wanadolabs.studio

import com.wanadolabs.core.field.Field
import com.wanadolabs.core.field.FieldRegistry
import com.wanadolabs.core.json.get
import com.wanadolabs.core.json.parseJson
import com.wanadolabs.core.json.str
import com.wanadolabs.core.json.toJson
import com.wanadolabs.core.lab.LabCheck
import com.wanadolabs.core.lab.LabRunner
import com.wanadolabs.core.lab.LabSpec
import com.wanadolabs.core.lab.parseLab
import com.wanadolabs.data.repository.ContentRepository
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** A lab the AI wrote and the checker accepted, plus the AI's one-line description of it. */
class AuthoredLab(val spec: LabSpec, val json: String, val summary: String, val attempts: Int)

/**
 * Turns a description into a working lab file: asks the AI, then runs the same checks the app's
 * tests run on the bundled labs (format, parts, sockets, facts, and a replay of the lab's own
 * solution). If anything fails, the problems go back to the AI to fix, up to [MAX_ATTEMPTS] times,
 * so a person only ever sees a lab that is known to be completable.
 */
class LabAuthor(private val content: ContentRepository, private val ai: AiClient) {
    private val prompts = HashMap<String, String>()

    /**
     * Writes a new lab when [current] is null, or changes [current] (a lab file) as [request] asks.
     * [onStatus] gets short progress lines for the screen.
     */
    suspend fun write(
        settings: AiSettings,
        fieldId: String,
        request: String,
        current: String?,
        onStatus: (String) -> Unit,
    ): AuthoredLab {
        val field = FieldRegistry.get(fieldId) ?: throw AiException("Unknown field '$fieldId'.")
        onStatus("Reading the ${fieldTitle(fieldId)} workshop…")
        val system =
            prompts.getOrPut(fieldId) { StudioPrompt.build(content, field, fieldTitle(fieldId)) }
        var message =
            if (current == null) {
                "Write a new lab for this request:\n\n$request"
            } else {
                "Here is the current lab:\n```json\n$current\n```\n\nChange it as follows, keeping everything else that still fits:\n\n$request"
            }
        var lastProblems = emptyList<String>()
        for (attempt in 1..MAX_ATTEMPTS) {
            onStatus(
                if (attempt == 1) "Writing the lab…"
                else
                    "Fixing ${lastProblems.size} problem${if (lastProblems.size == 1) "" else "s"} (try $attempt of $MAX_ATTEMPTS)…"
            )
            val answer = ai.complete(settings, system, message)
            onStatus("Testing the lab on the bench…")
            val (json, problems) = check(answer, field)
            if (problems.isEmpty() && json != null) {
                return AuthoredLab(parseLab(json), json, summaryOf(answer), attempt)
            }
            lastProblems = problems
            // Stateless repair: send the AI its own lab back with the checker's findings. Shorter
            // than a
            // growing conversation, and the cached system prompt keeps it cheap.
            message =
                "You wrote this lab:\n```json\n${json ?: answer.take(60_000)}\n```\n\n" +
                    "The lab checker found these problems:\n" +
                    problems.joinToString("\n") { "- $it" } +
                    "\n\nFix every problem and send the whole corrected lab, in the same answer format." +
                    (if (current == null) "\n\nThe original request was:\n$request"
                    else "\n\nThe change requested was:\n$request")
        }
        throw AiException(
            "The AI couldn't produce a working lab after $MAX_ATTEMPTS tries. Last problems: " +
                lastProblems.take(3).joinToString("; ")
        )
    }

    private fun fieldTitle(id: String) = content.catalog?.field(id)?.title ?: id

    companion object {
        const val MAX_ATTEMPTS = 3

        /**
         * Pulls the lab out of an answer, pins the fields the app owns (id, field, project, order)
         * and runs every check. Returns the normalised lab text (null if there was no readable
         * JSON) and the problems.
         */
        fun check(answer: String, field: Field): Pair<String?, List<String>> {
            val raw =
                extractJson(answer)
                    ?: return null to
                        listOf("The answer did not contain a lab JSON object in a ```json block.")
            val j =
                try {
                    parseJson(raw)
                } catch (e: Exception) {
                    return null to listOf("The JSON is not valid: ${e.message}")
                }
            if (j !is JsonObject) return null to listOf("The lab must be one JSON object.")
            val fixed =
                JsonObject(
                    LinkedHashMap(j).apply {
                        put(
                            "id",
                            JsonPrimitive(
                                "user/" +
                                    (j["id"].str().substringAfterLast('/').ifBlank { "draft" })
                            ),
                        )
                        put("field", JsonPrimitive(field.id))
                        put("project", JsonPrimitive("mine"))
                        put("order", JsonPrimitive(0.0))
                    }
                )
            val json = fixed.toJson(pretty = true)
            val spec =
                try {
                    parseLab(json)
                } catch (e: Exception) {
                    return json to listOf("The lab could not be read: ${e.message}")
                }
            val problems = ArrayList<String>()
            if (spec.title.isBlank()) problems.add("The lab needs a title.")
            if (spec.steps.isEmpty()) problems.add("The lab needs at least one step.")
            if (spec.goal == null) problems.add("The lab needs a goal.")
            if (spec.solution.isEmpty())
                problems.add("The lab needs a solution block that completes it.")
            if (spec.workspace.isBlank()) problems.add("The lab needs a workspace type.")
            if (problems.isNotEmpty()) return json to problems
            try {
                problems.addAll(LabCheck.validate(spec, field))
                if (problems.isEmpty()) {
                    val variants =
                        if (spec.variants.isEmpty()) listOf(-1) else spec.variants.indices.toList()
                    for (v in variants) LabCheck.runSolution(spec, field, emptyMap(), v)?.let {
                        problems.add(
                            (if (v >= 0) "Variant '${spec.variants[v].name}': " else "") + it
                        )
                    }
                }
            } catch (e: Exception) {
                problems.add("The lab crashed the checker: ${e.message ?: e::class.simpleName}")
            }
            return json to problems
        }

        /**
         * The lab is asked for in a ```json block; fall back to the outermost braces if the fence
         * is missing.
         */
        fun extractJson(text: String): String? {
            val fence =
                Regex("```(?:json)?\\s*\\n([\\s\\S]*?)\\n```")
                    .findAll(text)
                    .map { it.groupValues[1].trim() }
                    .filter { it.startsWith("{") }
                    .maxByOrNull { it.length }
            if (fence != null) return fence
            val start = text.indexOf('{')
            val end = text.lastIndexOf('}')
            return if (start >= 0 && end > start) text.substring(start, end + 1) else null
        }

        /** The sentence the AI writes before the JSON block, shown in the Studio chat. */
        fun summaryOf(answer: String): String =
            answer
                .substringBefore("```")
                .trim()
                .lines()
                .filter { it.isNotBlank() }
                .joinToString(" ")
                .take(400)
                .ifBlank { "Here is your lab." }
    }
}

/**
 * Builds the system prompt for one field from what the app itself knows, so new fields need no
 * extra writing.
 */
object StudioPrompt {
    suspend fun build(content: ContentRepository, field: Field, fieldTitle: String): String {
        val info = content.catalog?.field(field.id)
        val examples = ArrayList<Pair<String, LabSpec>>()
        for (lab in info?.labs.orEmpty().sortedBy { it.order }) {
            runCatching { content.ensure(lab.pack) }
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
            for (v in variants) runCatching {
                val r = LabRunner(spec, field)
                r.start(v)
                for ((k, value) in r.facts) facts
                    .getOrPut(k.replace(Regex("^[a-z]+[0-9]+\\."), "<id>.")) {
                        LinkedHashSet<String>()
                    }
                    .let { if (it.size < 6) it.add(value.toString()) }
            }
        }
        val workspaces = examples.map { it.second.workspace }.filter { it.isNotBlank() }.distinct()

        return buildString {
            appendLine(INTRO.replace("{FIELD}", fieldTitle))
            appendLine(FORMAT)
            appendLine("# The $fieldTitle field (id \"${field.id}\")")
            appendLine()
            appendLine("## Part types")
            appendLine(
                "Only these types exist. `pins` are the connector names used in part specs and solution ops. A part with free pins places each connector separately (\"pin\" op); other parts move as one piece (\"place\" op with \"at\" = the socket for their first pin)."
            )
            for ((id, t) in field.partTypes) {
                val text = partTexts[id]
                appendLine(
                    "- `$id`${text?.let { " (${it.name}: ${it.short})" } ?: ""}: pins ${t.pins}, ${if (t.freePins) "free pins" else "moves as one piece"}, actions ${t.actions.map { it.name.lowercase() }}${if (t.sharesSockets) ", may share sockets" else ""}"
                )
            }
            appendLine()
            for (ws in workspaces) {
                appendLine("## Sockets in workspace \"$ws\"")
                appendLine("Sockets listed on one line are permanently joined (same strip).")
                field
                    .allSockets(ws)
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
            for ((k, v) in facts.entries.sortedBy { it.key }) appendLine(
                "- $k: ${v.joinToString(", ")}"
            )
            appendLine()
            if (reactions.isNotEmpty()) {
                appendLine(
                    "## Default reactions already built in (a lab's own \"reactions\" override these)"
                )
                reactions.entries.take(60).forEach { appendLine("- ${it.key}: ${it.value}") }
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
        - "id" (any short slug), "field", "title", "activity" (one of build, choose, identify, measure, tune, predict, fix, free), "learned" (one sentence: the takeaway).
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
