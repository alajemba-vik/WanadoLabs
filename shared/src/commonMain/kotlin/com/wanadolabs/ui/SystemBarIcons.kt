package com.wanadolabs.ui

import androidx.compose.runtime.Composable

/**
 * While this is in the composition, the system bar icons are drawn light, for a screen with a dark background
 * such as the lab bench. Everywhere else they are dark, to read on the paper pages.
 */
@Composable
expect fun LightSystemBarIcons()
