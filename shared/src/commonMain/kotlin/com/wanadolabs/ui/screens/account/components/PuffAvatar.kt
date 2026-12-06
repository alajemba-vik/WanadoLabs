package com.wanadolabs.ui.screens.account.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import com.wanadolabs.data.identity.Avatar
import com.wanadolabs.ui.mascot.PuffPortrait
import com.wanadolabs.ui.theme.AvatarPalette
import com.wanadolabs.ui.theme.Border
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.utils.radians
import kotlin.math.cos
import kotlin.math.sin
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.account_avatar_named
import wanadolabs.shared.generated.resources.account_avatar_yours

/**
 * A round avatar: a puff, Puff-Puff's cousin, in a colour of its own. Everyone in the community is
 * a puff; the colour comes from the account (so it stays the same on every device), and a person
 * who isn't signed in is an orange puff.
 */
@Composable
fun PuffAvatar(
    name: String?,
    size: Dp,
    modifier: Modifier = Modifier,
    seed: String? = null,
    avatar: Avatar? = null,
) {
    val tint =
        remember(seed, avatar) {
            val shift = avatar?.hueTurnDegrees ?: seed?.let(::puffHue)
            shift?.takeIf { it != 0f }?.let { ColorFilter.colorMatrix(puffColour(it)) }
        }
    val description =
        if (name != null) stringResource(Res.string.account_avatar_named, name)
        else stringResource(Res.string.account_avatar_yours)
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(avatar?.let { AvatarPalette.forAvatar(it).surface } ?: AVATAR_FILL)
            .border(Border.outline, Ink.surface, CircleShape)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        PuffPortrait(Modifier.size(size * PORTRAIT_SHARE), tint)
    }
}

private val AVATAR_FILL = Ink.brandLight.copy(alpha = .45f)
private const val PORTRAIT_SHARE = .96f

/**
 * Puff colours, as turns of Puff-Puff's blue around the colour wheel: orange, green, yellow,
 * purple, pink, red.
 */
private val PUFF_SHIFTS = floatArrayOf(160f, 260f, 200f, 60f, 100f, 130f)

/** One of [PUFF_SHIFTS], always the same for the same [seed] (a simple string hash). */
private fun puffHue(seed: String): Float {
    if (seed.isEmpty()) return PUFF_SHIFTS[0]
    val hash = seed.fold(7) { sum, char -> sum * 31 + char.code } and Int.MAX_VALUE
    return PUFF_SHIFTS[hash % PUFF_SHIFTS.size]
}

/**
 * Turns Puff-Puff's hues by [shift], then restores the vividness a hue turn loses (blue to orange
 * goes brown otherwise).
 */
private fun puffColour(shift: Float): ColorMatrix =
    ColorMatrix().apply {
        setToSaturation(1.7f)
        timesAssign(hueRotation(shift))
    }

/**
 * A colour matrix that turns hues by [degrees] and keeps brightness (the standard
 * luminance-preserving rotation).
 */
private fun hueRotation(degrees: Float): ColorMatrix {
    val angle = radians(degrees)
    val cosine = cos(angle)
    val sine = sin(angle)
    // How much red, green and blue each add to brightness (the standard luminance weights).
    val red = 0.213f
    val green = 0.715f
    val blue = 0.072f
    return ColorMatrix(
        floatArrayOf(
            red + cosine * (1 - red) + sine * (-red),
            green + cosine * (-green) + sine * (-green),
            blue + cosine * (-blue) + sine * (1 - blue),
            0f,
            0f,
            red + cosine * (-red) + sine * 0.143f,
            green + cosine * (1 - green) + sine * 0.140f,
            blue + cosine * (-blue) + sine * (-0.283f),
            0f,
            0f,
            red + cosine * (-red) + sine * (-(1 - red)),
            green + cosine * (-green) + sine * green,
            blue + cosine * (1 - blue) + sine * blue,
            0f,
            0f,
            0f,
            0f,
            0f,
            1f,
            0f,
        )
    )
}
