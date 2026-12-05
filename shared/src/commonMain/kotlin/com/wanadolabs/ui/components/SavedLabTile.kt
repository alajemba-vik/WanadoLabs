package com.wanadolabs.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.wanadolabs.data.model.USER_LAB_PREFIX
import com.wanadolabs.data.model.UserLab
import com.wanadolabs.data.pictureFrom
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type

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
    val look = BenchLook.forField(lab.field)
    val id = USER_LAB_PREFIX + lab.id
    WorkshopCard(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth()
                .heightIn(min = 84.dp)
                .clickable(role = Role.Button, onClickLabel = "Open ${lab.title}") { onOpenLab(id) }
                .padding(horizontal = Space.md, vertical = Space.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            // The person's own picture when they gave the lab one; otherwise the workshop's object.
            val picture = remember(lab.picture) { pictureFrom(lab.picture) }
            Box(
                Modifier.size(64.dp, 56.dp)
                    .clip(RoundedCornerShape(Dim.radiusMd))
                    .background(look.tint),
                contentAlignment = Alignment.Center,
            ) {
                if (picture != null)
                    Image(picture, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                else WorkshopArt(look.objectArt, Modifier.size(56.dp, 46.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
                Txt(lab.title, Type.bodyStrong, maxLines = 2)
                Txt(
                    lab.blurb.ifBlank { "${look.nameForDisplay} · Lab Studio" },
                    Type.caption,
                    Ink.ink2,
                    maxLines = 2,
                )
                StarRow(stars, 14.dp, Modifier.padding(top = Space.xxs))
            }
            GlyphIcon(Glyph.ChevronRight, 20.dp, Ink.forest)
        }
    }
}
