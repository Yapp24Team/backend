package com.yapp.backend.api

import com.yapp.backend.domain.Exchange
import java.time.LocalDateTime
import java.util.Random

/** 제보 상태 계산: REPLIED > APPLIED > OPENED > SENT */
fun trackStatus(completed: Boolean, appliedAt: LocalDateTime?, openedAt: LocalDateTime?): String = when {
    completed -> "REPLIED"
    appliedAt != null -> "APPLIED"
    openedAt != null -> "OPENED"
    else -> "SENT"
}

/** 북극 우체국 후보 풀. 실사용자 반쪽이 있으면 그중에서만, 없으면 시드에서 최대 size개를 무작위로 */
data class PoolPick<T>(val real: Boolean, val pool: List<T>)

fun <T> pickPool(real: List<T>, seeds: List<T>, random: Random, size: Int = 6): PoolPick<T> =
    if (real.isNotEmpty()) PoolPick(true, real.shuffled(random).take(size))
    else PoolPick(false, seeds.shuffled(random).take(size))

/** 같은 반쪽이 여러 번 대기열에 있어도 한 번만 */
fun List<Exchange>.distinctByGift(): List<Exchange> = distinctBy { it.fromGiftId }
