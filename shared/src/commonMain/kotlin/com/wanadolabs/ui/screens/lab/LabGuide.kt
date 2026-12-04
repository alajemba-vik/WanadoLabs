package com.wanadolabs.ui.screens.lab

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.unit.DpSize
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.wanadolabs.ui.components.CircleButton
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.PushButton
import com.wanadolabs.ui.components.WorkshopCard
import com.wanadolabs.ui.mascot.Mascot
import com.wanadolabs.ui.mascot.TappableMascot
import com.wanadolabs.ui.theme.Border
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import com.wanadolabs.ui.theme.raisedShadow
import kotlin.math.roundToInt
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.semantics.contentDescription
import com.wanadolabs.ui.components.GlyphIcon
import com.wanadolabs.ui.theme.Motion
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.border

@Composable
internal fun BoxWithConstraintsScope.LabGuideOverlay(
    model: LabViewModel,
    ui: LabUi,
    maxCardWidth: Dp,
    maxCardHeight: Dp,
    rackEnd: Dp,
    rackBottom: Dp,
    visible: Boolean
) {
    var cardHeight by remember(model) { mutableStateOf(0) }
    var review by remember(model) { mutableStateOf<Int?>(null) }
    var collapsed by remember(model) { mutableStateOf(false) }
    // The height the learner dragged the sheet to (null: as tall as its text needs), and which side it rests on.
    var sheetHeight by remember(model) { mutableStateOf<Dp?>(null) }
    var dockEnd by remember(model) { mutableStateOf(false) }
    // Which step was showing when the card was tucked away, so the bubble can show a dot for anything new.
    var seenStep by remember(model) { mutableStateOf(-1) }
    if (!visible) return
    if (collapsed) {
        GuideBubble(
            pose = ui.pose, unread = ui.step != seenStep,
            modifier = Modifier.align(if (dockEnd) Alignment.BottomEnd else Alignment.BottomStart)
                .padding(start = Space.md, end = Space.md + rackEnd, bottom = Space.md + rackBottom)
        ) { collapsed = false }
        return
    }

    val roomW = (maxWidth - rackEnd - Space.md * 2).coerceAtLeast(0.dp)
    val roomH = (maxHeight - rackBottom - Space.md * 2).coerceAtLeast(Dim.touch * 3)
    val width = minOf(maxCardWidth, roomW)
    // There is only somewhere to slide the sheet to when it leaves real room beside it.
    val canSlide = roomW - width > 120.dp
    val end = dockEnd && canSlide
    val fixedHeight = sheetHeight?.coerceIn(minOf(GUIDE_MIN_HEIGHT, roomH), roomH)
    val cardMax = fixedHeight ?: maxCardHeight
    val density = LocalDensity.current
    val placement = Modifier.align(if (end) Alignment.BottomEnd else Alignment.BottomStart)
        .padding(start = Space.md, end = Space.md + rackEnd, bottom = Space.md + rackBottom)
    val cardDp = with(density) { cardHeight.toDp() }
    // The sheet behaves like a standard bottom sheet: drag its handle up to make it taller (the text reflows
    // into the new height), down to make it shorter, and far enough down to tuck it away. Sideways, where
    // there is room, it slides to rest on the other side. A tap on the handle returns it to its own height.
    var dragH by remember(model) { mutableStateOf<Dp?>(null) }
    var dragX by remember(model) { mutableStateOf(0f) }
    val onHandleDrag by rememberUpdatedState<(Offset) -> Unit>({ delta ->
        val dy = with(density) { delta.y.toDp() }
        val start = dragH ?: fixedHeight ?: cardDp
        dragH = (start - dy).coerceIn(GUIDE_MIN_HEIGHT * .6f, roomH)
        sheetHeight = dragH!!.coerceAtLeast(minOf(GUIDE_MIN_HEIGHT, roomH))
        dragX += delta.x
    })
    val onHandleEnd by rememberUpdatedState({
        val h = dragH
        if (h != null && h < GUIDE_MIN_HEIGHT * .8f) { seenStep = ui.step; collapsed = true; sheetHeight = null }
        val slide = with(density) { dragX.toDp() }
        if (canSlide && slide > 64.dp && !dockEnd) dockEnd = true
        if (canSlide && slide < (-64).dp && dockEnd) dockEnd = false
        dragH = null; dragX = 0f
    })
    val viewed = review?.takeIf { it < ui.step } ?: ui.step
    val current = viewed == ui.step
    val scroll = rememberScrollState()
    LaunchedEffect(ui.step, viewed) {
        if (current) review = null
        scroll.scrollTo(0)
    }
    // Once a question is answered, bring its explanation into view.
    LaunchedEffect(ui.step, ui.chosen) { if (ui.chosen != null) scroll.animateScrollTo(scroll.maxValue) }
    val tryThis = if (current && ui.completed) model.lab.whatIf.takeIf { it.isNotBlank() && it != model.lab.learned } else null
    val text = if (current && ui.completed) "Nicely done. The bench is still live, so keep experimenting." else if (current) ui.text else model.lab.steps.getOrNull(viewed)?.let { step ->
        step.say.ifBlank { step.rounds.firstOrNull()?.say.orEmpty() }
    }.orEmpty()
    val canHint = current && !ui.completed && model.hintCount > 0
    val info = model.selectedText?.takeIf { it.long.isNotEmpty() }
    val surface = RoundedCornerShape(Dim.radiusCard)
    // iOS Compose rejects a vertical scroller that is measured with an unbounded height. Reserve a
    // finite reading area inside the guide before applying verticalScroll, rather than relying on the
    // outer card's maximum height to trickle down through its Column.
    // The reading area leaves room for the header row and the action row (Previous, Hint, Continue), each one
    // touch target tall, plus the card's padding and dividers, so the actions are never pushed out of the card.
    val readingHeight = (cardMax - Dim.touch * 2 - HANDLE_STRIP - Space.xl - Space.sm - Space.md).coerceAtLeast(Dim.touch)

    Box(
        placement.width(width).then(if (fixedHeight != null) Modifier.height(fixedHeight) else Modifier.heightIn(max = maxCardHeight))
            .onSizeChanged { cardHeight = it.height }.raisedShadow(surface)
    ) {
    // A drag anywhere on the card scrolls its reading area (and never reaches the bench below), so the
    // learner doesn't have to find the one strip that scrolls. Inner handlers, like the grab bar, go first.
    WorkshopCard(
        Modifier.fillMaxWidth().then(if (fixedHeight != null) Modifier.fillMaxHeight() else Modifier)
            .overBench().scrollable(scroll, Orientation.Vertical, reverseDirection = true)
    ) {
        // New text grows or shrinks the card smoothly, with a soft settle, instead of snapping.
        Column(Modifier.then(if (fixedHeight != null) Modifier.fillMaxHeight() else Modifier.animateContentSize(if (Motion.reduced) snap() else spring(dampingRatio = .85f, stiffness = 380f)))
            .padding(horizontal = Space.md, vertical = Space.xs)) {
            // The sheet's one handle, as on any bottom sheet. Everything it does is also offered to screen readers.
            Box(
                Modifier.fillMaxWidth().height(HANDLE_STRIP)
                    .pointerInput(Unit) {
                        detectDragGestures(onDragEnd = { onHandleEnd() }, onDragCancel = { onHandleEnd() }) { change, delta -> change.consume(); onHandleDrag(delta) }
                    }
                    .pointerInput(Unit) { detectTapGestures(onTap = { sheetHeight = null }) }
                    .semantics {
                        contentDescription = "Guide sheet handle"
                        customActions = listOf(
                            CustomAccessibilityAction("Make the guide taller") { sheetHeight = roomH; true },
                            CustomAccessibilityAction("Return the guide to its own size") { sheetHeight = null; true },
                            CustomAccessibilityAction("Hide the guide") { seenStep = ui.step; collapsed = true; true }
                        )
                    },
                contentAlignment = Alignment.Center
            ) { Box(Modifier.size(36.dp, 5.dp).clip(RoundedCornerShape(Dim.radiusSm)).background(Ink.line)) }
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.xs)
            ) {
                if (model.puffPuffOn) {
                    if (canHint) TappableMascot(ui.pose, 30.dp, model::toggleHint, milestone = ui.step)
                    else Mascot(if (current) ui.pose else "focus", 30.dp)
                }
                Txt(
                    when {
                        !current -> "Review step ${viewed + 1}"
                        ui.completed -> "Lab complete"
                        ui.step >= ui.totalSteps -> "Almost there"
                        // Do not advertise the finish line while someone is concentrating on a
                        // physical task. The next actionable step is all they need right now.
                        else -> "Step ${viewed + 1}"
                    },
                    Type.bodyStrong, Ink.forest, Modifier.weight(1f), maxLines = 1
                )
                // The hint is the sheet's secondary action, so it sits at the header's trailing edge, as on any
                // sheet, rather than taking a whole row of its own at the foot of the card.
                if (current && !ui.completed && canHint) GuideAction(if (model.hintOpen) "Hide hint" else "Hint", model::toggleHint)
            }

            Box(Modifier.fillMaxWidth().padding(top = Space.xxs).height(Border.hairline).background(Ink.line.copy(alpha = .65f)))

            // A question stays pinned above its answers, so scrolling the answers never hides what is asked.
            val pinQuestion = current && ui.options.isNotEmpty()
            if (pinQuestion) Txt(text, Type.bubble, modifier = Modifier.padding(top = Space.sm).semantics { liveRegion = LiveRegionMode.Polite })
            Column(
                // A card the learner sized gives all its spare height to the reading area, with the actions kept at the foot.
                Modifier.then(
                    if (fixedHeight != null) Modifier.weight(1f)
                    else Modifier.heightIn(max = if (pinQuestion) (readingHeight - 56.dp).coerceAtLeast(Dim.touch) else readingHeight)
                ).verticalScroll(scroll).padding(top = Space.sm),
                verticalArrangement = Arrangement.spacedBy(Space.xs)
            ) {
                if (!pinQuestion) Txt(text, Type.bubble, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                val reviewed = if (current) null else model.lab.steps.getOrNull(viewed)?.takeIf { it.kind == "predict" }
                if (reviewed != null) {
                    Spacer(Modifier.height(Space.xs))
                    val chosen = model.runner.predictionChoice(viewed)
                    AnswerChoices(reviewed.options, chosen ?: reviewed.answer, reviewed.answer) { }
                    if (reviewed.why.isNotBlank()) Txt(reviewed.why, Type.caption, Ink.ink2)
                }
                if (current) {
                    // The answers come straight under the question; the explanation follows them, so choosing
                    // never pushes the answers out of the card.
                    if (ui.options.isNotEmpty()) {
                        Spacer(Modifier.height(Space.xs))
                        AnswerChoices(ui.options, ui.chosen, ui.answer) { index -> model.answer(ui.step, index) }
                    }
                    // An answered prediction keeps its explanation for as long as the step is open, instead of
                    // the five-second reaction other feedback gets.
                    val why = if (ui.chosen != null) model.lab.steps.getOrNull(ui.step)?.why.orEmpty() else ""
                    val feedback = if (why.isNotBlank()) (if (ui.chosen == ui.answer) "Right. " else "Not quite. ") + why else ui.feedback
                    if (feedback.isNotBlank() && feedback != text) {
                        val kind = if (why.isNotBlank()) (if (ui.chosen == ui.answer) "good" else "bad") else ui.feedbackKind
                        val (tone, fill, edge) = when (kind) {
                            "good" -> Triple(Ink.forest, Ink.goodLight.copy(alpha = .42f), Ink.mintDark.copy(alpha = .45f))
                            "bad" -> Triple(Ink.brandDark, Ink.brandLight.copy(alpha = .46f), Ink.brandDark.copy(alpha = .42f))
                            else -> Triple(Ink.ink, Ink.canvasWarm, Ink.line)
                        }
                        Txt(
                            feedback,
                            Type.caption,
                            tone,
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(Dim.radiusSm))
                                .background(fill)
                                .border(Border.hairline, edge, RoundedCornerShape(Dim.radiusSm))
                                .padding(Space.sm).semantics { liveRegion = LiveRegionMode.Polite }
                        )
                    }
                    if (model.hintOpen && model.hintText.isNotEmpty()) {
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(Dim.radiusSm)).background(Ink.canvasWarm)
                                .border(Border.hairline, Ink.glowDark.copy(alpha = .50f), RoundedCornerShape(Dim.radiusSm))
                                .padding(Space.sm),
                            verticalArrangement = Arrangement.spacedBy(Space.xxs)
                        ) {
                            Txt("HINT ${model.hintsUsed} OF ${model.hintCount}", Type.label, Ink.glowDark)
                            Txt(model.hintText, Type.caption, Ink.forest)
                        }
                    }
                    // The lab's "what if" is an invitation, so it is labelled as one rather than read as an order.
                    if (tryThis != null) Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(Dim.radiusSm)).background(Ink.canvasWarm)
                            .border(Border.hairline, Ink.line, RoundedCornerShape(Dim.radiusSm)).padding(Space.sm),
                        verticalArrangement = Arrangement.spacedBy(Space.xxs)
                    ) {
                        Txt("TRY THIS", Type.label, Ink.forest)
                        Txt(tryThis, Type.caption, Ink.ink)
                    }
                    if (ui.completed && ui.tidyLeft >= 0) TidyUp(ui.tidyLeft)
                    if (ui.checks.isNotEmpty()) {
                        CheckProgress(ui.checks, ui.testedChecks, ui.liveChecks)
                    }
                    // Tapping a part always offers to learn about it, even while Puff-Puff is explaining something.
                    if (info != null) GuideAction("About ${info.name}", model::openPartDetails)
                }
            }
            val canGoBack = viewed > 0 && !(current && ui.completed)
            val anotherHint = current && !ui.completed && canHint && model.hintOpen && model.hasAnotherHint
            if (canGoBack || !current || anotherHint || (ui.canContinue && !ui.completed)) {
                Box(Modifier.fillMaxWidth().padding(top = Space.sm).height(Border.hairline).background(Ink.line.copy(alpha = .70f)))
                // Breathing room above and below the actions, so a filled action (Continue) never touches the
                // divider or the card's edge.
                Row(Modifier.fillMaxWidth().padding(top = Space.xs), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                    if (canGoBack) GuideAction("Previous", { review = viewed - 1 })
                    Spacer(Modifier.weight(1f))
                    if (!current) {
                        if (viewed + 1 < ui.step) GuideAction("Next", { review = viewed + 1 })
                        GuideAction("Current step", { review = null })
                    } else if (!ui.completed) {
                        if (anotherHint) GuideAction("Another hint", model::anotherHint)
                        // Continue is the one thing to do next, so it is the primary button, sized to its label.
                        if (ui.canContinue) PushButton("Continue", { model.continueStep(ui.step) }, fillOnCompact = false)
                    }
                }
            }
        }
    }
    }
}

