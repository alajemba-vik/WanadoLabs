package com.wanadolabs.di

import org.koin.core.module.Module

/**
 * What each platform provides its own way, starting with the store behind
 * [com.wanadolabs.data.local.PreferencesManager].
 */
expect val platformModule: Module
