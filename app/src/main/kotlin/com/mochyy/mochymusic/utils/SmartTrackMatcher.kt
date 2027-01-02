// SmartTrackMatcher.kt

package com.mochyy.mochymusic.utils

import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Pure-Kotlin title/artist cleaner, remix/tempo detector, candidate scorer, and synced-lyrics
 * timestamp rescaler shared by Smart Fallback (cross-provider & YouTube re-upload rescue)
 * and Smart Lyrics Matcher (SoundCloud / YouTube / Remix / Sped-Up / Slowed tracks).
 */
object SmartTrackMatcher {
    enum class TempoVariant {
        NORMAL,
        SPED_UP,
        SLOWED,
    }

    data class CleanedTrackQuery(
        val title: String,
        val artists: List<String>,
        val variant: TempoVariant,
        val explicitSpeedFactor: Float?,
        val isRemixOrEdit: Boolean,
        val changed: Boolean,
        /** Swapped candidate when a noisy `A - B` title could be either `Title - Artist` or `Artist - Title`. */
        val alternateTitle: String? = null,
        val alternateArtist: String? = null,
    )

    private val PLACEHOLDER_ARTISTS = setOf(
        "unknown",
        "unknown artist",
        "<unknown>",
        "various",
        "various artists",
        "spotify",
        "soundcloud",
        "youtube",
        "youtube music",
        "nct",
        "nhaccuatui",
        "music",
        "audio",
        "remix",
        "lyrics",
        "official",
        "tiktok",
        "douyin",
    )

    private val SPED_UP_REGEX = Regex(
        """\b(?:sped[\s_-]*up|speed[\s_-]*up|nightcore|fast[\s_-]*ver(?:sion)?|chipmunk)\b""",
        RegexOption.IGNORE_CASE,
    )

    private val SLOWED_REGEX = Regex(
        """\b(?:slowed(?:\s*(?:\+|&|and)?\s*reverb)?|slow[\s_-]*reverb|daycore|chopped\s*(?:&|and)\s*screwed)\b""",
        RegexOption.IGNORE_CASE,
    )

    // Matches explicit tempo multipliers like "1.2x", "1.25x", "0.85x" without matching "4k", "8d", or "MCK x OBITO"
    private val EXPLICIT_SPEED_REGEX = Regex(
        """(?<![a-z0-9])(0\.[6-9]\d?|1\.[0-5]\d?)\s*x\b""",
        RegexOption.IGNORE_CASE,
    )

    private val REMIX_OR_EDIT_REGEX = Regex(
        """\b(?:remix|rmx|mix|mashup|bootleg|vinahouse|nonstop|lofi|lo[\s-]*fi|acoustic|cover|live|bass[\s_-]*boost(?:ed)?|8d|sped[\s_-]*up|speed[\s_-]*up|slowed|reverb|nightcore|daycore|extended|1\s*hour|tiktok|hot\s*trend|trend|prod\.?|edit|ver(?:sion)?)\b""",
        RegexOption.IGNORE_CASE,
    )

    private val LEADING_TAG_REGEX = Regex(
        """^\s*(?:\[[^\]]{1,48}\]|【[^】]{1,48}】)\s*""",
    )

    private val LEADING_MODE_PREFIX_REGEX = Regex(
        """^\s*(?:nightcore|sped[\s_-]*up|speed[\s_-]*up|slowed(?:\s*\+\s*reverb)?|lofi|lo-fi|remix)\s*[-–—:|]\s*""",
        RegexOption.IGNORE_CASE,
    )

    private val FEAT_BRACKET_REGEX = Regex(
        """\s*[\[(]\s*(?:feat\.?|ft\.?|featuring|with)\s+([^)\]]{1,60})[\])]""",
        RegexOption.IGNORE_CASE,
    )

    private val NOISE_BRACKET_REGEX = Regex(
        """\s*(?:\([^)]{1,80}\)|\[[^\]]{1,80}\]|【[^】]{1,80}】)""",
    )

