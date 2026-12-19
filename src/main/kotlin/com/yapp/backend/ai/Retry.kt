package com.yapp.backend.ai

import org.springframework.web.client.ResourceAccessException
import org.springframework.web.client.RestClientResponseException

/** 429, 5xx, 타임아웃/IO 오류만 1회 재시도한다. */
object Retry {
    fun isRetryable(e: Throwable): Boolean = when (e) {
        is RestClientResponseException -> e.statusCode.value().let { it == 429 || it in 500..599 }
        is ResourceAccessException -> true
        else -> false
    }

    fun <T> run(
        retries: Int = 1,
        delayMs: Long = 300,
        sleeper: (Long) -> Unit = { Thread.sleep(it) },
        block: () -> T,
    ): T {
        var attempt = 0
        while (true) {
            try {
                return block()
            } catch (e: Exception) {
                if (attempt >= retries || !isRetryable(e)) throw e
                attempt++
                sleeper(delayMs)
            }
        }
    }
}
