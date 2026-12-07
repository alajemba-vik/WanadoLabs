package com.wanadolabs.data.repository

import com.wanadolabs.data.local.LearnerKeys
import com.wanadolabs.data.local.PreferencesManager
import com.wanadolabs.data.model.LabProgress
import com.wanadolabs.data.progression.RewardPolicy
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds

/**
 * Stars, streak, tips seen and settings, stored as simple key-value pairs on the device. Each
 * finished lab also goes to [sendCompletion] (the app passes
 * [com.wanadolabs.data.progression.ProgressionRepository.submitOfficialCompletion]), which keeps it
 * for the server when the learner is signed in. [today] is the current day as whole days since 1970
 * (tests pass their own).
 */
class ProgressRepositoryImpl(
    private val prefs: PreferencesManager,
    private val sendCompletion: (labId: String, stars: Int) -> Unit,
    private val today: () -> Long = ::utcEpochDay,
) : ProgressRepository {
    override fun stars(labId: String): Int = prefs.bestStars(labId)

    override fun completed(labId: String): Boolean = stars(labId) > 0

    override fun record(labId: String, stars: Int) {
        if (stars > stars(labId)) prefs.putString(LearnerKeys.stars(labId), stars.toString())
        val day = today()
        val last = lastActiveDay()
        if (last != day) {
            val streak = if (last == day - 1) savedStreak() + 1 else 1
            prefs.putString(LearnerKeys.STREAK_COUNT, streak.toString())
            prefs.putString(LearnerKeys.STREAK_DAY, day.toString())
        }
        sendCompletion(labId, stars)
    }

    override fun adopt(starsByLab: Map<String, Int>) {
        for ((labId, earned) in starsByLab) if (earned > stars(labId))
            prefs.putString(LearnerKeys.stars(labId), earned.toString())
    }

    override fun totalStars(labIds: List<String>): Int = labIds.sumOf { stars(it) }

    override fun xp(labIds: List<String>): Int = totalStars(labIds) * RewardPolicy.XP_PER_STAR

    override fun streak(): Int {
        val last = lastActiveDay() ?: return 0
        return if (today() - last <= 1) savedStreak() else 0
    }

    override var namesOn by flag("settings.names", default = false)
    override var hapticsOn by flag("settings.haptics", default = true)
    override var puffPuffOn by flag("settings.puff-puff", default = true)
    override var walkthroughsOn by flag("settings.walkthroughs", default = true)

    override fun safetyCompleted(field: String): Boolean =
        prefs.hasSeen(LearnerKeys.safetyCompleted(field))

    override fun completeSafety(field: String) = prefs.markSeen(LearnerKeys.safetyCompleted(field))

    override fun hasSeenCoach(key: String): Boolean = prefs.hasSeen(LearnerKeys.coachSeen(key))

    override fun markCoachSeen(key: String) = prefs.markSeen(LearnerKeys.coachSeen(key))

    override fun reset(): Result<Unit> = runCatching {
        prefs.removeAll(LearnerKeys::isLearnerState)
    }

    override fun snapshot(labIds: List<String>): LabProgress =
        LabProgress(labIds.associateWith { stars(it) }.filterValues { it > 0 }, streak())

    private fun lastActiveDay() = prefs.getString(LearnerKeys.STREAK_DAY)?.toLongOrNull()

    private fun savedStreak() = prefs.getString(LearnerKeys.STREAK_COUNT)?.toIntOrNull() ?: 0

    /** A setting kept under [key]; [default] until the person changes it. */
    private fun flag(key: String, default: Boolean) =
        object : ReadWriteProperty<Any?, Boolean> {
            override fun getValue(thisRef: Any?, property: KProperty<*>): Boolean =
                prefs.getFlag(key) ?: default

            override fun setValue(thisRef: Any?, property: KProperty<*>, value: Boolean) =
                prefs.putFlag(key, value)
        }
}

/** The best stars kept on this device for [labId]; 0 when it was never finished. */
internal fun PreferencesManager.bestStars(labId: String): Int =
    getString(LearnerKeys.stars(labId))?.toIntOrNull() ?: 0

/** Whole days since 1 January 1970 in UTC, the day the daily streak counts in. */
private fun utcEpochDay(): Long = Clock.System.now().toEpochMilliseconds().milliseconds.inWholeDays
