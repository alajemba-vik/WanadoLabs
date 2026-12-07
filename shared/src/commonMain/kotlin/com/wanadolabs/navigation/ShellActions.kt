package com.wanadolabs.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.wanadolabs.AppConfig
import com.wanadolabs.data.community.ModeratorRole
import com.wanadolabs.ui.components.CircleButton
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.HairlineDivider
import com.wanadolabs.ui.components.IconTile
import com.wanadolabs.ui.components.LocalExpanded
import com.wanadolabs.ui.components.LocalShowsBell
import com.wanadolabs.ui.components.NavigationRow
import com.wanadolabs.ui.components.WorkshopCard
import com.wanadolabs.ui.screens.activity.ActivityButton
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.moderation_title
import wanadolabs.shared.generated.resources.settings_title
import wanadolabs.shared.generated.resources.shell_account_menu
import wanadolabs.shared.generated.resources.sidebar_profile

/**
 * The app's own actions on every main page: the Activity bell (with accounts on, on Home and
 * Profile only) and, on a desktop, the account menu with Profile, Settings and, for a moderator,
 * Moderation. Each move goes through [leave], so a page with unsaved work (Lab Studio) can ask
 * first.
 */
@Composable
internal fun RowScope.ShellActions(nav: NavController, leave: (() -> Unit) -> Unit = { it() }) {
    if (AppConfig.accountsEnabled && AppConfig.ACTIVITY_CENTRE && LocalShowsBell.current)
        ActivityButton({
            leave { nav.navigate(NavDestinations.Activity) { launchSingleTop = true } }
        })
    if (LocalExpanded.current) AccountMenu(nav, leave)
}

/** The desktop's account menu, behind the avatar at the top right. */
@Composable
private fun AccountMenu(
    nav: NavController,
    leave: (() -> Unit) -> Unit,
    role: ModeratorRole = koinInject(),
) {
    var open by remember { mutableStateOf(false) }
    val moderator by role.moderator.collectAsStateWithLifecycle()
    fun go(destination: NavDestinations) {
        open = false
        leave {
            if (destination is NavDestinations.Profile) nav.goToTopLevel(destination)
            else nav.navigate(destination) { launchSingleTop = true }
        }
    }
    Box {
        CircleButton(
            stringResource(Res.string.shell_account_menu),
            Glyph.Profile,
            { open = !open },
            fill = Ink.surfaceMuted,
            outlined = true,
        )
        if (open) {
            val below = with(LocalDensity.current) { (MENU_DROP).roundToPx() }
            Popup(
                alignment = Alignment.TopEnd,
                offset = IntOffset(0, below),
                onDismissRequest = { open = false },
                properties = PopupProperties(focusable = true),
            ) {
                WorkshopCard(Modifier.width(MENU_WIDTH), tint = Ink.surface) {
                    Column {
                        NavigationRow(
                            stringResource(Res.string.sidebar_profile),
                            { go(NavDestinations.Profile()) },
                            leading = { IconTile(Glyph.Profile, Ink.brand) },
                        )
                        HairlineDivider()
                        NavigationRow(
                            stringResource(Res.string.settings_title),
                            { go(NavDestinations.Settings) },
                            leading = { IconTile(Glyph.Settings, Ink.brand) },
                        )
                        if (moderator) {
                            HairlineDivider()
                            NavigationRow(
                                stringResource(Res.string.moderation_title),
                                { go(NavDestinations.Moderation) },
                                leading = { IconTile(Glyph.Check, Ink.brand) },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** The menu's width, and how far below the top of the avatar it opens. */
private val MENU_WIDTH = 260.dp
private val MENU_DROP = 56.dp + Space.xs
