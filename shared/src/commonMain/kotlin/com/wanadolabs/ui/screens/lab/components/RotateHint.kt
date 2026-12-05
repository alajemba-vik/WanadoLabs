package com.wanadolabs.ui.screens.lab.components

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.GlyphIcon
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.theme.Border
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Motion
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type

/**
 * A one-time nudge on a phone held upright: the bench has more room sideways. It goes after a few
 * seconds, when tapped, or as soon as the phone is turned, and never comes back. Portrait still
 * works fully.
 */
@Composable
internal fun RotateHint(show: Boolean, rotated: Boolean, modifier: Modifier) {
    val prefs = org.koin.compose.koinInject<com.wanadolabs.data.local.PreferencesManager>()
    var pending by remember { mutableStateOf(prefs.getString(ROTATE_HINT_KEY) != "seen") }
    fun done() {
        pending = false
        prefs.putString(ROTATE_HINT_KEY, "seen")
    }
    // Turning the phone is the hint working: no need to show it again.
    LaunchedEffect(rotated) { if (rotated && pending) done() }
    val visible = pending && show
    LaunchedEffect(visible) {
        if (visible) {
            kotlinx.coroutines.delay(6000)
            done()
        }
    }
    androidx.compose.animation.AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn(tween(if (Motion.reduced) 0 else 200)),
        exit = fadeOut(tween(if (Motion.reduced) 0 else 200)),
    ) {
        val shape = RoundedCornerShape(50)
        Row(
            Modifier.clip(shape)
                .background(Ink.surface)
                .border(Border.hairline, Ink.line, shape)
                .clickable(role = Role.Button, onClickLabel = "Dismiss") { done() }
                .padding(horizontal = Space.lg, vertical = Space.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.sm),
        ) {
            GlyphIcon(Glyph.Rotate, 22.dp, Ink.forest)
            Txt("Turn your phone sideways for a bigger bench", Type.caption, Ink.forest)
        }
    }
}

internal const val ROTATE_HINT_KEY = "hint.rotate-bench.v1"
