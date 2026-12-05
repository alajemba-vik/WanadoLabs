package com.wanadolabs.navigation

import androidx.navigation.ExperimentalBrowserHistoryApi
import androidx.navigation.NavController
import androidx.navigation.bindToBrowserNavigation

/** The address bar shows the page after the #, and the browser's back and forward buttons move through the app. */
@OptIn(ExperimentalBrowserHistoryApi::class)
actual suspend fun NavController.bindToPlatformNavigation() = bindToBrowserNavigation()
