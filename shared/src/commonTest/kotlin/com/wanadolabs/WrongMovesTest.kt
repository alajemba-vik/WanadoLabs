package com.wanadolabs

import com.wanadolabs.core.field.Field
import com.wanadolabs.core.field.LoopGap
import com.wanadolabs.core.lab.CoachMessage
import com.wanadolabs.core.lab.LabRunner
import com.wanadolabs.core.lab.NudgeKind
import com.wanadolabs.core.lab.parseLab
import com.wanadolabs.core.scene.Scene
import com.wanadolabs.fields.electronics.ElectronicsField
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** What Puff-Puff says after a move that leaves the step undone, and how long it stays up. */
class WrongMovesTest {
    private val parts =
        """
     "preplaced":[{"id":"battery","type":"battery"},{"id":"conn","type":"connector","red":"T+:2","black":"B-:2"},
       {"id":"feed","type":"jumper","a":"T+:8","b":"A:7"},{"id":"r1","type":"resistor","ohms":470,"at":"D:7"},
       {"id":"ret","type":"jumper","a":"B:13","b":"B-:14"},{"id":"meter","type":"meter","mode":"OFF"}],
     "tray":[{"id":"led1","type":"led","color":"red"},{"id":"r100","type":"resistor","ohms":100}],
    """

    /** A lab whose one step is [step]; its goal is a lit LED. */
    private fun run(
        step: String,
        field: Field = ElectronicsField,
        activity: String = "build",
    ): LabRunner {
        val lab =
            parseLab(
                """
            {"id":"electronics/p1/03","field":"electronics","project":"p1","order":3,"title":"T","activity":"$activity",
             "workspace":{"type":"breadboard-half"},$parts
             "steps":[$step],
             "goal":{"label":"LED lit","all":[{"fact":"led1.status","is":"GOOD"}]},
             "recover":[{"after":"led1.burned","button":"Fit a new LED","replace":"led1"}],
             "solution":[]}
            """
            )
        return LabRunner(
                lab,
                field,
                mapOf("event:*.burned" to "Burned.", "circuit.status=SHORT" to "Short."),
            )
            .also {
                it.start()
            }
    }

    private val ledStep =
        """{"id":"led","kind":"do","say":"LED in C12 and C13.",
            "doneWhen":{"all":[{"placed":"led1","at":["C:12","C:13"]},{"fact":"led1.status","is":"GOOD"}]}}"""

    @Test
    fun aPartAcrossTheGapIsExplained() {
        val run = run(ledStep)
        assertTrue(run.place("led1", "H:12"))
        assertEquals(CoachMessage.OtherHalf("LED", "H12", "C12"), run.coachMessage)
    }

    @Test
    fun aPartOneHoleOffIsExplained() {
        val run = run(ledStep)
        assertTrue(run.place("led1", "C:13"))
        assertEquals(CoachMessage.WrongSpot("LED", "C13", "C12"), run.coachMessage)
    }

    /** T144: a move Puff-Puff calls wrong costs like any other mistake. */
    @Test
    fun aWrongMoveCountsAsAMistake() {
        val run = run(ledStep)
        assertTrue(run.place("led1", "C:13"))
        assertEquals(1, run.mistakes)
        assertTrue(run.toTray("led1"))
        assertTrue(run.place("led1", "C:12"))
        assertEquals(1, run.mistakes)
    }

