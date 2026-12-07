package com.wanadolabs.ui.screens.home.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.wanadolabs.data.model.LabInfo
import com.wanadolabs.ui.components.ElectronicsHero
import com.wanadolabs.ui.components.Eyebrow
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.GlyphIcon
import com.wanadolabs.ui.components.LocalExpanded
import com.wanadolabs.ui.components.LocalSideways
import com.wanadolabs.ui.components.NumberBadge
import com.wanadolabs.ui.components.PoweredWorkshopArt
import com.wanadolabs.ui.components.PushButton
import com.wanadolabs.ui.components.QuietButton
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopCard
import com.wanadolabs.ui.components.WorkshopLook
import com.wanadolabs.ui.components.twoDigits
import com.wanadolabs.ui.screens.home.NextLab
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.home_jump_in
import wanadolabs.shared.generated.resources.home_next_lab
import wanadolabs.shared.generated.resources.home_safety_note
import wanadolabs.shared.generated.resources.home_start_lab
import wanadolabs.shared.generated.resources.home_start_safety
import wanadolabs.shared.generated.resources.home_up_next
import wanadolabs.shared.generated.resources.tile_open_lab

/** From this width the hero puts its words beside the picture rather than under it. */
internal val TWO_COLUMN_WIDTH = 640.dp

/**
 * Home's one unmistakable destination: the next lab, large, with its workshop's picture. On a phone
 * the lab after it follows as a quiet preview, not a stack of pretend cards behind it. Before a
 * learner's first lab in a workshop it suggests the workshop's safety lab first, and offers to jump
 * straight into the lab instead.
 */
@Composable
fun HomeHero(next: NextLab, onOpenLab: (String) -> Unit) {
    val short = LocalSideways.current
    val fontScale = maxOf(1f, LocalDensity.current.fontScale / 1.3f)
    val workshop = next.workshop
    val lab = next.lab
    val look = WorkshopLook.forField(workshop.id)
    // Workshop colours distinguish the catalogue cards below; the hero takes its own tint.
    val heroTint = look.heroTint
    val start = HeroStart(lab, next.safety, onOpenLab)
    val eyebrow =
        stringResource(
            Res.string.home_next_lab,
            twoDigits(lab.order),
            look.title(workshop.title),
        )
    val blurb = next.chapter?.info?.let { it.blurb.ifBlank { it.title } }.orEmpty()
    // A workshop without a picture (one this app version doesn't know) shows the words alone.
    val powered = look.powered
    val art: (@Composable (Modifier) -> Unit)? =
        when {
            look.heroScene -> { modifier ->
                ElectronicsHero(modifier)
            }
            powered != null -> { modifier ->
                PoweredWorkshopArt(powered, lab.id, modifier, puffPeeks = true)
            }
            else -> null
        }
    Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        // A quieter, lighter hero surface gives the working illustration enough contrast without
        // adding generic product-card shadow everywhere else in the app.
        WorkshopCard(
            Modifier.fillMaxWidth(),
            tint = heroTint,
            brush = Brush.verticalGradient(listOf(heroTint, heroTint.copy(alpha = HERO_FADE))),
        ) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                if (maxWidth >= (if (short) 480.dp else TWO_COLUMN_WIDTH) * fontScale)
                    Row(
                        Modifier.fillMaxWidth()
                            .heightIn(min = if (short) 204.dp else HERO_MIN_HEIGHT),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        HeroCopy(
                            eyebrow,
                            lab.title,
                            blurb,
                            start,
                            Modifier.weight(1f).padding(if (short) Space.md else Space.xxxl),
                        )
                        art?.invoke(
                            Modifier.weight(if (short) 0.85f else ART_WEIGHT)
                                .height(if (short) 188.dp else SIDE_ART)
                                .padding(if (short) Space.sm else Space.lg)
                        )
                    }
                else
                    HeroStacked(eyebrow, art) { modifier ->
                        HeroCopy(null, lab.title, blurb, start, modifier)
                    }
            }
        }
        // On a wide screen the whole chapter follows as cards, which already shows what comes next.
        if (!LocalExpanded.current)
            next.upAfter?.let { after -> UpAfterThis(after) { onOpenLab(after.id) } }
    }
}

