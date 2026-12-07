package com.wanadolabs.ui.screens.studio

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wanadolabs.ui.components.LocalExpanded
import com.wanadolabs.ui.components.SIDEWAYS_MAX_HEIGHT
import com.wanadolabs.ui.theme.Space
import org.jetbrains.compose.resources.StringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.studio_conversation
import wanadolabs.shared.generated.resources.studio_preview

/** Lab Studio's two views. On a phone held upright one shows at a time, chosen by tabs. */
enum class StudioView(val label: StringResource) {
    Conversation(Res.string.studio_conversation),
    Preview(Res.string.studio_preview);

    companion object {
        /** The view that shows what [session] has: its lab, or the conversation to make one. */
        fun of(session: StudioSession): StudioView =
            if (session.lab != null) Preview else Conversation
    }
}

/**
 * How Lab Studio fits the window, decided in one place from the app's screen sizes.
 *
 * @property split The conversation and the preview sit side by side, each scrolling on its own:
 *   anywhere wider than a phone held upright. Otherwise tabs switch between them.
 * @property short A phone held sideways: the panes tighten, the request box shrinks, and the
 *   preview keeps the lab's steps behind "View steps".
 * @property inlineSend The send button sits beside the request box instead of beneath it: wider
 *   than a phone held upright but narrower than a desktop, where height is scarcer than width.
 * @property newLabInHeader "New lab" fits in the page header. On a narrow phone it moves into the
 *   conversation's own header.
 */
data class StudioFit(
    val split: Boolean,
    val short: Boolean,
    val inlineSend: Boolean,
    val newLabInHeader: Boolean,
)

@Composable
fun studioFit(available: Dp, height: Dp): StudioFit {
    val expanded = LocalExpanded.current
    val margin = if (expanded) Space.xxxl else Space.screen
    val contentWidth = available - margin * 2
    val scale = maxOf(1f, LocalDensity.current.fontScale / 1.3f)
    val short = height < SIDEWAYS_MAX_HEIGHT
    val split = contentWidth >= MIN_SPLIT_WIDTH * scale && height >= 360.dp
    return StudioFit(
        split = split,
        short = short,
        inlineSend = (split && !expanded) || (short && contentWidth >= 420.dp * scale),
        newLabInHeader = contentWidth >= HEADER_ROOM_FOR_NEW_LAB * scale,
    )
}

/**
 * A phone at least this wide has room in the header for the back button, the title, "New lab" and
 * "My labs" on one line.
 */
private val HEADER_ROOM_FOR_NEW_LAB = 400.dp

private val MIN_SPLIT_WIDTH = 720.dp
