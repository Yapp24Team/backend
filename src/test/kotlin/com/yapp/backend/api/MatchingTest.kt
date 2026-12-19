package com.yapp.backend.api

import java.time.LocalDateTime
import java.util.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MatchingTest {
    private val now = LocalDateTime.now()

    @Test
    fun statusPriority() {
        assertEquals("SENT", trackStatus(false, null, null))
        assertEquals("OPENED", trackStatus(false, null, now))
        assertEquals("APPLIED", trackStatus(false, now, now))
        assertEquals("REPLIED", trackStatus(true, now, now))
    }

    @Test
    fun realHalvesOnlyWhenPresent() {
        val picked = pickPool((1L..10L).toList(), (100L..120L).toList(), Random(1))
        assertTrue(picked.real)
        assertEquals(6, picked.pool.size)
        assertTrue(picked.pool.all { it in 1L..10L })
    }

    @Test
    fun fallsBackToSeeds() {
        val picked = pickPool(emptyList(), (100L..120L).toList(), Random(1))
        assertFalse(picked.real)
        assertEquals(6, picked.pool.size)
        assertTrue(picked.pool.all { it in 100L..120L })
        assertEquals(2, pickPool(listOf(1L, 2L), emptyList(), Random(1)).pool.size)
    }
}
