package com.wanadolabs.data.repository

import com.wanadolabs.data.local.PreferencesManager
import com.wanadolabs.data.model.LabProgress
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds

/** Stars, streak and settings. Stored as simple key-value pairs on the device. */
class ProgressRepositoryImpl(
    private val prefs: PreferencesManager,
    private val today: () -> Long = ::utcEpochDay,
) : ProgressRepository {
    private fun get(key: String) = prefs.getString(key)

    private fun set(key: String, value: String) = prefs.putString(key, value)

    override fun stars(labId: String): Int = get("stars.$labId")?.toIntOrNull() ?: 0

    override fun completed(labId: String): Boolean = stars(labId) > 0

    /** Records a finished lab, keeping the best result, and updates the daily streak. */
    override fun record(labId: String, stars: Int) {
        if (stars > stars(labId)) set("stars.$labId", stars.toString())
        val day = today()
        val last = get("streak.day")?.toLongOrNull()
        val count = get("streak.count")?.toIntOrNull() ?: 0
        if (last != day) {
            set("streak.count", (if (last == day - 1) count + 1 else 1).toString())
            set("streak.day", day.toString())
        }
    }

    override fun totalStars(labIds: List<String>): Int = labIds.sumOf { stars(it) }

    override fun xp(labIds: List<String>): Int = totalStars(labIds) * 10

    /** The current streak, or 0 if the last active day was before yesterday. */
    override fun streak(): Int {
        val last = get("streak.day")?.toLongOrNull() ?: return 0
        return if (today() - last <= 1) get("streak.count")?.toIntOrNull() ?: 0 else 0
    }

    override var namesOn: Boolean
        get() = get("settings.names") == "1"
        set(v) = set("settings.names", if (v) "1" else "0")

    override var hapticsOn: Boolean
        get() = get("settings.haptics") != "0"
        set(v) = set("settings.haptics", if (v) "1" else "0")

    /** Coaching is opt-out, but never forced after the first introduction. */
    override var puffPuffOn: Boolean
        get() = get("settings.puff-puff") != "0"
        set(v) = set("settings.puff-puff", if (v) "1" else "0")

    override var walkthroughsOn: Boolean
        get() = get("settings.walkthroughs") != "0"
        set(v) = set("settings.walkthroughs", if (v) "1" else "0")

    override fun hasSeenCoach(key: String): Boolean = get("coach.$key") == "1"

    override fun markCoachSeen(key: String) = set("coach.$key", "1")

    override fun snapshot(labIds: List<String>): LabProgress =
        LabProgress(labIds.associateWith { stars(it) }.filterValues { it > 0 }, streak())
}

/** Whole days since 1 January 1970 in UTC, the day the daily streak counts in. */
private fun utcEpochDay(): Long = Clock.System.now().epochSeconds.seconds.inWholeDays
