package com.wanadolabs.data.repository

import com.wanadolabs.data.model.LabProgress

/** Stars, the daily streak and the learner's settings, kept on the device. */
interface ProgressRepository {
    fun stars(labId: String): Int

    fun completed(labId: String): Boolean

    /**
     * Records a finished lab, keeping the best result, and updates the daily streak. Signed in, an
     * official lab is also queued for the server (ProgressionRepository); signed out it waits on
     * the device for the next account that syncs.
     */
    fun record(labId: String, stars: Int)

    /**
     * Keeps the account's stars from the server ([starsByLab]) on this device where they are
     * higher, so every page counts labs finished on another device. Sends nothing and leaves the
     * streak alone.
     */
    fun adopt(starsByLab: Map<String, Int>)

    fun totalStars(labIds: List<String>): Int

    fun xp(labIds: List<String>): Int

    /** The current streak, or 0 if the last active day was before yesterday. */
    fun streak(): Int

    var namesOn: Boolean
    var hapticsOn: Boolean
    /** Coaching is opt-out, but never forced after the first introduction. */
    var puffPuffOn: Boolean
    var walkthroughsOn: Boolean

    /** Whether the learner completed this workshop's safety induction on this device. */
    fun safetyCompleted(field: String): Boolean

    /** Marks an induction complete without awarding stars, XP or league points. */
    fun completeSafety(field: String)

    fun hasSeenCoach(key: String): Boolean

    fun markCoachSeen(key: String)

    /** Stars for each of [labIds] and the current streak, as one value a screen can show. */
    fun snapshot(labIds: List<String>): LabProgress

    /**
     * Forgets everything the learner has done on this device, as on a first launch: the stars of
     * every lab (their own included), the streak, every tip and hint already shown and where they
     * moved the bench's panels, and completions made signed out that no account has taken yet (the
     * keys in [com.wanadolabs.data.local.LearnerKeys]). Their settings, account and own labs stay.
     *
     * A reset is about this device only. A signed-in learner's progress on the server (stars per
     * lab, XP, rank, streak) is their earned record and stays: the rules only ever let XP rise, and
     * only deleting the account removes it. Completions already queued for their account are still
     * sent, since they were earned before the reset.
     */
    fun reset(): Result<Unit>
}
