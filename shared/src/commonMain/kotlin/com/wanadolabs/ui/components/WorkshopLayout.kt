package com.wanadolabs.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wanadolabs.ui.theme.Border
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Motion
import com.wanadolabs.ui.theme.Type
import androidx.compose.runtime.compositionLocalOf

/**
 * True on a phone held upright (narrower than 600dp). On compact screens buttons fill the width of the
 * card or panel they sit in; see [PushButton]. Provided once at the root of the app.
 */
val LocalCompact = compositionLocalOf { false }

/** Width below which the app treats the screen as a phone held upright. */
val COMPACT_WIDTH = 600.dp

/**
 * Every full screen outside a lab is a WorkshopPage: paper background edge to edge, content clear of the
 * notch and system bars, [Space.screen] side margins and [Space.section] between sections.
 */
@Composable
fun WorkshopPage(maxWidth: Dp = 1040.dp, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize().background(Ink.paper)) {
        Column(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState()).padding(horizontal = Space.screen, vertical = Space.screenTop),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                Modifier.widthIn(max = maxWidth).fillMaxWidth().padding(bottom = Space.xl),
                verticalArrangement = Arrangement.spacedBy(Space.section),
                content = content
            )
        }
    }
}

@Composable
fun WorkshopHeader(title: String, onBack: () -> Unit, trailing: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.inline)
    ) {
        CircleButton("Back", Glyph.Back, onBack, fill = Ink.paper2)
        Txt(title, Type.title, modifier = Modifier.weight(1f))
        trailing()
    }
}

/** The one card style: surface fill, [Dim.radiusCard] corners, hairline border, no shadow. Never nest one in another. */
@Composable
fun WorkshopCard(
    modifier: Modifier = Modifier,
    tint: Color = Ink.surface,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(Dim.radiusCard)
    Column(
        modifier.clip(shape).background(tint).border(Border.hairline, Ink.line.copy(alpha = .72f), shape),
        content = content
    )
}

@Composable
fun BenchProgress(done: Int, total: Int, modifier: Modifier = Modifier) {
    val fraction = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0f
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        Txt("$done of $total labs complete", Type.caption, Ink.ink2)
        val shape = RoundedCornerShape(50)
        Box(Modifier.fillMaxWidth().height(6.dp).clip(shape).background(Ink.ink.copy(alpha = .13f)).progressSemantics(fraction)) {
            Box(Modifier.fillMaxWidth(fraction).height(6.dp).clip(shape).background(Ink.electricDark))
        }
    }
}

@Composable
fun WorkshopAction(label: String, action: () -> Unit, modifier: Modifier = Modifier, fillOnCompact: Boolean = true) {
    PushButton(label, action, modifier.widthIn(min = 116.dp), fillOnCompact = fillOnCompact)
}

/** The parent row supplies the switch role and handles input. */
@Composable
fun WorkshopSwitch(checked: Boolean) {
    val duration = if (Motion.reduced) 0 else 150
    val thumb by animateDpAsState(if (checked) 18.dp else 0.dp, tween(duration))
    val track by animateColorAsState(if (checked) Ink.forest else Ink.line, tween(duration))
    Box(Modifier.size(46.dp, 28.dp).clip(CircleShape).background(track), contentAlignment = Alignment.CenterStart) {
        Box(Modifier.offset(x = thumb).padding(Space.xs).size(20.dp).clip(CircleShape).background(Ink.surface))
    }
}
