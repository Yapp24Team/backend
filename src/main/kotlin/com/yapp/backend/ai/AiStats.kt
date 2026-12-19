package com.yapp.backend.ai

import org.springframework.stereotype.Component
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RestController
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/** AI 메서드별 호출 수, fallback 수, 평균 지연, 누적 토큰 집계 */
@Component
class AiStats {
    private class Entry {
        val count = AtomicLong()
        val fallbackCount = AtomicLong()
        val totalMs = AtomicLong()
        val inputTokens = AtomicLong()
        val outputTokens = AtomicLong()
    }

    private val entries = ConcurrentHashMap<String, Entry>()

    fun record(method: String, fallback: Boolean, ms: Long, inputTokens: Long, outputTokens: Long) {
        val e = entries.computeIfAbsent(method) { Entry() }
        e.count.incrementAndGet()
        if (fallback) e.fallbackCount.incrementAndGet()
        e.totalMs.addAndGet(ms)
        e.inputTokens.addAndGet(inputTokens)
        e.outputTokens.addAndGet(outputTokens)
    }

    fun snapshot(): Map<String, Any> {
        val methods = entries.toSortedMap().mapValues { (_, e) ->
            val c = e.count.get()
            mapOf(
                "count" to c,
                "fallbackCount" to e.fallbackCount.get(),
                "avgMs" to if (c == 0L) 0L else e.totalMs.get() / c,
                "inputTokens" to e.inputTokens.get(),
                "outputTokens" to e.outputTokens.get(),
            )
        }
        return mapOf(
            "methods" to methods,
            "totalInputTokens" to entries.values.sumOf { it.inputTokens.get() },
            "totalOutputTokens" to entries.values.sumOf { it.outputTokens.get() },
        )
    }
}

@RestController
class AiStatsController(private val stats: AiStats) {
    @GetMapping("/api/ai/stats")
    fun stats(): Map<String, Any> = stats.snapshot()
}
