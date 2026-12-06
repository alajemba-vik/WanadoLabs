package com.wanadolabs.data.community

import androidx.compose.runtime.snapshotFlow
import com.wanadolabs.data.repository.AuthRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * Whether the signed-in learner is a moderator, checked once per sign-in, for the desktop sidebar's
 * Moderation entry. A failed check shows no entry; Settings says why, and the rules refuse every
 * moderation write from anyone else whatever the app shows.
 */
class ModeratorRole(
    private val moderation: ModerationRepository,
    auth: AuthRepository,
    scope: CoroutineScope,
) {
    private val _moderator = MutableStateFlow(false)

    /** True while the signed-in learner is a moderator. */
    val moderator: StateFlow<Boolean> = _moderator.asStateFlow()

    init {
        scope.launch {
            snapshotFlow { auth.account?.uid }
                .distinctUntilChanged()
                .collect { uid ->
                    _moderator.value = uid != null && moderation.isModerator().getOrDefault(false)
                }
        }
    }
}
