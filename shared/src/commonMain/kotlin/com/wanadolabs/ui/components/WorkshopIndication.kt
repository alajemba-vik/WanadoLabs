package com.wanadolabs.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.HoverInteraction
import androidx.compose.foundation.interaction.Interaction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import com.wanadolabs.ui.theme.Border
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Motion
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.launch

/**
 * The app's own press highlight, used by every clickable through LocalIndication: a soft
 * brand-coloured wash with rounded corners that fades in on press and out on release, a lighter
 * wash on hover, and a brand ring for keyboard focus. With Reduce motion on, the wash appears and
 * goes at once. It replaces the platform's grey ripple, which looked foreign here.
 */
object WorkshopIndication : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode =
        Node(interactionSource)

    override fun equals(other: Any?) = other === this

    override fun hashCode() = WorkshopIndication::class.hashCode()

    private class Node(private val source: InteractionSource) : Modifier.Node(), DrawModifierNode {
        private val wash = Animatable(0f)
        private var hovered = false
        private var focused = false

        override fun onAttach() {
            coroutineScope.launch {
                val presses = mutableListOf<Interaction>()
                source.interactions.collect { interaction ->
                    when (interaction) {
                        is PressInteraction.Press -> presses += interaction
                        is PressInteraction.Release -> presses -= interaction.press
                        is PressInteraction.Cancel -> presses -= interaction.press
                        is HoverInteraction.Enter -> hovered = true
                        is HoverInteraction.Exit -> hovered = false
                        is FocusInteraction.Focus -> focused = true
                        is FocusInteraction.Unfocus -> focused = false
                    }
                    val target =
                        when {
                            presses.isNotEmpty() -> PRESSED
                            hovered -> HOVERED
                            else -> 0f
                        }
                    launch {
                        wash.animateTo(
                            target,
                            Motion.tween(if (target > wash.value) FADE_IN else FADE_OUT),
                        )
                    }
                    invalidateDraw()
                }
            }
        }

        override fun ContentDrawScope.draw() {
            drawContent()
            val radius = CornerRadius(Dim.radiusSm.toPx())
            if (wash.value > 0f)
                drawRoundRect(Ink.brand.copy(alpha = wash.value), cornerRadius = radius)
            if (focused)
                drawRoundRect(Ink.brand, cornerRadius = radius, style = Stroke(Border.focus.toPx()))
            if (wash.isRunning) invalidateDraw()
        }
    }

    private const val PRESSED = .12f
    private const val HOVERED = .05f
    private val FADE_IN = 90.milliseconds
    private val FADE_OUT = 220.milliseconds
}
