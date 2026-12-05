package com.wanadolabs.navigation

import androidx.navigation.NavController

/** iOS has no address bar to bind to, and its edge swipe back already goes through the NavHost. */
actual suspend fun NavController.bindToPlatformNavigation() {}
