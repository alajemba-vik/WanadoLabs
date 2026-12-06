package com.wanadolabs.ui.screens.lab.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.wanadolabs.fields.electronics.sim.Breadboard
import com.wanadolabs.ui.components.Callout
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.GlyphIcon
import com.wanadolabs.ui.components.LinkButton
import com.wanadolabs.ui.components.Tone
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.theme.Border
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.guide_bench_tidy
import wanadolabs.shared.generated.resources.guide_check_no_power
import wanadolabs.shared.generated.resources.guide_check_not_yet
import wanadolabs.shared.generated.resources.guide_check_power
import wanadolabs.shared.generated.resources.guide_check_powered
import wanadolabs.shared.generated.resources.guide_check_untested
import wanadolabs.shared.generated.resources.guide_state_correct
import wanadolabs.shared.generated.resources.guide_state_yours_correct
import wanadolabs.shared.generated.resources.guide_state_yours_wrong
import wanadolabs.shared.generated.resources.guide_tidy_done
import wanadolabs.shared.generated.resources.guide_tidy_left
import wanadolabs.shared.generated.resources.guide_tidy_up

/**
 * The end-of-lab tidy-up, as in any shared workshop: every part you took out goes back in its own
 * drawer and nothing is left lying on the bench. Optional, and it never affects stars.
 */
@Composable
internal fun TidyUp(left: Int) {
    val done = left == 0
    Callout(
        if (done) stringResource(Res.string.guide_tidy_done)
        else pluralStringResource(Res.plurals.guide_tidy_left, left, left),
        label = stringResource(if (done) Res.string.guide_bench_tidy else Res.string.guide_tidy_up),
        tone = if (done) Tone.Good else Tone.Warm,
        glyph = if (done) Glyph.Check else Glyph.Hammer,
    )
}

/** Short quiz answers become compact keys; longer answers remain easy-to-read full rows. */
@Composable
internal fun AnswerChoices(
    options: List<String>,
    chosen: Int?,
    answer: Int?,
    choose: (Int) -> Unit,
) {
    val grid = (options.size == 2 || options.size == 4) && options.all { it.length <= SHORT_ANSWER }
    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        if (grid)
            options.chunked(2).forEachIndexed { row, pair ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Space.xs),
                ) {
                    pair.forEachIndexed { column, label ->
                        AnswerChoice(
                            label,
                            row * 2 + column,
                            chosen,
                            answer,
                            choose,
                            Modifier.weight(1f),
                        )
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        else
            options.forEachIndexed { index, label ->
                AnswerChoice(label, index, chosen, answer, choose, Modifier.fillMaxWidth())
            }
    }
}

/**
 * One answer. Before an answer is chosen it is a button. Afterwards every option stays visible but
 * locked: the right answer is green with a tick, a wrong pick is in the error colour with a cross,
 * so the result never relies on colour alone, and the rest fade back.
 */
@Composable
private fun AnswerChoice(
    label: String,
    index: Int,
    chosen: Int?,
    answer: Int?,
    choose: (Int) -> Unit,
    modifier: Modifier,
) {
    val shape = RoundedCornerShape(Dim.radiusSm)
    val locked = chosen != null
    val right = locked && index == answer
    val wrongPick = locked && index == chosen && chosen != answer
    val tone =
        when {
            right -> Tone.Good
            wrongPick -> Tone.Bad
            else -> null
        }
    val faded = locked && tone == null
    val state =
        when {
            right && index == chosen -> stringResource(Res.string.guide_state_yours_correct)
            right -> stringResource(Res.string.guide_state_correct)
            wrongPick -> stringResource(Res.string.guide_state_yours_wrong)
            else -> ""
        }
    Row(
        modifier
            .heightIn(min = Dim.touch)
            .clip(shape)
            .background(tone?.fill ?: Ink.surface)
            .border(Border.hairline, tone?.edge ?: Ink.line, shape)
            .then(
                if (locked) Modifier.semantics { if (state.isNotEmpty()) stateDescription = state }
                else Modifier.clickable(role = Role.Button) { choose(index) }
            )
            .graphicsLayer { alpha = if (faded) FADED else 1f }
            .padding(horizontal = Space.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.xs),
    ) {
        Box(
            Modifier.size(ANSWER_KEY).clip(shape).background(Ink.canvasWarm),
            contentAlignment = Alignment.Center,
        ) {
            Txt(('A' + index).toString(), Type.label, Ink.brand)
        }
        Txt(label, Type.caption, Ink.ink, Modifier.weight(1f), maxLines = 2)
        when {
            right -> ResultMark(Glyph.Check, Ink.mintDark)
            wrongPick -> ResultMark(Glyph.Close, Ink.bad)
        }
    }
}

