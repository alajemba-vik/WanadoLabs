package com.wanadolabs

import com.wanadolabs.data.repository.ProgressRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ProgressRepositoryTest {
    private val store = HashMap<String, String>()
    private var day = 100L
    private fun repo() = ProgressRepository({ store[it] }, { k, v -> store[k] = v }, { day })

    @Test fun keepsBestStars() {
        val r = repo()
        r.record("a", 2); r.record("a", 1); r.record("b", 3)
        assertEquals(2, r.stars("a")); assertTrue(r.completed("b")); assertEquals(5, r.totalStars(listOf("a", "b", "c"))); assertEquals(50, r.xp(listOf("a", "b")))
    }

    @Test fun streakCountsConsecutiveDays() {
        val r = repo()
        r.record("a", 1); assertEquals(1, r.streak())
        r.record("b", 1); assertEquals(1, r.streak())
        day = 101; r.record("c", 1); assertEquals(2, r.streak())
        day = 102; assertEquals(2, r.streak())
        day = 103; assertEquals(0, r.streak())
        r.record("d", 1); assertEquals(1, r.streak())
    }
}
