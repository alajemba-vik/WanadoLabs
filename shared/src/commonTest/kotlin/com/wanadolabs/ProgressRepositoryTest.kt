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

    private fun repo() = ProgressRepositoryImpl(PreferencesManager(settings), { _, _ -> }, { day })

    @Test
    fun safetyInductionIsLocalAndDoesNotAwardProgress() {
        val progress = repo()
        progress.completeSafety("electronics")
        assertTrue(repo().safetyCompleted("electronics"))
        assertEquals(false, progress.safetyCompleted("hardware"))
        assertEquals(0, progress.streak())
        assertEquals(0, progress.stars("electronics/p0/00"))
        progress.reset().getOrThrow()
        assertEquals(false, repo().safetyCompleted("electronics"))
    }

    @Test
    fun keepsBestStars() {
        val progress = repo()
        progress.record("a", 2)
        progress.record("a", 1)
        progress.record("b", 3)
        assertEquals(2, progress.stars("a"))
        assertTrue(progress.completed("b"))
        assertEquals(5, progress.totalStars(listOf("a", "b", "c")))
        assertEquals(50, progress.xp(listOf("a", "b")))
    }

    @Test
    fun streakCountsConsecutiveDays() {
        val progress = repo()
        progress.record("a", 1)
        assertEquals(1, progress.streak())
        progress.record("b", 1)
        assertEquals(1, progress.streak())
        day = 101
        progress.record("c", 1)
        assertEquals(2, progress.streak())
        day = 102
        assertEquals(2, progress.streak())
        day = 103
        assertEquals(0, progress.streak())
        progress.record("d", 1)
        assertEquals(1, progress.streak())
    }
}