/** A small white tick or cross on a solid disc of [color]; the row's state says it in words. */
@Composable
private fun ResultMark(glyph: Glyph, color: Color) {
    Box(
        Modifier.size(RESULT_MARK).clip(CircleShape).background(color),
        contentAlignment = Alignment.Center,
    ) {
        GlyphIcon(glyph, RESULT_GLYPH, Ink.surface)
    }
}

/**
 * The holes to test, as a readout of what each test found: "power" on a live hole, "no power" on a
 * dead one. Testing happens on the board, so these are plain status marks, never shaped like
 * buttons. A dead hole is a correct finding too, but it must never look like part of the connected
 * group.
 */
@Composable
internal fun CheckProgress(
    checks: List<String>,
    tested: Set<String>,
    live: Set<String>,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
        checks.forEach { check ->
            val socket = holeOf(check)
            CheckMark(
                check,
                tested = socket in tested,
                powered = socket in live,
                Modifier.weight(1f),
            )
        }
    }
}

/** One hole's status: a dot coloured by what the test found, the hole's name and the finding. */
@Composable
private fun CheckMark(
    check: String,
    tested: Boolean,
    powered: Boolean,
    modifier: Modifier,
) {
    val tone =
        when {
            !tested -> null
            powered -> Tone.Good
            else -> Tone.Warm
        }
    val state =
        stringResource(
            when {
                !tested -> Res.string.guide_check_untested
                powered -> Res.string.guide_check_powered
                else -> Res.string.guide_check_no_power
            }
        )
    Column(
        modifier.semantics(mergeDescendants = true) { stateDescription = state },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.xxs),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.xs),
        ) {
            Box(Modifier.size(CHECK_DOT).clip(CircleShape).background(tone?.ink ?: Ink.line))
            Txt(check, Type.label, if (tested) Ink.ink else Ink.muted, maxLines = 1)
        }
        Txt(
            stringResource(
                when {
                    !tested -> Res.string.guide_check_not_yet
                    powered -> Res.string.guide_check_power
                    else -> Res.string.guide_check_no_power
                }
            ),
            Type.label,
            when {
                !tested -> Ink.muted
                powered -> Ink.brand
                else -> Ink.ink2
            },
            maxLines = 1,
        )
    }
}

private val CHECK_DOT = 8.dp

/** The bench's hole a check names: "a12" on the card is the hole "a:12" on the breadboard. */
private fun holeOf(check: String): String =
    check.drop(1).toIntOrNull()?.let { Breadboard.name(check.take(1), it) } ?: check

/** A quiet text action in the guide (Previous, Hint, About this part). */
@Composable
internal fun GuideAction(label: String, onClick: () -> Unit) {
    LinkButton(label, onClick, color = Ink.electricDark, style = Type.captionStrong)
}

/** Answers this short (in characters) are laid out two to a row. */
private const val SHORT_ANSWER = 20

/** How far the answers not chosen fade back once the question is answered. */
private const val FADED = .5f

/** The lettered key at the start of an answer. */
private val ANSWER_KEY = 22.dp

/** The tick or cross at the end of an answered choice, and the glyph inside it. */
private val RESULT_MARK = 18.dp
private val RESULT_GLYPH = 12.dp
