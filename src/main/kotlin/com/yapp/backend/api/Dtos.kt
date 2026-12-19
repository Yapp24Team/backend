package com.yapp.backend.api

import com.yapp.backend.ai.QA
import com.yapp.backend.ai.Report

class NotFoundException(message: String) : RuntimeException(message)
class BadRequestException(message: String) : RuntimeException(message)

// 요청
data class FollowUpRequest(val answers: List<QA> = emptyList())
data class CreateSantaRequest(val nickname: String = "", val answers: List<QA> = emptyList(), val linkToken: String? = null)
data class ArtRequest(val santaId: Long, val prompt: String)
data class CreateGiftRequest(val santaId: Long = 0, val type: String = "", val message: String = "")
data class CreateExchangeRequest(
    val santaId: Long = 0,
    val giftId: Long = 0,
    val friendName: String? = null,
    val tip: String? = null,
    val reason: String? = null,
    val type: String? = null,
    val message: String? = null,
)
data class ReplyRequest(val santaId: Long = 0, val giftId: Long = 0, val counterTip: String? = null)
data class DonationRequest(
    val santaId: Long = 0,
    val item: String = "",
    val amount: Int = 0,
    val statueName: String? = null,
    val statueMessage: String? = null,
    val style: Int? = null,
)
data class OpenRequest(val santaId: Long? = null)
data class UpdateStatueRequest(val santaId: Long = 0, val name: String? = null, val message: String? = null, val style: Int? = null)
data class CreateOrnamentRequest(val santaId: Long = 0, val shape: String = "", val message: String = "", val x: Double = 0.5, val y: Double = 0.5)

// 응답
data class FollowUpResponse(val question: String)
data class GiftDto(
    val id: Long,
    val santaId: Long,
    val type: String,
    val name: String,
    val message: String,
)
data class SantaDto(
    val id: Long,
    val nickname: String,
    val codename: String,
    val evaluation: String,
    val fitness: Int,
    val promoted: Boolean,
    val report: Report?,
    val giftType: String,
)
data class SantaRef(val id: Long, val codename: String)
data class ExchangeDto(
    val token: String,
    val fromSanta: SantaRef,
    val fromGift: GiftDto,
    val friendName: String?,
    val notice: String?,
    val toGift: GiftDto?,
    val toSanta: SantaRef?,
    val counterNotice: String?,
    val completed: Boolean,
    val completedName: String?,
    val completedStory: String?,
    val matched: Boolean?,
)
data class StatueDto(
    val id: Long,
    val santaId: Long,
    val codename: String,
    val epitaph: String,
    val tier: String,
    val name: String,
    val message: String,
    val style: Int,
)
data class TrackedExchangeDto(
    val token: String,
    val friendName: String?,
    val status: String,
    val sentAt: String,
    val openedAt: String?,
    val appliedAt: String?,
    val repliedAt: String?,
    val friendCodename: String?,
    val completedName: String?,
    val matched: Boolean?,
)
data class ReceivedDto(
    val token: String,
    val fromCodename: String,
    val fromGift: GiftDto,
    val completed: Boolean,
    val completedName: String?,
    val receivedAt: String,
    val matched: Boolean?,
)
data class InboxResponse(val sent: List<TrackedExchangeDto>, val received: List<ReceivedDto>)
data class SuggestionsResponse(val suggestions: List<String>)
data class OrnamentDto(val id: Long, val santaId: Long, val codename: String, val shape: String, val message: String, val x: Double, val y: Double)
data class OrnamentsResponse(val ornaments: List<OrnamentDto>)
data class DonationResponse(val santa: SantaDto, val statue: StatueDto)
data class CompletedDto(val name: String, val story: String, val codenames: List<String>)
data class TreeResponse(
    val santaCount: Long,
    val completedCount: Long,
    val statueCount: Long,
    val ornamentCount: Long,
    val completed: List<CompletedDto>,
    val statues: List<StatueDto>,
)
