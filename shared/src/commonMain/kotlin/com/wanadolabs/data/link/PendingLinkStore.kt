package com.wanadolabs.data.link

import com.wanadolabs.data.local.PreferencesManager

/**
 * The shared link someone opened before they could use it: signed out, or before the welcome flow
 * and the optional identity setup. It stays on the device through sign-in and onboarding, and the
 * app opens it once they are done, then [clear]s it. One link is kept; a newer one replaces it.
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
