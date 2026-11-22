package com.wanadolabs.navigation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

sealed interface Screen {
    object Home : Screen
    data class Pathway(val fieldId: String) : Screen
    data class Lab(val labId: String) : Screen
    object Settings : Screen
    object Studio : Screen
    /** The profile page; [mode] is "", "signup" or "signin". */
    data class Account(val mode: String = "") : Screen

    /** A small, platform-neutral representation that Compose can put in its saved state registry. */
    fun route(): String = when (this) {
        Home -> "home"
        is Pathway -> "pathway:$fieldId"
        is Lab -> "lab:$labId"
        Settings -> "settings"
        Studio -> "studio"
        is Account -> if (mode.isEmpty()) "account" else "account:$mode"
    }

    companion object {
        fun fromRoute(route: String): Screen = when {
            route.startsWith("pathway:") -> Pathway(route.removePrefix("pathway:").ifBlank { return Home })
            route.startsWith("lab:") -> Lab(route.removePrefix("lab:").ifBlank { return Home })
            route == "settings" -> Settings
            route == "studio" -> Studio
            route == "account" -> Account()
            route.startsWith("account:") -> Account(route.removePrefix("account:"))
            else -> Home
        }
    }
}

/**
 * A deliberately small back stack. The active route is mirrored to the caller, which means an activity
 * or host view recreated by a rotation resumes the same workshop or lab instead of dumping someone home.
 */
class Navigator(initial: Screen = Screen.Home, private val onRouteChanged: (String) -> Unit = {}) {
    var stack by mutableStateOf(listOf(initial)); private set
    val current: Screen get() = stack.last()
    private fun publish() = onRouteChanged(current.route())
    fun open(screen: Screen) { stack = stack + screen; publish() }
    fun replace(screen: Screen) { stack = stack.dropLast(1) + screen; publish() }
    /** Jumps to a top-level destination from the desktop sidebar: Home alone, or Home with that one screen on top. */
    fun goTo(screen: Screen) { stack = if (screen is Screen.Home) listOf(Screen.Home) else listOf(Screen.Home, screen); publish() }
    fun back(): Boolean {
        if (stack.size <= 1) return false
        stack = stack.dropLast(1)
        publish()
        return true
    }
}