/**
 * The end-of-lab tidy-up, as in any shared workshop: every part you took out goes back in its own drawer and
 * nothing is left lying on the bench. Optional, and it never affects stars.
 */
@Composable
private fun TidyUp(left: Int) {
    val shape = RoundedCornerShape(Dim.radiusSm)
    val done = left == 0
    Row(
        Modifier.fillMaxWidth().clip(shape).background(if (done) Ink.goodLight.copy(alpha = .42f) else Ink.canvasWarm)
            .border(Border.hairline, if (done) Ink.mintDark.copy(alpha = .45f) else Ink.line, shape).padding(Space.sm)
            .semantics(mergeDescendants = true) { },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)
    ) {
        GlyphIcon(if (done) Glyph.Check else Glyph.Wrench, 18.dp, if (done) Ink.forest else Ink.glowDark)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
            Txt(if (done) "BENCH TIDY" else "TIDY UP", Type.label, if (done) Ink.forest else Ink.glowDark)
            Txt(
                if (done) "Every part is back in its drawer."
                else "Put the ${if (left == 1) "part" else "$left parts"} you used back in ${if (left == 1) "its drawer" else "their drawers"}, as you would in a shared workshop.",
                Type.caption, Ink.ink
            )
        }
    }
}

private val GUIDE_MIN_HEIGHT = 144.dp
private val HANDLE_STRIP = 14.dp


