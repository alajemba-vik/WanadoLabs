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
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

/**
 * The share link waiting to be opened. A link opens as soon as it arrives. An invitation opened
 * while signed out is kept on the device ([PendingLinkStore]) and opens again once the learner
 * signs in, so it can be accepted; it is forgotten once it has opened for a signed-in learner. A
 * lab link needs no account, so it is not kept.
 */
class LinkViewModel(
    private val store: PendingLinkStore,
    private val auth: AuthRepository,
) : ViewModel() {
    private val _link = MutableStateFlow<ShareLink?>(null)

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
        // Each sign-in (one restored at launch among them) opens the invitation waiting for it.
        viewModelScope.launch {
            snapshotFlow { auth.account?.uid }
                .distinctUntilChanged()
                .filterNotNull()
                .collect { store.pending?.let { pending -> _link.value = pending } }
        }
    }

    /**
     * The link's page is open: forget it, unless it is an invitation and nobody is signed in to
     * accept it yet.
     */
    fun opened() {
        val opened = _link.value
        _link.value = null
        if (auth.signedIn || opened is ShareLink.Lab || opened is ShareLink.OfficialLab)
            store.clear()
    }
}

/** The page a share link opens. */
internal fun ShareLink.destination(): NavDestinations =
    when (this) {
        is ShareLink.Challenge -> NavDestinations.JoinChallenge(token)
        is ShareLink.League -> NavDestinations.JoinLeague(token)
        is ShareLink.Lab -> NavDestinations.CommunityLab(labId)
        is ShareLink.OfficialLab -> NavDestinations.Lab(NavDestinations.Lab.idFromAddress(address))
    }
