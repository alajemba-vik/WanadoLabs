package com.wanadolabs.di

import com.wanadolabs.data.local.PreferencesManager
import com.wanadolabs.data.repository.AuthRepository
import com.wanadolabs.data.repository.ContentRepository
import com.wanadolabs.data.repository.ProgressRepository
import com.wanadolabs.data.repository.UserLabsRepository
import com.wanadolabs.ui.screens.studio.StudioSession
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/** Temporary bridge to Koin for code that has not moved into a ViewModel yet. */
object AppModule : KoinComponent {
    val prefs: PreferencesManager by inject()
    val content: ContentRepository by inject()
    val progress: ProgressRepository by inject()
    val auth: AuthRepository by inject()
    val userLabs: UserLabsRepository by inject()
    val studio: StudioSession by inject()
}
