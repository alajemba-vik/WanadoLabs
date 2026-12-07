package com.wanadolabs.core.lab

import com.wanadolabs.core.json.bool
import com.wanadolabs.core.json.get
import com.wanadolabs.core.json.int
import com.wanadolabs.core.json.items
import com.wanadolabs.core.json.members
import com.wanadolabs.core.json.num
import com.wanadolabs.core.json.number
import com.wanadolabs.core.json.parseJson
import com.wanadolabs.core.json.str
import com.wanadolabs.core.json.strings
import com.wanadolabs.core.scene.RectMm
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull

/** The kinds of step a lab file may use, as written in its "kind" field. */
object StepKind {
    /** Change something on the bench until [StepSpec.done] holds. */
    const val DO = "do"
    /** Read, then continue. */
    const val SAY = "say"
    /** Answer a question before seeing what happens. */
    const val PREDICT = "predict"
    /** Choose something on the bench or the reference card, in rounds. */
    const val PICK = "pick"
    /** Tap holes to find out which are live. */
    const val PROBE = "probe"

    val all = setOf(DO, SAY, PREDICT, PICK, PROBE)
}

/**
 * What a lab asks the learner to do, by the [tag] lab files and the catalogue use for it in their
 * "activity" field.
 */
enum class LabActivity(val tag: String) {
    BUILD("build"),
    IDENTIFY("identify"),
    CHOOSE("choose"),
    FREE("free"),
    TUNE("tune"),
    PREDICT("predict"),
    MEASURE("measure"),
    FIX("fix");

    companion object {
        /** What a lab file that names no activity is. */
        val DEFAULT = BUILD

        /** The activity tagged [tag], or null for a tag this version does not know. */
        fun of(tag: String): LabActivity? = entries.firstOrNull { it.tag == tag }
    }
}

/** One round of a pick step: what to ask, which answers count and what to say to a wrong one. */
class PickRound(
    val say: String,
    val correct: List<String>,
    val wrong: String,
    val highlight: String,
)

class StepSpec(
    val id: String,
    /** One of [StepKind]. */
    val kind: String,
    val label: String,
    val say: String,
    val focus: RectMm?,
    val pointAt: String,
    /**
     * A second target, for a step with two ends to place (a meter's two probes): it glows instead
     * of [pointAt] once an instrument's lead reaches [pointAt]'s strip. Empty when there is none.
     */
    val pointNext: String,
    val done: Condition?,
    val options: List<String>,
    /** The index of the right option for a prediction; null when the file gives none. */
    val answer: Int?,
    val why: String,
    val rounds: List<PickRound>,
    val needLive: Int,
    val needDead: Int,
    val filter: String,
    val chip: String,
    val namesOn: Boolean,
    /** Hints belong to the active task. Empty falls back to legacy lab-wide hints. */
    val hints: List<String>,
    /** Optional named checks for a probe task, shown as a small progress checklist. */
    val checks: List<String>,
    /** Optional bundled illustration identifier; the engine does not render it. */
    val illustration: String = "",
)

/** A button offered after the event [after], putting the part [replace] back as it began. */
class Recover(val after: String, val button: String, val replace: String)

/**
 * Another version of a lab: [parts] added to it and the parts named in [remove] taken out.
 * [solution] is the recorded play-through that completes this version.
 */
class Variant(
    val name: String,
    val parts: List<JsonElement>,
    val remove: List<String>,
    val solution: List<JsonElement>,
)

/** The reading shown above the bench: a part [type], the fact it shows and its label. */
class Instrument(val type: String, val fact: String, val label: String)

class LabSpec(
    val id: String,
    val field: String,
    val project: String,
    val order: Int,
    val title: String,
    val activity: String,
    val learned: String,
    val workspace: String,
    val instrument: Instrument?,
    val preplaced: List<JsonElement>,
    val tray: List<JsonElement>,
    val steps: List<StepSpec>,
    val goalLabel: String,
    val goal: Condition?,
    val goalSay: String,
    val overview: RectMm?,
    val reactions: Map<String, String>,
    val recover: List<Recover>,
    val variants: List<Variant>,
    val hints: List<String>,
    /** For each of [hints], when its advice is already followed on the bench; null for never. */
    val hintsDone: List<Condition?>,
    val whatIf: String,
    val card: JsonElement?,
    val hideValues: Boolean,
    val solution: List<JsonElement>,
    val factNames: Set<String>,
    /** Whether the bench reveals which holes are joined once the lab is done. */
    val showNetsOnDone: Boolean,
) {
    /**
     * The versions the lab is played as: each of its [variants], or, for a lab without any, the lab
     * as written (a version that adds and removes nothing).
     */
    val versions: List<Variant> = variants.ifEmpty {
        listOf(Variant(name = "", parts = emptyList(), remove = emptyList(), solution = solution))
    }
}

