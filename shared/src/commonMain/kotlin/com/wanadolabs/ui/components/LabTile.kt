package com.wanadolabs.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wanadolabs.data.model.LabInfo
import com.wanadolabs.data.model.LabProgress
import com.wanadolabs.ui.theme.Border
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Motion
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type

/** What a lab asks you to do, in one word, from the catalogue's activity tag. */
fun activityName(activity: String): String =
    when (activity) {
        "build" -> "Build"
        "identify" -> "Spot"
        "choose" -> "Choose"
        "free" -> "Free build"
        "tune" -> "Tune"
        "predict" -> "Predict"
        "measure" -> "Measure"
        "fix" -> "Fix"
        else -> "Lab"
    }

/**
 * One lab as a card, for wide screens where a list of text rows would leave most of the window
 * empty: the lab's place on the path, what kind of lab it is, its title and the stars earned. The
 * next lab is lit so the eye lands on it first.
 */
@Composable
fun LabTile(
    lab: LabInfo,
    stars: Int,
    isNext: Boolean,
    onOpen: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val focused by interaction.collectIsFocusedAsState()
    val lift by
        animateFloatAsState(
            if (!Motion.reduced && (hovered || focused)) 1f else 0f,
            tween(if (Motion.reduced) 0 else 150),
        )
    val shape = RoundedCornerShape(Dim.radiusCard)
    Column(
        modifier
            .heightIn(min = 132.dp)
            .graphicsLayer { translationY = -2.dp.toPx() * lift }
            .clip(shape)
            .background(if (isNext) Ink.brandLight.copy(alpha = .6f) else Ink.surface)
            .border(
                if (isNext) Border.outline else Border.hairline,
                if (isNext) Ink.forest.copy(alpha = .5f) else Ink.line.copy(alpha = .72f),
                shape,
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClickLabel = if (stars > 0) "Replay ${lab.title}" else "Open ${lab.title}",
            ) {
                onOpen(lab.id)
            }
            .padding(Space.lg),
        verticalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.sm),
        ) {
            LabNode(lab.order, stars > 0, isNext, 28.dp)
            Txt(
                activityName(lab.activity).uppercase(),
                Type.label,
                if (isNext) Ink.forest else Ink.muted,
                Modifier.weight(1f),
            )
            GlyphIcon(Glyph.ChevronRight, 16.dp, if (isNext) Ink.forest else Ink.muted)
        }
        Txt(lab.title, Type.bodyStrong, maxLines = 2)
        Spacer(Modifier.weight(1f, fill = false))
        when {
            stars > 0 -> StarRow(stars, 16.dp)
            isNext -> Txt("Up next", Type.caption, Ink.forest)
            else -> Box(Modifier.height(16.dp))
        }
    }
}

/**
 * A lab's node on its chapter's path: a check when done, lit when it is next, its number otherwise.
 */
@Composable
fun LabNode(order: Int, done: Boolean, isNext: Boolean, size: Dp = 30.dp) {
    Box(
        Modifier.size(size)
            .clip(CircleShape)
            .background(
                when {
                    done -> Ink.forest
                    isNext -> Ink.glow
                    else -> Ink.canvasWarm
                }
            )
            .border(
                Border.hairline,
                if (done || isNext) Color.Transparent else Ink.line,
                CircleShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (done) GlyphIcon(Glyph.Check, size * .48f, Ink.paper)
        else Txt(order.toString(), Type.label, if (isNext) Ink.forestEdge else Ink.muted)
    }
}

/** Lays [LabTile]s out in as many equal columns as fit at [minTile] each. */
@Composable
fun LabGrid(
    labs: List<LabInfo>,
    progress: LabProgress,
    nextId: String?,
    onOpen: (String) -> Unit,
    modifier: Modifier = Modifier,
    minTile: Dp = 240.dp,
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        // Three across at most: lab titles stay on one or two lines, and a chapter of six reads as
        // two even rows.
        val columns = ((maxWidth + Space.md) / (minTile + Space.md)).toInt().coerceIn(1, 3)
        Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
            labs.chunked(columns).forEach { row ->
                Row(
                    Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(Space.md),
                ) {
                    row.forEach { lab ->
                        LabTile(
                            lab,
                            progress.stars(lab.id),
                            lab.id == nextId,
                            onOpen,
                            Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}
