package com.wanadolabs.ui.screens.pathway

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.wanadolabs.data.model.LabInfo
import com.wanadolabs.data.model.ProjectInfo
import com.wanadolabs.di.AppModule
import com.wanadolabs.ui.components.CircleButton
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.QuietButton
import com.wanadolabs.ui.components.StarRow
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.mascot.Mascot
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Type
import com.wanadolabs.ui.theme.floatingShadow
import com.wanadolabs.ui.theme.raisedShadow
import com.wanadolabs.utils.fixed
import kotlinx.coroutines.launch

@Composable
fun PathwayScreen(fieldId: String, onBack: () -> Unit, onOpenLab: (String) -> Unit) {
    val content = AppModule.content
    val progress = AppModule.progress
    val field = content.catalog?.field(fieldId)
    val scope = rememberCoroutineScope()
    var downloading by remember { mutableStateOf<String?>(null) }
    var fraction by remember { mutableStateOf(0f) }
    var error by remember { mutableStateOf("") }
    val labs = field?.labs.orEmpty().sortedBy { it.order }
    val nextId = labs.firstOrNull { !progress.completed(it.id) }?.id

    fun open(lab: LabInfo) {
        if (content.isReady(lab.pack)) { onOpenLab(lab.id); return }
        if (downloading != null) return
        downloading = lab.pack; fraction = 0f; error = ""
        scope.launch {
            try { content.ensure(lab.pack) { fraction = it }; downloading = null; onOpenLab(lab.id) }
            catch (e: Exception) { error = e.message ?: "The download failed."; downloading = null }
        }
    }

    Box(Modifier.fillMaxSize().background(Ink.paper)) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CircleButton("Back", Glyph.Back, onBack, fill = Ink.paper2)
                Column {
                    Txt(field?.title ?: "", Type.displayLg)
                    Txt("${labs.count { progress.completed(it.id) }} of ${labs.size} labs done", Type.caption, Ink.muted)
                }
            }
            field?.projects?.forEach { p -> ProjectRow(p, nextId, { id -> progress.stars(id) }, { lab -> lab.id == nextId || progress.completed(lab.id) }, ::open) }
        }
        val pack = downloading
        if (pack != null || error.isNotEmpty()) Box(Modifier.fillMaxSize().background(Ink.ink.copy(alpha = 0.55f)).clickable(enabled = false) {}, contentAlignment = Alignment.Center) {
            Column(
                Modifier.width(360.dp).floatingShadow(RoundedCornerShape(Dim.radiusLg)).clip(RoundedCornerShape(Dim.radiusLg)).background(Ink.paper).padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Mascot(if (error.isEmpty()) "focus" else "burned", 84.dp)
                if (error.isEmpty()) {
                    val mb = (content.pack(pack ?: "")?.bytes ?: 0L) / 1_048_576.0
                    Txt("Fetching these labs (${fixed(mb, 1)} MB)", Type.bodyStrong, align = TextAlign.Center)
                    Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(Ink.paper2)) {
                        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(10.dp).background(Ink.brand))
                    }
                    Txt("After this they work without a connection.", Type.caption, Ink.muted, align = TextAlign.Center)
                } else {
                    Txt(error, Type.body, align = TextAlign.Center)
                    QuietButton("Close", { error = "" }, Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun ProjectRow(project: ProjectInfo, nextId: String?, stars: (String) -> Int, unlocked: (LabInfo) -> Boolean, onOpen: (LabInfo) -> Unit) {
    Column(Modifier.fillMaxWidth().raisedShadow(RoundedCornerShape(Dim.radiusLg)).clip(RoundedCornerShape(Dim.radiusLg)).background(Ink.paper2).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Txt(project.title, Type.title)
        Txt(project.blurb, Type.caption, Ink.muted)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            project.labs.sortedBy { it.order }.forEach { lab ->
                val open = unlocked(lab)
                val isNext = lab.id == nextId
                Column(Modifier.width(96.dp).then(if (open) Modifier.clickable { onOpen(lab) } else Modifier), horizontalAlignment = Alignment.CenterHorizontally) {
                    val pulse by rememberInfiniteTransition().animateFloat(
                        1f, if (isNext) 1.08f else 1f,
                        infiniteRepeatable(tween(650, easing = FastOutSlowInEasing), RepeatMode.Reverse)
                    )
                    Box(
                        Modifier.size(64.dp).scale(pulse).then(if (open) Modifier.raisedShadow(CircleShape) else Modifier)
                            .clip(CircleShape).background(if (isNext) Ink.pop else if (open) Ink.brand else Ink.line),
                        contentAlignment = Alignment.Center
                    ) { Txt(if (open) lab.order.toString() else "•", Type.displayLg, if (isNext) Ink.ink else if (open) Ink.paper else Ink.muted) }
                    StarRow(stars(lab.id), 14.dp, Modifier.padding(top = 4.dp))
                    Txt(lab.title, Type.caption, if (open) Ink.ink else Ink.muted, Modifier.padding(top = 2.dp), align = TextAlign.Center, maxLines = 2)
                }
            }
        }
    }
}
