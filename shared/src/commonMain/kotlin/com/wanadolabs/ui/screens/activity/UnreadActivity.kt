package com.wanadolabs.ui.screens.activity

import com.wanadolabs.data.activity.ActivityRepository
import com.wanadolabs.data.repository.AuthRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * How many Activity entries the learner hasn't read, shared by every bell and by Profile's Activity
 * row, so they all show one number. There are no push notifications (the app has no server): the
 * bells read it again now and then while they are on screen ([refresh]), and Activity itself sets
 * it whenever it reads the feed or marks entries read ([set]).
 */
class UnreadActivity(
    private val activity: ActivityRepository,
    private val auth: AuthRepository,
) {
    private val _count = MutableStateFlow(0)

    /** The unread count; 0 while signed out. */
    val count: StateFlow<Int> = _count.asStateFlow()

    /** Reads the count from the server. A failure keeps the last count. */
    suspend fun refresh() {
        if (!auth.signedIn) {
            _count.value = 0
            return
        }
        activity.unreadCount().onSuccess { _count.value = it }
    }

    /** The count as Activity has just read or changed it. */
    fun set(count: Int) {
        _count.value = count.coerceAtLeast(0)
    }
}
