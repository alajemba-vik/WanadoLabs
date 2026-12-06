package com.wanadolabs.ui.screens.studio

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import com.wanadolabs.ui.components.LocalCompact
import com.wanadolabs.ui.components.LocalExpanded
import com.wanadolabs.ui.components.LocalSideways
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
fun studioFit(): StudioFit {
    val split = !LocalCompact.current
    val windowWidth =
        with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }
    return StudioFit(
        split = split,
        short = LocalSideways.current,
        inlineSend = split && !LocalExpanded.current,
        newLabInHeader = split || windowWidth >= HEADER_ROOM_FOR_NEW_LAB,
    )
}

/**
 * A phone at least this wide has room in the header for the back button, the title, "New lab" and
 * "My labs" on one line.
 */
private val HEADER_ROOM_FOR_NEW_LAB = 360.dp
