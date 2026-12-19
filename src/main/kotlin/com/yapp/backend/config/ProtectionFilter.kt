package com.yapp.backend.config

import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.core.Ordered
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component
import org.springframework.web.filter.OncePerRequestFilter

/** AI 호출 POST 엔드포인트의 IP별 레이트 리밋과 요청 body 크기 제한. */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
class ProtectionFilter : OncePerRequestFilter() {
    private val limiter = RateLimiter()

    override fun shouldNotFilter(request: HttpServletRequest): Boolean =
        request.method != "POST" || !isProtectedPath(request.requestURI)

    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        chain: FilterChain,
    ) {
        if (request.contentLengthLong > MAX_BODY_BYTES) {
            writeJson(response, 413, "요청 내용이 너무 큽니다.")
            return
        }
        if (!limiter.tryAcquire(clientIp(request))) {
            writeJson(response, 429, "요청이 너무 많습니다. 산타 인사팀이 잠시 숨을 고르는 중입니다.")
            return
        }
        chain.doFilter(request, response)
    }

    private fun writeJson(response: HttpServletResponse, status: Int, message: String) {
        response.status = status
        response.characterEncoding = "UTF-8"
        response.contentType = "application/json;charset=UTF-8"
        response.writer.write("""{"message":"$message"}""")
    }

    companion object {
        const val MAX_BODY_BYTES = 16L * 1024

        private val PROTECTED = listOf(
            Regex("^/api/interview/follow-up/?$"),
            Regex("^/api/santas/?$"),
            Regex("^/api/art/?$"),
            Regex("^/api/exchanges/?$"),
            Regex("^/api/exchanges/[^/]+/reply/?$"),
            Regex("^/api/exchanges/[^/]+/hq/?$"),
            Regex("^/api/donations/?$"),
        )

        fun isProtectedPath(path: String): Boolean = PROTECTED.any { it.matches(path) }

        fun clientIp(request: HttpServletRequest): String {
            val forwarded = request.getHeader("X-Forwarded-For")
                ?.substringBefore(',')?.trim()
            return if (!forwarded.isNullOrEmpty()) forwarded else request.remoteAddr ?: "unknown"
        }
    }
}