    private val NOISE_INTERIOR_REGEX = Regex(
        """\b(?:official|music\s*video|m/?v|audio|lyric(?:s)?|vietsub|engsub|pinyin|karaoke|visualizer|hd|hq|4k|8k|60fps|explicit|clean|deluxe|remaster(?:ed)?|version|ver\.?|full|edit|remix|rmx|mix|mashup|bootleg|vinahouse|nonstop|lofi|lo[\s-]*fi|chill|acoustic|cover|live|sped[\s_-]*up|speed[\s_-]*up|slowed|reverb|nightcore|daycore|bass[\s_-]*boost(?:ed)?|8d|tiktok|hot\s*trend|trend|prod\.?|beat(?:s)?|free|1\s*hour|extended|radio\s*edit|original|teaser|trailer|ost|nhạc\s*hot|hot\s*tiktok)\b|(?<![a-z0-9])(?:0\.[6-9]\d?|1\.[0-5]\d?)\s*x\b|\b20[12]\d\b""",
        RegexOption.IGNORE_CASE,
    )

    private val TRAILING_NOISE_SEGMENT_REGEX = Regex(
        """(?:\s*[-–—/|•]\s*|\s+)(?:official(?:\s+(?:music\s+)?(?:video|audio|mv|lyric(?:s)?(?:\s+video)?))?|music\s+video|lyric(?:s)?(?:\s+video)?|vietsub|engsub|sped[\s_-]*up|speed[\s_-]*up|slowed(?:\s*(?:\+|&|and)?\s*reverb)?|reverb|nightcore|daycore|bass[\s_-]*boost(?:ed)?|lofi(?:\s+ver(?:sion)?)?|lo[\s-]*fi|vinahouse|nonstop|hot\s+tiktok|tiktok(?:\s+20[12]\d)?|remix(?:\s+full|\s+20[12]\d)?|rmx|full(?:\s+hd|\s+audio|\s+mv)?|4k|hd|hq)\s*$""",
        RegexOption.IGNORE_CASE,
    )

    private val TRAILING_YEAR_REGEX = Regex("""\s+(?:20[12]\d)\s*$""")

    private val UPLOADER_NOISE_ARTIST_REGEX = Regex(
        """(?:^\s*prod\.?\s+)|(?:\b(?:remix|rmx|media|records?|entertainment|channel|tv|audio|lyrics?|lofi|lo[\s-]*fi|nightcore|daycore|tiktok|douyin|beats?|vibes?|productions?|studio|sound|vinahouse|nonstop|mix|mashup|editz?|edits|music\s*video|speed\s*up|sped\s*up|slowed)\b)""",
        RegexOption.IGNORE_CASE,
    )

    private val ARTIST_SUFFIX_CLEAN_REGEX = Regex(
        """\s*(?:-\s*topic|official(?:\s+channel|\s+music)?|vevo)\s*$""",
        RegexOption.IGNORE_CASE,
    )

    private val REMIX_CREDIT_REGEX = Regex(
        """\b(?:remix|rmx|bootleg|vinahouse|nonstop|mashup|lofi|lo[\s-]*fi|cover|prod\.?|dj|sped[\s_-]*up|speed[\s_-]*up|slowed|nightcore|daycore)\b""",
        RegexOption.IGNORE_CASE,
    )

    private val DASH_SPLIT_REGEX = Regex("""\s+[-–—]\s+""")
    private val ARTIST_SPLIT_REGEX = Regex("""\s*(?:,|&|\+|/|\bfeat\.?\b|\bft\.?\b|\bx\b|\bvà\b|\band\b)\s*""", RegexOption.IGNORE_CASE)
    private val MULTI_SPACE_REGEX = Regex("""\s+""")

    private val UNWANTED_CANDIDATE_REGEX = Regex(
        """\b(?:karaoke|instrumental|beat\s*only|1\s*hour|10\s*hours?|loop(?:ed)?|reaction|tutorial|piano\s*cover|guitar\s*cover|drum\s*cover|backing\s*track|acapella)\b""",
        RegexOption.IGNORE_CASE,
    )

