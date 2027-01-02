// CrossSourceLoudnessTest.kt

package com.mochyy.mochymusic.eq

import com.mochyy.mochymusic.eq.audio.CrossSourceLoudness
import com.mochyy.mochymusic.eq.audio.TrackLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class CrossSourceLoudnessTest {

    @Test
    fun `provider baselines attenuate hot SoundCloud and lift wide-dynamic NCT lossless`() {
        val sc = CrossSourceLoudness.providerBaselineDb("soundcloud", "svc:soundcloud:123", hasReplayGain = false, targetLufs = -14f)
        val nct = CrossSourceLoudness.providerBaselineDb("nct", "abc", hasReplayGain = false, targetLufs = -14f)
        val spotify = CrossSourceLoudness.providerBaselineDb("spotify", "svc:spotify:1", hasReplayGain = false, targetLufs = -14f)
        val monoWithRg = CrossSourceLoudness.providerBaselineDb("monochrome", "abc", hasReplayGain = true, targetLufs = -14f)

        assertTrue("SoundCloud should be attenuated, got $sc", sc <= -3.5f)
        assertTrue("NCT lossless should receive gentle lift, got $nct", nct >= 1.0f)
        assertTrue("Spotify should be trimmed slightly, got $spotify", spotify < 0f && spotify > sc)
        assertEquals(0f, monoWithRg, 0.001f)
    }

    @Test
    fun `YouTube loudness shift respects target LUFS and clamps safely`() {
        assertEquals(-4.0f, CrossSourceLoudness.computeYouTubeGainDb(4.0f, targetLufs = -14f), 0.01f)
        assertEquals(-6.0f, CrossSourceLoudness.computeYouTubeGainDb(4.0f, targetLufs = -16f), 0.01f)
        assertEquals(-2.0f, CrossSourceLoudness.computeYouTubeGainDb(4.0f, targetLufs = -12f), 0.01f)
        assertEquals(6.0f, CrossSourceLoudness.computeYouTubeGainDb(-18.0f, targetLufs = -14f), 0.01f)
    }

    @Test
    fun `adaptive RMS leveler ignores silence, pulls down hot masters, and gently lifts quiet masters`() {
        // Silence (-60 dBFS) -> NaN (hold gain, never pump noise floor)
        assertTrue(CrossSourceLoudness.computeAdaptiveTargetGain(0.001f, -14f, hasStaticMetadata = false).isNaN())

        // Very hot club remix (~ -8 dBFS RMS = 0.398) -> pulls down significantly
        val hotGain = CrossSourceLoudness.computeAdaptiveTargetGain(0.40f, -14f, hasStaticMetadata = false)
        assertTrue("Hot track should be attenuated (< 0.65), got $hotGain", hotGain < 0.65f)

        // Quiet acoustic lossless (~ -23 dBFS RMS = 0.071) -> lifts gently (<= +5 dB = 1.78)
        val quietGain = CrossSourceLoudness.computeAdaptiveTargetGain(0.07f, -14f, hasStaticMetadata = false)
        assertTrue("Quiet track should be lifted (> 1.3), got $quietGain", quietGain in 1.3f..1.80f)

        // Static metadata tracks keep tighter fine-trim (±2.5 dB -> 0.749..1.334)
        val bounded = CrossSourceLoudness.computeAdaptiveTargetGain(0.50f, -14f, hasStaticMetadata = true)
        assertTrue("Static-metadata trim must stay >= -2.5 dB, got $bounded", bounded >= 0.74f)
    }

    @Test
    fun `soft limiter passes clean signals untouched and caps peaks smoothly below ceiling`() {
        assertEquals(0.5f, CrossSourceLoudness.softLimitSample(0.5f), 0.0001f)
        assertEquals(-0.85f, CrossSourceLoudness.softLimitSample(-0.85f), 0.0001f)

        val clippedPos = CrossSourceLoudness.softLimitSample(2.5f)
        val clippedNeg = CrossSourceLoudness.softLimitSample(-2.5f)
        assertTrue("Positive peak must remain below 1.0, got $clippedPos", clippedPos in 0.90f..0.99f)
        assertTrue("Negative peak must be symmetric, got $clippedNeg", abs(clippedPos + clippedNeg) < 0.0001f)
    }

    @Test
    fun `TrackLevel supports up to +6 dB boost and tracks static metadata flag`() {
        val level = TrackLevel()
        level.set(5.5f, hasStatic = false)
        assertEquals(1f, level.linear, 0.001f)
        assertEquals(5.5f, level.boostDb, 0.01f)
        assertEquals(false, level.hasStaticLoudness)

        level.set(-6f, hasStatic = true)
        assertTrue(level.linear in 0.49f..0.51f)
        assertEquals(0f, level.boostDb, 0.01f)
        assertEquals(true, level.hasStaticLoudness)
    }
}