/** A rectangle in millimetres written as {"x", "y", "w", "h"}; null when absent. */
fun rectOf(json: JsonElement?): RectMm? =
    if (json == null || json is JsonNull) null
    else RectMm(json["x"].num(), json["y"].num(), json["w"].num(), json["h"].num())

/** Reads a lab file. Throws [LabFormatException] for a lab with no id or a broken condition. */
fun parseLab(text: String): LabSpec {
    val json = parseJson(text)
    val conditions = ConditionParser()
    val steps =
        json[LabFileKey.STEPS].items.mapIndexed { index, step ->
            parseStep(step, index, conditions)
        }
    val goal = json[LabFileKey.GOAL]
    // A goal is either a condition itself ({"label": …, "all": […]}) or wraps one in "when".
    val goalCondition = goal?.let { if (ConditionKeyword.of(it) != null) it else it["when"] }
    val solution = json[LabFileKey.SOLUTION].items
    // A lab with variants may record one solution per variant: [{"variants": [[…], […]]}].
    val perVariant = solution.firstOrNull()?.get(LabFileKey.VARIANTS)?.items
    return LabSpec(
        id = json[LabFileKey.ID].str().ifEmpty { throw LabFormatException("Lab has no id") },
        field = json[LabFileKey.FIELD].str(),
        project = json[LabFileKey.PROJECT].str(),
        order = json[LabFileKey.ORDER].int(),
        title = json[LabFileKey.TITLE].str(),
        activity = json[LabFileKey.ACTIVITY].str(LabActivity.DEFAULT.tag),
        learned = json[LabFileKey.LEARNED].str(),
        workspace = json[LabFileKey.WORKSPACE]?.get("type").str(),
        instrument =
            json[LabFileKey.INSTRUMENT]?.let {
                Instrument(it["type"].str(), it["fact"].str(), it["label"].str(""))
            },
        preplaced = json[LabFileKey.PREPLACED].items,
        tray = json[LabFileKey.TRAY].items,
        steps = steps,
        goalLabel = goal?.get("label").str("Goal"),
        goal = conditions.parse(goalCondition),
        goalSay = goal?.get("say").str(""),
        overview = rectOf(json[LabFileKey.OVERVIEW]),
        reactions = json[LabFileKey.REACTIONS].members.mapValues { it.value.str() },
        recover =
            json[LabFileKey.RECOVER].items.map {
                Recover(it["after"].str(), it["button"].str(), it["replace"].str())
            },
        variants =
            json[LabFileKey.VARIANTS].items.mapIndexed { index, variant ->
                Variant(
                    variant["name"].str(),
                    variant["parts"].items,
                    variant["remove"].strings(),
                    if (perVariant == null) solution else perVariant.getOrNull(index).items,
                )
            },
        hints = json[LabFileKey.HINTS].strings(),
        hintsDone =
            json[LabFileKey.HINTS_DONE].items.map {
                if (it is JsonNull) null else conditions.parse(it)
            },
        whatIf = json[LabFileKey.WHAT_IF].str(""),
        card = json[LabFileKey.CARD],
        hideValues = json[LabFileKey.HIDE_VALUES].bool(false),
        solution = solution,
        factNames = conditions.factNames,
        showNetsOnDone = json[LabFileKey.SHOW_NETS_ON_DONE].bool(false),
    )
}

private fun parseStep(step: JsonElement, index: Int, conditions: ConditionParser) =
    StepSpec(
        id = step["id"].str("step$index"),
        kind = step["kind"].str(StepKind.DO),
        label = step["label"].str(""),
        say = step["say"].str(step["ask"].str("")),
        focus = rectOf(step["focus"]),
        pointAt = step["pointAt"].str(""),
        pointNext = step["pointNext"].str(""),
        done = conditions.parse(step["doneWhen"]),
        options = step["options"].strings(),
        answer = step["answer"].number?.toInt(),
        why = step["why"].str(""),
        rounds =
            step["rounds"].items.map { round ->
                PickRound(
                    round["say"].str(),
                    round["correct"].strings(),
                    round["wrong"].str(""),
                    round["highlight"].str(""),
                )
            },
        needLive = step["need"]?.get(LIVE_TAP).int(0),
        needDead = step["need"]?.get(DEAD_TAP).int(0),
        filter = step["filter"].str(""),
        chip = step["chip"].str(""),
        namesOn = step["names"].bool(false),
        hints = step["hints"].strings(),
        checks = step["checks"].strings(),
        illustration = step["illustration"].str(),
    )
