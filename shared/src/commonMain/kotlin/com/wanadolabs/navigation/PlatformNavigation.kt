package com.wanadolabs.navigation

import androidx.navigation.NavController

/**
 * Connects the app's navigation to the platform. On the web it binds to the browser: the address
 * bar shows the page, and the browser's back and forward buttons move through the app. Elsewhere it
 * does nothing.
 */
expect suspend fun NavController.bindToPlatformNavigation()

/**
 * Shows [page] (its path without the leading /, such as "library-mine") in the browser's address
 * bar without moving through the app or adding to its history: for a choice inside a page, such as
 * the Library's tabs, so a reload or a shared address opens the same tab. Elsewhere it does
 * nothing.
 */
expect fun showAddress(page: String)
