package com.yapp.backend.ai

import java.awt.image.BufferedImage
import javax.imageio.ImageIO
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class GiftArtTest {
    @Test fun halvesReconstructOriginalWithoutOverlap() {
        val image = BufferedImage(12, 8, BufferedImage.TYPE_INT_ARGB)
        for (x in 0..11) for (y in 0..7) image.setRGB(x, y, 0xff000000.toInt() or (x * 256 + y))
        for (side in 0..1) {
            val half = ImageIO.read(halfPng(image, side == 1).inputStream())
            assertEquals(6, half.width)
            for (x in 0..5) for (y in 0..7) assertEquals(image.getRGB(x + side * 6, y), half.getRGB(x, y))
        }
    }
}
