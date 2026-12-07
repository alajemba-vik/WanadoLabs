package com.wanadolabs.ui.screens.account.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wanadolabs.AppConfig
import com.wanadolabs.data.community.ModeratorRole
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.HairlineDivider
import com.wanadolabs.ui.components.IconTile
import com.wanadolabs.ui.components.ListGroup
import com.wanadolabs.ui.components.NavigationRow
import com.wanadolabs.ui.screens.activity.UnreadActivity
import com.wanadolabs.ui.theme.Ink
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.account_more
import wanadolabs.shared.generated.resources.moderation_title
import wanadolabs.shared.generated.resources.social_activity
import wanadolabs.shared.generated.resources.social_unread

/**
 * Signed in, on Profile: Activity with its unread count (while [AppConfig.ACTIVITY_CENTRE] is on),
 * and Moderation for a moderator.
 */
@Composable
fun ProfileLinks(
    onActivity: () -> Unit,
    onModeration: () -> Unit,
    unread: UnreadActivity = koinInject(),
    role: ModeratorRole = koinInject(),
) {
    val count by unread.count.collectAsStateWithLifecycle()
    val moderator by role.moderator.collectAsStateWithLifecycle()
    if (!AppConfig.ACTIVITY_CENTRE && !moderator) return
    ListGroup(stringResource(Res.string.account_more)) {
        if (AppConfig.ACTIVITY_CENTRE)
            NavigationRow(
                stringResource(Res.string.social_activity),
                onActivity,
                detail =
                    if (count > 0) pluralStringResource(Res.plurals.social_unread, count, count)
                    else "",
                leading = { IconTile(Glyph.Bell, Ink.brand) },
            )
        if (moderator) {
            if (AppConfig.ACTIVITY_CENTRE) HairlineDivider()
            NavigationRow(
                stringResource(Res.string.moderation_title),
                onModeration,
                leading = { IconTile(Glyph.Check, Ink.brand) },
            )
        }
    }
}
