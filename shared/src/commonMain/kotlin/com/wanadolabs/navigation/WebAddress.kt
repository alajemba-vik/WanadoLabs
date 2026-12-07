package com.wanadolabs.navigation

import kotlinx.serialization.serializer

/**
 * How the web build reads its address bar (PlatformNavigation.wasmJs.kt). It is plain text work,
 * kept here so it is tested on every platform.
 */
internal object WebAddress {
    /**
     * Addresses of pages that were renamed, and the page each now opens, so bookmarks and links
     * shared before still work: Community became the Library's Explore tab.
     */
    private val RENAMED = mapOf("community" to "library")

    private val HOME = serializer<NavDestinations.Home>().descriptor.serialName

    /**
     * The page an address names, still URI-encoded: the part after a # (where addresses lived
     * before they became paths, so old links such as /#lab/electronics-p1-05 still open their
     * page), or else the path and its query.
     */
    fun page(hash: String, pathname: String, search: String): String {
        val typed = if (hash.length > 1) hash.substring(1) else pathname.trim('/') + search
        return typed.trim('/').takeUnless { it == "index.html" }.orEmpty()
    }

    /** Whether [page] is Home: the site's root, or the older #home. */
    fun isHome(page: String): Boolean = page.substringBefore('?').let { it.isEmpty() || it == HOME }

    /**
     * The routes to try for [page], in order: as written, then without a query the page may not
     * take. Empty for Home.
     */
    fun routes(page: String): List<String> =
        if (isHome(page)) emptyList()
        else listOf(page, page.substringBefore('?')).distinct().map { RENAMED[it] ?: it }

    /**
     * The routes navigation saved in a history entry ([state], one per line, the start page first
     * and the shown page last) that lay between the two: what a reload rebuilds beneath its page.
     */
    fun beneath(state: String): List<String> =
        state.lines().filter { it.isNotEmpty() }.drop(1).dropLast(1)
}
