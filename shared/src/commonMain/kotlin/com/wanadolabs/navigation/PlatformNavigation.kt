package com.wanadolabs.navigation

import androidx.navigation.NavController

/**
 * Connects the app's navigation to the platform. On the web it binds to the browser: the address
 * bar shows the page, and the browser's back and forward buttons move through the app. Elsewhere it
 * does nothing.
 */
expect suspend fun NavController.bindToPlatformNavigation()
