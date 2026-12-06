package com.wanadolabs.ui.theme

/**
 * Whether the device itself asks for less motion: Android's "Remove animations", iOS's Reduce
 * Motion, or the browser's prefers-reduced-motion. False where it can't be read.
 */
internal expect fun systemReducesMotion(): Boolean
