package com.wanadolabs.data.identity

/**
 * The learner's public identity: a unique username, a display name and an avatar, set up after
 * signing in and only when the learner wants to take part in challenges, leagues or the community
 * library. Official labs never need it.
 *
 * Every call returns a [Result]. Failures are a [ProfileException] when the reason is the learner's
 * identity (a taken or refused name, no sign-in, no profile yet), otherwise the failure of the call
 * itself ([com.wanadolabs.data.remote.firestore.FirestoreException],
 * [com.wanadolabs.data.remote.NetworkException]). Names are checked on the device first
 * ([UsernamePolicy], [DisplayNamePolicy]) and again by the security rules.
 */
interface ProfileRepository {
    /**
     * The signed-in learner's profile, or null when they haven't set it up yet. Used by the profile
     * page, the identity editor and to decide whether to offer identity setup.
     */
    suspend fun ownProfile(): Result<OwnProfile?>

    /**
     * Whether [username] (as typed; it is normalised first) is free, for the setup and change
     * forms. A name the policy refuses fails with its [ProfileProblem] instead. A name already held
     * by the learner counts as free.
     */
    suspend fun isUsernameFree(username: String): Result<Boolean>

    /**
     * Identity setup: creates the account record, reserves the username and creates the profile and
     * the progression record, in one commit, so it either all happens or none of it does. Retrying
     * after an interrupted call that did apply returns the profile it made.
     */
    suspend fun setUp(choice: IdentityChoice): Result<OwnProfile>

    /** Changes the display name and avatar. */
    suspend fun updateIdentity(displayName: String, avatar: Avatar): Result<Unit>

    /**
     * Moves the learner to [username]: the new reservation, the profile and the release of the old
     * name in one commit. Allowed once every [UsernamePolicy.CHANGE_INTERVAL].
     */
    suspend fun changeUsername(username: String): Result<Unit>

    /**
     * Other learners by uid, for a page of standings, a league's members or a lab's author, in one
     * round trip. A uid maps to null when that learner's account was deleted ("Former learner").
     */
    suspend fun learners(uids: Collection<String>): Result<Map<String, LearnerSummary?>>
}
