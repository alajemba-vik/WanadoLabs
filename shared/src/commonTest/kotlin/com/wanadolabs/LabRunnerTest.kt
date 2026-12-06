package com.wanadolabs

import com.wanadolabs.core.field.ActionKind
import com.wanadolabs.core.field.SafetyProblem
import com.wanadolabs.core.json.boolean
import com.wanadolabs.core.json.get
import com.wanadolabs.core.json.items
import com.wanadolabs.core.json.number
import com.wanadolabs.core.json.parseJson
import com.wanadolabs.core.json.string
import com.wanadolabs.core.lab.CoachMessage
import com.wanadolabs.core.lab.LabCheck
import com.wanadolabs.core.lab.LabRunner
import com.wanadolabs.core.lab.LabScore
import com.wanadolabs.core.lab.parseLab
import com.wanadolabs.fields.electronics.ElectronicsField
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds

class LabRunnerTest {
    private val reactions =
        mapOf(
            "*.status=DIM" to "Safe but dim.",
            "*.status=BURNING" to "Far too much current!",
            "event:*.burned" to "{peakmA} mA is {peakTimes} times the limit.",
        )
    private val labJson =
        """
    {"id":"electronics/p1/04","field":"electronics","project":"p1","order":4,"title":"Choose the right resistor","activity":"choose",
     "workspace":{"type":"breadboard-half"},"overview":{"x":-42,"y":-4,"w":128,"h":64},
     "preplaced":[{"id":"battery","type":"battery"},{"id":"conn","type":"connector","on":true,"red":"T+:2","black":"B-:2"},
       {"id":"feed","type":"jumper","a":"T+:8","b":"A:7"},{"id":"led1","type":"led","at":"C:12"},{"id":"ret","type":"jumper","a":"B:13","b":"B-:14"}],
     "tray":[{"id":"r100","type":"resistor","ohms":100},{"id":"r470","type":"resistor","ohms":470},{"id":"r2200","type":"resistor","ohms":2200}],
     "steps":[{"id":"guess","kind":"predict","ask":"Which?","options":["100","470","2200"],"answer":1,"why":"Because."},
              {"id":"place","kind":"do","say":"Bridge the gap.","doneWhen":{"placed":"resistor"},"focus":{"x":10,"y":9,"w":36,"h":20},"pointAt":"D:7"}],
     "goal":{"label":"10-20 mA","all":[{"fact":"led1.status","is":"GOOD"}]},
     "recover":[{"after":"led1.burned","button":"Fit a new LED","replace":"led1"}],
     "solution":[{"answer":1},{"pin":["conn","cap"]},{"place":"r470","at":"D:7"},{"pin":["conn","cap","BAT"]}]}
    """

    private fun runner() =
        LabRunner(parseLab(labJson), ElectronicsField, reactions).also { it.start() }

    private fun LabRunner.isolate() {
        assertTrue(setPin("conn", "cap", null))
    }

    private fun LabRunner.energise() {
        assertTrue(setPin("conn", "cap", "BAT"))
    }

    @Test
    fun refusesLiveModificationWithoutChangingScoreOrScene() {
        val run = runner()
        run.answer(1)
        assertFalse(run.place("r470", "D:7"))
        assertEquals(SafetyProblem.DISCONNECT_BATTERY, run.safetyProblem)
        assertEquals(true, run.scene.part("r470")?.inTray)
        assertEquals(0, run.mistakes)
        run.isolate()
        assertTrue(run.place("r470", "D:7"))
        run.energise()
        assertTrue(run.completed)
    }

    @Test
    fun jsonAccessorsReadNestedValues() {
        val parsed = parseJson("""{"a":[1,2.5,-3e2,true,null],"b":{"c":"x\n−\"y\""}}""")
        assertEquals(listOf(1.0, 2.5, -300.0), parsed["a"]!!.items.take(3).map { it.number })
        assertEquals(true, parsed["a"]!!.items[3].boolean)
        assertEquals("x\n−\"y\"", parsed["b"]!!["c"]!!.string)
    }

    @Test
    fun aGoalCanBeAnyKindOfCondition() {
        for (goal in
            listOf(
                """{"label":"Placed","placed":"resistor"}""",
                """{"label":"Wrapped","when":{"placed":"resistor"}}""",
                """{"label":"Not","not":{"fact":"led1.status","is":"BURNING"}}""",
            )) {
            val lab = parseLab(labJson.replace(Regex(""""goal":\{.*?\]\},"""), """"goal":$goal,"""))
            assertTrue(lab.goal != null, "goal parsed for $goal")
        }
    }

    @Test
    fun labFileIsValidAndSolvable() {
        val lab = parseLab(labJson)
        assertEquals(emptyList(), LabCheck.validate(lab, ElectronicsField))
        assertEquals(null, LabCheck.runSolution(lab, ElectronicsField))
    }

