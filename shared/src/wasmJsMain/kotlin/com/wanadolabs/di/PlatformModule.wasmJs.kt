package com.wanadolabs.di

import com.russhwolf.settings.Settings
import com.russhwolf.settings.StorageSettings
import org.koin.dsl.module

actual val platformModule = module {
    // The browser's localStorage, as before: nothing leaves this browser.
    single<Settings> { StorageSettings() }
}
