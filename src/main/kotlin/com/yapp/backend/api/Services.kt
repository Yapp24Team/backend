package com.yapp.backend.api

import com.yapp.backend.ai.AiService
import com.yapp.backend.ai.HalfGift
import com.yapp.backend.ai.Report
import com.yapp.backend.ai.QA
import com.yapp.backend.ai.SeedCandidate
import com.yapp.backend.domain.Donation
import com.yapp.backend.domain.DonationRepository
import com.yapp.backend.domain.Exchange
import com.yapp.backend.domain.ExchangeRepository
import com.yapp.backend.domain.Gift
import com.yapp.backend.domain.GiftRepository
import com.yapp.backend.domain.GiftTypes
import com.yapp.backend.domain.Santa
import com.yapp.backend.domain.SantaRepository
import com.yapp.backend.domain.Statue
import com.yapp.backend.domain.StatueRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import tools.jackson.databind.ObjectMapper
import tools.jackson.module.kotlin.readValue
import java.security.SecureRandom
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CompletionException

const val HQ_NAME = "산타 본부"

@Service
class SantaFlowService(
    private val ai: AiService,
    private val mapper: ObjectMapper,
    private val santas: SantaRepository,
    private val gifts: GiftRepository,
    private val exchanges: ExchangeRepository,
    private val donations: DonationRepository,
    private val statues: StatueRepository,
) {
    private val random = SecureRandom()

    // ---------- 매핑 ----------

    private fun Santa.dto() = SantaDto(
        id, nickname, codename, evaluation, fitness, promoted,
        report?.let { runCatching { mapper.readValue<Report>(it) }.getOrNull() },
    )

    private fun giftName(type: String) = GiftTypes.NAMES[type] ?: type

    private fun Gift.dto() = GiftDto(id, santaId, type, giftName(type), message)

    private fun Gift.card() = HalfGift(giftName(type), message)

    private fun Santa.answerList(): List<QA> =
        runCatching { mapper.readValue<List<QA>>(answers) }.getOrDefault(emptyList())

    private fun santaRef(id: Long): SantaRef =
        if (id == 0L) SantaRef(0, HQ_NAME) else SantaRef(id, santas.findById(id).map { it.codename }.orElse(HQ_NAME))

    private fun findSanta(id: Long): Santa =
        santas.findById(id).orElseThrow { NotFoundException("해당 산타를 찾을 수 없습니다.") }

    private fun findGift(id: Long): Gift =
        gifts.findById(id).orElseThrow { NotFoundException("해당 반쪽 선물을 찾을 수 없습니다.") }

    private fun findExchange(token: String): Exchange =
        exchanges.findByToken(token) ?: throw NotFoundException("해당 교환 링크를 찾을 수 없습니다.")

    private fun Exchange.dto(): ExchangeDto {
        val to = toGiftId?.let { gifts.findById(it).orElse(null) }
        return ExchangeDto(
            token = token,
            fromSanta = santaRef(fromSantaId),
            fromGift = findGift(fromGiftId).dto(),
            friendName = friendName,
            notice = notice,
            toGift = to?.dto(),
            toSanta = toSantaId?.let { santaRef(it) },
            counterNotice = counterNotice,
            completed = completed,
            completedName = completedName,
            completedStory = completedStory,
        )
    }

    private fun newToken(): String {
        val chars = "abcdefghjkmnpqrstuvwxyz23456789"
        repeat(20) {
            val t = (1..8).map { chars[random.nextInt(chars.length)] }.joinToString("")
            if (!exchanges.existsByToken(t)) return t
        }
        throw IllegalStateException("token generation failed")
    }

    // ---------- 면접과 산타 ----------

    fun followUp(req: FollowUpRequest): FollowUpResponse {
        if (req.answers.isEmpty()) throw BadRequestException("답변이 비어 있습니다.")
        return FollowUpResponse(ai.followUp(req.answers))
    }

    @Transactional
    fun createSanta(req: CreateSantaRequest): SantaDto {
        val nickname = req.nickname.trim()
        if (nickname.isEmpty()) throw BadRequestException("닉네임을 입력해 주세요.")
        if (nickname.length > 20) throw BadRequestException("닉네임은 20자 이내로 입력해 주세요.")
        if (req.answers.isEmpty()) throw BadRequestException("면접 답변이 비어 있습니다.")
        val evalFuture = CompletableFuture.supplyAsync { ai.evaluate(nickname, req.answers) }
        val reportFuture = CompletableFuture.supplyAsync { ai.report(nickname, req.answers) }
        val eval: com.yapp.backend.ai.Evaluation
        val report: Report
        try {
            eval = evalFuture.join()
            report = reportFuture.join()
        } catch (e: CompletionException) {
            throw e.cause ?: e
        }
        val referrer = req.linkToken?.takeIf { it.isNotBlank() }
            ?.let { exchanges.findByToken(it) }?.fromSantaId?.takeIf { it != 0L }
        val santa = santas.save(
            Santa(
                nickname = nickname,
                codename = eval.codename,
                answers = mapper.writeValueAsString(req.answers),
                evaluation = eval.evaluation,
                fitness = eval.fitness.coerceIn(0, 100),
                report = mapper.writeValueAsString(report),
                referrerId = referrer,
            ),
        )
        return santa.dto()
    }

    fun getSanta(id: Long): SantaDto = findSanta(id).dto()

    // ---------- 선물 ----------

    @Transactional
    fun createGift(req: CreateGiftRequest): GiftDto {
        val type = req.type.trim()
        if (type !in GiftTypes.NAMES) throw BadRequestException("선물 종류가 올바르지 않습니다.")
        val message = req.message.trim()
        if (message.isEmpty()) throw BadRequestException("한마디를 입력해 주세요.")
        if (message.length > 50) throw BadRequestException("한마디는 50자 이내로 적어 주세요.")
        findSanta(req.santaId)
        ai.requireClean(message)
        val gift = gifts.save(Gift(santaId = req.santaId, type = type, message = message))
        return gift.dto()
    }

    // ---------- 교환 ----------

    @Transactional
    fun createExchange(req: CreateExchangeRequest): ExchangeDto {
        val santa = findSanta(req.santaId)
        val gift = findGift(req.giftId)
        if (gift.santaId != santa.id) throw BadRequestException("본인의 반쪽 선물만 보낼 수 있습니다.")
        val friend = req.friendName?.trim()?.takeIf { it.isNotEmpty() }
        val tip = req.tip?.trim()?.takeIf { it.isNotEmpty() }
        if (tip != null && tip.length > 50) throw BadRequestException("제보 한 줄은 50자 이내로 적어 주세요.")
        if (friend != null && friend.length > 20) throw BadRequestException("친구 이름은 20자 이내로 적어 주세요.")
        if (tip != null) ai.requireClean(tip)
        if (friend != null) ai.requireClean(friend)
        val notice = friend?.let { ai.reportNotice(santa.codename, it, tip, req.reason, gift.card()) }
        val ex = exchanges.save(
            Exchange(
                token = newToken(),
                fromSantaId = santa.id,
                fromGiftId = gift.id,
                friendName = friend,
                tip = tip,
                reason = req.reason,
                notice = notice,
            ),
        )
        return ex.dto()
    }

    fun getExchange(token: String): ExchangeDto = findExchange(token).dto()

    @Transactional
    fun reply(token: String, req: ReplyRequest): ExchangeDto {
        val ex = findExchange(token)
        if (ex.completed) throw BadRequestException("이미 완성된 교환입니다.")
        val santa = findSanta(req.santaId)
        if (santa.id == ex.fromSantaId) throw BadRequestException("본인이 보낸 링크에는 답례할 수 없습니다.")
        val gift = findGift(req.giftId)
        if (gift.santaId != santa.id) throw BadRequestException("본인의 반쪽 선물만 보낼 수 있습니다.")
        val from = findGift(ex.fromGiftId)
        val counterTip = req.counterTip?.trim()?.takeIf { it.isNotEmpty() }
        if (counterTip != null && counterTip.length > 50) throw BadRequestException("맞제보 한 줄은 50자 이내로 적어 주세요.")
        if (counterTip != null) {
            ai.requireClean(counterTip)
            val senderCodename = santaRef(ex.fromSantaId).codename
            ex.counterTip = counterTip
            ex.counterNotice = ai.counterNotice(santa.codename, senderCodename, counterTip)
        }
        val merged = ai.merge(from.card(), gift.card())
        ex.toGiftId = gift.id
        ex.toSantaId = santa.id
        ex.completed = true
        ex.completedName = merged.name
        ex.completedStory = merged.story
        return exchanges.save(ex).dto()
    }

    @Transactional
    fun hq(token: String): ExchangeDto {
        val ex = findExchange(token)
        if (ex.completed) throw BadRequestException("이미 완성된 교환입니다.")
        val seeds = gifts.findBySeedTrueOrderByIdAsc().take(15)
        if (seeds.isEmpty()) throw NotFoundException("산타 본부에 남은 반쪽 선물이 없습니다.")
        val answers = santas.findById(ex.fromSantaId).map { it.answerList() }.orElse(emptyList())
        val pickedId = runCatching {
            ai.pickSeed(answers, seeds.map { SeedCandidate(it.id, giftName(it.type), it.message) })
        }.getOrNull()
        val seed = seeds.firstOrNull { it.id == pickedId } ?: seeds[random.nextInt(seeds.size)]
        val from = findGift(ex.fromGiftId)
        val merged = ai.merge(from.card(), seed.card())
        ex.toGiftId = seed.id
        ex.toSantaId = 0
        ex.completed = true
        ex.completedName = merged.name
        ex.completedStory = merged.story
        return exchanges.save(ex).dto()
    }

    // ---------- 후원 ----------

    @Transactional
    fun donate(req: DonationRequest): DonationResponse {
        val santa = findSanta(req.santaId)
        val item = req.item.trim()
        if (item.isEmpty()) throw BadRequestException("후원 품목을 선택해 주세요.")
        if (req.amount < 100) throw BadRequestException("후원 금액은 100원 이상이어야 합니다.")
        donations.save(Donation(santaId = santa.id, item = item, amount = req.amount))
        santa.promoted = true
        santas.save(santa)
        val tier = when {
            req.amount < 1000 -> "눈사람"
            req.amount < 5000 -> "나무"
            req.amount < 10000 -> "돌"
            else -> "황금"
        }
        val completedName = exchanges.findCompletedBySanta(santa.id).firstOrNull()?.completedName
        val epitaph = ai.epitaph(santa.codename, santa.answerList(), completedName, item)
        val statue = statues.save(Statue(santaId = santa.id, epitaph = epitaph, tier = tier))
        return DonationResponse(santa.dto(), statue.dto(santa.codename))
    }

    private fun Statue.dto(codename: String) = StatueDto(id, santaId, codename, epitaph, tier)

    // ---------- 트리 ----------

    fun tree(): TreeResponse {
        val completed = exchanges.findTop30ByCompletedTrueOrderByIdDesc().map { ex ->
            val names = listOfNotNull(
                santaRef(ex.fromSantaId).codename,
                ex.toSantaId?.let { santaRef(it).codename },
            )
            CompletedDto(ex.completedName ?: "", ex.completedStory ?: "", names.distinct())
        }
        val codenameCache = HashMap<Long, String>()
        val statueList = statues.findTop60ByOrderByIdDesc().map { s ->
            val name = codenameCache.getOrPut(s.santaId) { santaRef(s.santaId).codename }
            s.dto(name)
        }
        return TreeResponse(
            santaCount = santas.count(),
            completedCount = exchanges.countByCompletedTrue(),
            statueCount = statues.count(),
            completed = completed,
            statues = statueList,
        )
    }
}
