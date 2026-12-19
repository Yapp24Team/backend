package com.yapp.backend.ai

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PostProcessTest {
    @Test
    fun mergedNameCut() {
        assertEquals("각자 방 동시상영 세트", PostProcess.mergedName("\"각자 방 동시상영 세트\""))
        val n = PostProcess.mergedName("따뜻하게 나눠 쓰는 완전체 세트 풀버전")
        assertTrue(n.length <= 14, n)
    }

    @Test
    fun mergedStoryKeepsBothSentences() {
        val s = PostProcess.mergedStory("첫 문장이다. 둘째 문장이다. 셋째 문장이다.")
        assertEquals("첫 문장이다. 둘째 문장이다.", s)
        val long = "가".repeat(80) + ". " + "나 ".repeat(40) + "."
        val out = PostProcess.mergedStory(long)
        assertTrue(out.length <= 131)
        assertTrue(out.startsWith("가"))
        assertTrue(out.endsWith("…"))
    }

    @Test
    fun evaluationKeepsTail() {
        val raw = "가".repeat(200) + " 산타 적합도 50%"
        val out = PostProcess.evaluation(raw, 91)
        assertTrue(out.length <= 120, "${out.length}")
        assertTrue(out.endsWith("산타 적합도 91%"))
    }

    @Test
    fun reportTone() {
        assertEquals("fb", PostProcess.opinion("배달 업무 적합성 보류", "fb"))
        assertEquals("fb", PostProcess.prescription("처방: 이브 당일 배달 업무 제외", "fb"))
        assertEquals("fb", PostProcess.prescription("처방: 푹 쉴 것", "fb"))
        assertEquals("처방: 배달 가능. 단, 이불 지참", PostProcess.prescription("배달 가능. 단, 이불 지참", "fb").replace("처방: 처방", "처방"))
    }

    @Test
    fun codenameFallback() {
        assertEquals("기본", PostProcess.codename("ab", "기본"))
    }
}

class PostProcessV3Test {
    @org.junit.jupiter.api.Test
    fun followUpEndsWithQuestionAndFits() {
        val r = PostProcess.followUp("이불 속이라 하셨는데 선물은 누구와 개봉하십니까")!!
        org.junit.jupiter.api.Assertions.assertTrue(r.endsWith("?") && r.length <= 90)
        org.junit.jupiter.api.Assertions.assertNull(PostProcess.followUp("  "))
    }

    @org.junit.jupiter.api.Test
    fun suggestionsFallbackFitLength() {
        val fb = Fallbacks.epitaphSuggestions("이불 밖 위험 감지 산타", "붕어빵 장갑", "핫팩")
        org.junit.jupiter.api.Assertions.assertEquals(3, fb.size)
        org.junit.jupiter.api.Assertions.assertTrue(fb.all { it.length <= 40 })
        org.junit.jupiter.api.Assertions.assertNull(PostProcess.suggestion("가".repeat(51)))
    }

    @org.junit.jupiter.api.Test
    fun followUpPromptUsesChosenFormat() {
        val qa = listOf(QA("q", "이불"))
        org.junit.jupiter.api.Assertions.assertTrue(Prompts.followUp(qa, 1).contains("상황극형"))
        org.junit.jupiter.api.Assertions.assertTrue(Prompts.pickSeed(qa, listOf(SeedCandidate(1, "a", "b"))).contains("후보 반쪽"))
    }
}