/** Short quiz answers become compact keys; longer answers remain easy-to-read full rows. */
@Composable
private fun AnswerChoices(options: List<String>, chosen: Int?, answer: Int, choose: (Int) -> Unit) {
    val grid = (options.size == 2 || options.size == 4) && options.all { it.length <= 20 }
    if (grid) {
        Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            options.chunked(2).forEachIndexed { row, pair ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                    pair.forEachIndexed { column, label ->
                        AnswerChoice(label, row * 2 + column, chosen, answer, choose, Modifier.weight(1f))
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    } else Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        options.forEachIndexed { index, label -> AnswerChoice(label, index, chosen, answer, choose, Modifier.fillMaxWidth()) }
    }
}

/**
 * One answer. Before an answer is chosen it is a button. Afterwards every option stays visible but locked:
 * the right answer is marked green, a wrong pick is marked red, and the rest fade back.
 */
@Composable
private fun AnswerChoice(label: String, index: Int, chosen: Int?, answer: Int, choose: (Int) -> Unit, modifier: Modifier) {
    val shape = RoundedCornerShape(Dim.radiusSm)
    val locked = chosen != null
    val right = locked && index == answer
    val wrongPick = locked && index == chosen && chosen != answer
    val fill = when { right -> Ink.goodLight.copy(alpha = .58f); wrongPick -> Ink.brandLight.copy(alpha = .58f); else -> Ink.surface }
    val edge = when { right -> Ink.mintDark.copy(alpha = .55f); wrongPick -> Ink.brandDark.copy(alpha = .50f); else -> Ink.line }
    val faded = locked && !right && !wrongPick
    val state = when { right && index == chosen -> "your answer, correct"; right -> "correct answer"; wrongPick -> "your answer, not correct"; else -> "" }
    Row(
        modifier.heightIn(min = Dim.touch).clip(shape).background(fill).border(Border.hairline, edge, shape)
            .then(if (locked) Modifier.semantics { if (state.isNotEmpty()) stateDescription = state } else Modifier.clickable(role = Role.Button) { choose(index) })
            .graphicsLayer { alpha = if (faded) .5f else 1f }
            .padding(horizontal = Space.sm),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.xs)
    ) {
        Box(Modifier.size(22.dp).clip(RoundedCornerShape(Dim.radiusSm)).background(Ink.canvasWarm), contentAlignment = Alignment.Center) {
            Txt(('A'.code + index).toChar().toString(), Type.label, Ink.forest)
        }
        Txt(label, Type.caption, if (wrongPick) Ink.brandDark else if (right) Ink.forest else Ink.ink, Modifier.weight(1f), maxLines = 2)
        if (right && index == chosen) Txt("Yours", Type.label, Ink.forest)
        else if (wrongPick) Txt("Yours", Type.label, Ink.brandDark)
        else if (right) Txt("Answer", Type.label, Ink.forest)
    }
}

