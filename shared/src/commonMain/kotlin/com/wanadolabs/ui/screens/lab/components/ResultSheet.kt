package com.wanadolabs.ui.screens.lab.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wanadolabs.ui.components.DIALOG_WIDTH_EXPANDED
import com.wanadolabs.ui.components.LocalExpanded
import com.wanadolabs.ui.components.QuietButton
import com.wanadolabs.ui.components.StarRow
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopAction
import com.wanadolabs.ui.components.WorkshopArt
import com.wanadolabs.ui.components.WorkshopObject
import com.wanadolabs.ui.mascot.Mascot
import com.wanadolabs.ui.screens.lab.LabSession
import com.wanadolabs.ui.screens.lab.LabUi
import com.wanadolabs.ui.theme.Border
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Motion
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import com.wanadolabs.ui.theme.floatingShadow

/**
 * The end of a lab. It says one thing worth keeping (the lab's takeaway), shows the stars, and
 * offers the next step. Everything else (saving, how stars are earned when all three are already
 * won) stays out of the way. On a phone held sideways it lays out in two columns so nothing needs
 * scrolling.
 */
@Composable
internal fun ResultSheet(
    vm: LabSession,
    ui: LabUi,
    onNext: (() -> Unit)?,
    onBack: () -> Unit,
    veilTop: Dp = 0.dp,
) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val still = Motion.reduced
    val amount by animateFloatAsState(if (shown || still) 1f else 0f, Motion.tween(215))
    val expanded = LocalExpanded.current
    // The finished build stays in view behind a light veil: the lit LED or the booted PC is the
    // reward, so
    // the result sits at the side on a desktop and at the foot of the screen on a phone, not over
    // the middle.
    BoxWithConstraints(
        Modifier.fillMaxSize(),
        contentAlignment = if (expanded) Alignment.CenterEnd else Alignment.BottomCenter,
    ) {
        // The veil leaves the top bar uncovered, so the learner can still leave the lab or open its
        // options.
        Box(
            Modifier.matchParentSize()
                .padding(top = veilTop)
                .background(Ink.ink.copy(alpha = if (expanded) .12f else .24f))
                .pointerInput(Unit) { detectTapGestures {} }
        )
        val sideways = maxWidth > maxHeight && maxHeight < 560.dp
        val sheet =
            Modifier.safeDrawingPadding()
                .padding(Space.lg)
                .widthIn(
                    max =
                        when {
                            sideways -> 760.dp
                            expanded -> DIALOG_WIDTH_EXPANDED
                            else -> 470.dp
                        }
                )
                .fillMaxWidth()
                .heightIn(max = maxHeight)
                .graphicsLayer {
                    alpha = amount
                    translationY = (1f - amount) * 10.dp.toPx()
                }
                .floatingShadow(RoundedCornerShape(Dim.radiusLg))
                .clip(RoundedCornerShape(Dim.radiusLg))
                .background(Ink.paper)
                .verticalScroll(rememberScrollState())
                .padding(if (sideways) Space.lg else Space.xl)

        @Composable
        fun Celebration(compact: Boolean) {
            val art = if (compact) 84.dp else 106.dp
            Box(
                Modifier.size(
                    width = if (compact) 150.dp else 180.dp,
                    height = if (compact) 92.dp else 114.dp,
                ),
                contentAlignment = Alignment.Center,
            ) {
                // A quiet glow gives the earned badge a stage without turning the result into a
                // game splash.
                Box(
                    Modifier.size(art * .9f)
                        .clip(RoundedCornerShape(50))
                        .background(Ink.glow.copy(alpha = .20f))
                )
                WorkshopArt(
                    WorkshopObject.Badge,
                    Modifier.size(art)
                        .align(if (vm.puffPuffOn) Alignment.CenterStart else Alignment.Center),
                )
                if (vm.puffPuffOn)
                    Mascot(
                        "cheer",
                        art * .83f,
                        Modifier.align(Alignment.BottomEnd),
                        celebrate = true,
                    )
            }
        }

        @Composable
        fun Score() {
            Txt(
                if (ui.stars == 3) "Brilliant build!" else "Lab complete",
                Type.displayLg,
                align = TextAlign.Center,
            )
            val xp by
                animateIntAsState(
                    if (shown || still) ui.stars * 10 else 0,
                    Motion.tween(420),
                )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.sm),
            ) {
                StarRow(ui.stars, 30.dp, reveal = true)
                Txt("+$xp XP", Type.number.copy(color = Ink.glowDark))
            }
            // Only say how stars are earned when one was missed, and say which one.
            if (ui.stars < 3)
                Txt(
                    if (ui.destroyed > 0) "Finish without breaking a part for the second star."
                    else "Use no hints and guess right first time for the third star.",
                    Type.caption,
                    Ink.muted,
                    align = TextAlign.Center,
                )
        }

        @Composable
        fun Takeaway() {
            Column(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(Dim.radiusMd))
                    .background(Ink.canvasWarm)
                    .border(Border.hairline, Ink.line, RoundedCornerShape(Dim.radiusMd))
                    .padding(Space.md),
                verticalArrangement = Arrangement.spacedBy(Space.xs),
            ) {
                Txt("THE TAKEAWAY", Type.label, Ink.muted)
                Txt(vm.lab.learned, Type.body, Ink.ink2)
            }
        }

        @Composable
        fun Actions() {
            // The usual order: the one primary action full width, the secondary actions sharing a
            // row under it.
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                WorkshopAction(
                    if (onNext != null) "Next lab" else "Back to workshop",
                    onNext ?: onBack,
                    Modifier.fillMaxWidth(),
                )
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Space.sm),
                ) {
                    QuietButton("Replay", { vm.restart() }, Modifier.weight(1f))
                    QuietButton(
                        if (ui.tidyLeft > 0) "Tidy up" else "Inspect build",
                        { vm.resultDismissed = true },
                        Modifier.weight(1f),
                    )
                }
            }
        }

        if (sideways) {
            Row(
                sheet,
                horizontalArrangement = Arrangement.spacedBy(Space.xl),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    Modifier.weight(.42f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Space.sm),
                ) {
                    Celebration(compact = true)
                    Score()
                }
                Column(
                    Modifier.weight(.58f),
                    verticalArrangement = Arrangement.spacedBy(Space.md),
                ) {
                    Takeaway()
                    Actions()
                }
            }
        } else {
            Column(
                sheet,
                verticalArrangement = Arrangement.spacedBy(Space.md),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Celebration(compact = false)
                Score()
                Takeaway()
                Actions()
            }
        }
    }
}
