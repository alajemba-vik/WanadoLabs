package com.wanadolabs.ui.screens.pathway

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.wanadolabs.data.model.FieldInfo
import com.wanadolabs.data.model.LabInfo
import com.wanadolabs.data.model.ProjectInfo
import com.wanadolabs.di.AppModule
import com.wanadolabs.ui.components.BenchLook
import com.wanadolabs.ui.components.BenchProgress
import com.wanadolabs.ui.components.StarRow
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopAction
import com.wanadolabs.ui.components.WorkshopArt
import com.wanadolabs.ui.components.WorkshopCard
import com.wanadolabs.ui.components.WorkshopHeader
import com.wanadolabs.ui.components.WorkshopPage
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Motion
import com.wanadolabs.ui.theme.Type
import com.wanadolabs.utils.megabytes

@Composable
fun PathwayScreen(fieldId: String, onBack: () -> Unit, onOpenLab: (String) -> Unit) {
    val field = AppModule.content.catalog?.field(fieldId)
    val progress = AppModule.progress
    val labs = field?.labs.orEmpty().sortedBy { it.order }
    val next = labs.firstOrNull { !progress.completed(it.id) }
    val chapters = field?.projects.orEmpty()
    var openChapter by rememberSaveable(fieldId) { mutableStateOf<String?>(null) }

    WorkshopPage {
        WorkshopHeader("Workshop", onBack)
        if (field == null || labs.isEmpty()) {
            Txt("No labs are available at this bench yet.", Type.body)
        } else {
            val look = BenchLook.forField(fieldId)
            val done = labs.size - labs.count { !progress.completed(it.id) }
            val chaptersContent: @Composable () -> Unit = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Txt("Chapters", Type.displayLg)
                    chapters.forEachIndexed { index, chapter ->
                        ChapterCard(chapter, index + 1, chapter.id == openChapter, next?.id, onOpenLab) {
                            openChapter = if (openChapter == chapter.id) null else chapter.id
                        }
                    }
                }
            }
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                if (maxWidth >= 760.dp) {
                    Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        Column(Modifier.weight(.9f)) { BenchOverview(field, look, done, next, onOpenLab) }
                        Column(Modifier.weight(1.1f)) { chaptersContent() }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(22.dp)) {
                        BenchOverview(field, look, done, next, onOpenLab)
                        chaptersContent()
                    }
                }
            }
        }
    }
}

@Composable
private fun BenchOverview(field: FieldInfo, look: BenchLook, done: Int, next: LabInfo?, onOpenLab: (String) -> Unit) {
    WorkshopCard(Modifier.fillMaxWidth(), tint = look.tint) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(15.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Txt(look.nameForDisplay, Type.displayLg)
                    Txt(field.blurb, Type.caption, Ink.ink2)
                }
                WorkshopArt(look.objectArt, Modifier.weight(.65f).height(95.dp))
            }
            BenchProgress(done, field.labs.size, Modifier.fillMaxWidth())
            if (next != null) {
                WorkshopCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Txt("NEXT LAB", Type.label, Ink.forest)
                        Txt(next.title, Type.title)
                        WorkshopAction("Start lab", { onOpenLab(next.id) })
                    }
                }
            }
        }
    }
}

@Composable
private fun ChapterCard(
    chapter: ProjectInfo,
    number: Int,
    expanded: Boolean,
    nextLabId: String?,
    onOpenLab: (String) -> Unit,
    onToggle: () -> Unit
) {
    val labs = chapter.labs.sortedBy { it.order }
    val progress = AppModule.progress
    val done = labs.count { progress.completed(it.id) }
    WorkshopCard(Modifier.fillMaxWidth().animateContentSize(tween(if (Motion.reduced) 0 else 200))) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 65.dp)
                .semantics { stateDescription = if (expanded) "Expanded" else "Collapsed" }
                .clickable(role = Role.Button, onClickLabel = if (expanded) "Hide labs" else "Show labs", onClick = onToggle)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val allDone = done > 0 && done == labs.size
            Box(
                Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).background(if (allDone) Ink.goodLight else Ink.paper2),
                contentAlignment = Alignment.Center
            ) { Txt(if (allDone) "✓" else number.toString().padStart(2, '0'), Type.formula, Ink.forest) }
            Column(Modifier.weight(1f)) {
                Txt(chapter.title, Type.bodyStrong)
                Txt(if (done == 0) "${labs.size} labs" else "$done of ${labs.size} complete", Type.caption, Ink.muted)
            }
            Txt(if (expanded) "−" else "+", Type.title, Ink.forest)
        }
        if (expanded) {
            Column(Modifier.fillMaxWidth().padding(start = 13.dp, end = 13.dp, bottom = 13.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Txt(chapter.blurb, Type.caption, Ink.ink2, Modifier.padding(horizontal = 3.dp))
                val download = AppModule.content.downloadSize(chapter.pack)
                if (download > 0) Txt("${megabytes(download)} download · available offline after download", Type.caption, Ink.muted)
                labs.forEach { lab ->
                    val stars = progress.stars(lab.id)
                    val isNext = lab.id == nextLabId
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp))
                            .background(if (isNext) Ink.goodLight.copy(alpha = .57f) else Ink.canvasWarm)
                            .clickable(role = Role.Button, onClickLabel = "Open lab") { onOpenLab(lab.id) }
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        Txt(lab.order.toString().padStart(2, '0'), Type.formula, Ink.forest)
                        Txt(lab.title, Type.bodyStrong, modifier = Modifier.weight(1f))
                        when {
                            stars > 0 -> StarRow(stars, 15.dp, Modifier.semantics { stateDescription = "$stars of 3 stars" })
                            isNext -> Txt("Start ›", Type.caption, Ink.forest)
                            else -> Txt("›", Type.title, Ink.muted)
                        }
                    }
                }
            }
        }
    }
}
