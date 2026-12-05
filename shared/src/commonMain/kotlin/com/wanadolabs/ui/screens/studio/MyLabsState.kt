package com.wanadolabs.ui.screens.studio

import androidx.compose.runtime.snapshotFlow
import com.wanadolabs.data.model.UserLab
import com.wanadolabs.data.repository.AuthRepository
import com.wanadolabs.data.repository.UserLabsRepository
import kotlinx.coroutines.flow.Flow

/** The labs a person made in Lab Studio, as Home and Studio list them under My labs. */
data class MyLabsState(
    val signedIn: Boolean = false,
    val labs: List<UserLab> = emptyList(),
    val syncing: Boolean = false,
    /** Why the last sync failed, or "" when it worked. */
    val error: String = "",
)

/** [MyLabsState] whenever the account or the synced labs change (both are snapshot state). */
fun myLabsState(auth: AuthRepository, userLabs: UserLabsRepository): Flow<MyLabsState> =
    snapshotFlow {
        MyLabsState(auth.signedIn, userLabs.labs, userLabs.syncing, userLabs.error)
    }