    /** T142: a step left untouched gets one gentle nudge, which goes once the learner acts. */
    @Test
    fun aQuietStepIsNudgedOnceAndTheNudgeGoesOnTheNextMove() {
        val run =
            run(
                """{"id":"led","kind":"do","say":"LED in C12 and C13.","hints":["Drag the LED."],
                    "doneWhen":{"all":[{"placed":"led1","at":["C:12","C:13"]},{"fact":"led1.status","is":"GOOD"}]}}"""
            )
        repeat(29) { run.tick(1.seconds) }
        assertEquals(null, run.coachMessage)
        run.tick(1.seconds)
        assertEquals(CoachMessage.Nudge(NudgeKind.HINT), run.coachMessage)
        assertTrue(run.faultStanding, "the nudge stays up while the learner waits")
        val said = run.messageSeq
        repeat(120) { run.tick(1.seconds) }
        assertEquals(said, run.messageSeq, "a step is nudged only once")
        assertTrue(run.place("led1", "C:13"))
        assertFalse(run.coachMessage is CoachMessage.Nudge)
        assertEquals(0, run.hintsUsed)
        assertEquals(1, run.mistakes)
    }

    @Test
    fun aReadStepIsNudgedTowardContinue() {
        val run = run("""{"id":"intro","kind":"say","say":"Build it."}""")
        repeat(31) { run.tick(1.seconds) }
        assertEquals(CoachMessage.Nudge(NudgeKind.CONTINUE), run.coachMessage)
        assertTrue(run.next())
        assertFalse(run.faultStanding)
    }

    @Test
    fun theRightSpotSaysNothingWrong() {
        val run = run(ledStep)
        assertTrue(run.place("led1", "C:12"))
        assertFalse(run.coachMessage is CoachMessage.WrongSpot)
        assertFalse(run.coachMessage is CoachMessage.OtherHalf)
    }

    @Test
    fun takingOutTheWrongPartSaysWhichOneIsWanted() {
        val run =
            run(
                """{"id":"open","kind":"do","say":"Pull the jumper.","doneWhen":{"removed":"feed"}}"""
            )
        assertTrue(run.toTray("r1"))
        assertEquals(
            CoachMessage.WrongRemoval("470 Ω resistor", "jumper wire"),
            run.coachMessage,
        )
        assertEquals(0, run.stepIndex)
    }

    private val resistorFirst =
        """{"id":"fit","kind":"do","say":"Fit the resistor.",
            "doneWhen":{"placed":"r1","at":["D:7","D:12"]}}"""

    @Test
    fun movingAnEarlierPlacementIsNotedWithoutAMistake() {
        val run = run("$resistorFirst,$ledStep")
        assertEquals(1, run.stepIndex)
        assertTrue(run.toTray("r1"))
        assertEquals(
            CoachMessage.EarlierPlacement("470 Ω resistor", "D7 and D12"),
            run.coachMessage,
        )
        assertEquals(0, run.mistakes)
        assertTrue(run.place("r1", "D:7"))
        val said = run.messageSeq
        assertTrue(run.place("r1", "D:7"))
        assertEquals(said, run.messageSeq, "putting it back in the same holes says nothing")
    }

    @Test
    fun anOpenLoopExplanationTakesPriorityOverAnEarlierPlacementNote() {
        val field =
            object : Field by ElectronicsField {
                override fun openLoop(scene: Scene) = LoopGap("LED", null)
            }
        val run =
            run("""$resistorFirst,{"id":"look","kind":"say","say":"Check it."}""", field, "fix")
        assertTrue(run.toTray("r1"))
        assertEquals(CoachMessage.LoopOpen("LED", null), run.coachMessage)
        assertEquals(0, run.mistakes)
    }

    @Test
    fun movingAnEarlierPlacementDirectlyToAnotherHoleIsNoted() {
        val run = run("$resistorFirst,$ledStep")
        assertTrue(run.place("r1", "D:8"))
        assertEquals(
            CoachMessage.EarlierPlacement("470 Ω resistor", "D7 and D12"),
            run.coachMessage,
        )
        assertEquals(0, run.mistakes)
    }

    @Test
    fun liftingAnEndOfAnEarlierJumperIsNoted() {
        val run =
            run(
                """{"id":"wire","kind":"do","say":"Fit the jumper.",
            "doneWhen":{"placed":"feed","at":["T+:8","A:7"]}},$ledStep"""
            )
        assertTrue(run.setPin("feed", "a", null))
        assertEquals(CoachMessage.EarlierPlacement("jumper wire", "T+8 and A7"), run.coachMessage)
        assertEquals(0, run.mistakes)
    }

