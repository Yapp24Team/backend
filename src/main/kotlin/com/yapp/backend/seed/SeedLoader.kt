package com.yapp.backend.seed

import com.yapp.backend.domain.Exchange
import com.yapp.backend.domain.ExchangeRepository
import com.yapp.backend.domain.Gift
import com.yapp.backend.domain.GiftRepository
import com.yapp.backend.domain.GiftTypes
import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional

private data class SeedGift(val type: String, val message: String)

private data class SeedMerge(val a: Int, val b: Int, val name: String, val story: String)

@Component
class SeedLoader(
    private val gifts: GiftRepository,
    private val exchanges: ExchangeRepository,
) : ApplicationRunner {

    private val seedGifts = listOf(
        SeedGift("mitten", "나머지 한 짝은 전 애인이 가져갔다"),
        SeedGift("mitten", "왼손만 따뜻한 건 내 탓이 아니다"),
        SeedGift("mitten", "주머니는 두 개, 손은 한 개 따뜻함"),
        SeedGift("mitten", "손 시리면 내 주머니 쓰는 걸 허락한다"),
        SeedGift("bungeoppang", "꼬리는 내가 먹었다, 미안"),
        SeedGift("bungeoppang", "팥은 공평하게 반, 후회는 내 몫"),
        SeedGift("bungeoppang", "머리 쪽이다. 감사히 먹어라"),
        SeedGift("bungeoppang", "식기 전에 먹어, 식으면 그냥 슬프다"),
        SeedGift("sock", "한쪽 발은 네가 데워"),
        SeedGift("sock", "짝은 세탁기가 가져갔다"),
        SeedGift("sock", "오른발만 부자가 되는 양말"),
        SeedGift("sock", "이거 신고 이불 밖은 위험하다"),
        SeedGift("ssangssangbar", "원래 둘이 먹는 건데 혼자 먹었다"),
        SeedGift("ssangssangbar", "반쪽이라도 녹기 전에 먹어"),
        SeedGift("ssangssangbar", "쪼갤 때 큰 쪽은 내가 챙겼다"),
    )

    private val seedMerges = listOf(
        SeedMerge(
            4, 0, "따끈한 손난로 세트",
            "장갑 낀 한 손으로 붕어빵을 쥐고, 나머지 한 손은 주머니에 넣는다. 꼬리는 없어도 손은 따뜻하다.",
        ),
        SeedMerge(
            8, 12, "온탕 냉탕 한 세트",
            "한쪽 발은 수면양말로 데우고, 입에는 아이스크림을 문다. 앞뒤가 안 맞아도 이브는 간다.",
        ),
        SeedMerge(
            1, 9, "짝짝이 겨울나기 키트",
            "왼손 장갑과 오른발 양말만 남았다. 짝은 없어도 왼쪽과 오른쪽이 만나 한 사람 몫은 채웠다.",
        ),
    )

    @Transactional
    override fun run(args: ApplicationArguments) {
        // 구 형식 잔재 정리: 존재하지 않는 선물을 가리키는 교환 삭제
        exchanges.findAll().filter { !gifts.existsById(it.fromGiftId) }.forEach { exchanges.delete(it) }

        var seeded = gifts.findBySeedTrueOrderByIdAsc()
        val valid = seeded.size == seedGifts.size && seeded.all { it.type in GiftTypes.NAMES }
        if (!valid) {
            val ids = seeded.map { it.id }.toSet()
            exchanges.findAll()
                .filter { it.fromGiftId in ids || it.toGiftId in ids || it.token.startsWith("seed000") }
                .forEach { exchanges.delete(it) }
            gifts.deleteAll(seeded)
            gifts.flush()
            seeded = gifts.saveAll(
                seedGifts.map { Gift(santaId = 0, type = it.type, message = it.message, seed = true) },
            ).toList()
        }
        if (exchanges.countByFromSantaIdAndCompletedTrue(0) == 0L) {
            seedMerges.forEachIndexed { i, m ->
                exchanges.save(
                    Exchange(
                        token = "seed000${i + 1}",
                        fromSantaId = 0,
                        fromGiftId = seeded[m.a].id,
                        toGiftId = seeded[m.b].id,
                        toSantaId = 0,
                        completed = true,
                        completedName = m.name,
                        completedStory = m.story,
                    ),
                )
            }
        }
    }
}
