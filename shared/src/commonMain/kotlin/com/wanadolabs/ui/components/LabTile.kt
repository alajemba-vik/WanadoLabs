package com.wanadolabs.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wanadolabs.core.lab.LabActivity
import com.wanadolabs.data.model.LabInfo
import com.wanadolabs.data.model.LabProgress
import com.wanadolabs.ui.theme.Border
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.tile_activity_build
import wanadolabs.shared.generated.resources.tile_activity_choose
import wanadolabs.shared.generated.resources.tile_activity_fix
import wanadolabs.shared.generated.resources.tile_activity_free
import wanadolabs.shared.generated.resources.tile_activity_identify
import wanadolabs.shared.generated.resources.tile_activity_lab
import wanadolabs.shared.generated.resources.tile_activity_measure
import wanadolabs.shared.generated.resources.tile_activity_predict
import wanadolabs.shared.generated.resources.tile_activity_tune
import wanadolabs.shared.generated.resources.tile_open_lab
import wanadolabs.shared.generated.resources.tile_replay_lab
import wanadolabs.shared.generated.resources.tile_up_next

/**
 * What a lab asks you to do, in one word, from the catalogue's activity tag. A tag this version
 * does not know (from a newer lab pack) is shown as plain "Lab".
 */
fun activityName(activity: String): StringResource =
    when (LabActivity.of(activity)) {
        LabActivity.BUILD -> Res.string.tile_activity_build
        LabActivity.IDENTIFY -> Res.string.tile_activity_identify
        LabActivity.CHOOSE -> Res.string.tile_activity_choose
        LabActivity.FREE -> Res.string.tile_activity_free
        LabActivity.TUNE -> Res.string.tile_activity_tune
        LabActivity.PREDICT -> Res.string.tile_activity_predict
        LabActivity.MEASURE -> Res.string.tile_activity_measure
        LabActivity.FIX -> Res.string.tile_activity_fix
        null -> Res.string.tile_activity_lab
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
    val shape = RoundedCornerShape(Dim.radiusCard)
    // The next lab is drawn as selected, with its labels in the brand colour.
    val label = if (isNext) Ink.brand else Ink.muted
    val openLabel =
        stringResource(
            if (stars > 0) Res.string.tile_replay_lab else Res.string.tile_open_lab,
            lab.title,
        )
    Column(
        modifier
            .heightIn(min = TILE_MIN_HEIGHT)
            .hoverLift(interaction)
            .clip(shape)
            .then(
                if (isNext)
                    Modifier.background(Ink.selectedFill)
                        .border(Border.outline, Ink.selectedLine, shape)
                else Modifier.background(Ink.surface).border(Border.hairline, Ink.cardLine, shape)
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClickLabel = openLabel,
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
            LabNode(lab.order, stars > 0, isNext, TILE_NODE)
            Eyebrow(stringResource(activityName(lab.activity)), Modifier.weight(1f), label)
            GlyphIcon(Glyph.ChevronRight, Dim.iconSm, label)
        }
        Txt(lab.title, Type.bodyStrong, maxLines = 2)
        Spacer(Modifier.weight(1f, fill = false))
        when {
            stars > 0 -> StarRow(stars, TILE_STARS)
            isNext -> Txt(stringResource(Res.string.tile_up_next), Type.caption, Ink.brand)
            // An unplayed lab keeps the stars' line, so every tile in a row ends level.
            else -> StarRow(0, TILE_STARS, Modifier.alpha(0f).clearAndSetSemantics {})
        }
    }
}

private val TILE_MIN_HEIGHT = 132.dp
private val TILE_NODE = 28.dp
private val TILE_STARS = 16.dp

/** The usual size of a [LabNode]. */
private val LAB_NODE = 30.dp

/**
 * A lab's node on its chapter's path: a check when done, lit when it is next, its number otherwise.
 */
@Composable
fun LabNode(
    order: Int,
    done: Boolean,
    isNext: Boolean,
    size: Dp = LAB_NODE,
) {
    Box(
        Modifier.size(size)
            .clip(CircleShape)
            .background(
                when {
                    done -> Ink.brand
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
        if (done) GlyphIcon(Glyph.Check, size * CHECK_SHARE, Ink.paper)
        else Txt(order.toString(), Type.label, if (isNext) Ink.brandDark else Ink.muted)
    }
}

/** How much of a [LabNode] its check fills. */
private const val CHECK_SHARE = .48f

/** Lays [LabTile]s out in as many equal columns as fit at [MIN_TILE_WIDTH] each. */
@Composable
fun LabGrid(
    labs: List<LabInfo>,
    progress: LabProgress,
    nextId: String?,
    onOpen: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        // Three across at most: lab titles stay on one or two lines, and a chapter of six reads as
        // two even rows.
        val columns = ((maxWidth + Space.md) / (MIN_TILE_WIDTH + Space.md)).toInt().coerceIn(1, 3)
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

private val MIN_TILE_WIDTH = 240.dp
