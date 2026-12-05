package com.wanadolabs.ui.screens.studio

import androidx.compose.runtime.snapshotFlow
import com.wanadolabs.data.model.UserLab
import com.wanadolabs.data.repository.AuthRepository
import com.wanadolabs.data.repository.UserLabsRepository
import com.wanadolabs.ui.components.UiText
import kotlinx.coroutines.flow.Flow
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.problem_labs_load_failed

/** The labs a person made in Lab Studio, as Home and Studio list them under My labs. */
data class MyLabsState(
    val signedIn: Boolean = false,
    val labs: List<UserLab> = emptyList(),
    val syncing: Boolean = false,
    /** Why the last sync failed, or null when it worked. */
    val error: UiText? = null,
)

/** [MyLabsState] whenever the account or the synced labs change (both are snapshot state). */
fun myLabsState(auth: AuthRepository, userLabs: UserLabsRepository): Flow<MyLabsState> =
    snapshotFlow {
        MyLabsState(
            auth.signedIn,
            userLabs.labs,
            userLabs.syncing,
            userLabs.error?.let { UiText.of(it, Res.string.problem_labs_load_failed) },
        )
    }
