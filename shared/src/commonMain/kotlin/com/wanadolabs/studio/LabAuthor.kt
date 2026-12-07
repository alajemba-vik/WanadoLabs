package com.wanadolabs.studio

import com.wanadolabs.core.field.Field
import com.wanadolabs.core.field.FieldRegistry
import com.wanadolabs.core.json.get
import com.wanadolabs.core.json.parseJson
import com.wanadolabs.core.json.str
import com.wanadolabs.core.json.toJson
import com.wanadolabs.core.lab.LabCheck
import com.wanadolabs.core.lab.LabFileKey
import com.wanadolabs.core.lab.LabSpec
import com.wanadolabs.core.lab.StepKind
import com.wanadolabs.core.lab.dependsOnPlacement
import com.wanadolabs.core.lab.parseLab
import com.wanadolabs.data.repository.ContentRepository
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * A lab the AI wrote and the checker accepted, plus the AI's one-line description of it ([summary]
 * is blank when the AI wrote none).
 */
class AuthoredLab(val spec: LabSpec, val json: String, val summary: String, val attempts: Int)

/**
 * The AI found the request can't be made in this workshop at all, and wrote no lab. [reply] is its
 * words to the learner: what isn't possible yet and what it could build instead (blank when it
 * wrote none). Not a failure: nothing was retried.
 */
class LabOutOfScope(val reply: String) : Exception("Out of scope: $reply")

/** What [LabAuthor.write] is doing, for the screen to put into words. */
sealed interface AuthorStep {
    /** Reading the workshop's parts and example labs; [workshopTitle] is the catalog's name. */
    data class Reading(val workshopTitle: String) : AuthorStep

    data object Writing : AuthorStep

    /** Sending [problems] back to the AI, on try [attempt] of [LabAuthor.MAX_ATTEMPTS]. */
    data class Fixing(val problems: Int, val attempt: Int) : AuthorStep

    data object Testing : AuthorStep
}

/**
 * Turns a description into a working lab file: asks the AI, then runs the same checks the app's
 * tests run on the bundled labs (format, parts, sockets, facts, and a replay of the lab's own
 * solution), plus the step-by-step guidance Studio's labs must give. If anything fails, the
 * problems go back to the AI to fix, up to [MAX_ATTEMPTS] times, so a person only ever sees a lab
 * that is known to be completable.
 */
class LabAuthor(private val content: ContentRepository, private val ai: AiClient) {
    private val prompts = HashMap<String, String>()

    /**
     * Writes a new lab when [current] is null, or changes [current] (a lab file) as [request] asks.
     * [onStep] hears each step as it starts. Throws [LabOutOfScope] when the AI says the request
     * can't be made in this workshop.
     */
    suspend fun write(
        settings: AiSettings,
        fieldId: String,
        request: String,
        current: String?,
        onStep: suspend (AuthorStep) -> Unit,
    ): AuthoredLab {
        val field = requireNotNull(FieldRegistry.get(fieldId)) { "Unknown field '$fieldId'." }
        val workshopTitle = workshopTitle(fieldId)
        onStep(AuthorStep.Reading(workshopTitle))
        val system = prompts.getOrPut(fieldId) { StudioPrompt.build(content, field, workshopTitle) }
        var message =
            if (current == null) {
                "Write a new lab for this request:\n\n$request"
            } else {
                "Here is the current lab:\n```json\n$current\n```\n\nChange it as follows, keeping everything else that still fits:\n\n$request"
            }
        var lastProblems = emptyList<String>()
        for (attempt in 1..MAX_ATTEMPTS) {
            onStep(
                if (attempt == 1) AuthorStep.Writing
                else AuthorStep.Fixing(lastProblems.size, attempt)
            )
            val answer = ai.complete(settings, system, message)
            // Checked before any JSON: such an answer has no lab to test or repair.
            outOfScopeReply(answer)?.let { throw LabOutOfScope(it) }
            onStep(AuthorStep.Testing)
            val (json, problems) = check(answer, field)
            if (problems.isEmpty() && json != null) {
                return AuthoredLab(parseLab(json), json, summaryOf(answer), attempt)
            }
            lastProblems = problems
            // Stateless repair: send the AI its own lab back with the checker's findings. Shorter
            // than a growing conversation, and the cached system prompt keeps it cheap.
            message =
                "You wrote this lab:\n```json\n${json ?: answer.take(ANSWER_ECHO_LIMIT)}\n```\n\n" +
                    "The lab checker found these problems:\n" +
                    problems.joinToString("\n") { "- $it" } +
                    "\n\nFix every problem and send the whole corrected lab, in the same answer format." +
                    (if (current == null) "\n\nThe original request was:\n$request"
                    else "\n\nThe change requested was:\n$request")
        }
        throw AiException(
            AiProblem.NO_WORKING_LAB,
            detail = lastProblems.take(PROBLEMS_SHOWN).joinToString(" "),
        )
    }

    /** The workshop's name in the catalog, or its id while the catalog has none. */
    fun workshopTitle(fieldId: String): String = content.catalog?.field(fieldId)?.title ?: fieldId

