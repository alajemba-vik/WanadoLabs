package com.wanadolabs.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.wanadolabs.bundledBytes
import com.wanadolabs.data.decodeImage
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Motion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Purpose-made editorial art for the product surfaces. This deliberately sits apart from the
 * interactive bench renderer: a welcome surface can be warm and tactile without pretending to be
 * a live circuit diagram.
 */
enum class WorkshopObject(val file: String) {
    Circuit("electronics_hero_v1.png"),
    Computer("computer.png"),
    Meter("meter.png"),
    Badge("badge.png")
}

enum class BenchLook(val nameForDisplay: String, val objectArt: WorkshopObject, val tint: Color) {
    Electronics("Electronics", WorkshopObject.Circuit, Color(0xFFF6E8CA)),
    Computer("Build a PC", WorkshopObject.Computer, Color(0xFFDFEDE7));

    companion object {
        fun forField(id: String): BenchLook = if (id == "hardware") Computer else Electronics
    }
}

@Composable
fun WorkshopArt(
    art: WorkshopObject,
    modifier: Modifier = Modifier,
    description: String? = null,
    powerOnKey: String? = null
) {
    var image by remember(art) { mutableStateOf(artCache[art]) }
    LaunchedEffect(art) {
        if (image == null) {
            try {
                image = decodeImage(bundledBytes("files/illustrations/${art.file}"))
                image?.let { artCache[art] = it }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // The headings and controls remain available if decorative art cannot load.
            }
        }
    }
    Box(modifier) {
        image?.let { bitmap ->
            Image(bitmap, description, Modifier.matchParentSize(), contentScale = ContentScale.Fit)
            if (powerOnKey != null && art == WorkshopObject.Circuit) {
                // This is the settled, lit state; it remains visible in reduced-motion mode too.
                Canvas(Modifier.matchParentSize()) {
                    val scale = minOf(size.width / bitmap.width, size.height / bitmap.height)
                    val width = bitmap.width * scale
                    val height = bitmap.height * scale
                    val origin = Offset((size.width - width) / 2, (size.height - height) / 2)
                    val light = origin + Offset(width * .355f, height * .38f)
                    val haloRadius = width * .27f
                    val coreRadius = width * .105f
                    val amber = Color(0xFF0F5A23)
                    drawCircle(
                        Brush.radialGradient(listOf(amber.copy(alpha = .18f), amber.copy(alpha = .055f), Color.Transparent), light, haloRadius),
                        haloRadius, light, blendMode = BlendMode.Screen
                    )
                    drawCircle(
                        Brush.radialGradient(listOf(Color(0xFFFFF7D6).copy(alpha = .35f), Color(0xFFFFF7D6).copy(alpha = .08f), Color.Transparent), light, coreRadius),
                        coreRadius, light, blendMode = BlendMode.Plus
                    )
                }
            }
            if (powerOnKey != null && !Motion.reduced) {
                val power = remember(powerOnKey, art) { Animatable(0f) }
                LaunchedEffect(power) {
                    delay(240)
                    power.animateTo(1f, tween(1410))
                }
                Canvas(Modifier.matchParentSize()) {
                    val phase = power.value
                    val scale = minOf(size.width / bitmap.width, size.height / bitmap.height)
                    val width = bitmap.width * scale
                    val height = bitmap.height * scale
                    val origin = Offset((size.width - width) / 2, (size.height - height) / 2)
                    if (art == WorkshopObject.Circuit) {
                        val light = origin + Offset(width * .355f, height * .38f)
                        val radius = width * .16f
                        if (phase <= 0f || phase >= 1f) return@Canvas
                        val level = sin(phase * PI).toFloat()
                        drawCircle(
                            Brush.radialGradient(listOf(Ink.glow.copy(alpha = .82f * level), Ink.glow.copy(alpha = .26f * level), Color.Transparent), light, radius),
                            radius, light, blendMode = BlendMode.Screen
                        )
                    } else if (art == WorkshopObject.Computer) {
                        val hub = origin + Offset(width * .326f, height * .524f)
                        clipPath(Path().apply { addOval(Rect(center = hub, radius = width * .052f)) }) {
                            rotate(720f * phase, hub) {
                                drawImage(bitmap, dstOffset = IntOffset(origin.x.roundToInt(), origin.y.roundToInt()),
                                    dstSize = IntSize(width.roundToInt(), height.roundToInt()))
                            }
                        }
                    }
                }
            }
        }
    }
}

private val artCache = mutableMapOf<WorkshopObject, ImageBitmap>()
