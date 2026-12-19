package com.yapp.backend.api

import com.yapp.backend.ai.AiRejectedException
import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice

@RestControllerAdvice
class ApiExceptionHandler {
    private val log = LoggerFactory.getLogger(javaClass)

    private fun body(status: HttpStatus, message: String) =
        ResponseEntity.status(status).body(mapOf("message" to message))

    @ExceptionHandler(AiRejectedException::class)
    fun rejected(e: AiRejectedException) = body(HttpStatus.UNPROCESSABLE_ENTITY, e.message ?: "부적절한 내용이 포함되어 있습니다.")

    @ExceptionHandler(NotFoundException::class)
    fun notFound(e: NotFoundException) = body(HttpStatus.NOT_FOUND, e.message ?: "찾을 수 없습니다.")

    @ExceptionHandler(BadRequestException::class)
    fun badRequest(e: BadRequestException) = body(HttpStatus.BAD_REQUEST, e.message ?: "잘못된 요청입니다.")

    @ExceptionHandler(org.springframework.http.converter.HttpMessageNotReadableException::class)
    fun unreadable(e: org.springframework.http.converter.HttpMessageNotReadableException) =
        body(HttpStatus.BAD_REQUEST, "요청 형식이 올바르지 않습니다.")

    @ExceptionHandler(Exception::class)
    fun other(e: Exception): ResponseEntity<Map<String, String>> {
        if (e is org.springframework.web.ErrorResponse) {
            val status = HttpStatus.resolve(e.statusCode.value()) ?: HttpStatus.BAD_REQUEST
            return body(status, "요청을 처리할 수 없습니다.")
        }
        log.error("unexpected error", e)
        return body(HttpStatus.INTERNAL_SERVER_ERROR, "서버에 문제가 생겼습니다. 잠시 후 다시 시도해 주세요.")
    }
}
