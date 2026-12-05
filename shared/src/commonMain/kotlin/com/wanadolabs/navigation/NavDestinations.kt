package com.wanadolabs.navigation

import com.wanadolabs.data.model.USER_LAB_PREFIX
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Every place in the app. Routes are type-safe; the serial names are what the web build shows in
 * the address bar after the #, so a lab can be bookmarked or shared as …/#lab/electronics-p1-05.
 */
@Serializable
sealed interface NavDestinations {
    @Serializable @SerialName("welcome") data object Onboarding : NavDestinations

    @Serializable @SerialName("home") data object Home : NavDestinations

    /** One workshop's path of chapters and labs. */
    @Serializable @SerialName("workshop") data class Workshop(val fieldId: String) : NavDestinations

    /**
     * A lab on the bench; [labId] is a catalog id, or a person's own lab with the user-lab prefix.
     */
    @Serializable
    @SerialName("lab")
    data class Lab(val labId: String) : NavDestinations {
        companion object {
            /** How a lab reads in the address bar: electronics/p1/05 becomes electronics-p1-05. */
            fun address(labId: String): String =
                if (labId.startsWith(USER_LAB_PREFIX)) labId else labId.replace('/', '-')

            /** The lab id behind an [address], or the id itself when it already is one. */
            fun idFromAddress(address: String): String =
                if (address.startsWith(USER_LAB_PREFIX) || '/' in address) address
                else address.replace('-', '/')
        }
    }

    @Serializable @SerialName("studio") data object Studio : NavDestinations

    /** The profile page, opened on [mode]. */
    @Serializable
    @SerialName("profile")
    data class Profile(val mode: ProfileMode = ProfileMode.OVERVIEW) : NavDestinations

    @Serializable @SerialName("settings") data object Settings : NavDestinations
}

/**
 * What the profile page opens on: the overview, or straight into one of the two forms. The serial
 * names are how a mode reads in the web address (#profile?mode=signup).
 */
@Serializable
enum class ProfileMode {
    @SerialName("overview") OVERVIEW,
    @SerialName("signup") SIGN_UP,
    @SerialName("signin") SIGN_IN,
}
