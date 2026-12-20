package com.mochyy.mochymusic.eq

import com.mochyy.mochymusic.eq.audio.StudioFxParams
import kotlinx.serialization.Serializable

/** BitChord Studio Audio FX Suite settings: bass exciter, vocal clarity, tube warmth, stereo widener, and ping-pong echo */
@Serializable
data class StudioFxSettings(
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

    fun normalized() = copy(
        bassBoostDb = bassBoostDb.coerceIn(0f, 12f),
        bassBoostFreqHz = bassBoostFreqHz.coerceIn(45f, 160f),
        bassPunch = bassPunch.coerceIn(0f, 1f),
        vocalFocus = vocalFocus.coerceIn(0f, 1f),
        vocalAir = vocalAir.coerceIn(0f, 1f),
        tubeDrive = tubeDrive.coerceIn(0f, 1f),
        tubeMix = tubeMix.coerceIn(0f, 1f),
        stereoWidth = stereoWidth.coerceIn(0f, 2f),
        echoDelayMs = echoDelayMs.coerceIn(60f, 600f),
        echoFeedback = echoFeedback.coerceIn(0f, 0.75f),
        echoMix = echoMix.coerceIn(0f, 0.7f),
    )

    fun toParams() = StudioFxParams(
        bassBoostEnabled = bassBoostEnabled,
        bassBoostDb = bassBoostDb.coerceIn(0f, 12f),
        bassBoostFreqHz = bassBoostFreqHz.coerceIn(45f, 160f),
        bassPunch = bassPunch.coerceIn(0f, 1f),
        vocalClarityEnabled = vocalClarityEnabled,
        vocalFocus = vocalFocus.coerceIn(0f, 1f),
        vocalAir = vocalAir.coerceIn(0f, 1f),
        tubeWarmthEnabled = tubeWarmthEnabled,
        tubeDrive = tubeDrive.coerceIn(0f, 1f),
        tubeMix = tubeMix.coerceIn(0f, 1f),
        stereoWidthEnabled = stereoWidthEnabled,
        stereoWidth = stereoWidth.coerceIn(0f, 2f),
        bassMonoLock = bassMonoLock,
        echoEnabled = echoEnabled,
        echoDelayMs = echoDelayMs.coerceIn(60f, 600f),
        echoFeedback = echoFeedback.coerceIn(0f, 0.75f),
        echoMix = echoMix.coerceIn(0f, 0.7f),
        echoPingPong = echoPingPong,
    )
}
