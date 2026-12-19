package com.yapp.backend.ai

/** 한국어 조사 선택과 간단한 금칙어 검사. */
object Korean {

    /** 단어 끝에서 한글 음절을 찾아 받침 정보를 돌려준다. 한글이 아니면 null. */
    private fun finalJong(word: String): Int? {
        val c = word.trimEnd { !it.isLetterOrDigit() }.lastOrNull() ?: return null
        if (c !in '\uAC00'..'\uD7A3') return null
        return (c.code - 0xAC00) % 28
    }

    /** 받침이 있으면 true, 없으면 false, 한글이 아니면 null */
    fun hasBatchim(word: String): Boolean? = finalJong(word)?.let { it != 0 }

    fun eulReul(w: String) = if (hasBatchim(w) == true) "을" else "를"
    fun iGa(w: String) = if (hasBatchim(w) == true) "이" else "가"
    fun eunNeun(w: String) = if (hasBatchim(w) == true) "은" else "는"
    fun gwaWa(w: String) = if (hasBatchim(w) == true) "과" else "와"
    fun euroRo(w: String): String {
        val j = finalJong(w)
        return if (j != null && j != 0 && j != 8) "으로" else "로"
    }

    fun eulReulOf(w: String) = w + eulReul(w)
    fun iGaOf(w: String) = w + iGa(w)
    fun eunNeunOf(w: String) = w + eunNeun(w)
    fun gwaWaOf(w: String) = w + gwaWa(w)
    fun euroRoOf(w: String) = w + euroRo(w)

    private val banned = listOf(
        "씨발", "시발", "씹", "좆", "존나", "병신", "지랄", "개새끼", "새끼", "미친놈", "미친년", "썅", "꺼져",
        "fuck", "shit", "bitch",
        "섹스", "성관계", "야동", "포르노", "자위", "강간", "성기", "porn", "sex",
    )
    private val phone = Regex("""0\d{1,2}[-.\s]?\d{3,4}[-.\s]?\d{4}""")
    private val email = Regex("""[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}""")

    /** 걸리면 거절 사유, 아니면 null */
    fun violation(text: String?): String? {
        if (text.isNullOrBlank()) return null
        val lower = text.lowercase()
        val squeezed = lower.replace(Regex("""[\s.\-_*~!?]+"""), "")
        if (banned.any { lower.contains(it) || squeezed.contains(it) })
            return "부적절한 표현이 포함되어 접수 불가 처리함. 산타 인사팀은 순화된 문장만 취급함"
        if (phone.containsMatchIn(text) || email.containsMatchIn(text))
            return "개인 연락처(전화번호, 이메일)가 포함되어 접수 불가 처리함. 개인정보는 산타 인사팀 보안 규정상 취급하지 않음"
        return null
    }

    fun requireClean(vararg texts: String?) {
        for (t in texts) violation(t)?.let { throw AiRejectedException(it) }
    }
}
