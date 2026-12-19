package com.yapp.backend.ai

/** AI 호출이 불가능할 때 쓰는 기본 문구. 답변 일부를 끼워 넣어 사람마다 조금 다르게 보이게 한다. */
object Fallbacks {

    private fun clip(s: String, n: Int) = s.trim().let { if (it.length > n) it.take(n) else it }

    fun followUp(answers: List<QA>): String {
        val a = answers.firstOrNull()?.answer?.let { clip(it, 20) }
        val b = answers.getOrNull(1)?.answer?.let { clip(it, 20) }
        return when {
            a != null && b != null ->
                "제출하신 답변 \"$a\"${Korean.gwaWa(a)} \"$b\"${Korean.eulReul(b)} 증거물로 제출합니다. 이 둘이 한 사람의 답변이 맞습니까?"
            a != null -> "\"$a\"라고 답하셨습니다. 그 계획에 동행자 모집 공고를 내신 적은 있습니까?"
            else -> "지금 커플이 문 앞에 서 있다고 가정하겠습니다. 이불을 덮으시겠습니까, 선물을 건네시겠습니까?"
        }
    }

    fun evaluation(nickname: String, answers: List<QA>): Evaluation {
        val prefixes = listOf("이불 밖 위험 감지", "방구석 근무 희망", "읽씹 숙련", "배달앱 단골", "눈 오는 날 창가")
        val idx = (nickname.hashCode().and(0x7fffffff) + answers.size) % prefixes.size
        val fitness = 80 + (nickname.hashCode().and(0x7fffffff) % 20)
        val first = answers.firstOrNull()?.answer?.let { clip(it, 15) } ?: "계획 없음"
        return Evaluation(
            codename = "${prefixes[idx]} 산타",
            evaluation = "크리스마스 계획으로 \"$first\"를 제시한 점에서 방구석 근무 적성이 확인됨. 인력난으로 전원 합격 처리함. 산타 적합도 ${fitness}%",
            fitness = fitness.coerceIn(70, 99),
        )
    }

    val METRIC_NAMES = listOf("커플 사진 내성", "전 애인 연락 저항력", "이브 단독 생존력", "선물 배달 책임감")

    private fun ans(answers: List<QA>, i: Int) = answers.getOrNull(i)?.answer?.trim().orEmpty()

    private fun pick(a: String, table: List<Triple<String, Int, String>>, default: Pair<Int, String>): Pair<Int, String> {
        val hit = table.firstOrNull { a.contains(it.first) }
        return if (hit != null) hit.second to hit.third else default
    }

    /** 답변별 고정 점수표로 만든 검사 결과서 */
    fun report(nickname: String, answers: List<QA>): Report {
        val plan = ans(answers, 0)
        val ex = ans(answers, 1)
        val couple = ans(answers, 2)
        val extra = ans(answers, 3)

        val c1 = pick(couple, listOf(
            Triple("그래도", 92, "커플을 봐도 심박수 변화 없음. 배달 적성 우수"),
            Triple("반", 85, "선물을 반으로 쪼개는 공정함이 확인됨"),
            Triple("내가", 66, "커플 앞에서 선물을 챙기는 방어 본능이 관찰됨"),
        ), 78 to "커플 노출 시 경미한 눈 깜빡임이 관찰됨")
        val c2 = pick(ex, listOf(
            Triple("차단", 95, "연락 앞에서 손가락이 흔들리지 않음"),
            Triple("읽씹", 90, "읽고도 평정심을 유지하는 숙련자"),
            Triple("답장", 70, "엄지가 먼저 움직이는 증상이 관찰됨"),
            Triple("재결합", 45, "재발 위험이 높아 격리 관찰이 필요함"),
        ), 75 to "연락 수신 시 맥박이 소폭 상승함")
        val c3 = pick(plan, listOf(
            Triple("이불", 97, "이불 한 장으로 외부 자극을 완벽 차단함"),
            Triple("넷플릭스", 92, "시청 목록이 바닥나도 버티는 지구력 보유"),
            Triple("배달", 88, "배달앱과 함께라면 이브도 거뜬함"),
            Triple("없", 90, "계획이 없는 것이 곧 계획인 경지"),
        ), 80 to "혼자 있는 시간에 대한 적응력이 양호함")
        val extraBonus = if (extra.length >= 10) 8 else if (extra.isNotBlank()) 3 else 0
        val c4base = pick(couple, listOf(
            Triple("그래도", 90, "맡은 선물은 끝까지 배달하는 책임감 보유"),
            Triple("반", 84, "나눠서라도 전달하려는 성실함이 확인됨"),
            Triple("내가", 62, "선물을 중간에 압수할 우려가 있어 감독이 필요함"),
        ), 76 to "배달 의지는 있으나 동선 관리가 필요함")
        val c4 = (c4base.first + extraBonus).coerceAtMost(100) to c4base.second

        val metrics = listOf(c1, c2, c3, c4).mapIndexed { i, p -> Metric(METRIC_NAMES[i], p.first.coerceIn(0, 100), p.second) }
        val avg = metrics.sumOf { it.score } / 4
        val immunity = (avg + 4).coerceIn(70, 99)

        val type = when {
            plan.contains("이불") -> "철벽 이불형" to "외부 자극을 이불 한 장으로 완벽 차단함. 커플 사진은 보기 전에 스크롤이 끝남."
            plan.contains("넷플릭스") -> "정주행 요새형" to "이브 밤을 시리즈 한 시즌으로 채우는 유형. 로맨스 장르만 피하면 무적임."
            plan.contains("배달") -> "배달앱 단골형" to "문 앞에 도착하는 것은 언제나 음식뿐인 유형. 대신 배달 동선에는 빠삭함."
            else -> "무계획 자유형" to "계획이 없어서 변수도 없는 유형. 어디로 배달을 보내도 흔들리지 않음."
        }
        val prescription = when {
            plan.contains("넷플릭스") -> "처방: 이브 당일 커플 밀집 지역 배달 가능. 단, 넷플릭스는 배달 후 시청할 것"
            plan.contains("이불") -> "처방: 이브 당일 커플 밀집 지역 배달 가능. 단, 이불은 배달 후 덮을 것"
            plan.contains("배달") -> "처방: 이브 당일 커플 밀집 지역 배달 가능. 단, 야식은 배달 후 주문할 것"
            else -> "처방: 이브 당일 커플 밀집 지역 배달 가능. 단, 귀가 후 따뜻한 음료를 섭취할 것"
        }
        return Report(
            immunity = immunity,
            metrics = metrics,
            typeName = type.first,
            typeDescription = type.second,
            opinion = "${clip(nickname, 10)} 환자는 커플 노출 시에도 염장 증상이 관찰되지 않아 임시 산타 업무에 적합하다고 판단함. 단, 증상이 없는 것이 아니라 익숙한 것으로 추정됨.",
            prescription = prescription,
        )
    }

