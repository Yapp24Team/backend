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
    private val stats: AiStats = AiStats(),
) : AiService {

    private val log = LoggerFactory.getLogger(javaClass)
    private val mapper = JsonMapper.builder().build()

    private val client: RestClient = RestClient.builder()
        .baseUrl("https://api.anthropic.com")
        .requestFactory(
            SimpleClientHttpRequestFactory().apply {
                setConnectTimeout(Duration.ofSeconds(5))
                setReadTimeout(Duration.ofSeconds(10))
            },
        )
        .build()

    /** 한 번의 공개 메서드 호출 동안의 토큰 누적 */
    private class Call(var input: Long = 0, var output: Long = 0)

    /** fallback 여부와 지연을 집계한다. block이 null을 돌려주면 fallback. 예외는 그대로 전파(거절 등) */
    private fun <T> tracked(method: String, fallback: () -> T, block: (Call) -> T?): T {
        val call = Call()
        val t0 = System.nanoTime()
        var fb = false
        try {
            return block(call) ?: run { fb = true; fallback() }
        } finally {
            stats.record(method, fb, (System.nanoTime() - t0) / 1_000_000, call.input, call.output)
        }
    }

    /** Messages API 호출 후 응답 텍스트에서 첫 { 부터 마지막 } 까지 파싱. 어떤 실패든 null. 429/5xx/타임아웃은 1회 재시도 */
    private fun ask(call: Call, user: String, maxTokens: Int = 500): JsonNode? {
        if (apiKey.isBlank()) {
            log.warn("ANTHROPIC_API_KEY is blank, using fallback")
            return null
        }
        return try {
            val body = mapOf(
                "model" to model,
                "max_tokens" to maxTokens,
                "temperature" to 1.0,
                // 기본 thinking이 max_tokens를 다 써서 text가 비는 문제를 막는다
                "thinking" to mapOf("type" to "disabled"),
                "system" to Prompts.SYSTEM,
                "messages" to listOf(mapOf("role" to "user", "content" to user)),
            )
            val json = mapper.writeValueAsString(body)
            val raw = Retry.run {
                client.post()
                    .uri("/v1/messages")
                    .header("x-api-key", apiKey)
                    .header("anthropic-version", "2023-06-01")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(json)
                    .retrieve()
                    .body(String::class.java)
            } ?: return null
            val tree = mapper.readTree(raw)
            call.input += tree.path("usage").path("input_tokens").asLong(0)
            call.output += tree.path("usage").path("output_tokens").asLong(0)
            // 응답 앞에 thinking 블록이 올 수 있어 text 블록을 찾는다
            val text = tree.path("content")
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

    /** 시작 직후 첫 호출 지연을 줄이기 위한 짧은 호출 */
    fun warmup() {
        if (apiKey.isBlank()) return
        tracked("warmup", { "" }) { c -> ask(c, "{\"ok\": true} 라는 JSON만 출력하세요.", 20)?.toString() }
    }

    private fun JsonNode.str(field: String): String? =
        path(field).asString("").trim().takeIf { it.isNotEmpty() }

    private fun rejection(node: JsonNode): AiRejectedException? =
        if (node.path("rejected").asBoolean(false))
            AiRejectedException(node.str("reason") ?: "부적절한 내용이 포함되어 접수할 수 없음")
        else null

    override fun followUp(answers: List<QA>): String =
        tracked("followUp", { Fallbacks.followUp(answers) }) { c ->
            PostProcess.followUp(ask(c, Prompts.followUp(answers), 250)?.str("question"))
        }

    override fun evaluate(nickname: String, answers: List<QA>): Evaluation {
        val fb = Fallbacks.evaluation(nickname, answers)
        return tracked("evaluate", { fb }) { c ->
            val n = ask(c, Prompts.evaluate(nickname, answers), 400) ?: return@tracked null
            val codename = n.str("codename") ?: return@tracked null
            val evaluation = n.str("evaluation") ?: return@tracked null
            val fitness = n.path("fitness").asInt(fb.fitness).coerceIn(70, 99)
            Evaluation(
                PostProcess.codename(codename, fb.codename),
                PostProcess.evaluation(evaluation, fitness),
                fitness,
            )
        }
    }

    override fun report(nickname: String, answers: List<QA>): Report {
        val fb = Fallbacks.report(nickname, answers)
        return tracked("report", { fb }) { c ->
            val n = ask(c, Prompts.report(nickname, answers), 900) ?: return@tracked null
            val arr = n.path("metrics")
            val metrics = Fallbacks.METRIC_NAMES.mapIndexed { i, name ->
                val m = if (arr.isArray) arr.get(i) else null
                val comment = m?.str("comment")
                if (m == null || comment == null) fb.metrics[i]
                else Metric(name, m.path("score").asInt(fb.metrics[i].score).coerceIn(0, 100), comment)
            }
            Report(
                immunity = n.path("immunity").asInt(fb.immunity).coerceIn(70, 99),
                metrics = metrics,
                typeName = n.str("typeName") ?: fb.typeName,
                typeDescription = n.str("typeDescription") ?: fb.typeDescription,
                opinion = PostProcess.opinion(n.str("opinion"), fb.opinion),
                prescription = PostProcess.prescription(n.str("prescription"), fb.prescription),
            )
        }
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
        val fallback = { Fallbacks.reportNotice(senderCodename, friendName, tip, reason, gift) }
        return tracked("reportNotice", fallback) { c ->
            val n = ask(c, Prompts.reportNotice(senderCodename, friendName, tip, reason, gift), 500)
                ?: return@tracked null
            rejection(n)?.let { throw it }
            n.str("body")?.let { Prompts.wrapReportNotice(friendName, it) }
        }
    }

    override fun counterNotice(senderCodename: String, targetCodename: String, counterTip: String): String =
        tracked("counterNotice", { Fallbacks.counterNotice(senderCodename, targetCodename, counterTip) }) { c ->
            ask(c, Prompts.counterNotice(senderCodename, targetCodename, counterTip), 400)?.str("body")
        }

    override fun merge(a: HalfGift, b: HalfGift): MergedGift =
        tracked("merge", { Fallbacks.merge(a, b) }) { c ->
            val n = ask(c, Prompts.merge(a, b), 400) ?: return@tracked null
            val name = n.str("name") ?: return@tracked null
            val story = n.str("story") ?: return@tracked null
            MergedGift(PostProcess.mergedName(name), PostProcess.mergedStory(story))
        }

    override fun pickSeed(answers: List<QA>, candidates: List<SeedCandidate>): Long =
        tracked("pickSeed", { Fallbacks.pickSeed(candidates) }) { c ->
            val id = ask(c, Prompts.pickSeed(answers, candidates), 100)?.path("id")?.asLong(-1L) ?: -1L
            id.takeIf { v -> candidates.any { it.id == v } }
        }

    override fun epitaph(
        codename: String,
        answers: List<QA>,
        completedGiftName: String?,
        donationItem: String,
    ): String {
        return tracked("epitaph", { Fallbacks.epitaph(codename, completedGiftName, donationItem) }) { c ->
            ask(c, Prompts.epitaph(codename, answers, completedGiftName, donationItem), 300)?.str("epitaph")
        }
    }

    override fun epitaphSuggestions(
        codename: String,
        answers: List<QA>,
        completedGiftName: String?,
        donationItem: String?,
    ): List<String> {
        val fb = Fallbacks.epitaphSuggestions(codename, completedGiftName, donationItem)
        return tracked("epitaphSuggestions", { fb }) { c ->
            val arr = ask(c, Prompts.epitaphSuggestions(codename, answers, completedGiftName, donationItem), 400)
                ?.path("suggestions") ?: return@tracked null
            if (!arr.isArray) return@tracked null
            List(3) { i ->
                val s = PostProcess.suggestion(arr.get(i)?.asString(""))
                if (s == null || Korean.violation(s) != null) fb[i] else s
            }
        }
    }
}