    private val LRC_LINE_TAG_REGEX = Regex("""\[(\d{1,2}):(\d{2})\.(\d{2,3})\]""")
    private val RICH_WORD_TAG_REGEX = Regex("""<(\d{1,2}):(\d{2})\.(\d{2,3})>""")
    private val PIPE_WORD_LINE_REGEX = Regex("""^<[^<>|:]+:\d+(?:\.\d+)?:\d+(?:\.\d+)?(?:\|[^<>|:]+:\d+(?:\.\d+)?:\d+(?:\.\d+)?)*>$""")

    /**
     * Cleans cluttered YouTube / SoundCloud / Remix metadata into a studio-friendly query while
     * preserving speed variant metadata for lyrics timestamp rescaling and candidate scoring.
     */
    fun cleanTrackQuery(rawTitle: String, rawArtists: List<String>): CleanedTrackQuery {
        val originalTitle = rawTitle.trim()
        val originalArtists = rawArtists.map { it.trim() }.filter { it.isNotEmpty() }
        if (originalTitle.isBlank()) {
            return CleanedTrackQuery(
                title = originalTitle,
                artists = originalArtists,
                variant = TempoVariant.NORMAL,
                explicitSpeedFactor = null,
                isRemixOrEdit = false,
                changed = false,
            )
        }

        val combinedForDetection = buildString {
            append(originalTitle)
            if (originalArtists.isNotEmpty()) {
                append(' ')
                append(originalArtists.joinToString(" "))
            }
        }
        val (variant, explicitSpeed) = detectTempoVariant(combinedForDetection)
        var isRemixOrEdit = variant != TempoVariant.NORMAL || REMIX_OR_EDIT_REGEX.containsMatchIn(originalTitle)

        val strippedCredits = mutableListOf<String>()
        val extractedArtists = mutableListOf<String>()
        var working = originalTitle

        // 1. Strip leading bracket tags like [FREE], [Official MV], [Vietsub], 【4K】
        repeat(4) {
            val match = LEADING_TAG_REGEX.find(working) ?: return@repeat
            val after = working.substring(match.range.last + 1).trim()
            if (after.length >= 2) {
                strippedCredits += match.value
                working = after
            }
        }

        // 2. Strip leading tempo/mode prefixes like "Nightcore - ", "Sped Up - "
        LEADING_MODE_PREFIX_REGEX.find(working)?.let { match ->
            val after = working.substring(match.range.last + 1).trim()
            if (after.length >= 2) {
                isRemixOrEdit = true
                working = after
            }
        }

        // 3. Handle pipe-separated metadata (e.g. `" KHÔNG BUÔNG " | MCK X OBITO (Prod. Baoright)`)
        val pipeIdx = working.indexOf('|')
        if (pipeIdx > 0) {
            val left = working.substring(0, pipeIdx).trim()
            val rightRaw = working.substring(pipeIdx + 1).trim()
            if (left.length >= 2) {
                val rightWithoutBrackets = stripNoiseBrackets(rightRaw, strippedCredits) { isRemixOrEdit = true }
                if (looksLikeArtistSegment(rightWithoutBrackets)) {
                    extractedArtists += splitArtists(rightWithoutBrackets)
                }
                strippedCredits += rightRaw
                working = left
            }
        }

        // 4. Extract featured artists inside parentheses/brackets before noise stripping
        working = FEAT_BRACKET_REGEX.replace(working) { match ->
            extractedArtists += splitArtists(match.groupValues[1])
            ""
        }.trim()

        // 5. Strip noisy parenthetical / bracketed chunks while keeping meaningful subtitles like (摇一摇)
        working = stripNoiseBrackets(working, strippedCredits) { isRemixOrEdit = true }

        // 6. Unwrap outer decorative quotes: " KHÔNG BUÔNG " -> KHÔNG BUÔNG
        working = unwrapQuotes(working)

        // 6b. Drop pure-noise or remixer-credit dash suffixes BEFORE stripping bare trailing words
        // (e.g. "CHỜ CHÚT - TUANSIEU REMIX FULL" drops "TUANSIEU REMIX FULL" intact so "Tuan Sieu" is recognized as remixer,
        // while "Sơn Tùng M-TP - Lạc Trôi Official MV" keeps "Lạc Trôi" for Step 7 + Step 9).
        val preDashParts = DASH_SPLIT_REGEX.split(working, limit = 2)
        if (preDashParts.size == 2) {
            val left = unwrapQuotes(preDashParts[0]).trim()
            val right = unwrapQuotes(preDashParts[1]).trim()
            if (left.length >= 2 && isPureNoiseOrRemixerCredit(right, originalArtists)) {
                if (REMIX_OR_EDIT_REGEX.containsMatchIn(right)) isRemixOrEdit = true
                strippedCredits += right
                working = left
            }
        }

        // 7. Strip trailing bare noise suffixes (Remix, Sped Up, Official MV, Vietsub, etc.)
        repeat(4) {
            val next = TRAILING_NOISE_SEGMENT_REGEX.replace(working, "").trim()
            if (next.length >= 2 && next != working) {
                val removed = working.removePrefix(next).trim()
                if (REMIX_OR_EDIT_REGEX.containsMatchIn(removed)) isRemixOrEdit = true
                strippedCredits += removed
                working = next
            }
        }

        // Strip trailing year only when remix/edit noise was already present (never breaks songs like "2002")
        if (isRemixOrEdit) {
            val withoutYear = TRAILING_YEAR_REGEX.replace(working, "").trim()
            if (withoutYear.length >= 2) working = withoutYear
        }
        working = unwrapQuotes(working).replace(MULTI_SPACE_REGEX, " ").trim(' ', '-', '–', '—', '|', '•')

        // 8. Clean original artist list and check whether original artists look like uploaders/remixers
        val strippedCompact = compactAscii(strippedCredits.joinToString(" "))
        val cleanedOriginalArtists = originalArtists.mapNotNull { raw ->
            cleanArtistName(raw, strippedCompact)
        }.distinctBy { it.lowercase(Locale.ROOT) }
        val originalWasUploaderNoise = originalArtists.isNotEmpty() && cleanedOriginalArtists.isEmpty()

        // 9. Handle `A - B` title splits (both `Artist - Title` and `Title - Artist`, or `Title - REMIXER REMIX`)
        var alternateTitle: String? = null
        var alternateArtist: String? = null
        val dashParts = DASH_SPLIT_REGEX.split(working, limit = 2)
        if (dashParts.size == 2) {
            val left = unwrapQuotes(dashParts[0]).trim()
            val right = unwrapQuotes(dashParts[1]).trim()
            if (left.length >= 2 && right.length >= 2) {
                val leftNorm = normalizeForCompare(left)
                val rightNorm = normalizeForCompare(right)
                val knownArtistNorms = (cleanedOriginalArtists + extractedArtists).map(::normalizeForCompare).filter { it.isNotEmpty() }

                val rightIsNoise = NOISE_INTERIOR_REGEX.containsMatchIn(right) && !NOISE_INTERIOR_REGEX.containsMatchIn(left)
                val leftIsNoise = NOISE_INTERIOR_REGEX.containsMatchIn(left) && !NOISE_INTERIOR_REGEX.containsMatchIn(right)
                val leftMatchesArtist = knownArtistNorms.any { it == leftNorm || (leftNorm.length >= 3 && (it.contains(leftNorm) || leftNorm.contains(it))) }
                val rightMatchesArtist = knownArtistNorms.any { it == rightNorm || (rightNorm.length >= 3 && (it.contains(rightNorm) || rightNorm.contains(it))) }

                when {
                    rightIsNoise -> {
                        if (REMIX_OR_EDIT_REGEX.containsMatchIn(right)) isRemixOrEdit = true
                        strippedCredits += right
                        working = left
                    }
                    leftIsNoise -> {
                        if (REMIX_OR_EDIT_REGEX.containsMatchIn(left)) isRemixOrEdit = true
                        strippedCredits += left
                        working = right
                    }
                    leftMatchesArtist && !rightMatchesArtist -> {
                        working = right
                        if (cleanedOriginalArtists.isEmpty()) extractedArtists += splitArtists(left)
                    }
                    rightMatchesArtist && !leftMatchesArtist -> {
                        working = left
                        if (cleanedOriginalArtists.isEmpty()) extractedArtists += splitArtists(right)
                    }
                    originalWasUploaderNoise || originalArtists.isEmpty() -> {
                        // In SoundCloud/YT uploads like `CHỜ CHÚT - CONGB (ZANG REMIX)`, left is usually Title and right is Artist,
                        // but expose alternateTitle/alternateArtist in case it's `Artist - Title`.
                        working = left
                        extractedArtists += splitArtists(right)
                        alternateTitle = right
                        alternateArtist = left
                    }
                }
            }
        }

        // Re-check original artists against any newly stripped right-hand remix credit (e.g. `TUANSIEU REMIX FULL` vs `Tuan Sieu`)
        val finalStrippedCompact = compactAscii(strippedCredits.joinToString(" "))
        val filteredOriginalArtists = originalArtists.mapNotNull { raw ->
            cleanArtistName(raw, finalStrippedCompact)
        }.distinctBy { it.lowercase(Locale.ROOT) }

        val finalArtists = buildList {
            if (filteredOriginalArtists.isNotEmpty()) {
                addAll(filteredOriginalArtists)
            }
            for (artist in extractedArtists) {
                if (artist.isNotBlank() && none { it.equals(artist, ignoreCase = true) }) {
                    add(artist)
                }
            }
        }

        val finalTitle = working.ifBlank { originalTitle }
        val changed = finalTitle != originalTitle || finalArtists != originalArtists
        return CleanedTrackQuery(
            title = finalTitle,
            artists = finalArtists,
            variant = variant,
            explicitSpeedFactor = explicitSpeed,
            isRemixOrEdit = isRemixOrEdit,
            changed = changed,
            alternateTitle = alternateTitle,
            alternateArtist = alternateArtist,
        )
    }

