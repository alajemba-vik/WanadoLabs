package com.wanadolabs.ui.screens.lab.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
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
import com.wanadolabs.data.local.PreferencesManager
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.GlyphIcon
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.theme.Border
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Motion
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.rotate_dismiss
import wanadolabs.shared.generated.resources.rotate_hint

/**
 * A one-time chip on a phone held upright: the bench has more room sideways. It goes after a few
 * seconds, when tapped, or as soon as the phone is turned, and never comes back. Portrait still
 * works fully.
 */
@Composable
internal fun RotateHint(
    show: Boolean,
    rotated: Boolean,
    modifier: Modifier,
) {
    val prefs = koinInject<PreferencesManager>()
    var pending by remember { mutableStateOf(prefs.getString(ROTATE_HINT_KEY) != SEEN) }
    fun dismiss() {
        pending = false
        prefs.putString(ROTATE_HINT_KEY, SEEN)
    }
    // Turning the phone is the hint working: no need to show it again.
    LaunchedEffect(rotated) { if (rotated && pending) dismiss() }
    val visible = pending && show
    LaunchedEffect(visible) {
        if (visible) {
            delay(SHOWN_FOR)
            dismiss()
        }
    }
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn(Motion.tween(FADE)),
        exit = fadeOut(Motion.tween(FADE)),
    ) {
        Row(
            Modifier.clip(CircleShape)
                .background(Ink.surface)
                .border(Border.hairline, Ink.line, CircleShape)
                .clickable(
                    role = Role.Button,
                    onClickLabel = stringResource(Res.string.rotate_dismiss),
                ) {
                    dismiss()
                }
                .padding(horizontal = Space.lg, vertical = Space.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.sm),
        ) {
            GlyphIcon(Glyph.Rotate, ROTATE_GLYPH, Ink.brand)
            Txt(stringResource(Res.string.rotate_hint), Type.caption, Ink.brand)
        }
    }
}

private const val ROTATE_HINT_KEY = "hint.rotate-bench.v1"
private const val SEEN = "seen"
private val SHOWN_FOR = 6.seconds
private val FADE = 200.milliseconds
private val ROTATE_GLYPH = 22.dp
