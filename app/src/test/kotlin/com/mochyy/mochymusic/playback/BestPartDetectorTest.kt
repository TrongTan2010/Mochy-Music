package com.mochyy.mochymusic.playback

import com.mochyy.mochymusic.lyrics.LyricsEntry
import com.mochyy.mochymusic.module.catalog.ReplayMarker
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BestPartDetectorTest {

    @Test
    fun detectsHeatmapPeakIgnoringIntroSpike() {
        val markers = (0 until 100).map { i ->
            val startMs = i * 2_000L
            val heat = when {
                i < 4 -> 1.0f // opening replay spike must be ignored
                i in 35..42 -> 0.85f // chorus peak at 70s..84s
                else -> 0.25f
            }
            ReplayMarker(startMs = startMs, durationMs = 2_000L, heat = heat)
        }
        val start = BestPartDetector.detectFromHeatmap(markers, durationMs = 200_000L)
        assertNotNull(start)
        assertTrue("Expected peak near chorus (60s..86s), got $start", start!! in 60_000L..86_000L)
    }

    @Test
    fun detectsRepeatedChorusFromLyrics() {
        val lines = listOf(
            LyricsEntry(2_000L, "Verse one line alpha"),
            LyricsEntry(6_000L, "Verse one line beta"),
            LyricsEntry(22_000L, "Hold me close tonight"),
            LyricsEntry(26_000L, "Dancing in the neon light"),
            LyricsEntry(30_000L, "Never let me go away"),
            LyricsEntry(45_000L, "Verse two line gamma"),
            LyricsEntry(49_000L, "Verse two line delta"),
            LyricsEntry(70_000L, "Hold me close tonight"),
            LyricsEntry(74_000L, "Dancing in the neon light"),
            LyricsEntry(78_000L, "Never let me go away"),
        )
        val start = BestPartDetector.detectFromLyrics(lines, durationMs = 180_000L)
        assertNotNull(start)
        assertTrue("Expected chorus start at 22s, got $start", start == 22_000L)
    }
}
