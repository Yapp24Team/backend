package com.yapp.backend.config

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/** 고정 윈도우 레이트 리미터. IP별 한도와 전역 한도를 함께 검사한다. */
class RateLimiter(
    private val perIpLimit: Int = 20,
    private val globalLimit: Int = 300,
    private val windowMillis: Long = 60_000L,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private class Bucket(val windowStart: Long) {
        val count = AtomicInteger(0)
    }

    private val buckets = ConcurrentHashMap<String, Bucket>()
    private var globalBucket = Bucket(clock())
    private var lastCleanup = clock()

    fun size(): Int = buckets.size

    @Synchronized
    fun tryAcquire(ip: String): Boolean {
        val now = clock()
        cleanup(now)
        if (now - globalBucket.windowStart >= windowMillis) globalBucket = Bucket(now)
        if (globalBucket.count.get() >= globalLimit) return false

        var bucket = buckets[ip]
        if (bucket == null || now - bucket.windowStart >= windowMillis) {
            bucket = Bucket(now)
            buckets[ip] = bucket
        }
        if (bucket.count.get() >= perIpLimit) return false
        bucket.count.incrementAndGet()
        globalBucket.count.incrementAndGet()
        return true
    }

    private fun cleanup(now: Long) {
        if (now - lastCleanup < windowMillis) return
        lastCleanup = now
        buckets.entries.removeIf { now - it.value.windowStart >= windowMillis }
    }
}
