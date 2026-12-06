package com.wanadolabs.navigation

import com.wanadolabs.data.link.ShareLink
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Native and browser link entry points publish only recognised, opaque share links. */
object IncomingLinks {
    private val _link = MutableStateFlow<ShareLink?>(null)
    val link = _link.asStateFlow()

    fun receive(url: String) {
        ShareLink.parse(url)?.let { _link.value = it }
    }

    fun clear(link: ShareLink) {
        if (_link.value == link) _link.value = null
    }
}
