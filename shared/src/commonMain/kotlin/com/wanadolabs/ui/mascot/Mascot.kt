package com.wanadolabs.ui.mascot

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wanadolabs.AppConfig
import com.wanadolabs.bundledBytes
import com.wanadolabs.data.decodeImage
import com.wanadolabs.ui.theme.Ink
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Puff-Puff's poses, loaded once from the files bundled with the app. */
object MascotImages {
    private val cache = HashMap<String, ImageBitmap?>()
    suspend fun load(pose: String): ImageBitmap? {
        if (pose in cache) return cache[pose]
        val img = try { decodeImage(bundledBytes("files/mascot/$pose.png")) } catch (e: Exception) { null }
        cache[pose] = img
        return img
    }
}

/** The mascot: bobs gently, and grows a little when alarmed. Falls back to a drawn shape only if a pose file is missing. */
@Composable
fun Mascot(pose: String, size: Dp, modifier: Modifier = Modifier) {
    var image by remember { mutableStateOf<ImageBitmap?>(null) }
    // The stand-in drawing is only for a pose that truly failed to load. Drawing it while the PNG is
    // still decoding made a brief green-and-coral blob flash on the loading screen.
    var missing by remember { mutableStateOf(false) }
    LaunchedEffect(pose) { image = MascotImages.load(pose) ?: MascotImages.load("calm"); missing = image == null }
    val motion = rememberInfiniteTransition(label = "puff-puff-motion")
    val bob by motion.animateFloat(-3f, 3f, infiniteRepeatable(tween(1200, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "puff-puff-bob")
    // A tiny, unhurried tilt makes Puff-Puff feel present between interactions without competing with
    // the build task. Taps still trigger the more obvious sparkle response in TappableMascot.
    val curiosity by motion.animateFloat(0f, 1f, infiniteRepeatable(tween(6200, easing = LinearEasing), RepeatMode.Restart), label = "puff-puff-curiosity")
    val tilt = sin(curiosity * (2f * PI.toFloat())) * 1.25f
    val scale by animateFloatAsState(if (pose == "alarm") 1.18f else 1f)
    val still = com.wanadolabs.ui.theme.Motion.reduced
    Box(modifier.size(size).offset(y = if (still) 0.dp else bob.dp).graphicsLayer { scaleX = scale; scaleY = scale; rotationZ = if (still) 0f else tilt }) {
        val img = image
        if (img != null) Image(bitmap = img, contentDescription = AppConfig.MASCOT_NAME, modifier = Modifier.fillMaxSize())
        else if (missing) Canvas(Modifier.fillMaxSize()) {
            val r = this.size.minDimension / 2
            drawCircle(Ink.brand, r * 0.9f)
            drawCircle(Ink.mint, r * 0.55f, center + Offset(0f, r * 0.35f))
            drawCircle(Ink.ink, r * 0.1f, center + Offset(-r * 0.3f, -r * 0.15f)); drawCircle(Ink.ink, r * 0.1f, center + Offset(r * 0.3f, -r * 0.15f))
        }
    }
}

/** A mascot tap earns a tiny friendly sparkle, never the rectangular ripple of a generic button. */
@Composable
fun TappableMascot(pose: String, size: Dp, onClick: () -> Unit, modifier: Modifier = Modifier) {
    var twinkle by remember { mutableStateOf(false) }
    val glow by animateFloatAsState(if (twinkle) 1f else 0f)
    LaunchedEffect(twinkle) { if (twinkle) { delay(440); twinkle = false } }
    Box(
        modifier.size(size).clip(CircleShape).clickable(
            interactionSource = remember { MutableInteractionSource() }, indication = null
        ) { twinkle = true; onClick() }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val c = center
            val r = this.size.minDimension
            if (glow > 0f) {
                drawCircle(Ink.electric.copy(alpha = 0.22f * glow), r * (0.52f + 0.32f * glow), c)
                repeat(4) { i ->
                    val angle = i * (PI.toFloat() / 2f) + 0.35f
                    drawCircle(Ink.star.copy(alpha = glow), r * 0.055f, Offset(c.x + cos(angle) * r * 0.42f, c.y + sin(angle) * r * 0.42f))
                }
            }
        }
        Mascot(pose, size)
    }
}