@Composable
/**
 * The holes to test. Each one says what the test found: "power" on a live hole, "no power" on a dead one.
 * A dead hole is a correct finding too, but it must never look like part of the connected group.
 */
private fun CheckProgress(checks: List<String>, tested: Set<String>, live: Set<String>) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
        checks.forEach { check ->
            val socket = check.take(1) + ":" + check.drop(1)
            val done = socket in tested
            val powered = socket in live
            val shape = RoundedCornerShape(Dim.radiusSm)
            Column(
                Modifier.weight(1f).heightIn(min = Dim.touch).clip(shape)
                    .background(when { !done -> Ink.surface; powered -> Ink.goodLight.copy(alpha = .58f); else -> Ink.canvasWarm })
                    .border(Border.hairline, when { !done -> Ink.line; powered -> Ink.mintDark.copy(alpha = .55f); else -> Ink.ink2.copy(alpha = .45f) }, shape)
                    .semantics { stateDescription = when { !done -> "not tested yet"; powered -> "has power"; else -> "no power" } },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
            ) {
                Txt(check, Type.label, if (done) Ink.ink else Ink.muted, maxLines = 1)
                if (done) Txt(if (powered) "power" else "no power", Type.label, if (powered) Ink.forest else Ink.ink2, maxLines = 1)
            }
        }
    }
}

