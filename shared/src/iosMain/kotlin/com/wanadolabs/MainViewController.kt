package com.wanadolabs

import androidx.compose.ui.window.ComposeUIViewController

/** Called from iosApp's ContentView.swift as MainViewControllerKt.MainViewController(). */
fun MainViewController() =
    ComposeUIViewController(configure = { com.wanadolabs.di.initKoin() }) { App() }
