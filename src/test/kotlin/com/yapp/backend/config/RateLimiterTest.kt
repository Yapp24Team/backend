package com.yapp.backend.config

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RateLimiterTest {
    @Test
    fun perIpLimitAndWindowReset() {
        var now = 0L
        val limiter = RateLimiter(clock = { now })
        repeat(20) { assertTrue(limiter.tryAcquire("1.1.1.1")) }
        assertFalse(limiter.tryAcquire("1.1.1.1"))
        assertTrue(limiter.tryAcquire("2.2.2.2"))
        now += 60_000
        assertTrue(limiter.tryAcquire("1.1.1.1"))
    }

    @Test
    fun globalLimit() {
        val limiter = RateLimiter(perIpLimit = 20, globalLimit = 300, clock = { 0L })
        repeat(300) { assertTrue(limiter.tryAcquire("ip${it / 20}")) }
        assertFalse(limiter.tryAcquire("other"))
    }

    @Test
    fun staleBucketsAreCleaned() {
        var now = 0L
        val limiter = RateLimiter(clock = { now })
        repeat(50) { limiter.tryAcquire("ip$it") }
        assertEquals(50, limiter.size())
        now += 120_000
        limiter.tryAcquire("new")
        assertEquals(1, limiter.size())
    }

    @Test
    fun protectedPaths() {
        assertTrue(ProtectionFilter.isProtectedPath("/api/exchanges/abc/reply"))
        assertTrue(ProtectionFilter.isProtectedPath("/api/donations"))
        assertFalse(ProtectionFilter.isProtectedPath("/api/exchanges/abc"))
        assertFalse(ProtectionFilter.isProtectedPath("/api/health"))
    }
}
