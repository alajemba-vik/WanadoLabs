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

    /**
     * Safety lab [labId], taken as a detour from the lab beneath it, which finishing it goes back
     * to.
     */
    @Serializable
    @SerialName("safety-lab")
    data class SafetyLab(val labId: String) : NavDestinations

    @Serializable @SerialName("studio") data object Studio : NavDestinations

    @Serializable @SerialName("studio-edit") data class StudioEdit(val id: String) : NavDestinations

    /** The profile page, opened on [mode]. */
    @Serializable
    @SerialName("profile")
    data class Profile(val mode: ProfileMode = ProfileMode.OVERVIEW) : NavDestinations

    @Serializable @SerialName("settings") data object Settings : NavDestinations

    /** The open-source projects the app is built on, from Settings › About. */
    @Serializable @SerialName("licences") data object Licences : NavDestinations

    /**
     * The Library, on its Explore tab: labs other learners shared. Its other tabs, Mine and Saved,
     * open from the page itself or straight from [LibraryMine] and [LibrarySaved].
     */
    @Serializable @SerialName("library") data object Library : NavDestinations

    /** The Library on Mine: every lab the learner made, with where each stands. */
    @Serializable @SerialName("library-mine") data object LibraryMine : NavDestinations

    /** The Library on Saved: labs the learner saved from Explore. */
    @Serializable @SerialName("library-saved") data object LibrarySaved : NavDestinations

    /** The Library's Explore tab, opened on community lab [id] (a shared lab link). */
    @Serializable
    @SerialName("community-lab")
    data class CommunityLab(val id: String) : NavDestinations

    /** The learner's challenges and invitations. */
    @Serializable @SerialName("challenges") data object Challenges : NavDestinations

    /** One challenge. */
    @Serializable @SerialName("challenge") data class Challenge(val id: String) : NavDestinations

    /** The learner's leagues. */
    @Serializable @SerialName("leagues") data object Leagues : NavDestinations

    /** One league. */
    @Serializable @SerialName("league") data class League(val id: String) : NavDestinations

    /** What happened in the learner's challenges, leagues and labs. */
    @Serializable @SerialName("activity") data object Activity : NavDestinations

    /** Every rank and the XP it starts at. */
    @Serializable @SerialName("ranks") data object Ranks : NavDestinations

    /** A challenge invitation link, to accept or decline. */
    @Serializable
    @SerialName("join-challenge")
    data class JoinChallenge(val token: String) : NavDestinations

    /** A league invitation link, to accept or decline. */
    @Serializable
    @SerialName("join-league")
    data class JoinLeague(val token: String) : NavDestinations

    /** Community lab [id] on the bench. */
    @Serializable
    @SerialName("community-bench")
    data class CommunityBench(val id: String) : NavDestinations

    /** Challenge [id]'s next lab on the bench. */
    @Serializable
    @SerialName("challenge-bench")
    data class ChallengeBench(val id: String) : NavDestinations

    /** League round [roundId]'s next lab on the bench. */
    @Serializable
    @SerialName("round-bench")
    data class RoundBench(val leagueId: String, val roundId: String) : NavDestinations

    /** Moderation: shared labs waiting for review. Only moderators reach it. */
    @Serializable @SerialName("moderation") data object Moderation : NavDestinations

    /** The version of community lab [labId] waiting for review, on the bench. */
    @Serializable
    @SerialName("review-bench")
    data class ReviewBench(val labId: String) : NavDestinations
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

    /** The overview with the profile form open, for a signed-in learner with no profile yet. */
    @SerialName("setup") SET_UP,
}
