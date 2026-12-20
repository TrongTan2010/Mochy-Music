package com.mochyy.mochymusic.eq

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import com.mochyy.mochymusic.eq.audio.StudioFxAudioProcessor
import com.mochyy.mochymusic.eq.audio.StudioFxParams
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

@Suppress("DEPRECATION")
class StudioFxAudioProcessorTest {

    private val rate = 44_100

    private fun makeStereo(frames: Int, gen: (Int) -> Pair<Double, Double>): ShortArray =
        ShortArray(frames * 2).also { out ->
            for (i in 0 until frames) {
                val (l, r) = gen(i)
                out[i * 2] = (l.coerceIn(-1.0, 1.0) * 32767.0).toInt().toShort()
                out[i * 2 + 1] = (r.coerceIn(-1.0, 1.0) * 32767.0).toInt().toShort()
            }
        }

    private fun runProcessor(proc: StudioFxAudioProcessor, samples: ShortArray): ShortArray {
        val fmt = AudioProcessor.AudioFormat(rate, 2, C.ENCODING_PCM_16BIT)
        proc.configure(fmt)
        proc.flush()
        val input = ByteBuffer.allocateDirect(samples.size * 2).order(ByteOrder.nativeOrder())
        input.asShortBuffer().put(samples)
        input.position(0)
        input.limit(samples.size * 2)
        proc.queueInput(input)
        val outBuf = proc.getOutput().order(ByteOrder.nativeOrder())
        val out = ShortArray(outBuf.remaining() / 2)
        outBuf.asShortBuffer().get(out)
        return out
    }

    private fun rms(samples: ShortArray, channel: Int, fromFrame: Int = 500): Double {
        var sum = 0.0
        var count = 0
        var i = fromFrame * 2 + channel
        while (i < samples.size) {
            val v = samples[i] / 32768.0
            sum += v * v
            count++
            i += 2
        }
        return if (count > 0) sqrt(sum / count) else 0.0
    }

    @Test
    fun bypassesWhenAllEffectsDisabled() {
        val service = AudioFxService()
        val proc = StudioFxAudioProcessor(service)
        proc.configure(AudioProcessor.AudioFormat(rate, 2, C.ENCODING_PCM_16BIT))
        proc.flush()
        assertTrue(proc.canBypass())
    }

    @Test
    fun bassBoostRaisesLowFrequencyEnergy() {
        val service = AudioFxService()
        val dry = makeStereo(4096) { i ->
            val v = 0.25 * sin(2.0 * PI * 60.0 * i / rate)
            v to v
        }
        service.studioFx = StudioFxParams(bassBoostEnabled = true, bassBoostDb = 6.0f, bassBoostFreqHz = 90f, bassPunch = 0.4f)
        val proc = StudioFxAudioProcessor(service)
        assertFalse(run { proc.configure(AudioProcessor.AudioFormat(rate, 2, C.ENCODING_PCM_16BIT)); proc.flush(); proc.canBypass() })
        val wet = runProcessor(proc, dry)
        assertTrue("Expected bass boost to increase 60 Hz RMS", rms(wet, 0) > rms(dry, 0) * 1.25)
    }

    @Test
    fun tubeWarmthShapesSignalWithoutClippingOverflow() {
        val service = AudioFxService()
        val dry = makeStereo(4096) { i ->
            val v = 0.4 * sin(2.0 * PI * 440.0 * i / rate)
            v to v
        }
        service.studioFx = StudioFxParams(tubeWarmthEnabled = true, tubeDrive = 0.8f, tubeMix = 1.0f)
        val wet = runProcessor(StudioFxAudioProcessor(service), dry)
        val diff = dry.indices.sumOf { abs(wet[it] - dry[it]) } / dry.size.toDouble()
        assertTrue("Tube saturation should noticeably shape waveform (diff=$diff)", diff > 50.0)
    }

    @Test
    fun stereoWidenerWidensHighsAndLocksBassMono() {
        val service = AudioFxService()
        service.studioFx = StudioFxParams(stereoWidthEnabled = true, stereoWidth = 1.8f, bassMonoLock = true)
        val highStereo = makeStereo(4096) { i ->
            val l = 0.3 * sin(2.0 * PI * 2000.0 * i / rate)
            val r = 0.1 * sin(2.0 * PI * 2000.0 * i / rate)
            l to r
        }
        val wetHigh = runProcessor(StudioFxAudioProcessor(service), highStereo)
        var dryDiff = 0.0
        var wetDiff = 0.0
        for (i in 1000 until 4096) {
            dryDiff += abs(highStereo[i * 2] - highStereo[i * 2 + 1])
            wetDiff += abs(wetHigh[i * 2] - wetHigh[i * 2 + 1])
        }
        assertTrue("Stereo widener should widen 2 kHz side difference", wetDiff > dryDiff * 1.3)

        val lowDiff = makeStereo(8192) { i ->
            val s = 0.3 * sin(2.0 * PI * 60.0 * i / rate)
            s to 0.0
        }
        val lockedService = AudioFxService().apply {
            studioFx = StudioFxParams(stereoWidthEnabled = true, stereoWidth = 1.8f, bassMonoLock = true)
        }
        val unlockedService = AudioFxService().apply {
            studioFx = StudioFxParams(stereoWidthEnabled = true, stereoWidth = 1.8f, bassMonoLock = false)
        }
        val wetLocked = runProcessor(StudioFxAudioProcessor(lockedService), lowDiff)
        val wetUnlocked = runProcessor(StudioFxAudioProcessor(unlockedService), lowDiff)
        val lockedImbalance = abs(rms(wetLocked, 0, fromFrame = 4000) - rms(wetLocked, 1, fromFrame = 4000))
        val unlockedImbalance = abs(rms(wetUnlocked, 0, fromFrame = 4000) - rms(wetUnlocked, 1, fromFrame = 4000))
        assertTrue(
            "Bass Mono Lock should reduce 60 Hz L/R imbalance (locked=$lockedImbalance, unlocked=$unlockedImbalance)",
            lockedImbalance < unlockedImbalance * 0.65,
        )
    }

    @Test
    fun echoDelayProducesDelayedTail() {
        val service = AudioFxService()
        service.studioFx = StudioFxParams(echoEnabled = true, echoDelayMs = 100f, echoFeedback = 0.45f, echoMix = 0.5f, echoPingPong = true)
        val impulseLen = rate / 2
        val input = ShortArray(impulseLen * 2)
        for (i in 0 until 200) {
            val s = (sin(2.0 * PI * 800.0 * i / rate) * 20000.0).toInt().toShort()
            input[i * 2] = s
            input[i * 2 + 1] = s
        }
        val out = runProcessor(StudioFxAudioProcessor(service), input)
        val delayFrame = (0.1f * rate).toInt()
        val tailEnergy = (delayFrame until delayFrame + 500).sumOf { abs(out[it * 2].toInt()) + abs(out[it * 2 + 1].toInt()) }
        assertTrue("Expected audible echo tail at 100ms, got $tailEnergy", tailEnergy > 50_000)
    }
}
