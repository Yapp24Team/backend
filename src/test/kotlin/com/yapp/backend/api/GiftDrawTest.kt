package com.yapp.backend.api

import com.yapp.backend.domain.GiftTypes
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GiftDrawTest {
    @Test
    fun sameAnswersSameGift() {
        val a = listOf("넷플릭스", "차단", "선물을 반으로 쪼갠다")
        assertEquals(GiftTypes.drawFor(a), GiftTypes.drawFor(a.toList()))
    }

    @Test
    fun alwaysOneOfSix() {
        val all = listOf("이불 속", "넷플릭스", "배달 음식", "계획 없음").flatMap { x ->
            listOf("읽씹", "답장", "재결합", "차단").flatMap { y ->
                listOf("그래도 배달", "선물을 반으로 쪼갠다", "내가 갖는다").map { z -> GiftTypes.drawFor(listOf(x, y, z)) }
            }
        }
        assertTrue(all.all { it in GiftTypes.DRAW })
        // 48가지 답변 조합이 한두 종류로 몰리지 않는지
        assertTrue(all.toSet().size >= 5)
    }
}
