package com.alajemba.wanadolabs

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import com.wanadolabs.App

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    com.wanadolabs.di.initKoin()
    ComposeViewport {
        App()
    }
}
