package com.wanadolabs.ui.screens.studio

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wanadolabs.ui.components.LocalExpanded
import com.wanadolabs.ui.components.WorkshopHeader
import com.wanadolabs.ui.components.WorkshopPage
import com.wanadolabs.ui.screens.studio.components.StudioAiSetup
import com.wanadolabs.ui.screens.studio.components.StudioConversation
import com.wanadolabs.ui.screens.studio.components.StudioMyLabs
import com.wanadolabs.ui.screens.studio.components.StudioResult
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.sidebar_studio

/**
 * Lab Studio, on every platform: describe a lab, your own AI writes it, the app checks it can be
 * completed, you try it on the bench, refine it by chatting, give it your own title, description
 * and picture, and save it to your account.
 */
@Composable
fun StudioScreen(
    onBack: () -> Unit,
    onOpenLab: (String) -> Unit,
    onOpenAccount: () -> Unit,
    viewModel: StudioViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val session = viewModel.session
    val wide = LocalExpanded.current
    val aiSetup = @Composable { StudioAiSetup(session) }
    val myLabs =
        @Composable {
            StudioMyLabs(
                session,
                state.myLabs,
                state.workshops,
                viewModel::delete,
                onOpenLab,
                onOpenAccount,
            )
        }
    // Desktop: the lab being made is the page's centre (request, then the lab itself as a large
    // stage), and the AI connection and saved labs sit in the rail, like the inspector of an
    // authoring tool.
    WorkshopPage(
        header = { WorkshopHeader(stringResource(Res.string.sidebar_studio), onBack) },
        aside =
            if (wide)
                ({
                    aiSetup()
                    myLabs()
                })
            else null,
    ) {
        StudioConversation(session, state.workshops)
        if (!wide) aiSetup()
        StudioResult(session, state.myLabs.signedIn, { viewModel.save() }, onOpenLab, onOpenAccount)
        if (!wide) myLabs()
    }
}
