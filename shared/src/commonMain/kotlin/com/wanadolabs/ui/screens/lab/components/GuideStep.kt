package com.wanadolabs.ui.screens.lab.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.wanadolabs.core.lab.CoachMessage
import com.wanadolabs.core.lab.FeedbackKind
import com.wanadolabs.core.lab.StepKind
import com.wanadolabs.ui.components.Callout
import com.wanadolabs.ui.components.Illustration
import com.wanadolabs.ui.components.Tone
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopArt
import com.wanadolabs.ui.components.resolve
import com.wanadolabs.ui.screens.lab.LabSession
import com.wanadolabs.ui.screens.lab.LabUi
import com.wanadolabs.ui.screens.lab.selectedText
import com.wanadolabs.ui.screens.lab.turnRound
import com.wanadolabs.ui.screens.lab.turnable
import com.wanadolabs.ui.screens.lab.words
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.guide_about_part
import wanadolabs.shared.generated.resources.guide_done_text
import wanadolabs.shared.generated.resources.guide_hint_costs
import wanadolabs.shared.generated.resources.guide_hint_count
import wanadolabs.shared.generated.resources.guide_try_this
import wanadolabs.shared.generated.resources.guide_turn_round

/*
 * The guide card's body: what the step says, its answers, Puff-Puff's feedback, the hint and the
 * actions that belong to the step itself.
 */
/**
 * The instruction and everything that belongs to it, scrolling on its own when it is long. A
 * question stays pinned above its answers, so scrolling the answers never hides what is asked.
 */
@Composable
internal fun ColumnScope.GuideBody(
    session: LabSession,
    ui: LabUi,
    viewed: Int,
    current: Boolean,
    frame: GuideFrame,
    scroll: ScrollState,
    hasFooter: Boolean,
) {
    val text =
        when {
            current && ui.completed -> stringResource(Res.string.guide_done_text)
            current -> ui.text.words()
            else ->
                session.lab.steps
                    .getOrNull(viewed)
                    ?.let { step -> step.say.ifBlank { step.rounds.firstOrNull()?.say.orEmpty() } }
                    .orEmpty()
        }
    // iOS Compose rejects a vertical scroller that is measured with an unbounded height, so the
    // reading area gets a finite height before verticalScroll rather than relying on the card's
    // maximum trickling down. It leaves room for the header and the footer, each one touch target
    // tall, plus the card's padding and dividers, so the actions are never pushed out of the card.
    val readingHeight =
        (frame.cardMax - Dim.touch * 2 - HANDLE_STRIP - Space.xl - Space.sm - Space.md * 2)
            .coerceAtLeast(Dim.touch)
    val pinQuestion = current && ui.options.isNotEmpty()
    val spoken = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
    if (pinQuestion)
        Txt(
            text,
            Type.bubble,
            modifier =
                Modifier.padding(start = Space.lg, end = Space.lg, top = Space.sm) then spoken,
        )
    Column(
        // A card the learner sized gives all its spare height to the reading area, with the
        // actions kept at the foot.
        (if (frame.fixedHeight != null) Modifier.weight(1f)
            else
                Modifier.heightIn(
                    max =
                        if (pinQuestion) (readingHeight - PINNED_QUESTION).coerceAtLeast(Dim.touch)
                        else readingHeight
                ))
            .verticalScroll(scroll)
            .padding(
                start = Space.lg,
                end = Space.lg,
                top = Space.sm,
                bottom = if (hasFooter) Space.sm else Space.md,
            ),
        verticalArrangement = Arrangement.spacedBy(Space.xs),
    ) {
        if (!pinQuestion) Txt(text, Type.bubble, modifier = spoken)
        if (session.info.induction) {
            val art = Illustration.byId(session.lab.steps.getOrNull(viewed)?.illustration)
            art?.let { WorkshopArt(it, Modifier.fillMaxWidth().height(SAFETY_ART_HEIGHT)) }
        }
        if (current) CurrentStep(session, ui, text) else ReviewedStep(session, viewed)
    }
}