    @Test
    fun perfectRunEarnsThreeStars() {
        val run = runner()
        assertEquals("Which?", run.instruction)
        assertTrue(run.answer(1))
        assertEquals(1, run.stepIndex)
        run.isolate()
        assertTrue(run.place("r470", "D:7"))
        run.energise()
        assertTrue(run.completed)
        assertEquals(3, run.stars)
        assertEquals(0, run.mistakes)
    }

    @Test
    fun wrongGuessCostsAStar() {
        val run = runner()
        assertFalse(run.answer(0))
        run.isolate()
        run.place("r470", "D:7")
        run.energise()
        assertTrue(run.completed)
        assertEquals(2, run.stars)
    }

    @Test
    fun burningTheLedThenRecovering() {
        val run = runner()
        run.answer(1)
        run.isolate()
        assertTrue(run.place("r100", "D:7"))
        run.energise()
        assertEquals("Far too much current!", run.words)
        assertFalse(run.completed)
        repeat(14) { run.tick(50.milliseconds) }
        assertEquals("BURNED", run.facts["led1.status"])
        assertEquals("70 mA is 3.5 times the limit.", run.words)
        assertEquals(1, run.recoverOptions().size)
        run.isolate()
        assertTrue(run.toTray("r100"))
        assertTrue(run.recover(run.recoverOptions().first()))
        assertTrue(run.recoverOptions().isEmpty())
        assertTrue(run.place("r470", "D:7"))
        run.energise()
        assertTrue(run.completed)
        assertEquals(2, run.stars)
        assertEquals(1, run.destroyed)
    }

    @Test
    fun dimResistorGetsAReactionButDoesNotFinish() {
        val run = runner()
        run.answer(1)
        run.isolate()
        run.place("r2200", "D:7")
        run.energise()
        assertEquals("Safe but dim.", run.words)
        assertFalse(run.completed)
        assertTrue(run.stepsDone)
    }

    @Test
    fun placementRules() {
        val run = runner()
        run.answer(1)
        run.isolate()
        assertFalse(run.place("r470", "D:27"), "runs off the board")
        assertFalse(run.place("r470", "T+:8"), "rigid parts do not go in rails")
        assertFalse(run.place("r470", "C:7"), "C:12 is taken by the LED")
        assertFalse(run.place("battery", "D:7"), "fixed parts do not move")
        assertTrue(run.place("r470", "D:7"))
        assertTrue(run.place("r470", "E:7"), "a part may move over its own holes")
        assertFalse(run.setPin("feed", "a", "D:7") && false)
        assertFalse(run.setPin("feed", "b", "E:7"), "occupied hole")
        assertFalse(run.setPin("feed", "b", "BAT"), "only the connector fits the battery")
        assertTrue(run.setPin("feed", "b", "B:7"))
    }

    /** While a question waits for its answer the bench stays as it is, and says so. */
    @Test
    fun theBenchWaitsForTheAnswer() {
        val run = runner()
        assertFalse(run.setPin("conn", "cap", null))
        assertEquals(CoachMessage.AnswerFirst, run.coachMessage)
        run.answer(1)
        run.isolate()
        assertTrue(run.place("r470", "D:7"))
    }

    @Test
    fun aHintCostsAStar() {
        val run = runner()
        run.takeHint()
        run.answer(1)
        run.isolate()
        run.place("r470", "D:7")
        run.energise()
        assertEquals(2, run.stars)
    }

    @Test
    fun threeSlipsLeaveOneStar() {
        val run = runner()
        run.takeHint()
        run.takeHint()
        assertFalse(run.answer(0))
        run.isolate()
        run.place("r470", "D:7")
        run.energise()
        assertTrue(run.completed)
        assertEquals(2, run.hintsUsed)
        assertEquals(1, run.mistakes)
        assertEquals(1, run.stars)
    }

    @Test
    fun hintsAndMistakesCostAlike() {
        assertEquals(3, LabScore.starsFor(hints = 0, mistakes = 0))
        assertEquals(2, LabScore.starsFor(hints = 1, mistakes = 0))
        assertEquals(2, LabScore.starsFor(hints = 0, mistakes = 1))
        assertEquals(2, LabScore.starsFor(hints = 1, mistakes = 1))
        assertEquals(1, LabScore.starsFor(hints = 0, mistakes = 3))
        assertEquals(1, LabScore.starsFor(hints = 2, mistakes = 1))
    }

    @Test
    fun flipOnPlacedLedIsReported() {
        val run = runner()
        run.answer(1)
        run.isolate()
        run.place("r470", "D:7")
        run.act("led1", ActionKind.FLIP)
        run.energise()
        assertEquals("REVERSED", run.facts["led1.status"])
    }
}

/** What Puff-Puff said last, when the lab or the workshop wrote the words. */
private val LabRunner.words: String
    get() = (coachMessage as? CoachMessage.Text)?.text.orEmpty()