    /**
     * Rescales synced LRC line timestamps (`[mm:ss.xx]`), inline RichSync word timestamps
     * (`<mm:ss.xx>`), and next-line pipe word timings (`<word:start:end|...>`) when a
     * Sped-Up / Nightcore or Slowed track is matched against normal-speed studio lyrics.
     */
    fun scaleSyncedLyricsTimestamps(
        rawLyrics: String,
        variant: TempoVariant,
        explicitSpeedFactor: Float?,
        trackDurationSec: Int,
        fromStudioRescue: Boolean = true,
    ): String {
        if (variant == TempoVariant.NORMAL || rawLyrics.isBlank()) return rawLyrics
        val trimmed = rawLyrics.trimStart()
        // Never mutate TTML/XML or JSON payloads
        if (trimmed.startsWith("<") || trimmed.startsWith("{") || trimmed.startsWith("[{")) return rawLyrics

        val lineMatches = LRC_LINE_TAG_REGEX.findAll(rawLyrics).toList()
        if (lineMatches.size < 3) return rawLyrics

        val maxLineMs = lineMatches.maxOfOrNull { parseTagMs(it) } ?: return rawLyrics
        if (maxLineMs <= 0L) return rawLyrics
        val lastLyricSec = maxLineMs / 1000.0

        val speedFactor = resolveSpeedFactor(
            variant = variant,
            explicitSpeedFactor = explicitSpeedFactor,
            trackDurationSec = trackDurationSec,
            lastLyricSec = lastLyricSec,
            fromStudioRescue = fromStudioRescue,
        ) ?: return rawLyrics

        // Safety check: ensure rescaled lyrics won't overflow the track wildly
        if (trackDurationSec > 20 && (lastLyricSec / speedFactor) > trackDurationSec * 1.18) {
            return rawLyrics
        }

        val scale = 1.0 / speedFactor.toDouble()
        return rawLyrics.lines().joinToString("\n") { line ->
            val t = line.trim()
            if (PIPE_WORD_LINE_REGEX.matches(t)) {
                scalePipeWordLine(t, scale)
            } else {
                val scaledLines = LRC_LINE_TAG_REGEX.replace(line) { m ->
                    val newMs = (parseTagMs(m) * scale).roundToLong().coerceAtLeast(0L)
                    formatTagMs('[', ']', newMs, m.groupValues[3].length)
                }
                RICH_WORD_TAG_REGEX.replace(scaledLines) { m ->
                    val newMs = (parseTagMs(m) * scale).roundToLong().coerceAtLeast(0L)
                    formatTagMs('<', '>', newMs, m.groupValues[3].length)
                }
            }
        }
    }

