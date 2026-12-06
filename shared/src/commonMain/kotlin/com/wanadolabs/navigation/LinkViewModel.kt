package com.wanadolabs.navigation

import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wanadolabs.data.link.PendingLinkStore
import com.wanadolabs.data.link.ShareLink
import com.wanadolabs.data.repository.AuthRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

/**
 * The share link waiting to be opened. A link that arrives is kept on the device
 * ([PendingLinkStore]) until it can be used: it opens once the welcome flow is done, and a link
 * opened while signed out opens again after the learner signs in, so the invitation can be
 * accepted. It is forgotten once it has opened for a signed-in learner.
 */
class LinkViewModel(
    private val store: PendingLinkStore,
    private val auth: AuthRepository,
) : ViewModel() {
    private val _link = MutableStateFlow(store.pending)

    /** The link to open now, or null. */
    val link: StateFlow<ShareLink?> = _link.asStateFlow()

    init {
        viewModelScope.launch {
            IncomingLinks.link.filterNotNull().collect { link ->
                store.keep(link)
                IncomingLinks.clear(link)
                _link.value = link
            }
        }
        viewModelScope.launch {
            snapshotFlow { auth.account?.uid }
                .distinctUntilChanged()
                .drop(1)
                .filterNotNull()
                .collect { _link.value = store.pending }
        }
    }

    /** The link's page is open: forget it if the learner is signed in, else keep it for later. */
    fun opened() {
        _link.value = null
        if (auth.signedIn) store.clear()
    }
}

/** The page a share link opens. */
internal fun ShareLink.destination(): NavDestinations =
    when (this) {
        is ShareLink.Challenge -> NavDestinations.JoinChallenge(token)
        is ShareLink.League -> NavDestinations.JoinLeague(token)
        is ShareLink.Lab -> NavDestinations.CommunityLab(labId)
    }
