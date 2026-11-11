package com.wanadolabs.navigation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

sealed interface Screen {
    object Home : Screen
    data class Pathway(val fieldId: String) : Screen
    data class Lab(val labId: String) : Screen
}

/** A small back stack. Enough for three screens; replace with a navigation library if the app grows. */
class Navigator {
    var stack by mutableStateOf(listOf<Screen>(Screen.Home)); private set
    val current: Screen get() = stack.last()
    fun open(screen: Screen) { stack = stack + screen }
    fun replace(screen: Screen) { stack = stack.dropLast(1) + screen }
    fun back(): Boolean { if (stack.size <= 1) return false; stack = stack.dropLast(1); return true }
}