    fun reportNotice(senderCodename: String, friendName: String, tip: String?, reason: String?, gift: HalfGift): String {
        Korean.requireClean(tip, reason, friendName)
        val given = tip?.takeIf { it.isNotBlank() }?.let { clip(it, 30) }
            ?: reason?.takeIf { it.isNotBlank() }?.let { clip(it, 30) }
        val why = if (given != null) {
            "제보 사유($given)와 올해 크리스마스 계획 부재가"
        } else {
            "올해 크리스마스 계획 부재가"
        }
        val body = "귀하는 지인 \"$senderCodename\"에 의해 솔로로 제보되었습니다. $why 사실로 확인되어, 귀하를 임시 산타 후보로 추천합니다. 제보자는 귀하에게 반쪽 선물(${gift.name})을 동봉하였으며, 답례 및 맞제보는 지원 후 가능합니다."
        return Prompts.wrapReportNotice(friendName, body)
    }

    fun counterNotice(senderCodename: String, targetCodename: String, counterTip: String): String =
        "귀하는 \"$senderCodename\"에 의해 역으로 제보되었습니다. 제보 사유(${clip(counterTip, 40)})가 사실로 확인되었으며, 제보자 \"$targetCodename\" 또한 동일 조건의 솔로임이 함께 확인되었습니다. 나만 당할 수는 없었다는 것이 제보자의 입장이며, 본 통지서에 대한 이의 제기는 접수하지 않습니다."

    fun merge(a: HalfGift, b: HalfGift): MergedGift {
        if (a.name == b.name) {
            return MergedGift(
                name = "${clip(a.name, 12)} 완벽한 한 쌍",
                story = "같은 반쪽끼리 만나 완벽한 한 쌍이 되었다. \"${clip(a.message, 25)}\"와 \"${clip(b.message, 25)}\"가 한 벌로 맞아떨어졌으니, 이 크리스마스는 혼자가 아니다.",
            )
        }
        return MergedGift(
            name = "${clip(a.name, 12)} + ${clip(b.name, 12)} 세트",
            story = "서로 다른 방에서 온 두 반쪽이 하나로 합쳐졌다. \"${clip(a.message, 25)}\"라는 말과 \"${clip(b.message, 25)}\"라는 말이 만나, ${Korean.gwaWaOf(clip(a.name, 20))} ${Korean.iGaOf(clip(b.name, 20))} 만난 크리스마스는 혼자가 아니다.",
        )
    }

    fun pickSeed(candidates: List<SeedCandidate>): Long = candidates.random().id

    fun epitaph(codename: String, completedGiftName: String?, donationItem: String): String {
        val gift = completedGiftName?.let { "\"$it\"${Korean.eulReul(it)} 완성하고, " } ?: ""
        return "이 산타($codename)는 ${gift}${Korean.eulReulOf(donationItem.trim())} 배달하여 반쪽이던 크리스마스를 채웠다."
    }

    /** 비문 추천 3개 fallback. 톤: 웃김 / 찡함 / 허세. 각 40자 이내 */
    fun epitaphSuggestions(codename: String, completedGiftName: String?, donationItem: String?): List<String> {
        // 단어 중간에서 자르면 "넷플릭스 차단 ," 같은 문구가 나오므로, 길면 이름을 빼고 짧은 문장을 쓴다
        val item = donationItem?.trim()?.takeIf { it.isNotEmpty() } ?: "선물"
        val gift = completedGiftName?.trim()?.takeIf { it.isNotEmpty() }
        fun pick(full: String, short: String) = if (full.length <= 40) full else short
        return listOf(
            pick("${codename.trim()}, ${Korean.eulReulOf(item)} 배달하고도 끝내 솔로였음", "${Korean.eulReulOf(item)} 배달하고도 끝내 솔로였음"),
            if (gift != null) pick("혼자였던 밤, ${gift}${Korean.euroRo(gift)} 둘이 되었다", "혼자였던 밤, 반쪽과 반쪽이 만나 둘이 되었다")
            else "혼자였던 밤에도 배달은 멈추지 않았다",
            pick("${codename.trim()}, 커플 천지를 홀로 평정함", "커플 천지를 홀로 평정한 전설의 산타"),
        )
    }
}
