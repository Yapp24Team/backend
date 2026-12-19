package com.yapp.backend.ai

import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

/** 앱 시작 직후 백그라운드로 짧은 호출 1회. 키가 없으면 생략. */
@Component
class AiWarmup(private val ai: AnthropicAiService) {
    @EventListener(ApplicationReadyEvent::class)
    fun onReady() {
        Thread({ runCatching { ai.warmup() } }, "ai-warmup").apply { isDaemon = true }.start()
    }
}
