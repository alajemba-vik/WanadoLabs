package com.wanadolabs.ui.screens.home.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.wanadolabs.data.model.LabProgress
import com.wanadolabs.data.model.WorkshopInfo
import com.wanadolabs.ui.components.ArtThumb
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.GlyphIcon
import com.wanadolabs.ui.components.LabCompletion
import com.wanadolabs.ui.components.LocalExpanded
import com.wanadolabs.ui.components.PoweredWorkshopArt
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopCard
import com.wanadolabs.ui.components.WorkshopLook
import com.wanadolabs.ui.components.WorkshopProgress
import com.wanadolabs.ui.components.lifted
import com.wanadolabs.ui.components.rememberLift
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.home_chapter_count
import wanadolabs.shared.generated.resources.home_explore
import wanadolabs.shared.generated.resources.home_workshop_size
import wanadolabs.shared.generated.resources.tile_chapter_done
import wanadolabs.shared.generated.resources.tile_lab_count
import wanadolabs.shared.generated.resources.tile_open_lab

/** Below this width two workshop cards side by side would squeeze their titles. */
private val NARROW_WIDTH = 320.dp

/**
 * The workshops, laid out for the room there is: large showcases side by side on a desktop, tiles
 * two by two on a wide column, illustrated cards side by side on a phone, and one column only when
 * the screen is truly narrow.
 */
@Composable
fun HomeWorkshops(
    workshops: List<WorkshopInfo>,
    progress: LabProgress,
    onOpenWorkshop: (String) -> Unit,
) {
    val wide = LocalExpanded.current
    val scale = maxOf(1f, LocalDensity.current.fontScale / 1.15f)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        when {
            wide && maxWidth >= TWO_COLUMN_WIDTH * scale ->
                Row(
                    Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(Space.lg),
                ) {
                    workshops.forEach { workshop ->
                        WorkshopShowcase(
                            workshop,
                            progress.doneIn(workshop.labs),
                            Modifier.weight(1f).fillMaxHeight(),
                        ) {
                            onOpenWorkshop(workshop.id)
                        }
                    }
                }
            maxWidth >= TWO_COLUMN_WIDTH * scale ->
                Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
                    workshops.chunked(2).forEach { pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                            pair.forEach { workshop ->
                                WorkshopTile(
                                    workshop,
                                    progress.doneIn(workshop.labs),
                                    Modifier.weight(1f),
                                ) {
                                    onOpenWorkshop(workshop.id)
                                }
                            }
                            if (pair.size == 1) Box(Modifier.weight(1f))
                        }
                    }
                }
            maxWidth < NARROW_WIDTH * scale ->
                Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
                    workshops.forEach { workshop ->
                        WorkshopTile(
                            workshop,
                            progress.doneIn(workshop.labs),
                            Modifier.fillMaxWidth(),
                        ) {
                            onOpenWorkshop(workshop.id)
                        }
                    }
                }
            // The approved phone composition introduces the workshops as illustrated objects side
            // by side.
            else ->
                Row(
                    Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(Space.md),
                ) {
                    workshops.forEach { workshop ->
                        WorkshopCompactCard(
                            workshop,
                            progress.doneIn(workshop.labs),
                            Modifier.weight(1f).fillMaxHeight(),
                        ) {
                            onOpenWorkshop(workshop.id)
                        }
                    }
                }
        }
    }
}

/** "3 chapters · 18 labs". */
@Composable
private fun workshopSize(workshop: WorkshopInfo): String =
    stringResource(
        Res.string.home_workshop_size,
        pluralStringResource(
            Res.plurals.home_chapter_count,
            workshop.chapters.size,
            workshop.chapters.size,
        ),
        pluralStringResource(Res.plurals.tile_lab_count, workshop.labs.size, workshop.labs.size),
    )

/**
 * A workshop as a large card for wide screens: its object big on its tint, then what it teaches.
 */
@Composable
private fun WorkshopShowcase(
    workshop: WorkshopInfo,
    done: Int,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val look = WorkshopLook.forField(workshop.id)
    val interaction = remember { MutableInteractionSource() }
    val lift = rememberLift(interaction)
    val name = look.title(workshop.title)
    WorkshopCard(modifier) {
        Column(Modifier.fillMaxWidth().opensWorkshop(interaction, name, onClick)) {
            look.powered?.let { powered ->
                Box(
                    Modifier.fillMaxWidth().height(SHOWCASE_STAGE).background(look.tint),
                    contentAlignment = Alignment.Center,
                ) {
                    PoweredWorkshopArt(
                        powered,
                        workshop.id,
                        Modifier.fillMaxWidth()
                            .height(SHOWCASE_ART)
                            .padding(horizontal = Space.xl)
                            .lifted(lift, rise = SHOWCASE_RISE, grow = SHOWCASE_GROW),
                    )
                }
            }
            Column(
                Modifier.fillMaxWidth().padding(Space.cardLg),
                verticalArrangement = Arrangement.spacedBy(Space.sm),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Txt(name, Type.displayLg, modifier = Modifier.weight(1f))
                    GlyphIcon(Glyph.ChevronRight, SHOWCASE_CHEVRON, Ink.brand)
                }
                Txt(workshop.blurb, Type.body, Ink.ink2)
                Txt(workshopSize(workshop), Type.caption, Ink.muted)
                LabCompletion(
                    done,
                    workshop.labs.size,
                    Modifier.fillMaxWidth().padding(top = Space.xs),
                )
            }
        }
    }
}

