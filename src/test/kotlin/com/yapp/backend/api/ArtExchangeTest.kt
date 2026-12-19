package com.yapp.backend.api

import java.nio.file.Files
import java.nio.file.Path
import java.util.UUID
import javax.imageio.ImageIO
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest

@SpringBootTest(properties = ["spring.datasource.url=jdbc:h2:mem:art;MODE=PostgreSQL", "ai.anthropic.api-key=", "OPENAI_API_KEY="])
class ArtExchangeTest {
    @Autowired lateinit var api: SantaController

    @Test fun packagedGiftIsOnlyRevealedAfterReply() {
        val sender = api.createSanta(CreateSantaRequest("루돌프"))
        val type = "art-${sender.id}-${UUID.randomUUID()}"
        val dir = Files.createDirectories(Path.of("data", "gift-art"))
        val file = dir.resolve("$type.png")
        checkNotNull(javaClass.getResourceAsStream("/gifts/sock.png")).use { Files.copy(it, file) }
        try {
            val ex = api.createExchange(CreateExchangeRequest(santaId = sender.id, type = type, message = "선물"))
            val token = ex.token
            val friend = api.createSanta(CreateSantaRequest("눈사람", linkToken = token))
            assertThrows(NotFoundException::class.java) { api.completedArt(token, "pair") }
            assertThrows(BadRequestException::class.java) { api.reply(token, ReplyRequest(sender.id)) }
            assertEquals(true, api.reply(token, ReplyRequest(friend.id)).matched)
            assertThrows(BadRequestException::class.java) { api.reply(token, ReplyRequest(friend.id)) }
            assertEquals(type, api.inbox(friend.id).received.single().fromGift.type)
            val full = ImageIO.read(api.completedArt(token, "pair").inputStream())
            val left = ImageIO.read(api.half(type).inputStream())
            val right = ImageIO.read(api.completedArt(token, "right").inputStream())
            assertEquals(full.width, left.width + right.width)
        } finally {
            Files.deleteIfExists(file)
        }
    }
}
