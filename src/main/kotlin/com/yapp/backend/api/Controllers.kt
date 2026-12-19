package com.yapp.backend.api

import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api")
class SantaController(private val service: SantaFlowService) {

    @PostMapping("/interview/follow-up")
    fun followUp(@RequestBody req: FollowUpRequest) = service.followUp(req)

    @PostMapping("/santas")
    fun createSanta(@RequestBody req: CreateSantaRequest) = service.createSanta(req)

    @GetMapping("/santas/{id}")
    fun getSanta(@PathVariable id: Long) = service.getSanta(id)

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
}