    companion object {
        const val MAX_ATTEMPTS = 3

        /** Labs the AI writes get ids and a chapter of their own, apart from the catalog's. */
        private const val AUTHORED_ID_PREFIX = "user/"
        private const val AUTHORED_PROJECT = "mine"
        private const val DRAFT_SLUG = "draft"

        /** How many of the last try's problems a failed run shows. */
        private const val PROBLEMS_SHOWN = 3

        /** How much of an unreadable answer goes back to the AI to fix. */
        private const val ANSWER_ECHO_LIMIT = 60_000

        /** The longest one-line summary shown in the Studio chat. */
        private const val SUMMARY_LIMIT = 400

        /** The longest "can't build that" reply shown in the Studio chat. */
        private const val REPLY_LIMIT = 700

        /** [StudioPrompt.OUT_OF_SCOPE_MARKER], forgiving case and a space or hyphen for the "_". */
        private val OUT_OF_SCOPE =
            Regex("^cannot[ _-]?build\\b[\\s:.,!*`\"-]*", RegexOption.IGNORE_CASE)

        /** Markdown an AI may wrap the marker in: bold, a heading, a quote, a code span. */
        private val DECORATION = charArrayOf('*', '#', '>', '`', '"', '[', ']', ' ', '\t')

        /** A code fence line on its own, such as ``` or ```text. */
        private val FENCE = Regex("^```[a-zA-Z]*$")

        /**
         * The AI's words to the learner when [answer] says the request can't be made in this
         * workshop, or null for an ordinary answer. The marker counts on the answer's first line
         * with words (code fences and markdown around it are ignored), or on any line of an answer
         * that holds no lab at all. The marker line, any fences and blank lines are dropped; words
         * after the marker on its own line are kept.
         */
        fun outOfScopeReply(answer: String): String? {
            val lines =
                answer.lines().map { it.trim() }.filterNot { it.isEmpty() || FENCE.matches(it) }
            fun marked(line: String) = OUT_OF_SCOPE.containsMatchIn(line.trim(*DECORATION))
            val at =
                when {
                    lines.isEmpty() -> return null
                    marked(lines.first()) -> 0
                    extractJson(answer) == null -> lines.indexOfFirst(::marked)
                    else -> -1
                }
            if (at < 0) return null
            val rest = OUT_OF_SCOPE.replaceFirst(lines[at].trim(*DECORATION), "").trim()
            return (listOf(rest) + lines.filterIndexed { index, _ -> index != at })
                .filter { it.isNotBlank() }
                .joinToString(" ")
                .take(REPLY_LIMIT)
        }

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
            val parsed =
                try {
                    parseJson(raw)
                } catch (error: Exception) {
                    return null to listOf("The JSON is not valid: ${error.message}")
                }
            if (parsed !is JsonObject) return null to listOf("The lab must be one JSON object.")
            val slug = parsed[LabFileKey.ID].str().substringAfterLast('/').ifBlank { DRAFT_SLUG }
            val fixed =
                JsonObject(
                    LinkedHashMap(parsed).apply {
                        put(LabFileKey.ID, JsonPrimitive("$AUTHORED_ID_PREFIX$slug"))
                        put(LabFileKey.FIELD, JsonPrimitive(field.id))
                        put(LabFileKey.PROJECT, JsonPrimitive(AUTHORED_PROJECT))
                        put(LabFileKey.ORDER, JsonPrimitive(0.0))
                    }
                )
            val json = fixed.toJson(pretty = true)
            val spec =
                try {
                    parseLab(json)
                } catch (error: Exception) {
                    return json to listOf("The lab could not be read: ${error.message}")
                }
            val problems = ArrayList<String>()
            if (spec.title.isBlank()) problems.add("The lab needs a title.")
            if (spec.steps.isEmpty()) problems.add("The lab needs at least one step.")
            if (spec.goal == null) problems.add("The lab needs a goal.")
            if (spec.solution.isEmpty())
                problems.add("The lab needs a solution block that completes it.")
            if (spec.workspace.isBlank()) problems.add("The lab needs a workspace type.")
            if (problems.isNotEmpty()) return json to problems
            problems.addAll(guidanceProblems(spec))
            try {
                val invalid = LabCheck.validate(spec, field)
                problems.addAll(invalid)
                // Missing guidance doesn't stop the replay, so one retry can fix both.
                if (invalid.isEmpty()) {
                    for (version in spec.versions) LabCheck.runSolution(
                            spec,
                            field,
                            emptyMap(),
                            version,
                        )
                        ?.let { problem ->
                            problems.add(
                                if (spec.variants.isEmpty()) problem
                                else "Variant '${version.name}': $problem"
                            )
                        }
                }
            } catch (error: Exception) {
                problems.add(
                    "The lab crashed the checker: ${error.message ?: error::class.simpleName}"
                )
            }
            return json to problems
        }

        /**
         * What [StudioPrompt] asks of every "do" step so Puff-Puff can guide a beginner through it:
         * hints of its own, and a glowing target when the step waits on where parts sit. Only labs
         * the AI writes are held to this; the packs' older labs keep lab-wide hints.
         */
        private fun guidanceProblems(spec: LabSpec): List<String> = buildList {
            for (step in spec.steps.filter { it.kind == StepKind.DO }) {
                val name = LabCheck.nameOf(step)
                if (step.hints.isEmpty()) add("$name has no \"hints\" of its own")
                if (step.pointAt.isEmpty() && step.done?.dependsOnPlacement() == true)
                    add("$name waits on where parts sit but has no \"pointAt\"")
            }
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

        /**
         * The sentence the AI writes before the JSON block, shown in the Studio chat; blank when
         * there is none.
         */
        fun summaryOf(answer: String): String =
            answer
                .substringBefore("```")
                .trim()
                .lines()
                .filter { it.isNotBlank() }
                .joinToString(" ")
                .take(SUMMARY_LIMIT)
    }
}
