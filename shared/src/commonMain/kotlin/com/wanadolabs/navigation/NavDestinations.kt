package com.wanadolabs.navigation

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Every place in the app. Routes are type-safe; the serial names are what the web build shows in the
 * address bar after the #, so a lab can be bookmarked or shared as …/#lab/elec-p1-05.
 */
@Serializable
sealed interface NavDestinations {
    @Serializable @SerialName("welcome")
    data object Onboarding : NavDestinations

    @Serializable @SerialName("home")
    data object Home : NavDestinations

    /** One workshop's path of chapters and labs. */
    @Serializable @SerialName("workshop")
    data class Workshop(val fieldId: String) : NavDestinations

    /** A lab on the bench; [labId] is a catalog id, or a person's own lab with the user-lab prefix. */
    @Serializable @SerialName("lab")
    data class Lab(val labId: String) : NavDestinations

    @Serializable @SerialName("studio")
    data object Studio : NavDestinations

    /** The profile page; [mode] is "", "signup" or "signin". */
    @Serializable @SerialName("profile")
    data class Profile(val mode: String = "") : NavDestinations

    @Serializable @SerialName("settings")
    data object Settings : NavDestinations
}
