package com.wanadolabs.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import com.wanadolabs.ui.theme.Ink
import kotlin.math.PI
import kotlin.math.sin

/*
 * What the idle animations (IdleAnimation) add to a workshop's picture: an LED gone dark, the flash
 * and smoke as it blows, and the processor's glow. Sizes are shares of the picture's width, so they
 * hold at any size.
 */

/**
 * The LED's dome, [glass], dulled by [amount] (0 lit, 1 out): the picture redrawn there multiplied
 * by a dim amber, so it keeps its shape and shading but loses its light. Modulate multiplies the
 * alpha too, so the transparent picture around the dome stays transparent and nothing else darkens.
 */
internal fun DrawScope.drawUnlitGlass(
    bitmap: ImageBitmap,
    area: Rect,
    glass: Rect,
    amount: Float,
) {
    clipRect(glass.left, glass.top, glass.right, glass.bottom) {
        drawPicture(bitmap, area, amount, ColorFilter.tint(LED_UNLIT, BlendMode.Modulate))
    }
}

/** The burst of light as an LED blows, [amount] from 0 to 1, wider than its usual halo. */
internal fun DrawScope.drawBlowFlash(
    center: Offset,
    haloRadius: Float,
    amount: Float,
) {
    val radius = haloRadius * FLASH_REACH
    drawCircle(
        Brush.radialGradient(
            listOf(
                LED_HALO.copy(alpha = FLASH_STRENGTH * amount),
                Ink.glow.copy(alpha = FLASH_STRENGTH / 2f * amount),
                Color.Transparent,
            ),
            center,
            radius,
        ),
        radius,
        center,
        blendMode = BlendMode.Screen,
    )
}

/**
 * A thin wisp of smoke rising from [origin], [progress] from 0 to 1: a few soft puffs, one after
 * another, each growing and drifting as it rises, then thinning away.
 */
internal fun DrawScope.drawSmoke(
    origin: Offset,
    pictureWidth: Float,
    progress: Float,
) {
    val puffLife = 1f - PUFF_STAGGER * (SMOKE_PUFFS - 1)
    repeat(SMOKE_PUFFS) { index ->
        val puff = (progress - index * PUFF_STAGGER) / puffLife
        if (puff <= 0f || puff >= 1f) return@repeat
        val center =
            origin +
                Offset(
                    pictureWidth * SMOKE_DRIFT * sin(puff * PI.toFloat()),
                    -pictureWidth * SMOKE_RISE * puff,
                )
        val radius = pictureWidth * (PUFF_SIZE + PUFF_GROWTH * puff)
        val alpha = SMOKE_STRENGTH * smoothstep(puff / PUFF_FADE_IN) * (1f - smoothstep(puff))
        drawCircle(
            Brush.radialGradient(
                listOf(SMOKE.copy(alpha = alpha), Color.Transparent),
                center,
                radius,
            ),
            radius,
            center,
        )
    }
}

/** The processor's glow as it works, [amount] from 0 to 1. */
internal fun DrawScope.drawProcessorGlow(
    center: Offset,
    radius: Float,
    amount: Float,
) {
    drawCircle(
        Brush.radialGradient(
            listOf(PROCESSOR_LIGHT.copy(alpha = PROCESSOR_STRENGTH * amount), Color.Transparent),
            center,
            radius,
        ),
        radius,
        center,
        blendMode = BlendMode.Screen,
    )
}

/** How far the flash reaches, against the LED's usual halo, and how strong it is at its height. */
private const val FLASH_REACH = 1.6f
private const val FLASH_STRENGTH = .9f

// The wisp: how many puffs, how far apart they start (a share of the whole rise), how high and how
// far sideways they go, how big they start and grow, and how quickly each one appears.
private const val SMOKE_PUFFS = 3
private const val PUFF_STAGGER = .18f
private const val SMOKE_RISE = .16f
private const val SMOKE_DRIFT = .035f
private const val PUFF_SIZE = .02f
private const val PUFF_GROWTH = .04f
private const val PUFF_FADE_IN = .2f
private const val SMOKE_STRENGTH = .5f

private const val PROCESSOR_STRENGTH = .55f

// The illustrations' own colours: an LED's glass with no light in it, thin smoke, and the cool
// light of a busy chip.
private val LED_UNLIT = Color(0xFFB98A6E)
private val SMOKE = Color(0xFF9C93A8)
private val PROCESSOR_LIGHT = Color(0xFFE3FFF1)
