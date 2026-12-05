package com.wanadolabs.data.repository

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
}
