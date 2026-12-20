package com.mochyy.mochymusic.eq.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import com.mochyy.mochymusic.eq.AudioFxService
import com.mochyy.mochymusic.eq.data.FilterType
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.tanh

/** runtime snapshot of BitChord's 5-stage Studio Audio FX suite read on the audio thread */
data class StudioFxParams(
    val bassBoostEnabled: Boolean = false,
    val bassBoostDb: Float = 4.5f,
    val bassBoostFreqHz: Float = 85f,
    val bassPunch: Float = 0.25f,

    val vocalClarityEnabled: Boolean = false,
    val vocalFocus: Float = 0.5f,
    val vocalAir: Float = 0.35f,

    val tubeWarmthEnabled: Boolean = false,
    val tubeDrive: Float = 0.4f,
    val tubeMix: Float = 0.65f,

    val stereoWidthEnabled: Boolean = false,
    val stereoWidth: Float = 1.35f,
    val bassMonoLock: Boolean = true,

    val echoEnabled: Boolean = false,
    val echoDelayMs: Float = 260f,
    val echoFeedback: Float = 0.32f,
    val echoMix: Float = 0.25f,
    val echoPingPong: Boolean = true,
) {
    fun hasAnyEnabled(): Boolean =
        bassBoostEnabled ||
            vocalClarityEnabled ||
            tubeWarmthEnabled ||
            stereoWidthEnabled ||
            echoEnabled
}

/**
 * 5-stage PCM16 Studio Audio FX processor ported from BitChord:
 * Bass Boost + Sub-Bass Exciter -> Vocal Clarity & Air -> Tube Warmth -> Stereo Widener (Bass Mono Lock) -> Stereo/Ping-Pong Echo.
 *
 * Self-bypasses cleanly via [canBypass] when all stages are off so AudioPass/bit-perfect paths stay untouched.
 */
@UnstableApi
@Suppress("DEPRECATION")
class StudioFxAudioProcessor(private val service: AudioFxService) : AudioProcessor {

    private var pendingFormat = AudioProcessor.AudioFormat.NOT_SET
    private var sampleRate = 0
    private var channels = 0

    private var buffer: ByteBuffer = EMPTY_BUFFER
    private var outputBuffer: ByteBuffer = EMPTY_BUFFER
    private var pcm = ShortArray(0)
    private var inputEnded = false

    // cached RBJ biquad parameters
    private var lastBassDb = Float.NaN
    private var lastBassFreq = Float.NaN
    private var lastVocalFocus = Float.NaN
    private var lastVocalAir = Float.NaN

    private val bassShelf = StereoBiquad()
    private val vocalBell = StereoBiquad()
    private val vocalAirShelf = StereoBiquad()

    // sub-bass exciter 1-pole LP state
    private var subLpL = 0f
    private var subLpR = 0f

    // tube warmth 10 Hz DC blocker state
    private var dcPrevInL = 0f
    private var dcPrevOutL = 0f
    private var dcPrevInR = 0f
    private var dcPrevOutR = 0f

    // bass mono lock 120 Hz crossover state
    private var bassLockL = 0f
    private var bassLockR = 0f

    // echo / ping-pong delay line
    private var echoBufL = FloatArray(1)
    private var echoBufR = FloatArray(1)
    private var echoIdx = 0
    private var echoDampL = 0f
    private var echoDampR = 0f

    private var statesClean = true

