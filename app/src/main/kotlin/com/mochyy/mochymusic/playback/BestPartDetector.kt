package com.mochyy.mochymusic.playback

import android.content.Context
import android.util.LruCache
import com.mochyy.mochymusic.backend.CatalogBackend
import com.mochyy.mochymusic.db.entities.LyricsEntity
import com.mochyy.mochymusic.lyrics.LyricsEntry
import com.mochyy.mochymusic.lyrics.LyricsUtils
import com.mochyy.mochymusic.module.catalog.ReplayMarker
import com.mochyy.mochymusic.utils.DataSaver
import com.mochyy.mochymusic.utils.OfflineMode
import com.mochyy.mochymusic.utils.youtubeIdOrNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt

/** detected highlight / chorus jump target for a song */
data class BestPartResult(
    val startMs: Long,
    val source: Source,
) {
    enum class Source { HEATMAP, LYRICS }
}

/**
 * Pure Best-Part (chorus / most-replayed highlight) detector ported from BitChord's `BestPart.kt`.
 * Uses YouTube's "Most replayed" heatmap rise-over-local-trend first, then falls back to repeated
 * chorus blocks in synced lyrics.
 */
object BestPartDetector {

    private const val SKIP_HEAD_MS = 5_000L
    private const val SKIP_TAIL_MS = 30_000L
    private const val MIN_SONG_MS = 60_000L
    private const val MIN_MARKERS = 10
    private const val MIN_RISE = 0.08f
    private const val MIN_LIFT = 0.03f
    private const val SMOOTH_HALF_MS = 4_500.0
    private const val TREND_HALF_MS = 45_000.0
    private const val TREND_FLOOR = 0.05f

    private const val LYRICS_MIN_START_MS = 15_000L
    private const val LYRICS_MIN_TAIL_MS = 25_000L
    private const val MIN_LYRIC_LINES = 8

    private val NON_WORD_REGEX = Regex("""[^\p{L}\p{N}\s]+""")
    private val MULTI_SPACE_REGEX = Regex("""\s+""")

    private val cache = LruCache<String, BestPartResult>(64)

    fun detectFromHeatmap(markers: List<ReplayMarker>, durationMs: Long = 0L): Long? {
        if (markers.size < MIN_MARKERS) return null
        val sorted = markers.sortedBy { it.startMs }
        val seg = sorted.map { it.durationMs }.filter { it > 0L }.sorted()
            .takeIf { it.isNotEmpty() }
            ?.let { it[it.size / 2] }
            ?: return null
        val totalMs = durationMs.takeIf { it > 0L } ?: (sorted.last().startMs + seg)
        if (totalMs < MIN_SONG_MS) return null

        val n = sorted.size
        val heat = FloatArray(n) { sorted[it].heat.coerceIn(0f, 1f) }
        val half = (SMOOTH_HALF_MS / seg).roundToInt().coerceAtLeast(1)
        val smooth = FloatArray(n) { i ->
            var sum = 0f
            var count = 0
            for (j in (i - half).coerceAtLeast(0)..(i + half).coerceAtMost(n - 1)) {
                sum += heat[j]
                count++
            }
            sum / count
        }
        val wide = (TREND_HALF_MS / seg).roundToInt().coerceAtLeast(3)
        val trend = FloatArray(n) { i ->
            val from = (i - wide).coerceAtLeast(1)
            val to = (i + wide).coerceAtMost(n - 1)
            if (from > to) smooth[i]
            else {
                val window = (from..to).map { smooth[it] }.sorted()
                window[window.size / 2]
            }
        }

        fun rise(i: Int) = smooth[i] / trend[i].coerceAtLeast(TREND_FLOOR) - 1f

        val head = maxOf(SKIP_HEAD_MS, 2 * seg)
        val candidates = (0 until n).filter { i ->
            val start = sorted[i].startMs
            start >= head && start <= totalMs - SKIP_TAIL_MS
        }
        if (candidates.isEmpty()) return null
        val peak = candidates.maxBy { rise(it) }
        if (rise(peak) < MIN_RISE || smooth[peak] - trend[peak] < MIN_LIFT) return null

        val floor = rise(peak) * 0.5f
        var start = peak
        while (start - 1 in candidates && rise(start - 1) >= floor) start--
        var jump = start
        for (i in start..peak) {
            if (heat[i] / trend[i].coerceAtLeast(TREND_FLOOR) - 1f >= floor) {
                jump = i
                break
            }
        }
        return sorted[jump].startMs
    }

    fun detectFromLyrics(lines: List<LyricsEntry>, durationMs: Long): Long? {
        if (durationMs in 1 until MIN_SONG_MS) return null
        val sung = lines.filter { !it.isBackground && it.time > 0L && it.text.isNotBlank() }
        if (sung.size < MIN_LYRIC_LINES) return null
        val normalized = sung.map { normalize(it.text) }
        val maxTime = if (durationMs > 0L) durationMs - LYRICS_MIN_TAIL_MS else Long.MAX_VALUE

        for (blockLen in listOf(4, 3, 2)) {
            if (normalized.size < blockLen * 2) continue
            val occurrences = LinkedHashMap<String, MutableList<Int>>()
            for (i in 0..normalized.size - blockLen) {
                val slice = normalized.subList(i, i + blockLen)
                if (slice.any { it.length < 3 }) continue
                val key = slice.joinToString("\n")
                occurrences.getOrPut(key) { mutableListOf() }.add(i)
            }
            val best = occurrences.entries
                .filter { (_, indices) ->
                    indices.size >= 2 && indices.last() - indices.first() >= blockLen
                }
                .maxWithOrNull(compareBy<Map.Entry<String, MutableList<Int>>> { it.value.size }.thenByDescending { it.key.length })
                ?: continue
            val firstTime = best.value.map { sung[it].time }.firstOrNull { it in LYRICS_MIN_START_MS..maxTime }
                ?: sung[best.value.first()].time.takeIf { it in SKIP_HEAD_MS..maxTime }
            if (firstTime != null) return firstTime
        }
        return null
    }

    suspend fun resolve(
        context: Context,
        songId: String,
        durationMs: Long,
        rawLyrics: String?,
    ): BestPartResult? {
        val cacheKey = "$songId|$durationMs|${rawLyrics?.hashCode() ?: 0}"
        cache.get(cacheKey)?.let { return it }

        val videoId = youtubeIdOrNull(songId)
        val heatmapMs = if (videoId != null && !OfflineMode.isOn && !DataSaver.isActive(context)) {
            withContext(Dispatchers.IO) {
                CatalogBackend.mostReplayed(videoId).getOrNull()
            }?.let { markers ->
                withContext(Dispatchers.Default) { detectFromHeatmap(markers, durationMs) }
            }
        } else null

        val result = if (heatmapMs != null) {
            BestPartResult(heatmapMs, BestPartResult.Source.HEATMAP)
        } else {
            val clean = rawLyrics?.takeIf { it.isNotBlank() && it != LyricsEntity.LYRICS_NOT_FOUND }
            val lyricsMs = clean?.let { raw ->
                withContext(Dispatchers.Default) {
                    val parsed = LyricsUtils.parseLyrics(raw)
                    if (parsed.isEmpty() || LyricsUtils.isUnsynced(parsed)) null
                    else detectFromLyrics(parsed, durationMs)
                }
            }
            lyricsMs?.let { BestPartResult(it, BestPartResult.Source.LYRICS) }
        }

        if (result != null) cache.put(cacheKey, result)
        return result
    }

    private fun normalize(text: String): String =
        text.lowercase(Locale.ROOT)
            .replace(NON_WORD_REGEX, " ")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
}
