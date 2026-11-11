package com.wanadolabs.di

import com.wanadolabs.AppConfig
import com.wanadolabs.core.field.FieldRegistry
import com.wanadolabs.data.remote.BundledPackSource
import com.wanadolabs.data.remote.RemotePackSource
import com.wanadolabs.data.repository.ContentRepository
import com.wanadolabs.data.repository.ProgressRepository
import com.wanadolabs.fields.electronics.ElectronicsField
import com.wanadolabs.fields.electronics.render.ElectronicsRenderer
import com.wanadolabs.ui.bench.RendererRegistry

/**
 * Wires interfaces to implementations in one place. This is a hand-written container to keep the
 * dependency list short; it can be swapped for a DI library without touching the rest of the app.
 * To add a field, register it here.
 */
object AppModule {
    val content: ContentRepository by lazy {
        ContentRepository(if (AppConfig.PACKS_BASE_URL.isBlank()) BundledPackSource() else RemotePackSource(AppConfig.PACKS_BASE_URL))
    }
    val progress: ProgressRepository by lazy { ProgressRepository() }

    fun registerFields() {
        FieldRegistry.register(ElectronicsField)
        RendererRegistry.register(ElectronicsField.id, ElectronicsRenderer)
    }
}