    /**
     * Scores a candidate stream/video match for Smart Fallback (used by YouTube search/re-upload
     * rescue and cross-provider matching). Strongly favors `±8s` duration accuracy, clean title
     * + artist overlap, and rejects unwanted karaoke / 1-hour / reaction videos.
     */
    fun scoreCandidateMatch(
        query: CleanedTrackQuery,
        rawTitle: String,
        targetDurationMs: Long?,
        candTitle: String,
        candArtists: String,
        candDurationMs: Long?,
    ): Int {
        var score = 0
        val normCandTitle = normalizeForCompare(candTitle)
        val normQueryTitle = normalizeForCompare(query.title)
        val normRawTitle = normalizeForCompare(rawTitle)
        val normCandArtists = normalizeForCompare(candArtists)

        if (normCandTitle.isBlank()) return -100

        // Title match
        when {
            normCandTitle == normQueryTitle || normCandTitle == normRawTitle -> score += 12
            normCandTitle.contains(normQueryTitle) || normQueryTitle.contains(normCandTitle) -> score += 7
            else -> {
                val overlap = tokenOverlapRatio(normQueryTitle, normCandTitle)
                score += (overlap * 8f).toInt()
                if (overlap < 0.35f) score -= 6
            }
        }

        // Artist match
        val queryArtists = query.artists.map(::normalizeForCompare).filter { it.length >= 2 }
        if (queryArtists.isNotEmpty()) {
            val candFull = "$normCandArtists $normCandTitle"
            val matchedArtists = queryArtists.count { a ->
                candFull.contains(a) || (normCandArtists.length >= 3 && a.contains(normCandArtists))
            }
            if (matchedArtists > 0) score += 6 else score -= 2
        }

        // Duration accuracy (prefer ±8s for seamless playback rescue)
        val targetSec = targetDurationMs?.takeIf { it > 0L }?.div(1000L)
        val candSec = candDurationMs?.takeIf { it > 0L }?.div(1000L)
        if (targetSec != null && candSec != null) {
            val diff = abs(targetSec - candSec)
            score += when {
                diff <= 4L -> 8
                diff <= 8L -> 5
                diff <= 15L -> 2
                diff <= 30L -> 0
                diff <= 60L -> -4
                else -> -10
            }
        }

        // Variant alignment: match sped-up/slowed/remix vibe when requested, penalize otherwise
        val candVariant = detectTempoVariant("$candTitle $candArtists").first
        val candIsRemix = candVariant != TempoVariant.NORMAL || REMIX_OR_EDIT_REGEX.containsMatchIn(candTitle)
        if (query.variant != TempoVariant.NORMAL) {
            if (candVariant == query.variant) score += 5
            else if (candVariant != TempoVariant.NORMAL) score -= 6
        } else if (candVariant != TempoVariant.NORMAL) {
            score -= 6
        }
        if (!query.isRemixOrEdit && candIsRemix) {
            score -= 4
        }

        // Reject unwanted karaoke / 1 hour / reaction / cover videos unless requested
        val queryWantsUnwanted = UNWANTED_CANDIDATE_REGEX.containsMatchIn(rawTitle)
        if (!queryWantsUnwanted && UNWANTED_CANDIDATE_REGEX.containsMatchIn(candTitle)) {
            score -= 12
        }

        return score
    }

