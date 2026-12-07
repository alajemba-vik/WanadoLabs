package com.wanadolabs.ui.screens.lab

import com.wanadolabs.core.lab.CoachMessage
import com.wanadolabs.core.lab.FeedbackKind
import com.wanadolabs.core.lab.NudgeKind
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.Tone
import com.wanadolabs.ui.components.UiText
import com.wanadolabs.ui.screens.lab.components.outcomeGlyph
import com.wanadolabs.ui.screens.lab.components.outcomeTone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GuideReactionsTest {
    private val wrong = CoachMessage.Text("That LED is in backwards.")
    private val right = CoachMessage.Text("The LED lights.")
    private val answerFirst =
        SessionNote(UiText.Plain("Answer the question first."), FeedbackKind.BAD)

    @Test
    fun aReactionStaysUntilTheLearnersNextAction() {
        val reactions = GuideReactions()
        reactions.catchUp(1, wrong, FeedbackKind.BAD)
        // No timer: however many frames pass, nothing changes until the learner acts.
        repeat(1000) { assertEquals(wrong, reactions.shown(faultStanding = false)?.message) }
        reactions.acted()
        assertNull(reactions.shown(faultStanding = false))
    }

    @Test
    fun aNewMessageReplacesTheOldOneAtOnce() {
        val reactions = GuideReactions()
        reactions.catchUp(1, wrong, FeedbackKind.BAD)
        reactions.catchUp(2, right, FeedbackKind.GOOD)
        val shown = reactions.shown(faultStanding = false)
        assertEquals(right, shown?.message)
        assertEquals(FeedbackKind.GOOD, shown?.kind)
    }

    @Test
    fun theSameMessageIsNotNewsTwice() {
        val reactions = GuideReactions()
        assertEquals(true, reactions.catchUp(1, wrong, FeedbackKind.BAD))
        assertEquals(false, reactions.catchUp(1, wrong, FeedbackKind.BAD))
    }

    @Test
    fun aSessionNoteStaysUntilTheNextActionAndOutranksTheLab() {
        val reactions = GuideReactions()
        reactions.catchUp(1, right, FeedbackKind.GOOD)
        reactions.say(answerFirst)
        repeat(1000) { assertEquals(answerFirst.text, reactions.shown(false)?.note) }
        reactions.acted()
        assertNull(reactions.shown(false))
    }

    @Test
    fun aStandingFaultStaysThroughActions() {
        val reactions = GuideReactions()
        reactions.catchUp(1, wrong, FeedbackKind.BAD)
        reactions.acted()
        assertEquals(wrong, reactions.shown(faultStanding = true)?.message)
        assertNull(reactions.shown(faultStanding = false))
    }

    @Test
    fun newsThatFinishedAStepIsCarriedWithItsNumber() {
        val reactions = GuideReactions()
        reactions.acted()
        val news = reactions.catchUp(1, right, FeedbackKind.GOOD)
        reactions.stepChanged(
            from = 2,
            sameStep = false,
            news = news,
            asks = false,
            faultStanding = false,
        )
        val shown = reactions.shown(false)
        assertEquals(right, shown?.message)
        assertEquals(3, shown?.doneStep)
        // The learner's first action in the new step clears it.
        reactions.acted()
        assertNull(reactions.shown(false))
    }

    @Test
    fun newsIsNotCarriedUnderAQuestion() {
        val reactions = GuideReactions()
        val news = reactions.catchUp(1, right, FeedbackKind.GOOD)
        reactions.stepChanged(
            from = 0,
            sameStep = false,
            news = news,
            asks = true,
            faultStanding = false,
        )
        assertNull(reactions.shown(false))
        // It is still the finished step's outcome.
        assertEquals(StepOutcome(right, FeedbackKind.GOOD), reactions.outcome(0))
    }

    @Test
    fun oldNewsGoesOnAStepChangeWithoutNews() {
        val reactions = GuideReactions()
        reactions.catchUp(1, wrong, FeedbackKind.BAD)
        reactions.stepChanged(
            from = 0,
            sameStep = false,
            news = false,
            asks = false,
            faultStanding = false,
        )
        assertNull(reactions.shown(faultStanding = true))
        assertNull(reactions.outcome(0))
    }

    @Test
    fun aNewRoundKeepsItsNewsWithoutAStepHeading() {
        val reactions = GuideReactions()
        val news = reactions.catchUp(1, right, FeedbackKind.GOOD)
        reactions.stepChanged(
            from = 1,
            sameStep = true,
            news = news,
            asks = false,
            faultStanding = false,
        )
        assertEquals(right, reactions.shown(false)?.message)
        assertNull(reactions.shown(false)?.doneStep)
        assertNull(reactions.outcome(1))
    }

    @Test
    fun outcomesAreRecordedPerStepAndClearedOnReset() {
        val reactions = GuideReactions()
        reactions.stepChanged(
            0,
            false,
            reactions.catchUp(1, right, FeedbackKind.GOOD),
            false,
            false,
        )
        reactions.stepChanged(
            1,
            false,
            reactions.catchUp(2, wrong, FeedbackKind.INFO),
            false,
            false,
        )
        assertEquals(StepOutcome(right, FeedbackKind.GOOD), reactions.outcome(0))
        assertEquals(StepOutcome(wrong, FeedbackKind.INFO), reactions.outcome(1))
        assertNull(reactions.outcome(2))
        reactions.reset(seq = 2)
        assertNull(reactions.outcome(0))
        assertNull(reactions.outcome(1))
        assertNull(reactions.shown(false))
        // The message already said before the restart is not news again.
        assertEquals(false, reactions.catchUp(2, wrong, FeedbackKind.INFO))
    }

    private val nudge = CoachMessage.Nudge(NudgeKind.HINT)

    @Test
    fun aNudgeNeverReplacesAReactionStillShowing() {
        val reactions = GuideReactions()
        reactions.catchUp(1, right, FeedbackKind.GOOD)
        assertFalse(reactions.catchUp(2, nudge, FeedbackKind.INFO))
        assertEquals(right, reactions.shown(false)?.message)
        reactions.say(answerFirst)
        assertFalse(reactions.catchUp(3, nudge, FeedbackKind.INFO))
        assertEquals(answerFirst.text, reactions.shown(false)?.note)
    }

    @Test
    fun aNudgeShowsWhenNothingElseDoesAndGoesOnAnyAction() {
        val reactions = GuideReactions()
        reactions.catchUp(1, right, FeedbackKind.GOOD)
        reactions.acted()
        assertTrue(reactions.catchUp(2, nudge, FeedbackKind.INFO))
        assertEquals(nudge, reactions.shown(false)?.message)
        // The runner keeps a nudge "standing" while the learner is quiet; Hint or Previous don't
        // reset that, but the nudge still goes.
        reactions.acted()
        assertNull(reactions.shown(faultStanding = true))
    }

    @Test
    fun aStandingFaultSurvivesAStepChange() {
        val reactions = GuideReactions()
        reactions.catchUp(1, wrong, FeedbackKind.BAD)
        reactions.acted()
        reactions.stepChanged(0, sameStep = false, news = false, asks = false, faultStanding = true)
        assertEquals(wrong, reactions.shown(faultStanding = true)?.message)
        reactions.stepChanged(1, sameStep = false, news = false, asks = true, faultStanding = true)
        assertEquals(wrong, reactions.shown(faultStanding = true)?.message)
        assertNull(reactions.shown(faultStanding = true)?.doneStep)
        // Once fixed, it goes.
        assertNull(reactions.shown(faultStanding = false))
    }

    @Test
    fun oneGestureIsOneAction() {
        val reactions = GuideReactions()
        // The drop (gesture 7) is the action; it finishes the step with news.
        reactions.acted(gesture = 7)
        val news = reactions.catchUp(1, right, FeedbackKind.GOOD)
        reactions.stepChanged(0, sameStep = false, news = news, asks = false, faultStanding = false)
        // The same gesture then plugs the lead's fixed end in: not a new action.
        reactions.acted(gesture = 7)
        assertEquals(1, reactions.shown(false)?.doneStep)
        // The next gesture is.
        reactions.acted(gesture = 8)
        assertNull(reactions.shown(false))
    }

    @Test
    fun aFinishedStepsNewsKeepsItsOwnKind() {
        assertEquals(Tone.Good, outcomeTone(FeedbackKind.GOOD))
        assertEquals(Glyph.Check, outcomeGlyph(FeedbackKind.GOOD))
        assertEquals(Tone.Bad, outcomeTone(FeedbackKind.BAD))
        assertNull(outcomeGlyph(FeedbackKind.BAD))
        assertEquals(Tone.Warm, outcomeTone(FeedbackKind.INFO))
        assertNull(outcomeGlyph(FeedbackKind.INFO))
        val reactions = GuideReactions()
        val news = reactions.catchUp(1, wrong, FeedbackKind.BAD)
        reactions.stepChanged(0, sameStep = false, news = news, asks = false, faultStanding = false)
        assertEquals(FeedbackKind.BAD, reactions.shown(false)?.kind)
        assertEquals(FeedbackKind.BAD, reactions.outcome(0)?.kind)
    }
}
