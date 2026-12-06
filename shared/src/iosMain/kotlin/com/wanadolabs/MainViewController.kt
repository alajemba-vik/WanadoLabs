package com.wanadolabs

import androidx.compose.ui.window.ComposeUIViewController
import com.wanadolabs.di.initKoin
import com.wanadolabs.navigation.IncomingLinks

/** Called from iosApp's ContentView.swift as MainViewControllerKt.MainViewController(). */
fun MainViewController() = ComposeUIViewController(configure = { initKoin() }) { App() }

/** Called from ContentView.swift's onOpenURL with a Universal Link the app was opened by. */
fun openShareLink(url: String) = IncomingLinks.receive(url)