    private fun detectTempoVariant(text: String): Pair<TempoVariant, Float?> {
        val isSpedUp = SPED_UP_REGEX.containsMatchIn(text)
        val isSlowed = SLOWED_REGEX.containsMatchIn(text)
        val explicit = EXPLICIT_SPEED_REGEX.find(text)?.groupValues?.getOrNull(1)?.toFloatOrNull()
            ?.takeIf { it in 0.65f..1.55f && abs(it - 1.0f) >= 0.04f }

        val variant = when {
            isSpedUp && !isSlowed -> TempoVariant.SPED_UP
            isSlowed && !isSpedUp -> TempoVariant.SLOWED
            explicit != null && explicit > 1.04f -> TempoVariant.SPED_UP
            explicit != null && explicit < 0.96f -> TempoVariant.SLOWED
            else -> TempoVariant.NORMAL
        }
        val validatedExplicit = when (variant) {
            TempoVariant.SPED_UP -> explicit?.takeIf { it > 1.04f }
            TempoVariant.SLOWED -> explicit?.takeIf { it < 0.96f }
            TempoVariant.NORMAL -> null
        }
        return variant to validatedExplicit
    }

    private fun resolveSpeedFactor(
        variant: TempoVariant,
        explicitSpeedFactor: Float?,
        trackDurationSec: Int,
        lastLyricSec: Double,
        fromStudioRescue: Boolean,
    ): Float? {
        if (explicitSpeedFactor != null) {
            return when (variant) {
                TempoVariant.SPED_UP -> explicitSpeedFactor.coerceIn(1.05f, 1.50f)
                TempoVariant.SLOWED -> explicitSpeedFactor.coerceIn(0.65f, 0.95f)
                TempoVariant.NORMAL -> null
            }
        }
        return when (variant) {
            TempoVariant.SPED_UP -> when {
                trackDurationSec > 20 && lastLyricSec > trackDurationSec * 0.96 ->
                    (lastLyricSec / (trackDurationSec * 0.90)).toFloat().coerceIn(1.08f, 1.45f)
                fromStudioRescue -> 1.18f
                else -> null
            }
            TempoVariant.SLOWED -> when {
                trackDurationSec > 20 && lastLyricSec < trackDurationSec * (if (fromStudioRescue) 0.84 else 0.72) ->
                    (lastLyricSec / (trackDurationSec * 0.90)).toFloat().coerceIn(0.68f, 0.93f)
                fromStudioRescue -> 0.85f
                else -> null
            }
            TempoVariant.NORMAL -> null
        }
    }

