package com.wanadolabs.di

import com.wanadolabs.AppConfig
import com.wanadolabs.core.field.FieldRegistry
import com.wanadolabs.data.account.AuthRepository
import com.wanadolabs.data.account.UserLabsRepository
import com.wanadolabs.data.remote.BundledPackSource
import com.wanadolabs.data.remote.RemotePackSource
import com.wanadolabs.data.repository.ContentRepository
import com.wanadolabs.data.repository.ProgressRepository
import com.wanadolabs.fields.electronics.ElectronicsField
import com.wanadolabs.fields.electronics.render.ElectronicsRenderer
import com.wanadolabs.fields.hardware.HardwareField
import com.wanadolabs.fields.hardware.render.HardwareRenderer
import com.wanadolabs.ui.bench.RendererRegistry
import com.wanadolabs.ui.screens.studio.StudioSession

/**
 * Wires interfaces to implementations in one place. This is a hand-written container to keep the
 * dependency list short; it can be swapped for a DI library without touching the rest of the app.
 * To add a field, register it here.
 */
object AppModule {
    val content: ContentRepository by lazy {
        ContentRepository(if (AppConfig.PACKS_BASE_URL.isBlank()) BundledPackSource() else RemotePackSource(AppConfig.PACKS_BASE_URL), BundledPackSource())
    }
    val progress: ProgressRepository by lazy { ProgressRepository() }
    val auth: AuthRepository by lazy { AuthRepository() }
    val userLabs: UserLabsRepository by lazy { UserLabsRepository(auth) }
    val studio: StudioSession by lazy { StudioSession() }

    fun registerFields() {
        FieldRegistry.register(ElectronicsField)
        RendererRegistry.register(ElectronicsField.id, ElectronicsRenderer)
        FieldRegistry.register(HardwareField)
        RendererRegistry.register(HardwareField.id, HardwareRenderer)
    }
}
