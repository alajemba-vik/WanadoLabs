package com.wanadolabs.navigation

import androidx.navigation.NavType
import androidx.savedstate.SavedState
import androidx.savedstate.read
import androidx.savedstate.write

/**
 * Carries a [ProfileMode] in a route. Navigation only knows enums on Android, so iOS and the web
 * need this; each mode is written by its serial name, the same one the web address shows.
 */
internal object ProfileModeNavType : NavType<ProfileMode>(isNullableAllowed = false) {
    private val descriptor = ProfileMode.serializer().descriptor

    override fun serializeAsValue(value: ProfileMode): String =
        descriptor.getElementName(value.ordinal)

    /** Throws for a mode the app doesn't have, so a mistyped address opens nothing. */
    override fun parseValue(value: String): ProfileMode =
        requireNotNull(ProfileMode.entries.firstOrNull { serializeAsValue(it) == value }) {
            "No profile mode '$value'"
        }

    override fun put(bundle: SavedState, key: String, value: ProfileMode) = bundle.write {
        putString(key, serializeAsValue(value))
    }

    /**
     * An address without a mode (#profile) stores none; navigation can't see the route's Kotlin
     * default for a custom type, so the same default is given here.
     */
    override fun get(bundle: SavedState, key: String): ProfileMode =
        bundle.read { getStringOrNull(key) }?.let(::parseValue) ?: NavDestinations.Profile().mode
}