    private fun stripNoiseBrackets(
        input: String,
        strippedCredits: MutableList<String>,
        onRemixDetected: () -> Unit,
    ): String {
        val result = NOISE_BRACKET_REGEX.replace(input) { match ->
            val raw = match.value.trim()
            val inner = raw.substring(1, raw.length - 1).trim()
            if (NOISE_INTERIOR_REGEX.containsMatchIn(inner)) {
                if (REMIX_OR_EDIT_REGEX.containsMatchIn(inner)) onRemixDetected()
                strippedCredits += inner
                ""
            } else {
                match.value
            }
        }.trim()
        return result.ifBlank { input }
    }

    private fun unwrapQuotes(text: String): String {
        var s = text.trim()
        val pairs = listOf('"' to '"', '“' to '”', '\'' to '\'', '‘' to '’', '「' to '」', '『' to '』')
        for ((open, close) in pairs) {
            if (s.length >= 3 && s.first() == open && s.last() == close) {
                s = s.substring(1, s.length - 1).trim()
            }
        }
        return s
    }

    private fun isPureNoiseOrRemixerCredit(segment: String, rawArtists: List<String>): Boolean {
        val trimmed = segment.trim()
        if (trimmed.isBlank()) return false
        val residue = NOISE_INTERIOR_REGEX.replace(trimmed, " ")
            .replace(Regex("""[+\-&|/•.,!?\s]+"""), " ")
            .trim()
        if (residue.isEmpty()) return true
        if (!REMIX_CREDIT_REGEX.containsMatchIn(trimmed)) return false
        val words = residue.split(MULTI_SPACE_REGEX).filter { it.isNotBlank() }
        if (words.size in 1..3) return true
        val compactResidue = compactAscii(residue)
        return rawArtists.any { a ->
            val ca = compactAscii(a)
            ca.length >= 3 && (compactResidue.contains(ca) || ca.contains(compactResidue))
        }
    }

