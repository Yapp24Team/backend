package com.yapp.backend.ai

import kotlin.test.Test
import kotlin.test.assertEquals

class AiStatsTest {
    @Test
    fun aggregates() {
        val s = AiStats()
        s.record("merge", false, 100, 10, 5)
        s.record("merge", true, 300, 0, 0)
        @Suppress("UNCHECKED_CAST")
        val m = (s.snapshot()["methods"] as Map<String, Map<String, Any>>)["merge"]!!
        assertEquals(2L, m["count"])
        assertEquals(1L, m["fallbackCount"])
        assertEquals(200L, m["avgMs"])
        assertEquals(10L, m["inputTokens"])
    }
}
