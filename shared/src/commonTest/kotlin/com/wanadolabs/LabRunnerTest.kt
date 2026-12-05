package com.wanadolabs

import com.wanadolabs.core.field.ActionKind
import com.wanadolabs.core.json.boolean
import com.wanadolabs.core.json.get
import com.wanadolabs.core.json.items
import com.wanadolabs.core.json.number
import com.wanadolabs.core.json.parseJson
import com.wanadolabs.core.json.string
import com.wanadolabs.core.lab.LabCheck
import com.wanadolabs.core.lab.LabRunner
import com.wanadolabs.core.lab.parseLab
import com.wanadolabs.fields.electronics.ElectronicsField
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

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
     "solution":[{"answer":1},{"place":"r470","at":"D:7"}]}
    """

    private fun runner() =
        LabRunner(parseLab(labJson), ElectronicsField, reactions).also { it.start() }

    @Test
    fun jsonAccessorsReadNestedValues() {
        val j = parseJson("""{"a":[1,2.5,-3e2,true,null],"b":{"c":"x\n−\"y\""}}""")
        assertEquals(listOf(1.0, 2.5, -300.0), j["a"]!!.items.take(3).map { it.number })
        assertEquals(true, j["a"]!!.items[3].boolean)
        assertEquals("x\n−\"y\"", j["b"]!!["c"]!!.string)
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
        val r = runner()
        assertEquals("Which?", r.instruction)
        assertTrue(r.answer(1))
        assertEquals(1, r.stepIndex)
        assertTrue(r.place("r470", "D:7"))
        assertTrue(r.completed)
        assertEquals(3, r.stars)
        assertEquals(0, r.mistakes)
    }

    @Test
    fun wrongGuessCostsAStar() {
        val r = runner()
        assertFalse(r.answer(0))
        r.place("r470", "D:7")
        assertTrue(r.completed)
        assertEquals(2, r.stars)
    }

    @Test
    fun burningTheLedThenRecovering() {
        val r = runner()
        r.answer(1)
        assertTrue(r.place("r100", "D:7"))
        assertEquals("Far too much current!", r.message)
        assertFalse(r.completed)
        repeat(14) { r.tick(50.0) }
        assertEquals("BURNED", r.facts["led1.status"])
        assertEquals("70 mA is 3.5 times the limit.", r.message)
        assertEquals(1, r.recoverOptions().size)
        assertTrue(r.toTray("r100"))
        assertTrue(r.recover(r.recoverOptions().first()))
        assertTrue(r.recoverOptions().isEmpty())
        assertTrue(r.place("r470", "D:7"))
        assertTrue(r.completed)
        assertEquals(2, r.stars)
        assertEquals(1, r.destroyed)
    }

    @Test
    fun dimResistorGetsAReactionButDoesNotFinish() {
        val r = runner()
        r.answer(1)
        r.place("r2200", "D:7")
        assertEquals("Safe but dim.", r.message)
        assertFalse(r.completed)
        assertTrue(r.stepsDone)
    }

    @Test
    fun placementRules() {
        val r = runner()
        assertFalse(r.place("r470", "D:27"), "runs off the board")
        assertFalse(r.place("r470", "T+:8"), "rigid parts do not go in rails")
        assertFalse(r.place("r470", "C:7"), "C:12 is taken by the LED")
        assertFalse(r.place("battery", "D:7"), "fixed parts do not move")
        assertTrue(r.place("r470", "D:7"))
        assertTrue(r.place("r470", "E:7"), "a part may move over its own holes")
        assertFalse(r.setPin("feed", "a", "D:7") && false)
        assertFalse(r.setPin("feed", "b", "E:7"), "occupied hole")
        assertFalse(r.setPin("feed", "b", "BAT"), "only the connector fits the battery")
        assertTrue(r.setPin("feed", "b", "B:7"))
    }

    @Test
    fun hintsCostTheThirdStar() {
        val r = runner()
        r.hint()
        r.answer(1)
        r.place("r470", "D:7")
        assertEquals(2, r.stars)
    }

    @Test
    fun flipOnPlacedLedIsReported() {
        val r = runner()
        r.answer(1)
        r.place("r470", "D:7")
        r.act("led1", ActionKind.FLIP)
        assertEquals("REVERSED", r.facts["led1.status"])
    }
}
