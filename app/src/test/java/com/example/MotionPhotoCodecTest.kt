package com.example

import com.example.camera.MotionPhotoCodec
import com.example.model.formatShutterSpeed
import com.example.model.kelvinToRggbGains
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionPhotoCodecTest {

    private fun buildMinimalJpeg(): ByteArray {
        // SOI (FF D8) + APP0 JFIF (FF E0 00 04 00 00) + SOS + dummy entropy + EOI (FF D9)
        return byteArrayOf(
            0xFF.toByte(), 0xD8.toByte(),
            0xFF.toByte(), 0xE0.toByte(), 0x00, 0x04, 0x00, 0x00,
            0xFF.toByte(), 0xDA.toByte(), 0x00, 0x02, 0x11, 0x22,
            0xFF.toByte(), 0xD9.toByte()
        )
    }

    private fun buildMinimalMp4(size: Int = 2048): ByteArray {
        val out = ByteArray(size)
        // ISO BMFF ftyp box: size=20, type='ftyp', major_brand='mp42'
        out[0] = 0x00
        out[1] = 0x00
        out[2] = 0x00
        out[3] = 0x14
        out[4] = 'f'.code.toByte()
        out[5] = 't'.code.toByte()
        out[6] = 'y'.code.toByte()
        out[7] = 'p'.code.toByte()
        out[8] = 'm'.code.toByte()
        out[9] = 'p'.code.toByte()
        out[10] = '4'.code.toByte()
        out[11] = '2'.code.toByte()
        return out
    }

    @Test
    fun `pack and parse Motion Photo roundtrip preserves MP4 payload and presentation timestamp`() {
        val jpeg = buildMinimalJpeg()
        val mp4 = buildMinimalMp4(2048)
        val ptsUs = 1_450_000L

        val packed = MotionPhotoCodec.packMotionPhoto(jpeg, mp4, ptsUs)
        assertTrue(packed.size > jpeg.size + mp4.size)

        val info = MotionPhotoCodec.findEmbeddedMp4Info(packed)
        assertNotNull(info)
        val (offset, parsedPts) = info!!
        assertEquals(ptsUs, parsedPts)
        assertEquals(mp4.size, packed.size - offset)
        assertArrayEquals(mp4, packed.copyOfRange(offset, packed.size))
    }

    @Test
    fun `regular jpeg without embedded mp4 returns null`() {
        val jpeg = buildMinimalJpeg()
        assertNull(MotionPhotoCodec.findEmbeddedMp4Info(jpeg))
    }

    @Test
    fun `live photo filename heuristics recognize Nimzz, Pixel, and Vivo motion photos`() {
        assertTrue(MotionPhotoCodec.isLikelyLivePhotoName("NIMZZ_LIVE_20261220_141500.jpg"))
        assertTrue(MotionPhotoCodec.isLikelyLivePhotoName("MVIMG_20261220_141500.jpg"))
        assertTrue(MotionPhotoCodec.isLikelyLivePhotoName("PXL_20261220_141500.MP.jpg"))
        assertFalse(MotionPhotoCodec.isLikelyLivePhotoName("NIMZZ_20261220_141500.jpg"))
    }

    @Test
    fun `shutter speed formatter formats fast fractions and long exposures cleanly`() {
        assertEquals("Auto", formatShutterSpeed(0L))
        assertEquals("1/1000s", formatShutterSpeed(1_000_000L))
        assertEquals("1/100s", formatShutterSpeed(10_000_000L))
        assertEquals("0.50s", formatShutterSpeed(500_000_000L))
        assertEquals("2.0s", formatShutterSpeed(2_000_000_000L))
    }

    @Test
    fun `kelvin to RGGB gains stays within valid Camera2 range`() {
        for (k in listOf(2500, 3200, 5500, 6500, 8000)) {
            val gains = kelvinToRggbGains(k)
            assertEquals(4, gains.size)
            assertTrue(gains[0] in 0.5f..3.5f)
            assertEquals(1.0f, gains[1], 0.001f)
            assertEquals(1.0f, gains[2], 0.001f)
            assertTrue(gains[3] in 0.5f..3.5f)
        }
    }
}
