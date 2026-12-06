package com.wanadolabs.data.challenge

import androidx.compose.runtime.snapshotFlow
import com.wanadolabs.data.repository.AuthRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

/**
 * Sends challenge results that are waiting on the device ([ChallengeRepository.syncPending]) at
 * launch and each time someone signs in. A send that fails leaves them waiting; Challenges sends
 * them again when it opens and says what went wrong there.
 */
class ChallengeResultSync(
    challenges: ChallengeRepository,
    auth: AuthRepository,
    scope: CoroutineScope,
) {
    init {
        scope.launch {
            snapshotFlow { auth.account?.uid }
                .distinctUntilChanged()
                .filterNotNull()
                .collect { challenges.syncPending() }
        }
    }
}
