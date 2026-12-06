package com.wanadolabs.ui.theme

import platform.UIKit.UIAccessibilityIsReduceMotionEnabled

/** Reduce Motion in the accessibility settings. */
internal actual fun systemReducesMotion(): Boolean = UIAccessibilityIsReduceMotionEnabled()
