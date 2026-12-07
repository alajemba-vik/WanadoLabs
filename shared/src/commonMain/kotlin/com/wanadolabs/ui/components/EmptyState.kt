package com.wanadolabs.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type

/**
 * Every empty list, shelf or feed in the app: a picture, centred, then centred words saying why it
 * is empty or where its things come from (under an optional [title]), and an optional [action]
 * under them. The picture is fitted, never cropped, and shorter on a phone held sideways. [compact]
 * is for an empty state inside a card (standings, a drawer): a smaller picture and tighter spacing.
 * The picture is still, so there is nothing to reduce for [com.wanadolabs.ui.theme.Motion.reduced].
 */
@Composable
fun EmptyState(
    art: Illustration,
    text: String,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    title: String? = null,
    action: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val sideways = LocalSideways.current
    val artHeight =
        when {
            compact -> EMPTY_ART_COMPACT
            sideways -> EMPTY_ART_SIDEWAYS
            else -> EMPTY_ART
        }
    Column(
        modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(if (compact) Space.sm else Space.lg),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        WorkshopArt(
            art,
            Modifier.fillMaxWidth()
                .padding(
                    top = if (compact || sideways) Space.xs else Space.lg,
                    start = Space.lg,
                    end = Space.lg,
                )
                .heightIn(max = artHeight),
        )
        Column(
            Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(Space.xs),
        ) {
            if (title != null)
                Txt(title, Type.title, Ink.ink, Modifier.fillMaxWidth(), TextAlign.Center)
            Txt(text, Type.body, Ink.ink2, Modifier.fillMaxWidth(), TextAlign.Center)
        }
        action?.invoke(this)
    }
}

/** The picture's height cap on a page. */
private val EMPTY_ART = 144.dp

/** The picture on a phone held sideways, where height is short. */
private val EMPTY_ART_SIDEWAYS = 88.dp

/** The picture inside a card. */
private val EMPTY_ART_COMPACT = 64.dp
