package com.wanadolabs.data.link

import com.wanadolabs.data.local.PreferencesManager

/**
 * The invitation someone opened before they could accept it, signed out. It stays on the device
 * through sign-in, and the app opens it again once they are signed in, then [clear]s it. One link
 * is kept; a newer one replaces it.
 */
class PendingLinkStore(private val prefs: PreferencesManager) {
    /** The link waiting to be opened, or null. */
    val pending: ShareLink?
        get() = prefs.getString(KEY)?.let(ShareLink::parse)

    fun keep(link: ShareLink) = prefs.putString(KEY, link.url)

    /** Forgets the link once it has been opened. */
    fun clear() = prefs.removeAll { it == KEY }

    private companion object {
        const val KEY = "link.pending"
    }
}
