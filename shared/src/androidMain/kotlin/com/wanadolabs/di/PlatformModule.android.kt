package com.wanadolabs.di

import android.content.Context
import com.russhwolf.settings.Settings
import com.russhwolf.settings.SharedPreferencesSettings
import com.wanadolabs.data.AndroidApp
import org.koin.dsl.module

actual val platformModule = module {
    // The same file the app has always used, so progress saved before this change is kept.
    single<Settings> {
        SharedPreferencesSettings(
            AndroidApp.context.getSharedPreferences("wanadolabs", Context.MODE_PRIVATE)
        )
    }
}
