package com.yapp.backend.api

import com.yapp.backend.ai.GiftArt
import com.yapp.backend.ai.halfPng
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api")
class SantaController(private val service: SantaFlowService, private val art: GiftArt) {

    @PostMapping("/interview/follow-up")
    fun followUp(@RequestBody req: FollowUpRequest) = service.followUp(req)

    @PostMapping("/santas")
    fun createSanta(@RequestBody req: CreateSantaRequest) = service.createSanta(req)

    @GetMapping("/santas/{id}")
    fun getSanta(@PathVariable id: Long) = service.getSanta(id)

    @PostMapping("/santas/{id}/promote")
    fun promote(@PathVariable id: Long) = service.promote(id)

    @PostMapping("/art")
    fun createArt(@RequestBody req: ArtRequest) = service.createArt(req)

    @GetMapping("/art/{id}")
    fun status(@PathVariable id: String) = mapOf("status" to when {
        art.pending(id) -> "pending"
        art.file(id) != null -> "ready"
        else -> "failed"
    })

    @GetMapping("/art/{id}/half", produces = ["image/png"])
    fun half(@PathVariable id: String): ByteArray {
        val path = art.file(id) ?: throw NotFoundException("선물을 찾지 못했어요.")
        return halfPng(javax.imageio.ImageIO.read(path.toFile()), false)
    }

    @GetMapping("/exchanges/{token}/art/{part}", produces = ["image/png"])
    fun completedArt(@PathVariable token: String, @PathVariable part: String): ByteArray {
        val ex = service.getExchange(token)
        if (ex.matched != true || part !in listOf("right", "pair")) throw NotFoundException("아직 완성되지 않았어요.")
        val path = art.file(ex.fromGift.type) ?: throw NotFoundException("선물을 찾지 못했어요.")
        return if (part == "pair") java.nio.file.Files.readAllBytes(path)
            else halfPng(javax.imageio.ImageIO.read(path.toFile()), true)
    }

    @PostMapping("/gifts")
    fun createGift(@RequestBody req: CreateGiftRequest) = service.createGift(req)

    @PostMapping("/exchanges")
    fun createExchange(@RequestBody req: CreateExchangeRequest) = service.createExchange(req)

    @GetMapping("/exchanges/{token}")
    fun getExchange(@PathVariable token: String) = service.getExchange(token)

    @PostMapping("/exchanges/{token}/reply")
    fun reply(@PathVariable token: String, @RequestBody req: ReplyRequest) = service.reply(token, req)

    @PostMapping("/exchanges/{token}/hq")
    fun hq(@PathVariable token: String) = service.hq(token)

    @PostMapping("/donations")
    fun donate(@RequestBody req: DonationRequest) = service.donate(req)

    @GetMapping("/tree")
    fun tree() = service.tree()

    @PostMapping("/exchanges/{token}/open")
    fun open(@PathVariable token: String, @RequestBody(required = false) req: OpenRequest?) =
        service.open(token, req?.santaId)

    @GetMapping("/santas/{id}/inbox")
    fun inbox(@PathVariable id: Long) = service.inbox(id)

    @GetMapping("/santas/{id}/exchanges")
    fun sent(@PathVariable id: Long) = service.sentExchanges(id)

    @PostMapping("/santas/{id}/epitaph-suggestions")
    fun suggestions(@PathVariable id: Long) = service.epitaphSuggestions(id)

    @PatchMapping("/statues/{id}")
    fun updateStatue(@PathVariable id: Long, @RequestBody req: UpdateStatueRequest) = service.updateStatue(id, req)

    @GetMapping("/ornaments")
    fun ornaments() = service.ornaments()

    @PostMapping("/ornaments")
    fun createOrnament(@RequestBody req: CreateOrnamentRequest) = service.createOrnament(req)
}
