package com.wanadolabs

import com.russhwolf.settings.MapSettings
import com.wanadolabs.data.local.DeviceProgress
import com.wanadolabs.data.local.LearnerKeys
import com.wanadolabs.data.local.PreferencesManager
import com.wanadolabs.data.repository.ProgressRepositoryImpl
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The stars and streak on the device belong to one account at a time. */
class DeviceProgressTest {
    private val prefs = PreferencesManager(MapSettings())
    private val progress = ProgressRepositoryImpl(prefs, { _, _ -> }, { DAY })

    @Test
    fun aGuestsProgressGoesToTheFirstAccount() {
        progress.record(LAB, 3)
        DeviceProgress.claim(prefs, ADA)
        assertEquals(3, progress.stars(LAB))
        assertEquals(1, progress.streak())
    }

    @Test
    fun anotherAccountStartsWithoutTheFirstOnesProgress() {
        DeviceProgress.claim(prefs, ADA)
        progress.record(LAB, 3)

        DeviceProgress.claim(prefs, BEN)
        assertEquals(0, progress.stars(LAB))
        assertEquals(0, progress.streak())
        progress.record(OTHER_LAB, 1)

        // Ada comes back to her own stars, and Ben's wait for him.
        DeviceProgress.claim(prefs, ADA)
        assertEquals(3, progress.stars(LAB))
        assertEquals(0, progress.stars(OTHER_LAB))
        assertEquals(1, progress.streak())

        DeviceProgress.claim(prefs, BEN)
        assertEquals(0, progress.stars(LAB))
        assertEquals(1, progress.stars(OTHER_LAB))
    }

    @Test
    fun aGuestAfterSignOutStartsAfreshAndTheirProgressGoesToTheNextAccount() {
        DeviceProgress.claim(prefs, ADA)
        progress.record(LAB, 3)

        DeviceProgress.release(prefs)
        assertEquals(0, progress.stars(LAB))
        progress.record(OTHER_LAB, 2)

        // Ben signs in: the guest's lab is his, and none of Ada's.
        DeviceProgress.claim(prefs, BEN)
        assertEquals(0, progress.stars(LAB))
        assertEquals(2, progress.stars(OTHER_LAB))

        // Ada never sees the guest's lab.
        DeviceProgress.claim(prefs, ADA)
        assertEquals(3, progress.stars(LAB))
        assertEquals(0, progress.stars(OTHER_LAB))
    }

    @Test
    fun theSameAccountSigningInAgainKeepsItsProgress() {
        DeviceProgress.claim(prefs, ADA)
        progress.record(LAB, 2)
        DeviceProgress.claim(prefs, ADA)
        assertEquals(2, progress.stars(LAB))
    }

    @Test
    fun aResetForgetsProgressPutAside() {
        DeviceProgress.claim(prefs, ADA)
        progress.record(LAB, 3)
        DeviceProgress.claim(prefs, BEN)
        assertTrue(prefs.keys().any { LearnerKeys.isPutAsideFor(ADA, it) })

        progress.reset().getOrThrow()
        DeviceProgress.claim(prefs, ADA)
        assertEquals(0, progress.stars(LAB))
    }

    private companion object {
        const val ADA = "uidAda"
        const val BEN = "uidBen"
        const val LAB = "electronics/p1/01"
        const val OTHER_LAB = "electronics/p1/02"
        const val DAY = 20_000L
    }
}
