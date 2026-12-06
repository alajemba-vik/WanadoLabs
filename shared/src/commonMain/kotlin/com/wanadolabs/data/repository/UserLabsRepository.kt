package com.wanadolabs.data.repository

import com.wanadolabs.data.model.UserLab

/** A signed-in person's own labs, synced to their account with a copy kept on the device. */
interface UserLabsRepository {
    val labs: List<UserLab>
    val syncing: Boolean
    /** Why the last [refresh] failed, or null when it worked. The screens put it into words. */
    val error: Throwable?
    /** An unsaved lab from Lab Studio, so "Try it" can open it on the bench before it is saved. */
    var draft: UserLab?

    /** Shows the device copy at once, then replaces it with what the server has. */
    suspend fun refresh()

    fun get(id: String): UserLab?

    /**
     * Creates or overwrites a lab. Succeeds with the saved copy (new labs get their id here); fails
     * with a [com.wanadolabs.data.model.LabTooLargeException] when a part is too long to store. The
     * lab's link to its community lab ([UserLab.communityLabId]) is publishing's, so saving keeps
     * the one the lab has.
     */
    suspend fun save(lab: UserLab): Result<UserLab>

    /**
     * Records on the device that lab [id] is shared as community lab [communityLabId], after
     * publishing wrote the same link on the server in its own commit. A lab not on the device yet
     * gets the link with the next [refresh].
     */
    fun linkPublication(id: String, communityLabId: String)

    suspend fun delete(id: String): Result<Unit>

    fun clear()
}
