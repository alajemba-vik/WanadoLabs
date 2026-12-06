package com.wanadolabs.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.wanadolabs.data.model.UserLab
import com.wanadolabs.data.model.labId
import com.wanadolabs.data.pictureFrom
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.saved_lab_untitled
import wanadolabs.shared.generated.resources.tile_open_lab
import wanadolabs.shared.generated.resources.tile_saved_lab_place

/**
 * A lab someone made in Lab Studio, drawn as the same kind of tile as a workshop on Home: the
 * workshop's object on its tint, the title, where it belongs, the stars earned and a chevron. A
 * made lab is a lab like any other, so it should look like one rather than a line of text in a
 * list.
 */
@Composable
fun SavedLabTile(
    lab: UserLab,
    stars: Int,
    onOpenLab: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val look = WorkshopLook.forField(lab.field)
    val id = lab.labId
    val title = savedLabTitle(lab)
    val openLabel = stringResource(Res.string.tile_open_lab, title)
    // A made lab carries only its workshop's id, so an unknown workshop has no name to give here.
    val workshop = look.title(catalogTitle = "")
    val place =
        if (workshop.isEmpty()) "" else stringResource(Res.string.tile_saved_lab_place, workshop)
    WorkshopCard(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth()
                .heightIn(min = TILE_MIN_HEIGHT)
                .clickable(role = Role.Button, onClickLabel = openLabel) { onOpenLab(id) }
                .padding(horizontal = Space.md, vertical = Space.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            // The person's own picture when they gave the lab one; otherwise the workshop's object.
            val picture = remember(lab.picture) { pictureFrom(lab.picture) }
            ArtThumb(look, Modifier.size(ART_THUMB), picture)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
                Txt(title, Type.bodyStrong, maxLines = 2)
                val about = lab.blurb.ifBlank { place }
                if (about.isNotEmpty()) Txt(about, Type.caption, Ink.ink2, maxLines = 2)
                StarRow(stars, STARS, Modifier.padding(top = Space.xxs))
            }
            GlyphIcon(Glyph.ChevronRight, Dim.icon, Ink.brand)
        }
    }
}

private val TILE_MIN_HEIGHT = 84.dp
private val STARS = 14.dp

/** The title a made lab is shown with: its own, or "Untitled lab" when it has none. */
@Composable
fun savedLabTitle(lab: UserLab): String =
    lab.title.ifBlank { stringResource(Res.string.saved_lab_untitled) }
