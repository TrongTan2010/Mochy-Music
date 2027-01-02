package com.mochyy.mochymusic.eq.audio

import kotlin.math.abs

/** one player's "even out songs" level for its own song, so a mix's two songs never share one */
class TrackLevel {
    /** how far the sink turns a loud song down (1 or less) */
    @Volatile var linear: Float = 1f
        private set

    /** how much LoudnessAudioProcessor lifts a quiet song (0 to 6 db, soft-limited) */
    @Volatile var boostDb: Float = 0f
        private set

    /** true when YouTube loudnessDb or file ReplayGain already supplied a static gain for this track */
    @Volatile var hasStaticLoudness: Boolean = false
        private set

    /** a quality swap's trim, so the better copy plays on at the level the old one was heard at; 1 again on the next song */
    @Volatile var match: Float = 1f

    fun set(gainDb: Float, hasStatic: Boolean = false) {
        hasStaticLoudness = hasStatic
        if (!gainDb.isFinite() || abs(gainDb) < 0.05f) {
            linear = 1f
            boostDb = 0f
        } else if (gainDb < 0f) {
            linear = Math.pow(10.0, gainDb.coerceAtLeast(-15f) / 20.0).toFloat().coerceIn(0.03f, 1f)
            boostDb = 0f
        } else {
            linear = 1f
            boostDb = gainDb.coerceIn(0f, 6f)
        }
    }
}