private val SHOWCASE_STAGE = 200.dp
private val SHOWCASE_ART = 176.dp
private val SHOWCASE_RISE = 4.dp
private const val SHOWCASE_GROW = .04f
private val SHOWCASE_CHEVRON = 22.dp

/**
 * Phone-sized workshop cards preserve the illustrated two-column discovery moment from the approved
 * home.
 */
@Composable
private fun WorkshopCompactCard(
    workshop: WorkshopInfo,
    done: Int,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val look = WorkshopLook.forField(workshop.id)
    val interaction = remember { MutableInteractionSource() }
    val name = look.title(workshop.title)
    val total = workshop.labs.size
    WorkshopCard(modifier.lifted(rememberLift(interaction)), tint = look.tint) {
        Column(
            Modifier.fillMaxWidth().opensWorkshop(interaction, name, onClick).padding(Space.md),
            verticalArrangement = Arrangement.spacedBy(Space.xs),
        ) {
            look.powered?.let { powered ->
                PoweredWorkshopArt(
                    powered,
                    workshop.id,
                    Modifier.fillMaxWidth().height(COMPACT_ART).padding(horizontal = Space.xs),
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.xxs),
            ) {
                Txt(name, Type.title, modifier = Modifier.weight(1f))
                GlyphIcon(Glyph.ChevronRight, Dim.iconSm, Ink.brand)
            }
            Txt(workshopSize(workshop), Type.caption, Ink.ink2, maxLines = 2)
            WorkshopProgress(
                done.toFloat() / total.coerceAtLeast(1),
                Modifier.fillMaxWidth().padding(top = Space.xxs),
            )
            Txt(
                if (done > 0) stringResource(Res.string.tile_chapter_done, done, total)
                else stringResource(Res.string.home_explore),
                Type.caption,
                if (done > 0) Ink.brand else Ink.mintDark,
            )
        }
    }
}

private val COMPACT_ART = 96.dp

/** A workshop as a row-shaped tile: its picture, its name and its progress. */
@Composable
private fun WorkshopTile(
    workshop: WorkshopInfo,
    done: Int,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val look = WorkshopLook.forField(workshop.id)
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val focused by interaction.collectIsFocusedAsState()
    val pressed by interaction.collectIsPressedAsState()
    val lift = rememberLift(interaction, sinkOnPress = true)
    val name = look.title(workshop.title)
    WorkshopCard(modifier) {
        Row(
            Modifier.fillMaxWidth()
                .heightIn(min = TILE_HEIGHT)
                .opensWorkshop(interaction, name, onClick)
                .background(
                    if (pressed || focused || hovered) look.tint.copy(alpha = HOVER_TINT)
                    else Ink.surface
                )
                .padding(horizontal = Space.md, vertical = Space.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            ArtThumb(
                look,
                Modifier.size(TILE_THUMB_W, TILE_THUMB_H),
                art = Modifier.lifted(lift, rise = TILE_RISE, grow = TILE_GROW, tilt = TILE_TILT),
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Txt(name, Type.title)
                // Progress earns space on every device. It gives the catalogue a useful visual
                // rhythm and means the learner does not have to parse a fraction to feel progress.
                if (!LocalExpanded.current) Txt(workshopSize(workshop), Type.caption, Ink.ink2)
                LabCompletion(
                    done,
                    workshop.labs.size,
                    Modifier.fillMaxWidth().padding(top = Space.xs),
                )
            }
            GlyphIcon(Glyph.ChevronRight, Dim.icon, Ink.brand)
        }
    }
}

private val TILE_HEIGHT = 92.dp
private val TILE_THUMB_W = 82.dp
private val TILE_THUMB_H = 68.dp
private val TILE_RISE = 2.5.dp
private const val TILE_GROW = .055f
private const val TILE_TILT = -4f
private const val HOVER_TINT = .34f

/**
 * The whole card opens the workshop named [name]. The card's own lift shows hover and press, so
 * there is no ripple.
 */
@Composable
private fun Modifier.opensWorkshop(
    interaction: MutableInteractionSource,
    name: String,
    onClick: () -> Unit,
): Modifier =
    clickable(
        interactionSource = interaction,
        indication = null,
        role = Role.Button,
        onClickLabel = stringResource(Res.string.tile_open_lab, name),
        onClick = onClick,
    )
