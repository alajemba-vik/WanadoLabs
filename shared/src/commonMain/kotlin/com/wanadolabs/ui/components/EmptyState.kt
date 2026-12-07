package com.wanadolabs.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type

/**
 * A deliberate empty-state composition: the original sculptural art, a concise heading, an
 * explanation and an optional next action. A narrow or tall space stacks them; a short wide space
 * can place the artwork beside the words. Compact in-card states remain small.
 */
@Composable
fun EmptyState(
    art: Illustration?,
    text: String,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    title: String? = null,
    sidewaysLayout: Boolean = false,
    action: (@Composable ColumnScope.() -> Unit)? = null,
) {
    BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val scale = maxOf(1f, LocalDensity.current.fontScale / 1.3f)
        val beside =
            sidewaysLayout &&
                LocalSideways.current &&
                !compact &&
                art != null &&
                maxWidth >= SIDE_BY_SIDE_WIDTH * scale
        if (beside && art != null) {
            Row(
                Modifier.widthIn(max = EMPTY_WIDE_WIDTH).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Space.xxl),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                WorkshopArt(art, Modifier.size(EMPTY_ART_SIDEWAYS))
                EmptyWords(
                    text,
                    title,
                    action,
                    Modifier.weight(1f),
                    TextAlign.Start,
                    compact = false,
                )
            }
        } else {
            Column(
                Modifier.widthIn(max = EMPTY_TEXT_WIDTH).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(if (compact) Space.sm else Space.lg),
            ) {
                if (art != null)
                    WorkshopArt(
                        art,
                        Modifier.size(
                            when {
                                compact -> EMPTY_ART_COMPACT
                                LocalSideways.current -> EMPTY_ART_SIDEWAYS
                                else -> EMPTY_ART
                            }
                        ),
                    )
                EmptyWords(
                    text,
                    title,
                    action,
                    Modifier.fillMaxWidth(),
                    TextAlign.Center,
                    compact,
                )
            }
        }
    }
}

@Composable
private fun EmptyWords(
    text: String,
    title: String?,
    action: (@Composable ColumnScope.() -> Unit)?,
    modifier: Modifier,
    align: TextAlign,
    compact: Boolean,
) {
    Column(
        modifier,
        horizontalAlignment =
            if (align == TextAlign.Center) Alignment.CenterHorizontally else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(if (compact) Space.xs else Space.sm),
    ) {
        if (title != null)
            Txt(
                title,
                if (compact) Type.bodyStrong else Type.title,
                Ink.ink,
                Modifier.fillMaxWidth(),
                align,
            )
        Txt(
            text,
            if (compact) Type.caption else Type.body,
            Ink.ink2,
            Modifier.fillMaxWidth(),
            align,
        )
        if (action != null) {
            Column(
                Modifier.fillMaxWidth().padding(top = Space.xs),
                horizontalAlignment =
                    if (align == TextAlign.Center) Alignment.CenterHorizontally
                    else Alignment.Start,
                verticalArrangement = Arrangement.spacedBy(Space.sm),
                content = action,
            )
        }
    }
}

/**
 * Centres a page state inside the real available content area, not the entire device. The floating
 * navigation stays clear and large text can scroll rather than clipping.
 */
@Composable
fun CenteredState(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(
        modifier.fillMaxSize().padding(bottom = LocalBottomBarSpace.current),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.widthIn(max = EMPTY_WIDE_WIDTH)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(vertical = Space.md),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Space.md),
            content = content,
        )
    }
}

private val EMPTY_ART = 184.dp
private val EMPTY_ART_SIDEWAYS = 120.dp
private val EMPTY_ART_COMPACT = 64.dp
private val EMPTY_TEXT_WIDTH = 420.dp
private val EMPTY_WIDE_WIDTH = 560.dp
private val SIDE_BY_SIDE_WIDTH = 460.dp
