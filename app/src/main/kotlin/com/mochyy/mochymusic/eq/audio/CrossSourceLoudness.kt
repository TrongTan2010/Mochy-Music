// CrossSourceLoudness.kt

package com.mochyy.mochymusic.eq.audio

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.tanh

/**
 * Pure-Kotlin loudness calibration & adaptive leveling math for Cross-Source Loudness Normalization
 * and transparent soft-knee peak limiting across SoundCloud, YouTube, Spotify, NCT Lossless,
 * Monochrome FLAC, and JioSaavn.
 */
object CrossSourceLoudness {
    const val DefaultTargetLufs = -14f
    const val MinTargetLufs = -18f
    const val MaxTargetLufs = -10f

    // Below -42 dBFS RMS is silence/intro/noise floor: never lift background hiss.
    private const val SilenceGateLinear = 0.007943282f // 10^(-42/20)

    // Music crest factor offset: an integrated -14 LUFS track typically averages around -15.5 dBFS short-term RMS.
    private const val LufsToRmsOffsetDb = 1.5f

    /**
     * Immediate per-source baseline loudness trim (in dB) applied from sample 0 before the slow
     * adaptive RMS follower settles, preventing loud SoundCloud remixes from blasting on track start
     * or wide-dynamic NCT Lossless tracks from starting too quiet.
     */
    fun providerBaselineDb(
        providerId: String?,
        mediaId: String?,
        hasReplayGain: Boolean,
        targetLufs: Float = DefaultTargetLufs,
    ): Float {
        val target = targetLufs.coerceIn(MinTargetLufs, MaxTargetLufs)
        val id = normalizeProvider(providerId, mediaId)
        // If a FLAC/local track carries explicit Vorbis ReplayGain tags, let ReplayGain handle static gain.
        if (hasReplayGain && id != "soundcloud") return 0f

        val nominalSourceLufs = when (id) {
            "soundcloud" -> -10.0f // Club / remix masters typically hit -7..-10 LUFS
            "spotify" -> -12.5f
            "jiosaavn" -> -12.5f
            "nct", "nhaccuatui" -> -15.5f // Lossless / Hi-Res masters often carry wider dynamic range
            "monochrome" -> -15.0f
            "youtube" -> -14.0f
            else -> -14.0f
        }
        return (target - nominalSourceLufs).coerceIn(-12f, 6f)
    }

    /**
     * Shifts YouTube's reported loudnessDb (which is referenced to -14 LUFS) to the chosen targetLufs.
     */
    fun computeYouTubeGainDb(
        youtubeLoudnessDb: Float,
        targetLufs: Float = DefaultTargetLufs,
    ): Float {
        if (!youtubeLoudnessDb.isFinite()) return 0f
        val targetShift = targetLufs.coerceIn(MinTargetLufs, MaxTargetLufs) - DefaultTargetLufs
        return (-youtubeLoudnessDb + targetShift).coerceIn(-15f, 6f)
    }

    /**
     * Computes the slow adaptive RMS linear multiplier for the current audio block.
     * Returns [Float.NaN] when the block is below the silence gate (-42 dBFS) so the caller holds
     * the existing gain steady without pumping quiet intros or pauses.
     */
    fun computeAdaptiveTargetGain(
        measuredRmsLinear: Float,
        targetLufs: Float = DefaultTargetLufs,
        hasStaticMetadata: Boolean = false,
    ): Float {
        if (!measuredRmsLinear.isFinite() || measuredRmsLinear < SilenceGateLinear) {
            return Float.NaN
        }
        val measuredDbfs = 20f * log10(measuredRmsLinear.coerceAtLeast(1e-6f))
        val targetRmsDbfs = (targetLufs.coerceIn(MinTargetLufs, MaxTargetLufs) - LufsToRmsOffsetDb)
            .coerceIn(-22f, -10f)
        val rawDeltaDb = targetRmsDbfs - measuredDbfs
        val clampedDb = if (hasStaticMetadata) {
            rawDeltaDb.coerceIn(-2.5f, 2.5f)
        } else {
            rawDeltaDb.coerceIn(-7.0f, 5.0f)
        }
        return 10f.pow(clampedDb / 20f)
    }

    /**
     * Transparent soft-knee saturator above [knee] approaching [ceiling] smoothly via tanh,
     * eliminating harsh digital hard-clipping on hot remixes or EQ boosts.
     */
    fun softLimitSample(
        sample: Float,
        knee: Float = 0.90f,
        ceiling: Float = 0.985f,
    ): Float {
        val a = abs(sample)
        if (a <= knee) return sample
        val headroom = (ceiling - knee).coerceAtLeast(0.01f)
        val shaped = knee + headroom * tanh((a - knee) / headroom)
        return if (sample < 0f) -shaped else shaped
    }

    private fun normalizeProvider(providerId: String?, mediaId: String?): String {
        val p = providerId?.trim()?.lowercase().orEmpty()
        if (p.isNotEmpty()) {
            return when {
                "soundcloud" in p -> "soundcloud"
                "spotify" in p -> "spotify"
                "nct" in p || "nhaccuatui" in p -> "nct"
                "monochrome" in p -> "monochrome"
                "jiosaavn" in p || "saavn" in p -> "jiosaavn"
                "youtube" in p -> "youtube"
                else -> p
            }
        }
        val m = mediaId?.trim()?.lowercase().orEmpty()
        return when {
            m.startsWith("svc:soundcloud:") -> "soundcloud"
            m.startsWith("svc:spotify:") -> "spotify"
            m.startsWith("svc:nct:") || m.startsWith("svc:nhaccuatui:") -> "nct"
            else -> "youtube"
        }
    }
}
