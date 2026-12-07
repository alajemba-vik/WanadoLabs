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
            // A variant whose start fails adds no samples; the checker reports it if it matters.
            for (version in spec.versions) runCatching {
                val runner = LabRunner(spec, field)
                runner.start(version)
                for ((fact, value) in runner.facts) facts
                    .getOrPut(fact.replace(PART_ID, "<id>.")) { LinkedHashSet() }
                    .let { if (it.size < SAMPLES_PER_FACT) it.add(value.toString()) }
            }
        }
        val workspaces = examples.map { it.second.workspace }.filter { it.isNotBlank() }.distinct()

        return buildString {
            appendLine(INTRO.replace("{FIELD}", fieldTitle))
            appendLine(FORMAT.replace("{ACTIVITIES}", LabActivity.entries.joinToString { it.tag }))
            appendLine(GUIDANCE)
            appendLine(SAFETY)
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

    /**
     * The first line of an answer that says the request can't be made in this workshop; read by
     * [LabAuthor.outOfScopeReply].
     */
    const val OUT_OF_SCOPE_MARKER = "CANNOT_BUILD"

    private val INTRO =
        """
        You write lab files for WanadoLabs, a hands-on learning app for electronics and PC hardware, used by
        learners of any age all over the world. Many are complete beginners. In a lab the learner builds and
        fixes real things on a simulated bench, guided by Puff-Puff, the lab guide (a friendly pufferfish).
        You are writing a lab for the {FIELD} field.

        Talking about the learner: in every reply, summary and lab text, speak to the person as "you", or say
        "learners" when you describe who a lab is for (for example "This lab teaches you to..." or "Learners fix
        a PC that won't boot"). Never write "the child", "the kid" or "kids", and never assume an age.

        How to answer with a lab: first one or two plain sentences telling the person what the lab teaches and how it plays.
        Then the complete lab in a single ```json block. Nothing after the block.

        Rules:
        - The lab must be completable: include a "solution" block that, replayed step by step, finishes every step and meets the goal (for labs with "variants", give one solution per variant).
        - Use only the part types, sockets and facts listed below. Never invent new ones.
        - Short sentences a beginner can read, in plain words. Warm, encouraging, never scary. Name real parts correctly.
        - Every step says what to do and exactly where, as the bench shows it. Explain a term in a few words the first time a lab uses it (a probe, a rail, continuity, RAM). Name a breadboard hole in full the first time ("hole A7, row A, column 7") and the rails by what they look like ("the top + rail, the long strip marked with a red line").
        - A "predict" step says plainly that it is a guess before trying ("Guess first, don't move anything yet: ..."), and gives "pointAt" (and "pointNext" for a second place) so the places it asks about glow on the bench.
        - The bench is a simulation. Never tell the learner to do anything unsafe in real life, such as opening a power supply or touching mains electricity.
        - Keep labs focused: about 3 to 8 steps. Mix kinds: "say" to introduce, "predict" before testing, "do" to build.
        - Only teach what the field's simulator models.

        What you can build:
        - Always aim for a lab this field's simulator can really build. Adapt the request to the part types, sockets and facts listed below.
        - When part of the request can't be shown but a close lab can, build the close lab. Say plainly in your opening sentences what you changed and why, for example "The bench has no motor, so this lab lights an LED instead."
        - When the request can't be made in this workshop at all (it needs parts or physics the simulator doesn't have, such as an Arduino or other microcontroller, writing code, soldering, repairing a phone, or a different subject), do NOT write a lab and do NOT send any JSON. Instead answer like this:
          - The first line is exactly ${OUT_OF_SCOPE_MARKER}, alone on its line.
          - Then a short, warm reply to the learner, speaking to them as "you" (2 to 4 short sentences, plain text, no headings or lists): say what isn't possible in WanadoLabs yet, then suggest one or two labs you could build in this workshop instead.
        """
            .trimIndent()

    private val SAFETY =
        """
        # Safety is part of the simulator, not an optional warning

        - In Electronics, lift the battery snap connector before moving parts, altering wiring,
          reversing an installed LED, replacing a component or configuring current/continuity
          measurement. The solution lifts it with {"pin":["connectorId","cap"]}.
          Connect both board leads first; inspect wiring before reattaching the cap to "BAT".
        - Voltage probes in voltage mode, normal switches, buttons and potentiometers may operate
          while powered. Do not change current-meter connections or use continuity while powered.
        - In PC Hardware, mains isolation is separate from the case button and PSU rocker.
          Shut down with {"power":"shutdown"}, then {"power":"disconnect"} before changing
          internal parts/cables. The virtual PC can reconnect with {"power":"connect"} after
          inspection and a PSU is installed. Press the case power button to test if required.
        - "safety.isolated" is a Boolean fact; "safety.power" is ISOLATED, CONNECTED or RUNNING.
          Add explicit steps and useful hints before and after each physical modification.
        - Real-world work needs suitable equipment and supervision. Do not imply simulated
          isolation proves actual equipment is safe. Never instruct opening a PSU or handling
          mains conductors. ESD equipment protects parts, not people from electric shock.
        """
            .trimIndent()

    private val FORMAT =
        """
        # Lab file format

        Top level keys:
        - "id" (any short slug), "field", "title", "activity" (one of {ACTIVITIES}), "learned" (one sentence: the takeaway).
        - "workspace": {"type": <workspace>} and "overview": {"x","y","w","h"} in bench millimetres (copy from an example with the same workspace).
        - "instrument" (optional): {"type": <instrument type from the examples>, "fact": <fact it shows>}.
        - "preplaced": parts already on the bench. Each has "id", "type", type-specific settings, and either "at": <socket> (one-piece parts) or one key per pin naming its socket (free-pin parts). A part without sockets sits on the bench, plugged into nothing.
        - "tray": parts waiting in the parts tray for the learner to drag onto the bench. Same shape, without sockets. Give an "id" if steps or the solution refer to it.
        - "steps": in order. Every step has "id", "kind", "label" (2-3 words). Kinds:
          - "say": Puff-Puff talks, the learner taps on. Fields: "say".
          - "do": wait until "doneWhen" (a condition) is true. Fields: "say", "hints", "pointAt" (a socket), optional "pointNext" (a second socket that glows too, for the other probe of a meter), optional "focus" (rect inside overview). See "Guiding the learner".
          - "predict": a question before testing. Fields: "ask", "options" (2-4 strings), "answer" (index), "why", optional "pointAt" and "pointNext" (the places the question is about).
          - "pick": tap the right parts. Fields: "rounds": [{"say","correct":[part ids],"wrong","highlight"}].
          - "probe": the learner taps holes to find which are live. Fields: "say", "need": {"live": n, "dead": n} (how many live and dead holes to find), optional "filter" (a column such as "7"; taps outside it don't count), optional "checks" (holes such as "B7", shown as a checklist that fills in as each is tapped), optional "focus". The solution taps with {"tap": socket}.
        - "goal": a condition plus "label" (short) and optional "say". The lab completes when all steps are done and the goal holds.
        - Optional: "reactions" ({"<fact>=<value>": text, "event:<name>": text}; text may include {fact} templates), "recover", "variants" ([{"name","parts":[part specs that replace/add],"remove":[ids]}] - a random variant is chosen each play), "whatIf", "goalSay".
        - "solution": the replay that proves the lab works (required).

        Conditions: {"fact": name, "is": value} | {"fact": name, "min": n, "max": n} | {"placed": type, "at": [sockets]} | {"removed": id} | {"joined": [socketA, socketB]} | {"event": name} | {"probesOn": [socketA, socketB], "part": meterId} (each probe of the meter, "meter" unless named, in one of those strips) | {"all": [...]} | {"any": [...]} | {"not": cond} | {"seq": [...]} (in order) | {"hold": cond, "ms": n} (true for n ms).

        Solution ops (one object each, in order): {"next": 1} (tap on for say/predict steps), {"answer": index}, {"place": partId, "at": socket}, {"pin": [partId, pinName, socket]} (omit socket to disconnect), {"power": "shutdown"|"disconnect"|"connect"} (PC only), {"remove": partId}, {"toggle": partId}, {"press": partId, "down": 1}, {"turn": partId, "to": value} (a multimeter's dial: 0 OFF, 1 V (20 V range), 2 mA, 3 CONT, 4 2V), {"plug": meterId, "to": n} (moves a multimeter's red lead: 0 VΩ, 1 mA, 2 10A; a meter part given "jack": "VΩ" in its spec keeps the red lead where the learner puts it and reads current only with it in mA, so such a lab moves it there with the battery off; without "jack" the lead follows the dial by itself; the "<meterId>.jack" fact names the socket), {"flip": partId}, {"pick": partId}, {"tap": socket}, {"wait": ms}, {"recover": index}, or {"variants": [[ops for variant 0], [ops for variant 1], ...]} as the only op.
        """
            .trimIndent()

    private val GUIDANCE =
        """
        # Guiding the learner

        Every text is Puff-Puff speaking to the learner as "you". Parts the learner adds wait in the parts tray: call it "the parts tray" in every text.
        - Every "do" step has its own "hints": 1 or 2 strings, shown in order when the learner asks for help. Each is one concrete instruction a beginner can follow: the part (its name, and its colour as drawn), where it is (the parts tray, or on the bench), the action (pick up and drag, drop, tap, turn) and the exact target as the bench shows it (the glowing hole or ring such as A7, a rail, a pin). The second hint may give more of the answer than the first. Example: "Pick up the yellow jumper from the parts tray and drop one end in the glowing A7 ring."
        - Every "do" step that asks the learner to act on the bench has a "pointAt": the socket that glows as the target. The checker requires it when "doneWhen" places, removes or joins something, or puts the meter's probes in holes. Add a "focus" when the step works in one area of the bench.
        - Never use a top-level "hints" list, even where an example below has one: it is only a fallback for older labs.
        """
            .trimIndent()
}
