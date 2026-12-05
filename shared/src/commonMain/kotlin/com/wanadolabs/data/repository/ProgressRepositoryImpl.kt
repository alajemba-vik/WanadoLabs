package com.wanadolabs.data.repository

import com.wanadolabs.data.local.PreferencesManager
import com.wanadolabs.data.model.LabProgress
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds

/**
 * Stars, streak and settings, stored as simple key-value pairs on the device. [today] is the
 * current day as whole days since 1970 (tests pass their own).
 */
class ProgressRepositoryImpl(
    private val prefs: PreferencesManager,
    private val today: () -> Long = ::utcEpochDay,
) : ProgressRepository {
    override fun stars(labId: String): Int = prefs.getString(starsKey(labId))?.toIntOrNull() ?: 0

    override fun completed(labId: String): Boolean = stars(labId) > 0

    override fun record(labId: String, stars: Int) {
        if (stars > stars(labId)) prefs.putString(starsKey(labId), stars.toString())
        val day = today()
        val last = lastActiveDay()
        if (last != day) {
            val streak = if (last == day - 1) savedStreak() + 1 else 1
            prefs.putString(PREF_STREAK_COUNT, streak.toString())
            prefs.putString(PREF_STREAK_DAY, day.toString())
        }
    }

    override fun totalStars(labIds: List<String>): Int = labIds.sumOf { stars(it) }

    override fun xp(labIds: List<String>): Int = totalStars(labIds) * LabProgress.XP_PER_STAR

    override fun streak(): Int {
        val last = lastActiveDay() ?: return 0
        return if (today() - last <= 1) savedStreak() else 0
    }

    override var namesOn by flag("settings.names", default = false)
    override var hapticsOn by flag("settings.haptics", default = true)
    override var puffPuffOn by flag("settings.puff-puff", default = true)
    override var walkthroughsOn by flag("settings.walkthroughs", default = true)

    override fun hasSeenCoach(key: String): Boolean = prefs.getString(coachKey(key)) == ON

    override fun markCoachSeen(key: String) = prefs.putString(coachKey(key), ON)

    override fun snapshot(labIds: List<String>): LabProgress =
        LabProgress(labIds.associateWith { stars(it) }.filterValues { it > 0 }, streak())

    private fun lastActiveDay() = prefs.getString(PREF_STREAK_DAY)?.toLongOrNull()

    private fun savedStreak() = prefs.getString(PREF_STREAK_COUNT)?.toIntOrNull() ?: 0

    private fun starsKey(labId: String) = "stars.$labId"

    private fun coachKey(key: String) = "coach.$key"

    /** A setting kept as "1" or "0" under [key]; [default] until the person changes it. */
    private fun flag(key: String, default: Boolean) =
        object : ReadWriteProperty<Any?, Boolean> {
            override fun getValue(thisRef: Any?, property: KProperty<*>): Boolean =
                prefs.getString(key)?.let { it == ON } ?: default

            override fun setValue(thisRef: Any?, property: KProperty<*>, value: Boolean) =
                prefs.putString(key, if (value) ON else OFF)
        }

    private companion object {
        const val PREF_STREAK_DAY = "streak.day"
        const val PREF_STREAK_COUNT = "streak.count"
        const val ON = "1"
        const val OFF = "0"
    }
}

/** Whole days since 1 January 1970 in UTC, the day the daily streak counts in. */
private fun utcEpochDay(): Long = Clock.System.now().toEpochMilliseconds().milliseconds.inWholeDays
