package com.wanadolabs.core.lab

import com.wanadolabs.core.json.bool
import com.wanadolabs.core.json.get
import com.wanadolabs.core.json.int
import com.wanadolabs.core.json.items
import com.wanadolabs.core.json.members
import com.wanadolabs.core.json.num
import com.wanadolabs.core.json.parseJson
import com.wanadolabs.core.json.str
import com.wanadolabs.core.json.strings
import com.wanadolabs.core.scene.RectMm
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull

class PickRound(
    val say: String,
    val correct: List<String>,
    val wrong: String,
    val highlight: String,
)

class StepSpec(
    val id: String,
    /** do, say, predict, pick or probe. */
    val kind: String,
    val label: String,
    val say: String,
    val focus: RectMm?,
    val pointAt: String,
    val done: Cond?,
    val options: List<String>,
    val answer: Int,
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
)

class Recover(val after: String, val button: String, val replace: String)

class Variant(val name: String, val parts: List<JsonElement>, val remove: List<String>)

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
    val goal: Cond?,
    val goalSay: String,
    val overview: RectMm?,
    val reactions: Map<String, String>,
    val recover: List<Recover>,
    val variants: List<Variant>,
    val hints: List<String>,
    val whatIf: String,
    val card: JsonElement?,
    val hideValues: Boolean,
    val solution: List<JsonElement>,
    val factNames: Set<String>,
    /**
     * The whole lab file, for optional settings the runner does not need (for example
     * "showNetsOnDone").
     */
    val raw: JsonElement,
)

fun rectOf(j: JsonElement?): RectMm? =
    if (j == null || j is JsonNull) null
    else RectMm(j["x"].num(), j["y"].num(), j["w"].num(), j["h"].num())

fun parseLab(text: String): LabSpec {
    val j = parseJson(text)
    val cp = CondParser()
    val steps =
        j["steps"]?.items.orEmpty().mapIndexed { i, s ->
            StepSpec(
                id = s["id"].str("step$i"),
                kind = s["kind"].str("do"),
                label = s["label"].str(""),
                say = s["say"].str(s["ask"].str("")),
                focus = rectOf(s["focus"]),
                pointAt = s["pointAt"].str(""),
                done = cp.parse(s["doneWhen"]),
                options = s["options"].strings(),
                answer = s["answer"].int(-1),
                why = s["why"].str(""),
                rounds =
                    s["rounds"]?.items.orEmpty().map { r ->
                        PickRound(
                            r["say"].str(),
                            r["correct"].strings(),
                            r["wrong"].str(""),
                            r["highlight"].str(""),
                        )
                    },
                needLive = s["need"]?.get("live").int(0),
                needDead = s["need"]?.get("dead").int(0),
                filter = s["filter"].str(""),
                chip = s["chip"].str(""),
                namesOn = s["names"].bool(false),
                hints = s["hints"].strings(),
                checks = s["checks"].strings(),
            )
        }
    val goalJ = j["goal"]
    val goalCondJ = goalJ?.let { g ->
        if (
            g["all"] != null ||
                g["any"] != null ||
                g["seq"] != null ||
                g["hold"] != null ||
                g["fact"] != null
        )
            g
        else g["when"]
    }
    return LabSpec(
        id = j["id"].str().ifEmpty { throw LabFormatException("Lab has no id") },
        field = j["field"].str(),
        project = j["project"].str(),
        order = j["order"].int(),
        title = j["title"].str(),
        activity = j["activity"].str("build"),
        learned = j["learned"].str(),
        workspace = j["workspace"]?.get("type").str(),
        instrument =
            j["instrument"]?.let {
                Instrument(it["type"].str(), it["fact"].str(), it["label"].str(""))
            },
        preplaced = j["preplaced"]?.items.orEmpty(),
        tray = j["tray"]?.items.orEmpty(),
        steps = steps,
        goalLabel = goalJ?.get("label").str("Goal"),
        goal = cp.parse(goalCondJ),
        goalSay = goalJ?.get("say").str(""),
        overview = rectOf(j["overview"]),
        reactions = j["reactions"].members.mapValues { it.value.str() },
        recover =
            j["recover"]?.items.orEmpty().map {
                Recover(it["after"].str(), it["button"].str(), it["replace"].str())
            },
        variants =
            j["variants"]?.items.orEmpty().map {
                Variant(it["name"].str(), it["parts"]?.items.orEmpty(), it["remove"].strings())
            },
        hints = j["hints"].strings(),
        whatIf = j["whatIf"].str(""),
        card = j["card"],
        hideValues = j["hideValues"].bool(false),
        solution = j["solution"]?.items.orEmpty(),
        factNames = cp.factNames,
        raw = j,
    )
}
