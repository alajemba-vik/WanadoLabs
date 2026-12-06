package com.wanadolabs.data.safety

import com.wanadolabs.data.remote.firestore.PageCursor
import com.wanadolabs.data.remote.networkResult

/** The reader's own block list, including every page, for filtering public labs and standings. */
suspend fun SafetyRepository.blockedIds(): Result<Set<String>> = networkResult {
    val ids = mutableSetOf<String>()
    var cursor: PageCursor? = null
    do {
        val page = blocked(cursor).getOrThrow()
        page.learners.forEach { ids.add(it.uid) }
        cursor = page.next
    } while (cursor != null)
    ids
}