    private val jumperFirst =
        """{"id":"wire","kind":"do","say":"Fit the jumper.",
            "doneWhen":{"placed":"feed","at":["T+:8","A:7"]}}"""

    @Test
    fun aShortFromMovingAnEarlierPlacementIsNotCoveredByTheNote() {
        // The electronics bench refuses moves while the battery is on; without that gate a move
        // can short the battery, and the short's warning must stay up.
        val field =
            object : Field by ElectronicsField {
                override val safety = null
            }
        val run = run("$jumperFirst,$ledStep", field)
        assertTrue(run.setPin("conn", "cap", "BAT"))
        val slips = run.mistakes
        assertTrue(run.setPin("feed", "b", "B-:5"))
        assertEquals(CoachMessage.Text("Short."), run.coachMessage)
        assertTrue(run.faultStanding, "the short stands until it is fixed")
        assertEquals(slips + 1, run.mistakes)
    }

    @Test
    fun aJumperMovedToJoinNothingIsSaidOverTheNote() {
        val run = run("$jumperFirst,$ledStep")
        assertTrue(run.setPin("feed", "a", "E:7"))
        assertEquals(CoachMessage.ConnectsNothing, run.coachMessage)
        assertEquals(1, run.mistakes)
    }

    @Test
    fun aPartTheCurrentStepAsksToRemoveIsNotReported() {
        val run =
            run(
                """$resistorFirst,
            {"id":"remove","kind":"do","say":"Remove it.",
             "doneWhen":{"all":[{"removed":"r1"},{"fact":"never","is":"yes"}]}}"""
            )
        assertTrue(run.toTray("r1"))
        assertFalse(run.coachMessage is CoachMessage.EarlierPlacement)
        assertEquals(0, run.mistakes)
    }

    @Test
    fun movingMeterProbesIsNotReported() {
        val run = run("$resistorFirst,$ledStep")
        assertTrue(run.setPin("meter", "red", "A:13"))
        assertTrue(run.setPin("meter", "red", null))
        assertFalse(run.coachMessage is CoachMessage.EarlierPlacement)
        assertEquals(0, run.mistakes)
    }

    @Test
    fun theGoalIsNamedFirstAndQuestionedOnlyAfterAStall() {
        val run = run("""{"id":"intro","kind":"say","say":"Build it."}""")
        assertTrue(run.next())
        assertEquals(CoachMessage.Goal("LED lit"), run.guidance)
        repeat(31) { run.tick(1.seconds) }
        assertEquals(CoachMessage.GoalNotMet("LED lit"), run.guidance)
        assertTrue(run.place("led1", "C:12"))
        assertEquals(CoachMessage.Goal("LED lit"), run.guidance)
    }

    @Test
    fun aBurnedLedStaysReportedAndAFreshOneInTheSameFaultIsWarned() {
        val run = run("""{"id":"intro","kind":"say","say":"Build it."}""")
        run.next()
        assertTrue(run.toTray("r1"))
        assertTrue(run.place("r100", "D:7"))
        assertTrue(run.place("led1", "C:12"))
        assertTrue(run.setPin("conn", "cap", "BAT"))
        repeat(14) { run.tick(50.milliseconds) }
        assertTrue(run.recoverOptions().isNotEmpty())
        assertTrue(run.faultStanding, "the burned LED's news stays up")
        assertTrue(run.setPin("conn", "cap", null))
        assertTrue(run.recover(run.recoverOptions().first()))
        assertTrue(run.setPin("conn", "cap", "BAT"))
        repeat(14) { run.tick(50.milliseconds) }
        assertEquals(CoachMessage.SameFault("LED"), run.coachMessage)
    }
}
