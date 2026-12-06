package com.wanadolabs.navigation

import com.wanadolabs.data.link.ShareLink
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Where share links enter the app: Android's intent, iOS's onOpenURL and the web address at start
 * all call [receive]. Only links [ShareLink.parse] recognises get through; [LinkViewModel] takes
 * them from here.
 */
object IncomingLinks {
    private val _link = MutableStateFlow<ShareLink?>(null)

    /** The last link received and not yet taken. */
    val link: StateFlow<ShareLink?> = _link.asStateFlow()

    /** Receives [url], if it is a share link. */
    fun receive(url: String) {
        ShareLink.parse(url)?.let { _link.value = it }
    }

    /** Marks [link] as taken. */
    fun clear(link: ShareLink) {
        if (_link.value == link) _link.value = null
    }
}