    override fun configure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT || inputAudioFormat.channelCount !in 1..2) {
            pendingFormat = AudioProcessor.AudioFormat.NOT_SET
            return AudioProcessor.AudioFormat.NOT_SET
        }
        pendingFormat = inputAudioFormat
        return inputAudioFormat
    }

    override fun isActive(): Boolean = pendingFormat != AudioProcessor.AudioFormat.NOT_SET

    fun canBypass(): Boolean {
        if (channels == 0 || service.studioFx.hasAnyEnabled()) return false
        if (!statesClean) clearStates()
        return true
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val bytes = inputBuffer.remaining()
        if (bytes == 0) return
        if (channels == 0) {
            inputBuffer.position(inputBuffer.limit())
            return
        }
        val params = service.studioFx
        val out = replaceOutputBuffer(bytes)
        if (!params.hasAnyEnabled()) {
            if (!statesClean) clearStates()
            out.put(inputBuffer)
            out.flip()
            return
        }
        statesClean = false

        val frames = bytes / (2 * channels)
        val count = frames * channels
        if (pcm.size < count) pcm = ShortArray(count)
        inputBuffer.order(ByteOrder.nativeOrder())
        inputBuffer.asShortBuffer().get(pcm, 0, count)
        inputBuffer.position(inputBuffer.position() + count * 2)

        val sr = sampleRate
        val stereo = channels == 2

        if (params.bassBoostEnabled && (params.bassBoostDb != lastBassDb || params.bassBoostFreqHz != lastBassFreq)) {
            lastBassDb = params.bassBoostDb
            lastBassFreq = params.bassBoostFreqHz
            bassShelf.configure(FilterType.LSC, params.bassBoostFreqHz.toDouble(), params.bassBoostDb.toDouble(), 0.707, sr)
        }
        if (params.vocalClarityEnabled && (params.vocalFocus != lastVocalFocus || params.vocalAir != lastVocalAir)) {
            lastVocalFocus = params.vocalFocus
            lastVocalAir = params.vocalAir
            vocalBell.configure(FilterType.PK, 2800.0, (params.vocalFocus * 5.0f).toDouble(), 1.1, sr)
            vocalAirShelf.configure(FilterType.HSC, 10_000.0, (params.vocalAir * 5.0f).toDouble(), 0.707, sr)
        }

        val bassOn = params.bassBoostEnabled && (params.bassBoostDb > 0.05f || params.bassPunch > 0.01f)
        val subLpCoeff = if (bassOn && params.bassPunch > 0.01f) {
            exp(-2.0 * PI * params.bassBoostFreqHz / sr).toFloat()
        } else 0f
        val subPunchDrive = 1f + params.bassPunch * 3.2f
        val subPunchBlend = params.bassPunch * 0.14f

        val vocalOn = params.vocalClarityEnabled && (params.vocalFocus > 0.01f || params.vocalAir > 0.01f)
        val vocalMidGain = 1f + params.vocalFocus * 0.14f
        val vocalSideGain = 1f - params.vocalFocus * 0.10f

        val tubeOn = params.tubeWarmthEnabled && params.tubeDrive > 0.01f && params.tubeMix > 0.01f
        val tubeK = 1.0 + params.tubeDrive * 4.0
        val tubeBias = params.tubeDrive * 0.22
        val tubeTanhBias = tanh(tubeBias)
        val tubeNorm = 1.0 / (tubeK * (1.0 - tubeTanhBias * tubeTanhBias))
        val dcR = exp(-2.0 * PI * 10.0 / sr).toFloat()

        val widenerOn = stereo && params.stereoWidthEnabled && abs(params.stereoWidth - 1f) > 0.005f
        val bassLockCoeff = if (widenerOn && params.bassMonoLock) exp(-2.0 * PI * 120.0 / sr).toFloat() else 0f

        val echoOn = params.echoEnabled && params.echoMix > 0.005f
        val echoDelayFrames = if (echoOn && echoBufL.size > 1) {
            (params.echoDelayMs * 0.001f * sr).roundToInt().coerceIn(1, echoBufL.size - 1)
        } else 1
        val echoDampCoeff = if (echoOn) exp(-2.0 * PI * 4500.0 / sr).toFloat() else 0f

        val scale = 1f / 32768f
        var idx = 0
        for (f in 0 until frames) {
            var l = pcm[idx] * scale
            var r = if (stereo) pcm[idx + 1] * scale else l

            if (bassOn) {
                if (params.bassBoostDb > 0.05f) {
                    l = bassShelf.processL(l)
                    if (stereo) r = bassShelf.processR(r)
                }
                if (params.bassPunch > 0.01f) {
                    subLpL = (1f - subLpCoeff) * l + subLpCoeff * subLpL + ANTI_DENORMAL
                    val excL = tanh((subLpL * subPunchDrive).toDouble()).toFloat() - subLpL
                    l += excL * subPunchBlend
                    if (stereo) {
                        subLpR = (1f - subLpCoeff) * r + subLpCoeff * subLpR + ANTI_DENORMAL
                        val excR = tanh((subLpR * subPunchDrive).toDouble()).toFloat() - subLpR
                        r += excR * subPunchBlend
                    }
                }
            }

            if (vocalOn) {
                if (params.vocalFocus > 0.01f) {
                    l = vocalBell.processL(l)
                    if (stereo) r = vocalBell.processR(r)
                }
                if (params.vocalAir > 0.01f) {
                    l = vocalAirShelf.processL(l)
                    if (stereo) r = vocalAirShelf.processR(r)
                }
                if (stereo && params.vocalFocus > 0.01f) {
                    val mid = (l + r) * 0.5f
                    val side = (l - r) * 0.5f
                    l = mid * vocalMidGain + side * vocalSideGain
                    r = mid * vocalMidGain - side * vocalSideGain
                }
            }

            if (tubeOn) {
                val satL = ((tanh(l.toDouble() * tubeK + tubeBias) - tubeTanhBias) * tubeNorm).toFloat()
                val dcL = satL - dcPrevInL + dcR * dcPrevOutL + ANTI_DENORMAL
                dcPrevInL = satL
                dcPrevOutL = dcL
                l += (dcL - l) * params.tubeMix
                if (stereo) {
                    val satR = ((tanh(r.toDouble() * tubeK + tubeBias) - tubeTanhBias) * tubeNorm).toFloat()
                    val dcRVal = satR - dcPrevInR + dcR * dcPrevOutR + ANTI_DENORMAL
                    dcPrevInR = satR
                    dcPrevOutR = dcRVal
                    r += (dcRVal - r) * params.tubeMix
                }
            }

            if (widenerOn) {
                if (params.bassMonoLock) {
                    bassLockL = (1f - bassLockCoeff) * l + bassLockCoeff * bassLockL + ANTI_DENORMAL
                    bassLockR = (1f - bassLockCoeff) * r + bassLockCoeff * bassLockR + ANTI_DENORMAL
                    val lowM = (bassLockL + bassLockR) * 0.5f
                    val hiL = l - bassLockL
                    val hiR = r - bassLockR
                    val mid = (hiL + hiR) * 0.5f
                    val side = (hiL - hiR) * 0.5f * params.stereoWidth
                    l = lowM + mid + side
                    r = lowM + mid - side
                } else {
                    val mid = (l + r) * 0.5f
                    val side = (l - r) * 0.5f * params.stereoWidth
                    l = mid + side
                    r = mid - side
                }
            }

            if (echoOn && echoBufL.size > 1) {
                var readIdx = echoIdx - echoDelayFrames
                if (readIdx < 0) readIdx += echoBufL.size
                val delayedL = echoBufL[readIdx]
                val delayedR = if (stereo) echoBufR[readIdx] else delayedL
                echoDampL = (1f - echoDampCoeff) * delayedL + echoDampCoeff * echoDampL + ANTI_DENORMAL
                echoDampR = (1f - echoDampCoeff) * delayedR + echoDampCoeff * echoDampR + ANTI_DENORMAL
                if (stereo && params.echoPingPong) {
                    val monoSend = (l + r) * 0.5f
                    echoBufL[echoIdx] = monoSend + echoDampR * params.echoFeedback
                    echoBufR[echoIdx] = echoDampL * params.echoFeedback
                } else {
                    echoBufL[echoIdx] = l + echoDampL * params.echoFeedback
                    if (stereo) echoBufR[echoIdx] = r + echoDampR * params.echoFeedback
                }
                echoIdx = if (echoIdx + 1 == echoBufL.size) 0 else echoIdx + 1
                l += delayedL * params.echoMix
                if (stereo) r += delayedR * params.echoMix
            }

            pcm[idx] = toPcm(l)
            if (stereo) {
                pcm[idx + 1] = toPcm(r)
                idx += 2
            } else {
                idx++
            }
        }

        out.asShortBuffer().put(pcm, 0, count)
        out.position(count * 2)
        out.flip()
    }

    override fun queueEndOfStream() {
        inputEnded = true
    }

    override fun getOutput(): ByteBuffer {
        val out = outputBuffer
        outputBuffer = EMPTY_BUFFER
        return out
    }

    override fun isEnded(): Boolean = inputEnded && outputBuffer === EMPTY_BUFFER

    @Deprecated("Deprecated in Java")
    override fun flush() {
        outputBuffer = EMPTY_BUFFER
        inputEnded = false
        sampleRate = pendingFormat.sampleRate
        channels = pendingFormat.channelCount
        if (sampleRate > 0 && channels in 1..2) {
            val needed = (sampleRate * (MAX_ECHO_DELAY_MS / 1000f)).roundToInt().coerceAtLeast(16)
            if (echoBufL.size != needed) {
                echoBufL = FloatArray(needed)
                echoBufR = FloatArray(needed)
            }
        }
        invalidateFilterCache()
        clearStates()
    }

    override fun reset() {
        outputBuffer = EMPTY_BUFFER
        inputEnded = false
        pendingFormat = AudioProcessor.AudioFormat.NOT_SET
        sampleRate = 0
        channels = 0
        buffer = EMPTY_BUFFER
        pcm = ShortArray(0)
        echoBufL = FloatArray(1)
        echoBufR = FloatArray(1)
        invalidateFilterCache()
        clearStates()
    }

    private fun replaceOutputBuffer(count: Int): ByteBuffer {
        if (buffer.capacity() < count) {
            buffer = ByteBuffer.allocateDirect(count).order(ByteOrder.nativeOrder())
        } else {
            buffer.clear()
        }
        outputBuffer = buffer
        return buffer
    }

    private fun invalidateFilterCache() {
        lastBassDb = Float.NaN
        lastBassFreq = Float.NaN
        lastVocalFocus = Float.NaN
        lastVocalAir = Float.NaN
    }

    private fun clearStates() {
        bassShelf.reset()
        vocalBell.reset()
        vocalAirShelf.reset()
        subLpL = 0f
        subLpR = 0f
        dcPrevInL = 0f
        dcPrevOutL = 0f
        dcPrevInR = 0f
        dcPrevOutR = 0f
        bassLockL = 0f
        bassLockR = 0f
        echoBufL.fill(0f)
        echoBufR.fill(0f)
        echoIdx = 0
        echoDampL = 0f
        echoDampR = 0f
        statesClean = true
    }

    private fun toPcm(sample: Float): Short {
        val safe = if (sample.isFinite()) sample else 0f
        val limited = if (abs(safe) > 0.98f) tanh(safe.toDouble()).toFloat() else safe
        return (limited.coerceIn(-1f, 1f) * 32767f).roundToInt().toShort()
    }

    private class StereoBiquad {
        private val coeffs = DoubleArray(Biquad.Stride)
        private var x1L = 0.0
        private var x2L = 0.0
        private var y1L = 0.0
        private var y2L = 0.0
        private var x1R = 0.0
        private var x2R = 0.0
        private var y1R = 0.0
        private var y2R = 0.0

        fun configure(type: FilterType, frequency: Double, gainDb: Double, q: Double, sampleRate: Int) {
            Biquad.coefficients(type, frequency, gainDb, q, sampleRate, coeffs, 0)
        }

        fun processL(input: Float): Float {
            val x = input.toDouble()
            val y = coeffs[0] * x + coeffs[1] * x1L + coeffs[2] * x2L - coeffs[3] * y1L - coeffs[4] * y2L
            x2L = x1L
            x1L = x
            y2L = y1L
            y1L = if (abs(y) < 1e-18) 0.0 else y
            return y.toFloat()
        }

        fun processR(input: Float): Float {
            val x = input.toDouble()
            val y = coeffs[0] * x + coeffs[1] * x1R + coeffs[2] * x2R - coeffs[3] * y1R - coeffs[4] * y2R
            x2R = x1R
            x1R = x
            y2R = y1R
            y1R = if (abs(y) < 1e-18) 0.0 else y
            return y.toFloat()
        }

        fun reset() {
            x1L = 0.0; x2L = 0.0; y1L = 0.0; y2L = 0.0
            x1R = 0.0; x2R = 0.0; y1R = 0.0; y2R = 0.0
        }
    }

    private companion object {
        val EMPTY_BUFFER: ByteBuffer = ByteBuffer.allocateDirect(0).order(ByteOrder.nativeOrder())
        const val MAX_ECHO_DELAY_MS = 650f
        const val ANTI_DENORMAL = 1e-18f
    }
}
