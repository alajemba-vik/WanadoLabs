package com.wanadolabs

import androidx.compose.ui.window.ComposeUIViewController
import com.wanadolabs.di.initKoin

/** Called from iosApp's ContentView.swift as MainViewControllerKt.MainViewController(). */
fun MainViewController() = ComposeUIViewController(configure = { initKoin() }) { App() }

/** The Universal Link delivered by SwiftUI. */
fun openWanadoLink(url: String) {
    com.wanadolabs.navigation.IncomingLinks.receive(url)
}
