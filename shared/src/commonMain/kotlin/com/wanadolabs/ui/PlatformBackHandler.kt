package com.wanadolabs.ui

import androidx.compose.runtime.Composable

/**
 * While [enabled], the system back gesture or button calls [onBack] (go back a screen, close a
 * panel) instead of leaving the app. Only Android has one; elsewhere this does nothing.
 */
@Composable expect fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit)
