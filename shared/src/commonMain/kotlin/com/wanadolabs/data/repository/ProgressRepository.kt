package com.wanadolabs.data.repository

import com.wanadolabs.data.model.LabProgress

/** Stars, the daily streak and the learner's settings, kept on the device. */
interface ProgressRepository {
    fun stars(labId: String): Int

    fun completed(labId: String): Boolean

    /** Records a finished lab, keeping the best result, and updates the daily streak. */
    fun record(labId: String, stars: Int)

    fun totalStars(labIds: List<String>): Int

    fun xp(labIds: List<String>): Int

    /** The current streak, or 0 if the last active day was before yesterday. */
    fun streak(): Int

    var namesOn: Boolean
    var hapticsOn: Boolean
    /** Coaching is opt-out, but never forced after the first introduction. */
    var puffPuffOn: Boolean
    var walkthroughsOn: Boolean

    fun hasSeenCoach(key: String): Boolean

    fun markCoachSeen(key: String)

    /** Stars for each of [labIds] and the current streak, as one value a screen can show. */
    fun snapshot(labIds: List<String>): LabProgress

    /**
     * Forgets everything the learner has done on this device, as on a first launch: the stars of
     * every lab (their own included), the streak, the welcome, every tip and hint already shown and
     * where they moved the bench's panels (the keys in [com.wanadolabs.data.local.LearnerKeys]).
     * Their settings, account and own labs stay. Progress is never synced to an account, so there
     * is nothing to clear on the server.
     */
    fun reset(): Result<Unit>
}
