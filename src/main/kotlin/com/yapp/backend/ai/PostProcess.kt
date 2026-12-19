package com.yapp.backend.ai

/** AI 출력이 길이 제한을 넘거나 스토리에 어긋날 때 코드로 보정한다. */
object PostProcess {

    private val TAIL = Regex("""산타\s*적합도\s*\d+\s*%""")
    private val SENTENCE_SPLIT = Regex("""(?<=[.!?])\s+""")
    private val REJECT_WORDS = listOf("보류", "제외", "불가", "부적합", "불합격", "배제")

    private fun hardCut(s: String, n: Int) = if (s.length > n) s.take(n).trimEnd() else s

    private fun sentences(s: String): List<String> =
        s.trim().split(SENTENCE_SPLIT).map { it.trim() }.filter { it.isNotEmpty() }

    /** 합체 선물 이름: 따옴표 제거, 14자 초과 시 공백 기준으로 자르고 안 되면 강제 절단 */
    fun mergedName(raw: String, max: Int = 14): String {
        val s = raw.trim().trim('"', '\'', '“', '”').trim()
        if (s.length <= max) return s
        val cut = s.take(max + 1).lastIndexOf(' ')
        return if (cut >= 6) s.take(cut).trim() else s.take(max).trim()
    }

    /** 합체 이야기: 2문장, 130자 이내. 두 문장에 각자의 한마디가 들어가므로 문장을 버리지 않고 끝에서 자른다. */
    fun mergedStory(raw: String, max: Int = 130): String {
        val ss = sentences(raw).take(2)
        if (ss.isEmpty()) return hardCut(raw.trim(), max)
        val joined = ss.joinToString(" ")
        if (joined.length <= max) return joined
        val cut = joined.take(max).lastIndexOf(' ')
        return (if (cut >= max / 2) joined.take(cut) else joined.take(max)).trimEnd() + "…"
    }

    /** 평가문: 120자 이내, 끝에 "산타 적합도 N%"를 유지한다. */
    fun evaluation(raw: String, fitness: Int, max: Int = 120): String {
        val tail = "산타 적합도 ${fitness}%"
        val body = raw.replace(TAIL, "").trim().trimEnd(',', ' ')
        val room = max - tail.length - 1
        val trimmed = if (body.length <= room) body else {
            val cut = body.take(room)
            val end = cut.lastIndexOfAny(charArrayOf('.', '!', '?', '음', '임', '함'))
            if (end >= room / 2) cut.take(end + 1) else cut
        }.trim()
        return if (trimmed.isEmpty()) tail else "$trimmed $tail"
    }

    fun codename(raw: String, fallback: String, min: Int = 4, max: Int = 16): String {
        val s = raw.trim().trim('"', '\'', '“', '”').trim()
        if (s.length < min) return fallback
        return if (s.length <= max) s else hardCut(s, max)
    }

    fun hasRejectTone(s: String): Boolean = REJECT_WORDS.any { s.contains(it) }

    /** 결과서 소견: 불합격 뉘앙스면 대체 문구 */
    fun opinion(raw: String?, fallback: String): String =
        if (raw.isNullOrBlank() || hasRejectTone(raw)) fallback else sentenceCut(raw.trim(), 140)

    /** 길면 마지막 완결 문장까지만 남긴다. 완결 문장이 없으면 강제 절단 */
    private fun sentenceCut(s: String, max: Int): String {
        if (s.length <= max) return s
        val kept = sentences(s).runningReduce { acc, x -> "$acc $x" }.lastOrNull { it.length <= max }
        return kept ?: hardCut(s, max)
    }

    /** 처방: 불합격 뉘앙스이거나 배달 언급이 없으면 대체 문구. "처방:" 접두 보장 */
    fun prescription(raw: String?, fallback: String): String {
        if (raw.isNullOrBlank() || hasRejectTone(raw) || !raw.contains("배달")) return fallback
        val s = raw.trim().let { if (it.startsWith("처방")) it else "처방: $it" }
        return hardCut(s, 100)
    }

    /** 추가 질의: 160자 이내(상황극형은 두 문장이라 길다), 존댓말 의문문(?)으로 끝나게 한다. 비거나 너무 길면 null(fallback) */
    fun followUp(raw: String?, max: Int = 160): String? {
        val s = raw?.trim()?.trim('"', '“', '”')?.trim().orEmpty()
        if (s.isEmpty()) return null
        // 따옴표 안의 물음표에서 자르면 문장이 깨지므로, 넘치면 자르지 않고 fallback으로 보낸다
        if (s.length > max) return null
        // 선택지형은 "...하시겠습니까? (A / B)"로 끝나므로 괄호 뒤에 물음표를 붙이지 않는다
        val t = s.removeSuffix(")?").let { if (it != s) "$it)" else it }
        return if (t.endsWith("?") || (t.endsWith(")") && t.contains("?"))) t else t.trimEnd('.', '!') + "?"
    }

    /** 비문 추천 한 항목: 따옴표 제거, 40자 초과면 null(fallback으로 교체) */
    fun suggestion(raw: String?, max: Int = 50): String? {
        val s = raw?.trim()?.trim('"', '\'', '“', '”')?.trim().orEmpty()
        return s.takeIf { it.isNotEmpty() && it.length <= max }
    }
}
