package com.yapp.backend.ai

// 리드 소유. 구현은 AI 세션(AnthropicAiService), 호출은 도메인 세션.
// 구현체는 키가 없거나 호출이 실패해도 예외 대신 기본 문구를 돌려준다. 부적절한 입력만 AiRejectedException.

data class QA(val question: String, val answer: String)

data class Evaluation(val codename: String, val evaluation: String, val fitness: Int)

/** 염장 면역 정밀검사 결과서. metrics는 정확히 4개, 순서: 커플 사진 내성, 전 애인 연락 저항력, 이브 단독 생존력, 선물 배달 책임감 */
data class Metric(val name: String, val score: Int, val comment: String)

data class Report(
    val immunity: Int, // 70~99
    val metrics: List<Metric>,
    val typeName: String, // 예: "철벽 이불형"
    val typeDescription: String,
    val opinion: String, // 엘프 의사 소견
    val prescription: String, // 처방
)

/** 반쪽 선물. name은 4종 고정 이름(벙어리장갑 한 짝 등), message는 사용자가 쓴 한마디 */
data class HalfGift(val name: String, val message: String)

data class MergedGift(val name: String, val story: String)

data class SeedCandidate(val id: Long, val name: String, val message: String)

class AiRejectedException(message: String) : RuntimeException(message)

interface AiService {
    /** 기본 3문항 답변을 보고 꼬리질문 1개 */
    fun followUp(answers: List<QA>): String

    /** 4문항 답변 전체로 면접 평가와 코드네임. fitness는 70~99 */
    fun evaluate(nickname: String, answers: List<QA>): Evaluation

    /** 4문항 답변으로 염장 면역 정밀검사 결과서 */
    fun report(nickname: String, answers: List<QA>): Report

    /** 한마디, 제보 등 사용자 자유 입력 검사. 부적절하면 AiRejectedException. 금칙어 규칙 기반이라 빠르다 */
    fun requireClean(text: String)

    /** 솔로 제보 통지서 본문. 부적절한 제보는 AiRejectedException */
    fun reportNotice(senderCodename: String, friendName: String, tip: String?, reason: String?, gift: HalfGift): String

    /** 맞제보 통지서 본문 */
    fun counterNotice(senderCodename: String, targetCodename: String, counterTip: String): String

    /** 두 반쪽(선물 이름 + 한마디)을 하나의 완성 선물로. 같은 종류면 "완벽한 한 쌍" 느낌을 살린다 */
    fun merge(a: HalfGift, b: HalfGift): MergedGift

    /** 산타 본부 반쪽 후보 중 면접 답변에 가장 어울리는 것의 id */
    fun pickSeed(answers: List<QA>, candidates: List<SeedCandidate>): Long

    /** 동상 비문 한 문장 */
    fun epitaph(codename: String, answers: List<QA>, completedGiftName: String?, donationItem: String): String

    /** 동상 비문 추천 3개 (각 40자 이내, 서로 다른 톤: 웃김 / 찡함 / 허세) */
    fun epitaphSuggestions(codename: String, answers: List<QA>, completedGiftName: String?, donationItem: String?): List<String>
}
