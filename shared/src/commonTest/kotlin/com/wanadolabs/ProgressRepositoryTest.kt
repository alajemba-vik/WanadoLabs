package com.wanadolabs

import com.russhwolf.settings.MapSettings
import com.wanadolabs.data.local.PreferencesManager
import com.wanadolabs.data.repository.ProgressRepositoryImpl
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ProgressRepositoryTest {
    private var day = 100L
    private val settings = MapSettings()

    private fun repo() = ProgressRepositoryImpl(PreferencesManager(settings), { day })

    @Test
    fun keepsBestStars() {
        val r = repo()
        r.record("a", 2)
        r.record("a", 1)
        r.record("b", 3)
        assertEquals(2, r.stars("a"))
        assertTrue(r.completed("b"))
        assertEquals(5, r.totalStars(listOf("a", "b", "c")))
        assertEquals(50, r.xp(listOf("a", "b")))
    }

    @Test
    fun streakCountsConsecutiveDays() {
        val r = repo()
        r.record("a", 1)
        assertEquals(1, r.streak())
        r.record("b", 1)
        assertEquals(1, r.streak())
        day = 101
        r.record("c", 1)
        assertEquals(2, r.streak())
        day = 102
        assertEquals(2, r.streak())
        day = 103
        assertEquals(0, r.streak())
        r.record("d", 1)
        assertEquals(1, r.streak())
    }
}
