package com.wanadolabs.navigation

import com.wanadolabs.data.model.isUserLabId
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
                if (isUserLabId(labId)) labId else labId.replace('/', '-')

            /** The lab id behind an [address], or the id itself when it already is one. */
            fun idFromAddress(address: String): String =
                if (isUserLabId(address) || '/' in address) address else address.replace('-', '/')
        }
    }

    @Serializable @SerialName("studio") data object Studio : NavDestinations

    @Serializable @SerialName("studio-edit") data class StudioEdit(val id: String) : NavDestinations

    /** The profile page, opened on [mode]. */
    @Serializable
    @SerialName("profile")
    data class Profile(val mode: ProfileMode = ProfileMode.OVERVIEW) : NavDestinations

    @Serializable @SerialName("settings") data object Settings : NavDestinations

    @Serializable @SerialName("community") data object Community : NavDestinations

    @Serializable
    @SerialName("community-lab")
    data class CommunityLab(val id: String) : NavDestinations

    @Serializable @SerialName("challenges") data object Challenges : NavDestinations

    @Serializable @SerialName("challenge") data class Challenge(val id: String) : NavDestinations

    @Serializable @SerialName("leagues") data object Leagues : NavDestinations

    @Serializable @SerialName("league") data class League(val id: String) : NavDestinations

    @Serializable @SerialName("activity") data object Activity : NavDestinations

    @Serializable @SerialName("library") data object Library : NavDestinations

    @Serializable @SerialName("ranks") data object Ranks : NavDestinations

    @Serializable
    @SerialName("join-challenge")
    data class JoinChallenge(val token: String) : NavDestinations

    @Serializable
    @SerialName("join-league")
    data class JoinLeague(val token: String) : NavDestinations

    @Serializable
    @SerialName("community-bench")
    data class CommunityBench(val id: String) : NavDestinations

    @Serializable
    @SerialName("challenge-bench")
    data class ChallengeBench(val id: String) : NavDestinations

    @Serializable
    @SerialName("round-bench")
    data class RoundBench(val leagueId: String, val roundId: String) : NavDestinations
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