/** An earlier question, read again: the answer the learner gave, the right one, and why. */
@Composable
private fun ReviewedStep(session: LabSession, viewed: Int) {
    val reviewed =
        session.lab.steps.getOrNull(viewed)?.takeIf { it.kind == StepKind.PREDICT } ?: return
    Spacer(Modifier.height(Space.xs))
    val chosen = session.runner.predictionChoice(viewed)
    AnswerChoices(reviewed.options, chosen ?: reviewed.answer, reviewed.answer) {}
    if (reviewed.why.isNotBlank()) Txt(reviewed.why, Type.caption, Ink.ink2)
}

/** Everything under the current step's text: answers, feedback, the hint and what to try. */
@Composable
private fun CurrentStep(
    session: LabSession,
    ui: LabUi,
    text: String,
) {
    // The answers come straight under the question; the explanation follows them, so choosing
    // never pushes the answers out of the card.
    if (ui.options.isNotEmpty()) {
        Spacer(Modifier.height(Space.xs))
        AnswerChoices(ui.options, ui.chosen, ui.answer) { index -> session.answer(ui.step, index) }
    }
    Feedback(session, ui, text)
    val hint = session.hints.shown?.words().orEmpty()
    if (session.hints.open && hint.isNotEmpty()) {
        // The card grows for an open hint (LabLayout's extra room), but a card the learner sized
        // or a long hint can still leave it below the fold: the hint they asked for comes into
        // view, and the card stays put if it already shows.
        val hintInView = remember { BringIntoViewRequester() }
        LaunchedEffect(session.hints.shown) { hintInView.bringIntoView() }
        Callout(
            hint,
            Modifier.bringIntoViewRequester(hintInView),
            label =
                stringResource(
                    Res.string.guide_hint_count,
                    session.hints.used,
                    session.hints.count,
                ),
        )
        if (session.hints.explainCost)
            Txt(stringResource(Res.string.guide_hint_costs), Type.caption, Ink.ink2)
    }
    // The lab's "what if" is an invitation, so it is labelled as one rather than read as an
    // order.
    val tryThis =
        session.lab.whatIf.takeIf { ui.completed && it.isNotBlank() && it != session.lab.learned }
    if (tryThis != null) Callout(tryThis, label = stringResource(Res.string.guide_try_this))
    if (ui.completed) ui.tidyLeft?.let { TidyUp(it) }
    if (ui.checks.isNotEmpty()) CheckProgress(ui.checks, ui.testedChecks, ui.liveChecks)
    // Tapping a part always offers to learn about it, even while Puff-Puff is explaining
    // something.
    session.selectedText
        ?.takeIf { it.long.isNotEmpty() }
        ?.let { info ->
            GuideAction(
                stringResource(Res.string.guide_about_part, info.name),
                session::openPartDetails,
            )
        }
    // An LED on the bench turns round where it sits, without a trip back to the tray.
    session.turnable?.let { part ->
        GuideAction(
            stringResource(Res.string.guide_turn_round, session.field.label(part)),
            session::turnRound,
        )
    }
}

/**
 * Puff-Puff's reaction to what the learner just did. An answered prediction keeps its explanation
 * for as long as the step is open, instead of the five seconds other feedback gets.
 */
@Composable
private fun Feedback(
    session: LabSession,
    ui: LabUi,
    text: String,
) {
    val why = if (ui.chosen != null) session.lab.steps.getOrNull(ui.step)?.why.orEmpty() else ""
    val explanation =
        when {
            why.isBlank() -> null
            ui.chosen == ui.answer -> CoachMessage.Right(why)
            else -> CoachMessage.NotQuite(why)
        }
    val feedback =
        explanation?.words() ?: ui.feedbackNote?.resolve() ?: ui.feedback?.words().orEmpty()
    if (feedback.isBlank() || feedback == text) return
    val kind =
        when (explanation) {
            is CoachMessage.Right -> FeedbackKind.GOOD
            is CoachMessage.NotQuite -> FeedbackKind.BAD
            else -> ui.feedbackKind
        }
    Callout(
        feedback,
        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        tone =
            when (kind) {
                FeedbackKind.GOOD -> Tone.Good
                FeedbackKind.BAD -> Tone.Bad
                else -> Tone.Warm
            },
    )
}

/** The room a question pinned above the reading area takes from it. */
private val PINNED_QUESTION = 56.dp
private val SAFETY_ART_HEIGHT = 64.dp
