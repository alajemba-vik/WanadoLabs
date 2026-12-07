package com.wanadolabs.ui.screens.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import com.wanadolabs.ui.components.CenteredState
import com.wanadolabs.ui.components.EmptyState
import com.wanadolabs.ui.components.Illustration
import com.wanadolabs.ui.components.LocalSideways
import com.wanadolabs.ui.components.PushButton
import com.wanadolabs.ui.components.QuietButton
import com.wanadolabs.ui.theme.Space
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.library_explore_action
import wanadolabs.shared.generated.resources.library_mine_empty
import wanadolabs.shared.generated.resources.library_mine_empty_title
import wanadolabs.shared.generated.resources.library_mine_guest_note
import wanadolabs.shared.generated.resources.library_open_studio
import wanadolabs.shared.generated.resources.library_saved_empty
import wanadolabs.shared.generated.resources.library_saved_empty_title
import wanadolabs.shared.generated.resources.library_saved_guest_note
import wanadolabs.shared.generated.resources.social_sign_in

/**
 * Mine supports trying Studio without an account; Saved needs an account. Each empty shelf
 * therefore has one purposeful primary action and copy that describes the actual access rules.
 */
@Composable
internal fun LibraryEmpty(
    shown: LibraryTab,
    signedIn: Boolean,
    actions: LibraryActions,
    onExplore: () -> Unit,
) {
    CenteredState {
        when (shown) {
            LibraryTab.MINE ->
                EmptyState(
                    Illustration.LibraryCreated,
                    stringResource(
                        if (signedIn) Res.string.library_mine_empty
                        else Res.string.library_mine_guest_note
                    ),
                    title = stringResource(Res.string.library_mine_empty_title),
                    sidewaysLayout = true,
                ) {
                    val studio = stringResource(Res.string.library_open_studio)
                    val signIn = stringResource(Res.string.social_sign_in)
                    // Sideways the height is short: the two actions share a row, primary first.
                    if (
                        !signedIn && LocalSideways.current && LocalDensity.current.fontScale <= 1.3f
                    )
                        Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                            PushButton(studio, actions.onStudio)
                            QuietButton(signIn, actions.onAccount)
                        }
                    else {
                        PushButton(studio, actions.onStudio)
                        if (!signedIn) QuietButton(signIn, actions.onAccount)
                    }
                }
            LibraryTab.SAVED ->
                EmptyState(
                    Illustration.LibrarySaved,
                    stringResource(
                        if (signedIn) Res.string.library_saved_empty
                        else Res.string.library_saved_guest_note
                    ),
                    title = stringResource(Res.string.library_saved_empty_title),
                    sidewaysLayout = true,
                ) {
                    if (signedIn)
                        PushButton(stringResource(Res.string.library_explore_action), onExplore)
                    else PushButton(stringResource(Res.string.social_sign_in), actions.onAccount)
                }
            LibraryTab.EXPLORE -> Unit
        }
    }
}
