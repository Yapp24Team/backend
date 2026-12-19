package com.yapp.backend.ai

import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.http.MediaType
import org.springframework.http.client.SimpleClientHttpRequestFactory
import org.springframework.stereotype.Service
import org.springframework.web.client.RestClient
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import java.time.Duration

@Service
class AnthropicAiService(
    @Value("\${ai.anthropic.api-key:}") private val apiKey: String,
    @Value("\${ai.anthropic.model:claude-haiku-5-5}") private val model: String,
) : AiService {

    private val log = LoggerFactory.getLogger(javaClass)
    private val mapper = JsonMapper.builder().build()

    private val client: RestClient = RestClient.builder()
        .baseUrl("https://api.anthropic.com")
        .requestFactory(
            SimpleClientHttpRequestFactory().apply {
                setConnectTimeout(Duration.ofSeconds(5))
                setReadTimeout(Duration.ofSeconds(12))
            },
        )
        .build()

    /** Messages API 호출 후 응답 텍스트에서 첫 { 부터 마지막 } 까지 파싱. 어떤 실패든 null */
    private fun ask(user: String, maxTokens: Int = 500): JsonNode? {
        if (apiKey.isBlank()) {
            log.warn("ANTHROPIC_API_KEY is blank, using fallback")
            return null
        }
        return try {
            val body = mapOf(
                "model" to model,
                "max_tokens" to maxTokens,
                // 기본 thinking이 max_tokens를 다 써서 text가 비는 문제를 막는다
                "thinking" to mapOf("type" to "disabled"),
                "system" to Prompts.SYSTEM,
                "messages" to listOf(mapOf("role" to "user", "content" to user)),
            )
            val raw = client.post()
                .uri("/v1/messages")
                .header("x-api-key", apiKey)
                .header("anthropic-version", "2023-06-01")
                .contentType(MediaType.APPLICATION_JSON)
                .body(mapper.writeValueAsString(body))
                .retrieve()
                .body(String::class.java) ?: return null
            // 응답 앞에 thinking 블록이 올 수 있어 text 블록을 찾는다
            val text = mapper.readTree(raw).path("content")
                .firstOrNull { it.path("type").asString("") == "text" }
                ?.path("text")?.asString("") ?: ""
            val start = text.indexOf('{')
            val end = text.lastIndexOf('}')
            if (start < 0 || end <= start) {
                log.warn("AI response without JSON: {}", raw.take(300))
                return null
            }
            mapper.readTree(text.substring(start, end + 1))
        } catch (e: Exception) {
            log.warn("AI call failed: {}", e.message)
            null
        }
    }

    private fun JsonNode.str(field: String): String? =
        path(field).asString("").trim().takeIf { it.isNotEmpty() }

    private fun rejection(node: JsonNode): AiRejectedException? =
        if (node.path("rejected").asBoolean(false))
            AiRejectedException(node.str("reason") ?: "부적절한 내용이 포함되어 접수할 수 없음")
        else null

    override fun followUp(answers: List<QA>): String {
        val n = ask(Prompts.followUp(answers), 200)
        return n?.str("question") ?: Fallbacks.followUp(answers)
    }

    override fun evaluate(nickname: String, answers: List<QA>): Evaluation {
        val fb = Fallbacks.evaluation(nickname, answers)
        val n = ask(Prompts.evaluate(nickname, answers), 400) ?: return fb
        val codename = n.str("codename") ?: return fb
        val evaluation = n.str("evaluation") ?: return fb
        val fitness = n.path("fitness").asInt(fb.fitness).coerceIn(70, 99)
        return Evaluation(codename, evaluation, fitness)
    }

    override fun report(nickname: String, answers: List<QA>): Report {
        val fb = Fallbacks.report(nickname, answers)
        val n = ask(Prompts.report(nickname, answers), 900) ?: return fb
        val arr = n.path("metrics")
        val metrics = Fallbacks.METRIC_NAMES.mapIndexed { i, name ->
            val m = if (arr.isArray) arr.get(i) else null
            val comment = m?.str("comment")
            if (m == null || comment == null) fb.metrics[i]
            else Metric(name, m.path("score").asInt(fb.metrics[i].score).coerceIn(0, 100), comment)
        }
        return Report(
            immunity = n.path("immunity").asInt(fb.immunity).coerceIn(70, 99),
            metrics = metrics,
            typeName = n.str("typeName") ?: fb.typeName,
            typeDescription = n.str("typeDescription") ?: fb.typeDescription,
            opinion = n.str("opinion") ?: fb.opinion,
            prescription = n.str("prescription") ?: fb.prescription,
        )
    }

    override fun requireClean(text: String) {
        Korean.requireClean(text)
    }

    override fun reportNotice(
        senderCodename: String,
        friendName: String,
        tip: String?,
        reason: String?,
        gift: HalfGift,
    ): String {
        Korean.requireClean(friendName, tip, reason)
        val n = ask(Prompts.reportNotice(senderCodename, friendName, tip, reason, gift), 500)
            ?: return Fallbacks.reportNotice(senderCodename, friendName, tip, reason, gift)
        rejection(n)?.let { throw it }
        val body = n.str("body")
            ?: return Fallbacks.reportNotice(senderCodename, friendName, tip, reason, gift)
        return Prompts.wrapReportNotice(friendName, body)
    }

    override fun counterNotice(senderCodename: String, targetCodename: String, counterTip: String): String {
        val n = ask(Prompts.counterNotice(senderCodename, targetCodename, counterTip), 400)
        return n?.str("body") ?: Fallbacks.counterNotice(senderCodename, targetCodename, counterTip)
    }

    override fun merge(a: HalfGift, b: HalfGift): MergedGift {
        val n = ask(Prompts.merge(a, b), 400) ?: return Fallbacks.merge(a, b)
        val name = n.str("name") ?: return Fallbacks.merge(a, b)
        val story = n.str("story") ?: return Fallbacks.merge(a, b)
        return MergedGift(name, story)
    }

    override fun pickSeed(answers: List<QA>, candidates: List<SeedCandidate>): Long {
        val n = ask(Prompts.pickSeed(answers, candidates), 100)
        val id = n?.path("id")?.asLong(-1L) ?: -1L
        return if (candidates.any { it.id == id }) id else Fallbacks.pickSeed(candidates)
    }

    override fun epitaph(
        codename: String,
        answers: List<QA>,
        completedGiftName: String?,
        donationItem: String,
    ): String {
        val n = ask(Prompts.epitaph(codename, answers, completedGiftName, donationItem), 300)
        return n?.str("epitaph") ?: Fallbacks.epitaph(codename, completedGiftName, donationItem)
    }
}
