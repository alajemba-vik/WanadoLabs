package com.wanadolabs.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import kotlin.time.Duration.Companion.milliseconds
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.action_close

/**
 * Dialogs and sheets: phone width on a phone, a little more on a tablet or a phone held sideways,
 * and room to breathe in a desktop window, where a phone-sized sheet looked lost. On a desktop
 * [WorkshopDialog] also draws the sheet [com.wanadolabs.ui.theme.Dim.DIALOG_WIDE] times bigger.
 */
val DIALOG_WIDTH = 416.dp
val DIALOG_WIDTH_MEDIUM = 480.dp
val DIALOG_WIDTH_DESKTOP = 640.dp

/** A sheet over the bench on a desktop (the lab's result), kept narrower so the bench shows. */
val DIALOG_WIDTH_EXPANDED = 560.dp

/**
 * The app's dialog: a warm sheet with a title and a close button, holding white grouped lists or
 * text and [DialogActions]. It scrolls when the window is short.
 */
@Composable
fun WorkshopDialog(
    title: String,
    onClose: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        // On a desktop the whole sheet, its words, buttons and margins, is drawn bigger: at the
        // default size it read as small in a browser window.
        val density = LocalDensity.current
        val scale = if (LocalExpanded.current) Dim.DIALOG_WIDE else 1f
        CompositionLocalProvider(
            LocalDensity provides Density(density.density * scale, density.fontScale)
        ) {
            DialogSheet(title, onClose, content)
        }
    }
}

/** The bounded sheet inside a [WorkshopDialog]. */
@Composable
private fun DialogSheet(
    title: String,
    onClose: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val windowHeight =
        with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
            .let { if (it > 0.dp) (it - Space.md * 2).coerceAtLeast(1.dp) else 480.dp }
    val entrance = rememberEntrance(ENTER)
    WorkshopCard(
        Modifier.padding(horizontal = Space.screen, vertical = Space.md)
            .widthIn(
                max =
                    when {
                        LocalExpanded.current -> DIALOG_WIDTH_DESKTOP
                        LocalCompact.current -> DIALOG_WIDTH
                        else -> DIALOG_WIDTH_MEDIUM
                    }
            )
            .fillMaxWidth()
            // A dialog can be measured with no height limit while the device rotates, and a
            // vertical scroller inside it then crashes on iOS. Cap it at the window's height.
            .heightIn(max = windowHeight)
            .rise(entrance),
        tint = Ink.paper,
    ) {
        Column(
            Modifier.padding(if (LocalExpanded.current) Space.cardLg else Space.card),
            verticalArrangement = Arrangement.spacedBy(Space.lg),
        ) {
            CardHeader(title, onClose)
            Column(
                Modifier.weight(1f, fill = false)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Space.lg),
                content = content,
            )
        }
    }
}

private val ENTER = 180.milliseconds

/** A card's title row: the title, and the close button at the end. */
@Composable
fun CardHeader(
    title: String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.inline),
    ) {
        Txt(title, Type.title, modifier = Modifier.weight(1f).semantics { heading() })
        CloseButton(stringResource(Res.string.action_close), onClose)
    }
}

/**
 * The buttons of every dialog, laid out one way everywhere. On a phone held upright they fill the
 * dialog and stack, the main action on top. Anywhere wider they share one row, equal widths, the
 * main action on the right. Labels are a word or two: the dialog's text explains, the buttons only
 * act. A [destructive] main action is a [DestructiveButton].
 */
@Composable
fun DialogActions(
    primary: String,
    onPrimary: () -> Unit,
    secondary: String? = null,
    onSecondary: () -> Unit = {},
    destructive: Boolean = false,
) {
    @Composable
    fun Primary(modifier: Modifier) =
        if (destructive) DestructiveButton(primary, onPrimary, modifier)
        else PushButton(primary, onPrimary, modifier)
    if (LocalCompact.current || secondary == null) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            Primary(Modifier.fillMaxWidth())
            if (secondary != null) QuietButton(secondary, onSecondary, Modifier.fillMaxWidth())
        }
    } else {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            QuietButton(secondary, onSecondary, Modifier.weight(1f))
            Primary(Modifier.weight(1f))
        }
    }
}