    private fun looksLikeArtistSegment(segment: String): Boolean {
        val s = segment.trim()
        if (s.length !in 2..50) return false
        if (NOISE_INTERIOR_REGEX.containsMatchIn(s)) return false
        val words = s.split(MULTI_SPACE_REGEX).filter { it.isNotBlank() }
        return words.size in 1..6
    }

    private fun splitArtists(raw: String): List<String> =
        ARTIST_SPLIT_REGEX.split(raw)
            .map { it.trim(' ', '-', '–', '—', '"', '\'') }
            .filter { it.length >= 2 && it.lowercase(Locale.ROOT) !in PLACEHOLDER_ARTISTS && !NOISE_INTERIOR_REGEX.containsMatchIn(it) }

    private fun cleanArtistName(raw: String, strippedCreditsCompact: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return null
        val lower = trimmed.lowercase(Locale.ROOT)
        if (lower in PLACEHOLDER_ARTISTS) return null
        if (UPLOADER_NOISE_ARTIST_REGEX.containsMatchIn(trimmed)) return null

        val compact = compactAscii(trimmed)
        if (compact.length >= 3 && strippedCreditsCompact.contains(compact)) {
            return null
        }

        val cleaned = ARTIST_SUFFIX_CLEAN_REGEX.replace(trimmed, "").trim()
        if (cleaned.isBlank() || cleaned.lowercase(Locale.ROOT) in PLACEHOLDER_ARTISTS) return null
        return cleaned
    }

    private fun parseTagMs(match: MatchResult): Long {
        val min = match.groupValues[1].toLongOrNull() ?: 0L
        val sec = match.groupValues[2].toLongOrNull() ?: 0L
        val fracStr = match.groupValues[3]
        val frac = fracStr.toLongOrNull() ?: 0L
        val ms = if (fracStr.length == 3) frac else frac * 10L
        return min * 60_000L + sec * 1_000L + ms
    }

    private fun formatTagMs(open: Char, close: Char, totalMs: Long, fracDigits: Int): String {
        val safe = totalMs.coerceAtLeast(0L)
        val min = safe / 60_000L
        val sec = (safe % 60_000L) / 1_000L
        val ms = safe % 1_000L
        return if (fracDigits >= 3) {
            String.format(Locale.US, "%c%02d:%02d.%03d%c", open, min, sec, ms, close)
        } else {
            val cs = ((ms + 5L) / 10L).coerceAtMost(99L)
            String.format(Locale.US, "%c%02d:%02d.%02d%c", open, min, sec, cs, close)
        }
    }

    private fun scalePipeWordLine(line: String, scale: Double): String {
        val body = line.removeSurrounding("<", ">")
        val rebuilt = body.split("|").joinToString("|") { part ->
            val segs = part.split(":")
            if (segs.size == 3) {
                val start = segs[1].toDoubleOrNull()
                val end = segs[2].toDoubleOrNull()
                if (start != null && end != null) {
                    String.format(Locale.US, "%s:%.2f:%.2f", segs[0], (start * scale).coerceAtLeast(0.0), (end * scale).coerceAtLeast(0.0))
                } else part
            } else part
        }
        return "<$rebuilt>"
    }

    internal fun normalizeForCompare(text: String): String {
        val decomposed = Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        val stripped = StringBuilder(decomposed.length)
        for (c in decomposed) {
            when {
                c == 'đ' -> stripped.append('d')
                Character.getType(c) == Character.NON_SPACING_MARK.toInt() -> continue
                c.isLetterOrDigit() || c.isWhitespace() -> stripped.append(c)
                else -> stripped.append(' ')
            }
        }
        return stripped.toString().replace(MULTI_SPACE_REGEX, " ").trim()
    }

    private fun compactAscii(text: String): String =
        normalizeForCompare(text).replace(" ", "")

    private fun tokenOverlapRatio(a: String, b: String): Float {
        val tokensA = a.split(' ').filter { it.length >= 2 }.toSet()
        val tokensB = b.split(' ').filter { it.length >= 2 }.toSet()
        if (tokensA.isEmpty() || tokensB.isEmpty()) return 0f
        val common = tokensA.intersect(tokensB).size
        return common.toFloat() / minOf(tokensA.size, tokensB.size).toFloat()
    }
}
