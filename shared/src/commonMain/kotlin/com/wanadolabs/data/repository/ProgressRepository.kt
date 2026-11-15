package com.wanadolabs.data.repository

import com.wanadolabs.data.epochDay
import com.wanadolabs.data.prefGet
import com.wanadolabs.data.prefSet

/** Stars, streak and settings. Stored as simple key-value pairs on the device. */
class ProgressRepository(
    private val get: (String) -> String? = ::prefGet,
    private val set: (String, String) -> Unit = ::prefSet,
    private val today: () -> Long = ::epochDay
) {
    fun stars(labId: String): Int = get("stars.$labId")?.toIntOrNull() ?: 0
    fun completed(labId: String): Boolean = stars(labId) > 0

    /** Records a finished lab, keeping the best result, and updates the daily streak. */
    fun record(labId: String, stars: Int) {
        if (stars > stars(labId)) set("stars.$labId", stars.toString())
        val day = today()
        val last = get("streak.day")?.toLongOrNull()
        val count = get("streak.count")?.toIntOrNull() ?: 0
        if (last != day) {
            set("streak.count", (if (last == day - 1) count + 1 else 1).toString())
            set("streak.day", day.toString())
        }
    }

    fun totalStars(labIds: List<String>): Int = labIds.sumOf { stars(it) }
    fun xp(labIds: List<String>): Int = totalStars(labIds) * 10

    /** The current streak, or 0 if the last active day was before yesterday. */
    fun streak(): Int {
        val last = get("streak.day")?.toLongOrNull() ?: return 0
        return if (today() - last <= 1) get("streak.count")?.toIntOrNull() ?: 0 else 0
    }

    var namesOn: Boolean
        get() = get("settings.names") == "1"
        set(v) = set("settings.names", if (v) "1" else "0")
    var hapticsOn: Boolean
        get() = get("settings.haptics") != "0"
        set(v) = set("settings.haptics", if (v) "1" else "0")

    /** Coaching is opt-out, but never forced after the first introduction. */
    var puffPuffOn: Boolean
        get() = get("settings.puff-puff") != "0"
        set(v) = set("settings.puff-puff", if (v) "1" else "0")
    var walkthroughsOn: Boolean
        get() = get("settings.walkthroughs") != "0"
        set(v) = set("settings.walkthroughs", if (v) "1" else "0")

    fun hasSeenCoach(key: String): Boolean = get("coach.$key") == "1"
    fun markCoachSeen(key: String) = set("coach.$key", "1")
}
