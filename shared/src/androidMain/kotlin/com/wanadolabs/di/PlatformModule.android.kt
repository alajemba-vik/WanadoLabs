package com.wanadolabs.di

import android.content.Context
import com.russhwolf.settings.Settings
import com.russhwolf.settings.SharedPreferencesSettings
import com.wanadolabs.data.AndroidApp
import org.koin.dsl.module

actual val platformModule = module {
    // The file name is fixed: renaming it would lose the progress already saved on the device.
    single<Settings> {
        SharedPreferencesSettings(
            AndroidApp.context.getSharedPreferences("wanadolabs", Context.MODE_PRIVATE)
        )
    }
}
