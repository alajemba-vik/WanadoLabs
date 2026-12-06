package com.wanadolabs.ui.screens.lab.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.wanadolabs.ui.components.CircleButton
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.PushButton
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.screens.lab.LabSession
import com.wanadolabs.ui.screens.lab.LabUi
import com.wanadolabs.ui.screens.lab.arranging
import com.wanadolabs.ui.theme.Border
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.action_back
import wanadolabs.shared.generated.resources.camera_fit_bench
import wanadolabs.shared.generated.resources.camera_zoom_in
import wanadolabs.shared.generated.resources.camera_zoom_out
import wanadolabs.shared.generated.resources.lab_options_arrange
import wanadolabs.shared.generated.resources.lab_options_title
import wanadolabs.shared.generated.resources.toolbar_arrange_hint
import wanadolabs.shared.generated.resources.toolbar_complete
import wanadolabs.shared.generated.resources.toolbar_done
import wanadolabs.shared.generated.resources.toolbar_progress

/**
 * The lab's top bar: one quiet dark rail in the lab's chrome colour with Back, the title over a
 * segment per step, then the tools. While the workspace is being arranged it says what is going on
 * and how, instead of the lab's progress. [roomy] screens show the zoom buttons all the time;
 * others offer "Fit bench" only once the camera has zoomed in.
 */
@Composable
internal fun LabToolbar(
    session: LabSession,
    ui: LabUi,
    roomy: Boolean,
    onBack: () -> Unit,
    onMore: () -> Unit,
) {
    val rail = RoundedCornerShape(Dim.radiusMd)
    Box(
        Modifier.fillMaxWidth().padding(horizontal = Space.sm, vertical = Space.xs),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.fillMaxWidth()
                .overBench()
                .clip(rail)
                .background(Ink.night)
                .border(Border.hairline, Ink.nightLine.copy(alpha = RAIL_EDGE_ALPHA), rail)
                .padding(Space.xxs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.xxs),
        ) {
            ToolbarButton(Res.string.action_back, Glyph.Back, onBack)
            Column(
                Modifier.weight(1f).padding(horizontal = Space.xs),
                verticalArrangement = Arrangement.spacedBy(Space.xxs),
            ) {
                if (session.arranging) {
                    Txt(
                        stringResource(Res.string.lab_options_arrange),
                        Type.button,
                        Ink.paper,
                        maxLines = 1,
                    )
                    Txt(
                        stringResource(Res.string.toolbar_arrange_hint),
                        Type.caption,
                        Ink.surfaceLine,
                        maxLines = 2,
                    )
                } else {
                    Txt(session.lab.title, Type.button, Ink.paper, maxLines = 2)
                    LabProgress(ui)
                }
            }
            ToolbarTools(session, roomy, onMore)
        }
    }
}

/**
 * The bar left in focus mode. It hides the title and steps, never the way out: Back stays where it
 * always is, with the same tools as the full bar.
 */
@Composable
internal fun FocusToolbar(
    session: LabSession,
    onBack: () -> Unit,
    onMore: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(start = Space.md, end = Space.md, top = Space.hud),
        horizontalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        ToolbarButton(Res.string.action_back, Glyph.Back, onBack)
        Spacer(Modifier.weight(1f))
        ToolbarTools(session, roomy = false, onMore)
    }
}

/** Done while arranging; otherwise the camera buttons that fit, then Lab options. */
@Composable
private fun RowScope.ToolbarTools(
    session: LabSession,
    roomy: Boolean,
    onMore: () -> Unit,
) {
    if (session.arranging) {
        PushButton(
            stringResource(Res.string.toolbar_done),
            session.workspace::finishArranging,
            fillOnCompact = false,
        )
        return
    }
    if (roomy) {
        ToolbarButton(Res.string.camera_zoom_in, Glyph.ZoomIn, session.director::zoomIn)
        ToolbarButton(Res.string.camera_zoom_out, Glyph.ZoomOut, session.director::zoomOut)
    }
    if (roomy || session.director.zoomedIn)
        ToolbarButton(Res.string.camera_fit_bench, Glyph.Frame, session::showOverview)
    ToolbarButton(Res.string.lab_options_title, Glyph.More, onMore)
}

/** A round button on the dark rail. */
@Composable
private fun ToolbarButton(
    label: StringResource,
    glyph: Glyph,
    onClick: () -> Unit,
) {
    CircleButton(
        stringResource(label),
        glyph,
        onClick,
        fill = Ink.night,
        color = Ink.paper,
        size = Dim.touch,
    )
}

/** "2 / 5" and a segment per step, or "Complete". */
@Composable
private fun LabProgress(ui: LabUi) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        // LabUi counts at least one step, so a lab without steps still reads "1 / 1".
        val total = ui.totalSteps
        val current = if (ui.completed) total else (ui.step + 1).coerceIn(1, total)
        Txt(
            if (ui.completed) stringResource(Res.string.toolbar_complete)
            else stringResource(Res.string.toolbar_progress, current, total),
            Type.caption,
            Ink.surfaceLine,
            maxLines = 1,
        )
        StepTrack(ui.step, total, ui.completed, Modifier.weight(1f))
    }
}

/**
 * Where the learner is in the lab: one short segment per step, done ones filled, the current one
 * lit. A lab with many steps falls back to a continuous bar.
 */
@Composable
private fun StepTrack(
    step: Int,
    total: Int,
    completed: Boolean,
    modifier: Modifier,
) {
    val fraction = if (completed) 1f else step.toFloat().div(total).coerceIn(0f, 1f)
    val segment = RoundedCornerShape(Dim.radiusSm)
    if (total > MAX_SEGMENTS) {
        Box(
            modifier
                .height(TRACK_HEIGHT)
                .progressSemantics(fraction)
                .clip(segment)
                .background(Ink.nightLine)
        ) {
            Box(Modifier.fillMaxWidth(fraction).height(TRACK_HEIGHT).background(Ink.glow))
        }
        return
    }
    Row(
        modifier.progressSemantics(fraction),
        horizontalArrangement = Arrangement.spacedBy(Space.xxs),
    ) {
        repeat(total) { index ->
            val color =
                when {
                    completed || index < step -> Ink.mint
                    index == step -> Ink.glow
                    else -> Ink.nightLine
                }
            Box(Modifier.weight(1f).height(TRACK_HEIGHT).clip(segment).background(color))
        }
    }
}

/** Labs with more steps than this get one continuous bar instead of a segment per step. */
private const val MAX_SEGMENTS = 12
private val TRACK_HEIGHT = 4.dp
private const val RAIL_EDGE_ALPHA = .7f
