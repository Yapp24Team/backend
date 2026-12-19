package com.yapp.backend.ai

import org.springframework.http.HttpStatus
import org.springframework.web.client.HttpClientErrorException
import org.springframework.web.client.HttpServerErrorException
import org.springframework.web.client.ResourceAccessException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class RetryTest {
    @Test
    fun retriesOnceOn5xxThenSucceeds() {
        var calls = 0
        val sleeps = mutableListOf<Long>()
        val r = Retry.run(sleeper = { sleeps += it }) {
            if (++calls == 1) throw HttpServerErrorException(HttpStatus.BAD_GATEWAY) else "ok"
        }
        assertEquals("ok", r)
        assertEquals(2, calls)
        assertEquals(listOf(300L), sleeps)
    }

    @Test
    fun retriesOnlyOnce() {
        var calls = 0
        assertFailsWith<ResourceAccessException> {
            Retry.run(sleeper = {}) { calls++; throw ResourceAccessException("timeout") }
        }
        assertEquals(2, calls)
    }

    @Test
    fun noRetryOn400() {
        var calls = 0
        assertFailsWith<HttpClientErrorException> {
            Retry.run(sleeper = {}) { calls++; throw HttpClientErrorException(HttpStatus.BAD_REQUEST) }
        }
        assertEquals(1, calls)
    }

    @Test
    fun retriesOn429() {
        var calls = 0
        Retry.run(sleeper = {}) { if (++calls == 1) throw HttpClientErrorException(HttpStatus.TOO_MANY_REQUESTS) }
        assertEquals(2, calls)
    }
}