private const val HERO_FADE = .86f
private const val ART_WEIGHT = 1.15f
private val HERO_MIN_HEIGHT = 330.dp
private val SIDE_ART = 306.dp
private val STACKED_ART = 204.dp
private val STACKED_ART_WIDE = 250.dp

/**
 * A narrow hero: the eyebrow, then the picture, then [copy] (the title, blurb and Start button)
 * below it.
 */
@Composable
private fun HeroStacked(
    eyebrow: String,
    art: (@Composable (Modifier) -> Unit)?,
    copy: @Composable (Modifier) -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Eyebrow(
            eyebrow,
            Modifier.padding(start = Space.lg, end = Space.lg, top = Space.lg),
            Ink.brandDark,
        )
        // A desktop column beside the rail can be narrow, and still deserves a generous
        // illustration rather than the phone's compressed one.
        art?.invoke(
            Modifier.fillMaxWidth()
                .height(if (LocalExpanded.current) STACKED_ART_WIDE else STACKED_ART)
                .padding(horizontal = Space.lg, vertical = Space.sm)
        )
        copy(Modifier.fillMaxWidth().padding(start = Space.lg, end = Space.lg, bottom = Space.lg))
    }
}

/**
 * How the hero starts: the next [lab], or first the workshop's [safety] lab when it suggests one.
 */
private class HeroStart(val lab: LabInfo, val safety: LabInfo?, val open: (String) -> Unit)

/**
 * The next lab in words: its eyebrow (when the layout hasn't shown it already), title and blurb,
 * then how to start.
 */
@Composable
private fun HeroCopy(
    eyebrow: String?,
    title: String,
    blurb: String,
    start: HeroStart,
    modifier: Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        eyebrow?.let { Eyebrow(it, color = Ink.brand) }
        Txt(title, Type.displayXl)
        if (blurb.isNotBlank()) Txt(blurb, Type.body, Ink.ink2)
        val safety = start.safety
        if (safety == null)
            PushButton(
                stringResource(Res.string.home_start_lab),
                { start.open(start.lab.id) },
                Modifier.fillMaxWidth().padding(top = Space.sm),
                trailing = Glyph.ChevronRight,
            )
        else {
            PushButton(
                stringResource(Res.string.home_start_safety),
                { start.open(safety.id) },
                Modifier.fillMaxWidth().padding(top = Space.sm),
                trailing = Glyph.ChevronRight,
            )
            Txt(stringResource(Res.string.home_safety_note), Type.caption, Ink.ink2)
            QuietButton(
                stringResource(Res.string.home_jump_in, start.lab.order),
                { start.open(start.lab.id) },
                Modifier.fillMaxWidth(),
            )
        }
    }
}

/** The lab after the next one, as one quiet row. */
@Composable
private fun UpAfterThis(lab: LabInfo, onClick: () -> Unit) {
    WorkshopCard(Modifier.fillMaxWidth(), tint = Ink.surfaceMuted) {
        Row(
            Modifier.fillMaxWidth()
                .clickable(
                    role = Role.Button,
                    onClickLabel = stringResource(Res.string.tile_open_lab, lab.title),
                    onClick = onClick,
                )
                .padding(horizontal = Space.lg, vertical = Space.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            // A compact lesson-number badge, not a second navigation arrow.
            NumberBadge(
                twoDigits(lab.order),
                size = UP_NEXT_BADGE,
                color = Ink.brand,
                square = true,
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
                Eyebrow(stringResource(Res.string.home_up_next, twoDigits(lab.order)))
                Txt(lab.title, Type.bodyStrong)
            }
            GlyphIcon(Glyph.ChevronRight, Dim.icon, Ink.brand)
        }
    }
}

private val UP_NEXT_BADGE = 48.dp