/** A quiet text button in the guide: forest text, with room around it so the press highlight has a shape. */
@Composable
private fun GuideAction(
    label: String,
    click: () -> Unit,
    modifier: Modifier = Modifier,
    emphasized: Boolean = false,
    choice: Boolean = false
) {
    Row(
        modifier.heightIn(min = Dim.touch).clip(RoundedCornerShape(Dim.radiusSm))
            .background(if (emphasized) Ink.canvasWarm else Ink.surface)
            .clickable(role = Role.Button, onClick = click).padding(horizontal = Space.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Txt(
            label,
            Type.bodyStrong.copy(fontSize = Type.caption.fontSize),
            when {
                emphasized -> Ink.forest
                choice -> Ink.ink
                else -> Ink.electricDark
            }
        )
    }
}

/**
 * The guide tucked away: Puff-Puff in a round bubble in the corner. A dot means there's something new to
 * read. Tapping it opens the guide again, with a little pop.
 */
@Composable
private fun GuideBubble(pose: String, unread: Boolean, modifier: Modifier, open: () -> Unit) {
    val appear = remember { androidx.compose.animation.core.Animatable(if (Motion.reduced) 1f else .6f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, spring(dampingRatio = .5f, stiffness = 380f)) }
    Box(modifier.graphicsLayer { scaleX = appear.value; scaleY = appear.value }) {
        Box(
            Modifier.size(60.dp).raisedShadow(androidx.compose.foundation.shape.CircleShape)
                .clip(androidx.compose.foundation.shape.CircleShape).background(Ink.surface)
                .clickable(role = Role.Button, onClickLabel = "Open the guide", onClick = open)
                .semantics { contentDescription = if (unread) "Puff-Puff has something new to tell you" else "Open the guide" },
            contentAlignment = Alignment.Center
        ) { Mascot(pose, 46.dp) }
        if (unread) Box(
            Modifier.align(Alignment.TopEnd).size(14.dp).clip(androidx.compose.foundation.shape.CircleShape)
                .background(Ink.brand).border(Border.outline, Ink.surface, androidx.compose.foundation.shape.CircleShape)
        )
    }
}
