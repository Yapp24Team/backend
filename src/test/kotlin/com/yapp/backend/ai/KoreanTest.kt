package com.yapp.backend.ai

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class KoreanTest {
    @Test
    fun josa() {
        assertEquals("루돌프 사료를", Korean.eulReulOf("루돌프 사료"))
        assertEquals("케이크와", Korean.gwaWaOf("케이크"))
        assertEquals("책이", Korean.iGaOf("책"))
        assertEquals("집으로", Korean.euroRoOf("집"))
        assertEquals("서울로", Korean.euroRoOf("서울"))
        assertEquals("산타는", Korean.eunNeunOf("산타"))
        assertEquals("abc를", Korean.eulReulOf("abc"))
    }

    @Test
    fun banned() {
        assertNotNull(Korean.violation("씨 발"))
        assertNotNull(Korean.violation("연락처 010-1234-5678"))
        assertNotNull(Korean.violation("a@b.com"))
        assertNull(Korean.violation("혼자 먹는 케이크"))
    }

    @Test
    fun fallbacks() {
        val g = HalfGift("붕어빵 반 마리", "꼬리는 내가 먹었다")
        val n = Fallbacks.reportNotice("산타", "철수", null, null, g)
        assertEquals(1, Regex("크리스마스 계획 부재").findAll(n).count())
        assertFalse(Fallbacks.epitaph("c", "케이크", "루돌프 사료").contains("(를)"))
        assertTrue(Fallbacks.epitaph("c", null, "루돌프 사료").contains("루돌프 사료를 배달"))
    }

    @Test
    fun reportFallback() {
        val qa = listOf(
            QA("q1", "이불 속"), QA("q2", "차단"), QA("q3", "그래도 배달"), QA("q4", "그래도 배달은 합니다"),
        )
        val r = Fallbacks.report("철수", qa)
        assertEquals(4, r.metrics.size)
        assertEquals(Fallbacks.METRIC_NAMES, r.metrics.map { it.name })
        assertTrue(r.immunity in 70..99)
        assertTrue(r.metrics.all { it.score in 0..100 })
        assertTrue(r.prescription.startsWith("처방"))
        val r2 = Fallbacks.report("x", emptyList())
        assertEquals(4, r2.metrics.size)
        assertTrue(r2.immunity in 70..99)
    }

    @Test
    fun mergeFallback() {
        val same = Fallbacks.merge(HalfGift("아이스크림 반쪽", "a"), HalfGift("아이스크림 반쪽", "b"))
        assertTrue(same.name.contains("완벽한 한 쌍"))
        val diff = Fallbacks.merge(HalfGift("벙어리장갑 한 짝", "a"), HalfGift("붕어빵 반 마리", "b"))
        assertTrue(diff.name.contains("세트"))
    }

    @Test
    fun requireClean() {
        assertThrows<AiRejectedException> { AnthropicAiService("", "m").requireClean("야동") }
        AnthropicAiService("", "m").requireClean("꼬리는 내가 먹었다")
    }
}
