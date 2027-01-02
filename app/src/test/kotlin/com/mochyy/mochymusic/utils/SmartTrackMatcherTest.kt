// SmartTrackMatcherTest.kt

package com.mochyy.mochymusic.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartTrackMatcherTest {

    @Test
    fun `cleans SoundCloud remix with pipe artist and producer uploader`() {
        val cleaned = SmartTrackMatcher.cleanTrackQuery(
            rawTitle = """[ FREE ] " KHÔNG BUÔNG " | MCK X OBITO (Prod. Baoright)""",
            rawArtists = listOf("prod. Baoright"),
        )
        assertEquals("KHÔNG BUÔNG", cleaned.title)
        assertEquals(listOf("MCK", "OBITO"), cleaned.artists)
        assertTrue(cleaned.isRemixOrEdit)
        assertTrue(cleaned.changed)
        assertEquals(SmartTrackMatcher.TempoVariant.NORMAL, cleaned.variant)
    }

    @Test
    fun `cleans Vietnamese remix with remixer in parens and extracts real artist`() {
        val cleaned = SmartTrackMatcher.cleanTrackQuery(
            rawTitle = "CHỜ CHÚT - CONGB (ZANG REMIX) 2026",
            rawArtists = listOf("ZANG"),
        )
        assertEquals("CHỜ CHÚT", cleaned.title)
        assertEquals(listOf("CONGB"), cleaned.artists)
        assertEquals("CONGB", cleaned.alternateTitle)
        assertEquals("CHỜ CHÚT", cleaned.alternateArtist)
        assertTrue(cleaned.isRemixOrEdit)
        assertTrue(cleaned.changed)
    }

    @Test
    fun `cleans remix title and strips fake uploader channels`() {
        val cleaned = SmartTrackMatcher.cleanTrackQuery(
            rawTitle = "Để Anh Lương Thiện (Phương Anh Remix)",
            rawArtists = listOf("Phương Anh Remix", "MeMe Media"),
        )
        assertEquals("Để Anh Lương Thiện", cleaned.title)
        assertTrue(cleaned.artists.isEmpty())
        assertTrue(cleaned.isRemixOrEdit)
        assertTrue(cleaned.changed)
    }

    @Test
    fun `strips trailing remixer segment after dash`() {
        val cleaned = SmartTrackMatcher.cleanTrackQuery(
            rawTitle = "CHỜ CHÚT - TUANSIEU REMIX FULL",
            rawArtists = listOf("Tuan Sieu"),
        )
        assertEquals("CHỜ CHÚT", cleaned.title)
        assertTrue(cleaned.artists.isEmpty())
        assertTrue(cleaned.isRemixOrEdit)
    }

    @Test
    fun `cleans official YouTube MV and preserves studio artist`() {
        val cleaned = SmartTrackMatcher.cleanTrackQuery(
            rawTitle = "Sơn Tùng M-TP - Lạc Trôi (Official Music Video) [4K]",
            rawArtists = listOf("Sơn Tùng M-TP Official"),
        )
        assertEquals("Lạc Trôi", cleaned.title)
        assertEquals(listOf("Sơn Tùng M-TP"), cleaned.artists)
        assertFalse(cleaned.isRemixOrEdit)
        assertEquals(SmartTrackMatcher.TempoVariant.NORMAL, cleaned.variant)
    }

    @Test
    fun `keeps real title when dash-separated title ends with bare Official MV`() {
        val cleaned = SmartTrackMatcher.cleanTrackQuery(
            rawTitle = "Sơn Tùng M-TP - Lạc Trôi Official MV",
            rawArtists = listOf("Sơn Tùng M-TP Official"),
        )
        assertEquals("Lạc Trôi", cleaned.title)
        assertEquals(listOf("Sơn Tùng M-TP"), cleaned.artists)
        assertFalse(cleaned.isRemixOrEdit)
    }

    @Test
    fun `preserves clean studio tracks untouched`() {
        val cleaned = SmartTrackMatcher.cleanTrackQuery(
            rawTitle = "2002",
            rawArtists = listOf("Anne-Marie"),
        )
        assertEquals("2002", cleaned.title)
        assertEquals(listOf("Anne-Marie"), cleaned.artists)
        assertFalse(cleaned.isRemixOrEdit)
        assertFalse(cleaned.changed)
    }

    @Test
    fun `preserves non-noise CJK subtitle and does not misread x collab as speed`() {
        val cleaned = SmartTrackMatcher.cleanTrackQuery(
            rawTitle = "Yao Yi Yao (摇一摇) x Turn Up",
            rawArtists = listOf("Fleeting Wings"),
        )
        assertEquals("Yao Yi Yao (摇一摇) x Turn Up", cleaned.title)
        assertEquals(SmartTrackMatcher.TempoVariant.NORMAL, cleaned.variant)
        assertEquals(null, cleaned.explicitSpeedFactor)
    }

    @Test
    fun `detects Sped Up explicit speed and rescales LRC and word timestamps`() {
        val cleaned = SmartTrackMatcher.cleanTrackQuery(
            rawTitle = "Nightcore - Mockingbird (Sped Up 1.25x)",
            rawArtists = listOf("Nightcore Reality"),
        )
        assertEquals("Mockingbird", cleaned.title)
        assertTrue(cleaned.artists.isEmpty())
        assertEquals(SmartTrackMatcher.TempoVariant.SPED_UP, cleaned.variant)
        assertEquals(1.25f, cleaned.explicitSpeedFactor)

        val lrc = """
            [00:10.00]<00:10.00>Yeah <00:10.50>I know
            [00:25.00]Line two
            [01:40.00]Line three
            <Line:100.00:100.50|three:100.50:101.25>
        """.trimIndent()

        val scaled = SmartTrackMatcher.scaleSyncedLyricsTimestamps(
            rawLyrics = lrc,
            variant = cleaned.variant,
            explicitSpeedFactor = cleaned.explicitSpeedFactor,
            trackDurationSec = 160,
            fromStudioRescue = true,
        )
        assertTrue(scaled.contains("[00:08.00]<00:08.00>Yeah <00:08.40>I know"))
        assertTrue(scaled.contains("[00:20.00]Line two"))
        assertTrue(scaled.contains("[01:20.00]Line three"))
        assertTrue(scaled.contains("<Line:80.00:80.40|three:80.40:81.00>"))
    }

    @Test
    fun `detects Slowed plus Reverb and rescales timestamps slower`() {
        val cleaned = SmartTrackMatcher.cleanTrackQuery(
            rawTitle = "Blinding Lights (Slowed + Reverb)",
            rawArtists = listOf("lofi vibes"),
        )
        assertEquals("Blinding Lights", cleaned.title)
        assertTrue(cleaned.artists.isEmpty())
        assertEquals(SmartTrackMatcher.TempoVariant.SLOWED, cleaned.variant)

        val lrc = """
            [00:20.00]First line
            [01:00.00]Second line
            [02:40.00]Last line
        """.trimIndent()

        val scaled = SmartTrackMatcher.scaleSyncedLyricsTimestamps(
            rawLyrics = lrc,
            variant = cleaned.variant,
            explicitSpeedFactor = 0.80f,
            trackDurationSec = 240,
            fromStudioRescue = true,
        )
        assertTrue(scaled.contains("[00:25.00]First line"))
        assertTrue(scaled.contains("[01:15.00]Second line"))
        assertTrue(scaled.contains("[03:20.00]Last line"))
    }

    @Test
    fun `does not mutate XML TTML or normal tracks during timestamp rescaling`() {
        val ttml = "<tt><body><p begin=\"00:10.00\">Hello</p></body></tt>"
        assertEquals(
            ttml,
            SmartTrackMatcher.scaleSyncedLyricsTimestamps(ttml, SmartTrackMatcher.TempoVariant.SPED_UP, 1.25f, 180),
        )
        val lrc = "[00:10.00]A\n[00:20.00]B\n[00:30.00]C"
        assertEquals(
            lrc,
            SmartTrackMatcher.scaleSyncedLyricsTimestamps(lrc, SmartTrackMatcher.TempoVariant.NORMAL, null, 180),
        )
    }

    @Test
    fun `candidate scorer favors duration match and penalizes karaoke or wrong length`() {
        val query = SmartTrackMatcher.cleanTrackQuery("Lạc Trôi", listOf("Sơn Tùng M-TP"))
        val good = SmartTrackMatcher.scoreCandidateMatch(
            query = query,
            rawTitle = "Lạc Trôi",
            targetDurationMs = 233_000L,
            candTitle = "Lac Troi",
            candArtists = "Son Tung M-TP",
            candDurationMs = 235_000L,
        )
        val karaoke = SmartTrackMatcher.scoreCandidateMatch(
            query = query,
            rawTitle = "Lạc Trôi",
            targetDurationMs = 233_000L,
            candTitle = "Lạc Trôi (Karaoke Instrumental)",
            candArtists = "Karaoke Beat",
            candDurationMs = 233_000L,
        )
        val oneHour = SmartTrackMatcher.scoreCandidateMatch(
            query = query,
            rawTitle = "Lạc Trôi",
            targetDurationMs = 233_000L,
            candTitle = "Lạc Trôi 1 Hour Loop",
            candArtists = "Sơn Tùng M-TP",
            candDurationMs = 3_600_000L,
        )
        assertTrue("Expected good ($good) > karaoke ($karaoke)", good > karaoke)
        assertTrue("Expected good ($good) > oneHour ($oneHour)", good > oneHour)
    }
}
