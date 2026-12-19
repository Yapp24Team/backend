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
import com.yapp.backend.domain.Ornament
import com.yapp.backend.domain.OrnamentRepository
import com.yapp.backend.domain.Santa
import com.yapp.backend.domain.SantaRepository
import com.yapp.backend.domain.Statue
import com.yapp.backend.domain.StatueRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import tools.jackson.databind.ObjectMapper
import tools.jackson.module.kotlin.readValue
import java.security.SecureRandom
import java.time.LocalDateTime
import java.util.concurrent.CompletableFuture
import com.yapp.backend.ai.GiftArt

const val HQ_NAME = "산타 본부"
val STATUE_STYLES = 0..7
val ORNAMENT_SHAPES = setOf("red", "green", "star", "bell", "candy", "sock")

@Service
class SantaFlowService(
    private val ai: AiService,
    private val art: GiftArt,
    private val mapper: ObjectMapper,
    private val santas: SantaRepository,
    private val gifts: GiftRepository,
    private val exchanges: ExchangeRepository,
    private val donations: DonationRepository,
    private val statues: StatueRepository,
    private val ornaments: OrnamentRepository,
) {
    private val random = SecureRandom()

    // ---------- 매핑 ----------

    private fun Santa.dto() = SantaDto(
        id, nickname, codename, evaluation, fitness, promoted,
        report?.let { runCatching { mapper.readValue<Report>(it) }.getOrNull() },
        if (answers == "[]") GiftTypes.DRAW[(id % GiftTypes.DRAW.size).toInt()] else GiftTypes.drawFor(answerList().map { it.answer }),
    )

    private fun giftName(type: String) = if (type.startsWith("art-")) "반쪽 선물" else GiftTypes.NAMES[type] ?: type

    private fun Gift.dto() = GiftDto(id, santaId, type, giftName(type), message)

    private fun Gift.card() = HalfGift(giftName(type), message)

    private fun Santa.answerList(): List<QA> =
        runCatching { mapper.readValue<List<QA>>(answers) }.getOrDefault(emptyList())

    private fun santaRef(id: Long): SantaRef =
        if (id == 0L) SantaRef(0, HQ_NAME) else SantaRef(id, santas.findById(id).map { it.codename }.orElse(HQ_NAME))

    // 우체국 매칭 상대는 익명 번호로만 보인다
    private fun Exchange.toSantaRef(): SantaRef? {
        val id = toSantaId ?: return null
        if (hq == true) return if (id == 0L) SantaRef(0, "북극 우체국") else SantaRef(id, "익명의 산타 #$id")
        return santaRef(id)
    }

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
            toSanta = toSantaRef(),
            counterNotice = counterNotice,
            completed = completed,
            completedName = completedName,
            completedStory = completedStory,
            matched = matchedOf(this),
        )
    }

    /** 답례 반쪽이 도착했을 때만 의미가 있다. 같은 종류면 짝이 맞은 것 */
    private fun matchedOf(ex: Exchange): Boolean? {
        val to = ex.toGiftId ?: return null
        return gifts.findById(to).map { it.type == findGift(ex.fromGiftId).type }.orElse(null)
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
        ai.requireClean(nickname)
        // 면접 답변이 있으면 AI가 평가와 검사 결과서를 동시에 쓴다. 답변 없이 오면 이름만으로 바로 채용한다
        val eval = if (req.answers.isEmpty()) null else CompletableFuture.supplyAsync { ai.evaluate(nickname, req.answers) }
        val report = if (req.answers.isEmpty()) null else CompletableFuture.supplyAsync { ai.report(nickname, req.answers) }
        val linkEx = req.linkToken?.takeIf { it.isNotBlank() }?.let { exchanges.findByToken(it) }
        val referrer = linkEx?.fromSantaId?.takeIf { it != 0L }
        val santa = santas.save(
            Santa(
                nickname = nickname,
                codename = eval?.join()?.codename ?: "${nickname} 산타",
                answers = mapper.writeValueAsString(req.answers),
                evaluation = eval?.join()?.evaluation ?: "",
                fitness = eval?.join()?.fitness?.coerceIn(0, 100) ?: 80,
                report = report?.join()?.let { mapper.writeValueAsString(it) },
                referrerId = referrer,
            ),
        )
        if (linkEx != null && linkEx.appliedAt == null && !linkEx.completed && linkEx.fromSantaId != santa.id) {
            linkEx.appliedAt = LocalDateTime.now()
            linkEx.friendSantaId = santa.id
            exchanges.save(linkEx)
        }
        return santa.dto()
    }

    fun createArt(req: ArtRequest): Map<String, String> {
        findSanta(req.santaId)
        return mapOf("type" to art.start(req.santaId, req.prompt.trim()))
    }

    fun getSanta(id: Long): SantaDto = findSanta(id).dto()

    /** 후원은 외부 후원처 링크로 하므로, 발령은 금액 없이 승진 처리만 한다 */
    @Transactional
    fun promote(id: Long): SantaDto {
        val santa = findSanta(id)
        santa.promoted = true
        return santas.save(santa).dto()
    }

    // ---------- 선물 ----------

    @Transactional
    fun createGift(req: CreateGiftRequest): GiftDto {
        val type = req.type.trim()
        if (type !in GiftTypes.NAMES && !(type.startsWith("art-${req.santaId}-") && art.file(type) != null)) throw BadRequestException("선물 종류가 올바르지 않습니다.")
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
        // giftId 없이 type과 message를 주면 반쪽 생성까지 한 번에 처리한다 (반쪽 보내기 화면 한 장)
        val giftId = if (req.giftId == 0L && req.type != null) {
            createGift(CreateGiftRequest(req.santaId, req.type, req.message ?: "")).id
        } else req.giftId
        val gift = findGift(giftId)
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
        val from = findGift(ex.fromGiftId)
        val custom = from.type.startsWith("art-")
        val gift = if (custom) {
            gifts.save(Gift(santaId = santa.id, type = from.type, message = "나머지 반쪽을 열었어요"))
        } else findGift(req.giftId)
        if (gift.santaId != santa.id) throw BadRequestException("본인의 반쪽 선물만 보낼 수 있습니다.")
        val counterTip = req.counterTip?.trim()?.takeIf { it.isNotEmpty() }
        if (counterTip != null && counterTip.length > 50) throw BadRequestException("맞제보 한 줄은 50자 이내로 적어 주세요.")
        if (counterTip != null) {
            ai.requireClean(counterTip)
            val senderCodename = santaRef(ex.fromSantaId).codename
            ex.counterTip = counterTip
            ex.counterNotice = ai.counterNotice(santa.codename, senderCodename, counterTip)
        }
        ex.toGiftId = gift.id
        ex.toSantaId = santa.id
        ex.completed = true
        // 짝이 맞을 때만 AI가 완성 선물을 쓴다. 안 맞으면 각자 다른 친구와 다시 합쳐 보게 한다
        if (custom) {
            ex.completedName = "우리의 픽셀 선물"
        } else if (gift.type == from.type) {
            val merged = ai.merge(from.card(), gift.card())
            ex.completedName = merged.name
            ex.completedStory = merged.story
        }
        ex.repliedAt = LocalDateTime.now()
        if (ex.appliedAt == null) ex.appliedAt = ex.repliedAt
        if (ex.friendSantaId == null) ex.friendSantaId = santa.id
        return exchanges.save(ex).dto()
    }

    @Transactional
    fun hq(token: String): ExchangeDto {
        val ex = findExchange(token)
        if (ex.completed) throw BadRequestException("이미 완성된 교환입니다.")
        val seeds = gifts.findBySeedTrueOrderByIdAsc().take(15)
        val queue = exchanges.findHqQueue(ex.fromSantaId, ex.token).distinctByGift()
        if (seeds.isEmpty() && queue.isEmpty()) throw NotFoundException("북극 우체국에 남은 반쪽 선물이 없습니다.")
        val answers = santas.findById(ex.fromSantaId).map { it.answerList() }.orElse(emptyList())
        // 답변이 같으면 AI가 늘 같은 반쪽을 고르므로, 무작위 후보 6개 안에서 고르게 한다
        val picked = pickPool(queue.map { it.fromGiftId }, seeds.map { it.id }, random)
        val pool = picked.pool.map { findGift(it) }
        val pickedId = runCatching {
            ai.pickSeed(answers, pool.map { SeedCandidate(it.id, giftName(it.type), it.message) })
        }.getOrNull()
        val chosen = pool.firstOrNull { it.id == pickedId } ?: pool[random.nextInt(pool.size)]
        val from = findGift(ex.fromGiftId)
        val merged = ai.merge(from.card(), chosen.card())
        var toSanta = 0L
        if (picked.real) {
            val other = queue.first { it.fromGiftId == chosen.id }
            other.delivered = true
            exchanges.save(other)
            toSanta = other.fromSantaId
        }
        ex.toGiftId = chosen.id
        ex.toSantaId = toSanta
        ex.hq = true
        ex.delivered = false
        ex.completed = true
        ex.completedName = merged.name
        ex.completedStory = merged.story
        ex.repliedAt = LocalDateTime.now()
        return exchanges.save(ex).dto()
    }

    @Transactional
    fun open(token: String, santaId: Long?): Map<String, Boolean> {
        val ex = findExchange(token)
        if (santaId != null && santaId == ex.fromSantaId) return mapOf("ok" to true)
        var changed = false
        if (ex.openedAt == null) {
            ex.openedAt = LocalDateTime.now()
            changed = true
        }
        // 이미 산타인 친구가 링크를 열면 그 친구의 메시지함 '받은 반쪽'에 바로 보이게 연결한다
        if (santaId != null && ex.friendSantaId == null && !ex.completed && santas.existsById(santaId)) {
            ex.friendSantaId = santaId
            if (ex.appliedAt == null) ex.appliedAt = LocalDateTime.now()
            changed = true
        }
        if (changed) exchanges.save(ex)
        return mapOf("ok" to true)
    }

    fun sentExchanges(santaId: Long): List<TrackedExchangeDto> {
        findSanta(santaId)
        return exchanges.findByFromSantaIdAndFriendNameIsNotNullOrderByIdDesc(santaId).map { ex ->
            val friendId = ex.friendSantaId ?: ex.toSantaId?.takeIf { it != 0L }
            TrackedExchangeDto(
                token = ex.token,
                friendName = ex.friendName,
                status = trackStatus(ex.completed, ex.appliedAt, ex.openedAt),
                sentAt = ex.createdAt.toString(),
                openedAt = ex.openedAt?.toString(),
                appliedAt = ex.appliedAt?.toString(),
                repliedAt = ex.repliedAt?.toString(),
                friendCodename = friendId?.let { santas.findById(it).map { s -> s.codename }.orElse(null) },
                completedName = ex.completedName,
                matched = matchedOf(ex),
            )
        }
    }

    /** 메시지함: 내가 보낸 제보와, 친구가 보내서 내가 링크로 받은 반쪽 */
    fun inbox(santaId: Long): InboxResponse {
        val received = exchanges.findByFriendSantaIdOrderByIdDesc(santaId).map { ex ->
            ReceivedDto(
                token = ex.token,
                fromCodename = santas.findById(ex.fromSantaId).map { it.codename }.orElse("익명의 산타"),
                fromGift = findGift(ex.fromGiftId).dto(),
                completed = ex.completed,
                completedName = ex.completedName,
                receivedAt = (ex.appliedAt ?: ex.createdAt).toString(),
                matched = matchedOf(ex),
            )
        }
        return InboxResponse(sentExchanges(santaId), received)
    }

    // ---------- 후원 ----------

    @Transactional
    fun donate(req: DonationRequest): DonationResponse {
        val santa = findSanta(req.santaId)
        val item = req.item.substringBefore("(주문번호").trim()
        if (item.isEmpty()) throw BadRequestException("후원 품목을 선택해 주세요.")
        if (req.amount < 100) throw BadRequestException("후원 금액은 100원 이상이어야 합니다.")
        val sName = req.statueName?.trim()?.takeIf { it.isNotEmpty() }
        val sMsg = req.statueMessage?.trim()?.takeIf { it.isNotEmpty() }
        val style = req.style ?: 0
        if (style !in STATUE_STYLES) throw BadRequestException("동상 모양이 올바르지 않습니다.")
        if (sName != null && sName.length > 12) throw BadRequestException("동상 이름은 12자 이내로 적어 주세요.")
        if (sMsg != null && sMsg.length > 50) throw BadRequestException("동상 멘트는 50자 이내로 적어 주세요.")
        sName?.let { ai.requireClean(it) }
        sMsg?.let { ai.requireClean(it) }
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
        val epitaph = sMsg ?: ai.epitaph(santa.codename, santa.answerList(), completedName, item)
        val statue = statues.save(
            Statue(santaId = santa.id, epitaph = epitaph, tier = tier, name = sName ?: santa.codename, message = epitaph, style = style),
        )
        return DonationResponse(santa.dto(), statue.dto(santa.codename))
    }

    private fun Statue.dto(codename: String) =
        StatueDto(id, santaId, codename, message ?: epitaph, tier, name ?: codename, message ?: epitaph, style ?: 0)

    @Transactional
    fun updateStatue(id: Long, req: UpdateStatueRequest): StatueDto {
        val st = statues.findById(id).orElseThrow { NotFoundException("해당 동상을 찾을 수 없습니다.") }
        if (st.santaId != req.santaId) throw BadRequestException("본인의 동상만 수정할 수 있습니다.")
        val santa = findSanta(st.santaId)
        req.name?.trim()?.let {
            if (it.isEmpty()) throw BadRequestException("동상 이름을 입력해 주세요.")
            if (it.length > 12) throw BadRequestException("동상 이름은 12자 이내로 적어 주세요.")
            ai.requireClean(it)
            st.name = it
        }
        req.message?.trim()?.let {
            if (it.isEmpty()) throw BadRequestException("동상 멘트를 입력해 주세요.")
            if (it.length > 50) throw BadRequestException("동상 멘트는 50자 이내로 적어 주세요.")
            ai.requireClean(it)
            st.message = it
            st.epitaph = it
        }
        req.style?.let {
            if (it !in STATUE_STYLES) throw BadRequestException("동상 모양이 올바르지 않습니다.")
            st.style = it
        }
        return statues.save(st).dto(santa.codename)
    }

    fun epitaphSuggestions(santaId: Long): SuggestionsResponse {
        val santa = findSanta(santaId)
        val completedName = exchanges.findCompletedBySanta(santa.id).firstOrNull()?.completedName
        val item = donations.findFirstBySantaIdOrderByIdDesc(santa.id)?.item?.substringBefore("(주문번호")
        return SuggestionsResponse(ai.epitaphSuggestions(santa.codename, santa.answerList(), completedName, item))
    }

    // ---------- 오너먼트 ----------

    fun ornaments(): OrnamentsResponse {
        val cache = HashMap<Long, String>()
        return OrnamentsResponse(
            ornaments.findTop200ByOrderByIdDesc().map {
                val name = cache.getOrPut(it.santaId) { santaRef(it.santaId).codename }
                OrnamentDto(it.id, it.santaId, name, it.shape, it.message, it.x, it.y)
            },
        )
    }

    @Transactional
    fun createOrnament(req: CreateOrnamentRequest): OrnamentDto {
        val santa = findSanta(req.santaId)
        if (req.shape !in ORNAMENT_SHAPES) throw BadRequestException("오너먼트 모양이 올바르지 않습니다.")
        val message = req.message.trim()
        if (message.isEmpty()) throw BadRequestException("한마디를 입력해 주세요.")
        if (message.length > 30) throw BadRequestException("한마디는 30자 이내로 적어 주세요.")
        if (req.x !in 0.0..1.0 || req.y !in 0.0..1.0) throw BadRequestException("오너먼트 위치가 올바르지 않습니다.")
        if (ornaments.countBySantaId(santa.id) >= 3) throw BadRequestException("오너먼트는 산타당 3개까지 걸 수 있습니다.")
        ai.requireClean(message)
        val o = ornaments.save(Ornament(santaId = santa.id, shape = req.shape, message = message, x = req.x, y = req.y))
        return OrnamentDto(o.id, o.santaId, santa.codename, o.shape, o.message, o.x, o.y)
    }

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
            ornamentCount = ornaments.count(),
            completed = completed,
            statues = statueList,
        )
    }
}
