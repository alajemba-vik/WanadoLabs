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
import com.wanadolabs.ui.mascot.PuffPortrait
import com.wanadolabs.ui.theme.Border
import com.wanadolabs.ui.theme.Ink
import kotlin.math.PI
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
fun PuffAvatar(name: String?, size: Dp, modifier: Modifier = Modifier, seed: String? = null) {
    val tint = remember(seed) { seed?.let { ColorFilter.colorMatrix(puffColour(puffHue(it))) } }
    val description =
        if (name != null) stringResource(Res.string.account_avatar_named, name)
        else stringResource(Res.string.account_avatar_yours)
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(AVATAR_FILL)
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

private fun puffHue(seed: String?): Float =
    if (seed.isNullOrEmpty()) PUFF_SHIFTS[0]
    else PUFF_SHIFTS[(seed.fold(7) { h, c -> h * 31 + c.code } and 0x7fffffff) % PUFF_SHIFTS.size]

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
    val r = degrees * PI.toFloat() / 180f
    val c = cos(r)
    val s = sin(r)
    val lr = 0.213f
    val lg = 0.715f
    val lb = 0.072f
    return ColorMatrix(
        floatArrayOf(
            lr + c * (1 - lr) + s * (-lr),
            lg + c * (-lg) + s * (-lg),
            lb + c * (-lb) + s * (1 - lb),
            0f,
            0f,
            lr + c * (-lr) + s * 0.143f,
            lg + c * (1 - lg) + s * 0.140f,
            lb + c * (-lb) + s * (-0.283f),
            0f,
            0f,
            lr + c * (-lr) + s * (-(1 - lr)),
            lg + c * (-lg) + s * lg,
            lb + c * (1 - lb) + s * lb,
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
