package com.wanadolabs.ui.mascot

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wanadolabs.AppConfig
import com.wanadolabs.bundledBytes
import com.wanadolabs.data.decodeImage
import com.wanadolabs.ui.theme.Ink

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

/** The mascot: bobs gently, and grows a little when alarmed. Falls back to a drawn shape if a pose is missing. */
@Composable
fun Mascot(pose: String, size: Dp, modifier: Modifier = Modifier) {
    var image by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(pose) { image = MascotImages.load(pose) ?: MascotImages.load("calm") }
    val bob by rememberInfiniteTransition().animateFloat(-3f, 3f, infiniteRepeatable(tween(1200, easing = FastOutSlowInEasing), RepeatMode.Reverse))
    val scale by animateFloatAsState(if (pose == "alarm") 1.18f else 1f)
    Box(modifier.size(size).offset(y = bob.dp).graphicsLayer { scaleX = scale; scaleY = scale }) {
        val img = image
        if (img != null) Image(bitmap = img, contentDescription = AppConfig.MASCOT_NAME, modifier = Modifier.fillMaxSize())
        else Canvas(Modifier.fillMaxSize()) {
            val r = this.size.minDimension / 2
            drawCircle(Ink.brand, r * 0.9f)
            drawCircle(Ink.mint, r * 0.55f, center + Offset(0f, r * 0.35f))
            drawCircle(Ink.ink, r * 0.1f, center + Offset(-r * 0.3f, -r * 0.15f)); drawCircle(Ink.ink, r * 0.1f, center + Offset(r * 0.3f, -r * 0.15f))
        }
    }
}
