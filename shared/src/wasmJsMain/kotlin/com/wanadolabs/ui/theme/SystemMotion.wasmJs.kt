package com.wanadolabs.ui.theme

/** The browser's prefers-reduced-motion, which follows the system's own setting. */
internal actual fun systemReducesMotion(): Boolean = prefersReducedMotion()

private fun prefersReducedMotion(): Boolean =
    js(
        """(typeof window !== 'undefined' && !!window.matchMedia &&
            window.matchMedia('(prefers-reduced-motion: reduce)').matches)"""
    )
