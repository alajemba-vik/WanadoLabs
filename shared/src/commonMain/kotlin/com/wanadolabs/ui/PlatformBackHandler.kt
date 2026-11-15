package com.wanadolabs.ui

import androidx.compose.runtime.Composable

/** Platform back is a navigation event, not a request to terminate the workshop. */
@Composable
expect fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit)
