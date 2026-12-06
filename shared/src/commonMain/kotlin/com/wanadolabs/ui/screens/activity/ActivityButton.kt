package com.wanadolabs.ui.screens.activity

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wanadolabs.data.repository.AuthRepository
import com.wanadolabs.ui.components.CircleButton
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.NumberBadge
import com.wanadolabs.ui.theme.Ink
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.social_activity
import wanadolabs.shared.generated.resources.social_unread

/**
 * The bell that opens Activity, in the top bar of every main page, with the number of unread
 * entries on it. While it is on screen the count is read again every [COUNT_EVERY], so a new entry
 * shows without a reload; there is no push to say so sooner.
 */
@Composable
fun ActivityButton(
    onOpen: () -> Unit,
    unread: UnreadActivity = koinInject(),
    auth: AuthRepository = koinInject(),
) {
    val count by unread.count.collectAsStateWithLifecycle()
    // Activity belongs to an account: signed out (Profile's sign-in form, say) there is no bell.
    val uid = auth.account?.uid ?: return
    LaunchedEffect(uid) {
        while (true) {
            unread.refresh()
            delay(COUNT_EVERY)
        }
    }
    val label =
        if (count > 0) pluralStringResource(Res.plurals.social_unread, count, count)
        else stringResource(Res.string.social_activity)
    Box {
        CircleButton(label, Glyph.Bell, onOpen, fill = Ink.surfaceMuted, outlined = true)
        if (count > 0)
            UnreadBadge(
                count,
                Modifier.align(Alignment.TopEnd).offset(x = BADGE_NUDGE, y = -BADGE_NUDGE),
            )
    }
}

/** The unread count on a bell or a row: up to 9, then "9+". */
@Composable
fun UnreadBadge(count: Int, modifier: Modifier = Modifier) {
    NumberBadge(
        if (count > MAX_SHOWN) "$MAX_SHOWN+" else count.toString(),
        modifier,
        size = BADGE,
        fill = Ink.bad,
        color = Ink.surface,
    )
}

private val COUNT_EVERY = 30.seconds
private const val MAX_SHOWN = 9

/** The badge on the bell, and how far it sits out over the bell's corner. */
private val BADGE = 20.dp
private val BADGE_NUDGE = 4.dp
