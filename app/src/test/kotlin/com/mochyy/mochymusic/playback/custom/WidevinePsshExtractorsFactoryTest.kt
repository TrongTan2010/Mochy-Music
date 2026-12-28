package com.mochyy.mochymusic.playback.custom

import androidx.media3.common.C
import androidx.media3.common.DrmInitData
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer

@UnstableApi
class WidevinePsshExtractorsFactoryTest {

    @Test
    fun `wraps raw widevine protobuf into full ISO BMFF pssh atom`() {
        val raw = byteArrayOf(0x08, 0x01, 0x12, 0x04, 0xAA.toByte(), 0xBB.toByte(), 0xCC.toByte(), 0xDD.toByte())
        val wrapped = WidevinePsshExtractorsFactory.normalizeWidevinePssh(raw)
        assertNotNull(wrapped)
        assertEquals(32 + raw.size, wrapped!!.size)
        assertTrue(WidevinePsshExtractorsFactory.isFullPsshAtom(wrapped))
        assertEquals(wrapped.size, ByteBuffer.wrap(wrapped, 0, 4).int)
        assertEquals("pssh", String(wrapped.copyOfRange(4, 8), Charsets.US_ASCII))
        assertEquals(raw.size, ByteBuffer.wrap(wrapped, 28, 4).int)
        assertArrayEquals(raw, wrapped.copyOfRange(32, wrapped.size))
    }

    @Test
    fun `preserves already wrapped pssh atom unchanged`() {
        val raw = byteArrayOf(0x08, 0x01, 0x12, 0x02, 0x01, 0x02)
        val full = WidevinePsshExtractorsFactory.normalizeWidevinePssh(raw)!!
        val again = WidevinePsshExtractorsFactory.normalizeWidevinePssh(full)
        assertSame(full, again)
    }

    @Test
    fun `returns null for empty pssh bytes`() {
        assertNull(WidevinePsshExtractorsFactory.normalizeWidevinePssh(ByteArray(0)))
    }

    @Test
    fun `injects widevine scheme data when container omitted pssh`() {
        val raw = byteArrayOf(0x08, 0x01, 0x12, 0x04, 0x10, 0x20, 0x30, 0x40)
        val merged = WidevinePsshExtractorsFactory.mergeWidevineInitData(
            existing = null,
            widevineInitData = listOf(raw),
        )
        assertNotNull(merged)
        assertEquals(C.CENC_TYPE_cenc, merged!!.schemeType)
        assertEquals(1, merged.schemeDataCount)
        val sd = merged.get(0)
        assertTrue(sd.matches(C.WIDEVINE_UUID))
        assertEquals(MimeTypes.AUDIO_MP4, sd.mimeType)
        assertTrue(WidevinePsshExtractorsFactory.isFullPsshAtom(sd.data!!))
    }

    @Test
    fun `appends widevine while keeping existing playready scheme and schemeType`() {
        val existing = DrmInitData(
            C.CENC_TYPE_cbcs,
            DrmInitData.SchemeData(C.PLAYREADY_UUID, MimeTypes.AUDIO_MP4, byteArrayOf(1, 2, 3, 4)),
        )
        val raw = byteArrayOf(0x08, 0x01, 0x12, 0x02, 0x55, 0x66)
        val merged = WidevinePsshExtractorsFactory.mergeWidevineInitData(existing, listOf(raw))
        assertNotNull(merged)
        assertEquals(C.CENC_TYPE_cbcs, merged!!.schemeType)
        assertEquals(2, merged.schemeDataCount)
        assertTrue((0 until merged.schemeDataCount).any { merged.get(it).matches(C.WIDEVINE_UUID) })
    }

    @Test
    fun `leaves existing drmInitData untouched when container already has widevine pssh`() {
        val full = WidevinePsshExtractorsFactory.normalizeWidevinePssh(byteArrayOf(0x08, 0x01))!!
        val existing = DrmInitData(
            C.CENC_TYPE_cenc,
            DrmInitData.SchemeData(C.WIDEVINE_UUID, MimeTypes.AUDIO_MP4, full),
        )
        val merged = WidevinePsshExtractorsFactory.mergeWidevineInitData(existing, listOf(byteArrayOf(9, 9)))
        assertSame(existing, merged)
    }
}
