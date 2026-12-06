package com.wanadolabs.navigation

import androidx.navigation.NavController

/** The system back button and gesture already go through the NavHost here. */
actual suspend fun NavController.bindToPlatformNavigation() {}

/** There is no address bar here. */
actual fun showAddress(page: String) {}
