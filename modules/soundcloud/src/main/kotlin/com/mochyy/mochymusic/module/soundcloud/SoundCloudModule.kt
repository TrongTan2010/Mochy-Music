package com.mochyy.mochymusic.module.soundcloud

import com.mochyy.mochymusic.module.AccountState
import com.mochyy.mochymusic.module.CatalogTrack
import com.mochyy.mochymusic.module.DiagnosticStep
import com.mochyy.mochymusic.module.HttpRequest
import com.mochyy.mochymusic.module.HttpResponse
import com.mochyy.mochymusic.module.IntegrationCapability
import com.mochyy.mochymusic.module.IntegrationPlaylist
import com.mochyy.mochymusic.module.IntegrationSearchResult
import com.mochyy.mochymusic.module.IntegrationShelf
import com.mochyy.mochymusic.module.IntegrationTrack
import com.mochyy.mochymusic.module.MatchedTrack
import com.mochyy.mochymusic.module.ModuleChoice
import com.mochyy.mochymusic.module.ModuleFeature
import com.mochyy.mochymusic.module.ModuleHost
import com.mochyy.mochymusic.module.ModuleIdentity
import com.mochyy.mochymusic.module.ModuleInfo
import com.mochyy.mochymusic.module.NO_ACCOUNT_LABEL
import com.mochyy.mochymusic.module.ResolveResult
import com.mochyy.mochymusic.module.ResolvedLinkResult
import com.mochyy.mochymusic.module.ServiceIntegrationModule
import com.mochyy.mochymusic.module.SourceModule
import com.mochyy.mochymusic.module.SourceStream
import com.mochyy.mochymusic.module.StreamFormat
import com.mochyy.mochymusic.module.StreamOption
import com.mochyy.mochymusic.module.TrackMatcher
import com.mochyy.mochymusic.module.TrackQuery
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import java.net.URI
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/** zero-login soundcloud audio source & discovery integration ported from BitChord's SoundCloud v2 client */
class SoundCloudModule : SourceModule, ServiceIntegrationModule, ModuleIdentity {

    override val info = ModuleInfo(
        id = Id,
        name = "SoundCloud",
        version = "1.0",
        description = "Stream, search, discover trending charts, smart radio, and resolve SoundCloud links — no account needed",
    )

    override val adds: Set<ModuleFeature> = setOf(ModuleFeature.AudioSource, ModuleFeature.Integration)

    override val category: String = "sources"

    override val flairs: List<String> = listOf("Stream", "Search", "Radio", "No Login")

    override val integrationCapabilities: Set<IntegrationCapability> = setOf(
        IntegrationCapability.Search,
        IntegrationCapability.MadeForYou,
        IntegrationCapability.Radio,
        IntegrationCapability.LinkResolve,
        IntegrationCapability.LinkCopy,
    )

    override val choices = listOf(
        ModuleChoice(
            id = ChoiceFormat,
            label = "Stream",
            options = listOf(
                StreamOption(OptionAuto, "Auto (MP3 / HLS)", "Prefers direct MP3, falls back to HLS AAC/Opus"),
                StreamOption(OptionMp3, "MP3 Progressive", "Direct MP3 stream when available"),
                StreamOption(OptionHls, "HLS Stream", "Adaptive HLS (AAC/Opus/MP3)"),
            ),
        ),
    )

    private lateinit var host: ModuleHost
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val clientIdLock = Any()
    private val matches = ConcurrentHashMap<String, ScTrack>()
    private val misses = ConcurrentHashMap<String, Long>()

    @Volatile private var cachedClientId: String? = null
    @Volatile private var cachedClientIdAtMs: Long = 0L

    override fun attach(host: ModuleHost) {
        this.host = host
        val savedId = host.storage.get(KeyClientId)?.takeIf { it.isNotBlank() }
        val savedAt = host.storage.get(KeyClientIdAt)?.toLongOrNull() ?: 0L
        if (savedId != null && System.currentTimeMillis() - savedAt < ClientIdTtlMs) {
            cachedClientId = savedId
            cachedClientIdAtMs = savedAt
        }
    }

    override fun accountState(): AccountState {
        val reason = host.storage.get(KeyUnreachable) ?: return AccountState.SignedIn(NO_ACCOUNT_LABEL)
        val markedAt = host.storage.get(KeyUnreachableAt)?.toLongOrNull() ?: 0L
        return if (System.currentTimeMillis() - markedAt < UnreachableRetryMs) {
            AccountState.Expired(reason)
        } else {
            AccountState.SignedIn(NO_ACCOUNT_LABEL)
        }
    }

    override suspend fun verifyAccount(): AccountState {
        val cid = getClientId(forceRefresh = true)
        if (cid == null) {
            val reason = "SoundCloud didn't provide a client ID"
            markUnreachable(reason)
            return AccountState.Expired(reason)
        }
        val resp = apiGet("/charts?kind=trending&genre=soundcloud%3Agenres%3Aall-music&limit=1")
        return if (resp != null) {
            host.storage.set(KeyUnreachable, null)
            AccountState.SignedIn("$NO_ACCOUNT_LABEL · server reachable")
        } else {
            val reason = "SoundCloud didn't answer"
            markUnreachable(reason)
            AccountState.Expired(reason)
        }
    }

    override fun signOut() {
        trimMemory()
    }

    override fun trimMemory() {
        matches.clear()
        misses.clear()
    }

    // ---- SourceModule --------------------------------------------------------------------------

    override suspend fun resolve(track: TrackQuery, picks: Map<String, String>): ResolveResult =
        diagnose(track, picks) {}

    override suspend fun diagnose(
        track: TrackQuery,
        picks: Map<String, String>,
        report: (DiagnosticStep) -> Unit,
    ): ResolveResult {
        val key = "${track.title.lowercase(Locale.ROOT)}|${track.artists.joinToString(",").lowercase(Locale.ROOT)}"
        val missedAt = misses[key]
        if (missedAt != null && System.currentTimeMillis() - missedAt < MissMemoryMs) {
            report(DiagnosticStep("Find the song", false, "Not on SoundCloud"))
            return ResolveResult.NotFound("Not on SoundCloud")
        }

        report(DiagnosticStep("Find the song", null, "Searching SoundCloud…"))
        val selected = matches[key] ?: run {
            val coreTitle = TrackMatcher.core(track.title)
            val query = "$coreTitle ${track.artists.firstOrNull().orEmpty()}".trim()
            if (query.isEmpty()) {
                report(DiagnosticStep("Find the song", false, "Missing track title"))
                return ResolveResult.NotFound("Missing track title")
            }
            val result = apiGet("/search/tracks?q=${enc(query)}&limit=15")
            if (result == null) {
                report(DiagnosticStep("Find the song", false, "SoundCloud didn't answer"))
                markUnreachable("SoundCloud didn't answer")
                return ResolveResult.Unavailable("SoundCloud didn't answer")
            }
            host.storage.set(KeyUnreachable, null)
            val parsed = (result.first.arr("collection")).orEmpty()
                .mapNotNull { (it as? JsonObject)?.let(::parseTrack) }
            val pool = parsed.filter { !it.isPreviewOnly }.ifEmpty { parsed }
            val best = TrackMatcher.ranked(track, pool.map { it.catalog }).firstOrNull()
                ?.let { scored -> pool.firstOrNull { it.catalog === scored.track } }
            if (best == null) {
                misses[key] = System.currentTimeMillis()
                report(DiagnosticStep("Find the song", false, "No matching recording of “${track.title}”"))
                return ResolveResult.NotFound("No matching recording on SoundCloud")
            }
            if (matches.size > 256) matches.clear()
            matches[key] = best
            best
        }

        report(DiagnosticStep("Find the song", true, "${selected.catalog.title} · ${selected.catalog.artist}"))
        report(DiagnosticStep("Stream", null, "Opening the stream…"))

        val stream = resolveStream(selected, picks[ChoiceFormat] ?: OptionAuto)
        if (stream == null) {
            report(DiagnosticStep("Stream", false, "No playable SoundCloud stream found"))
            return ResolveResult.Unavailable("No playable SoundCloud stream found")
        }
        report(DiagnosticStep("Stream", true, stream.qualityLabel))

        return ResolveResult.Found(
            SourceStream(
                url = stream.url,
                format = if (stream.isHls) StreamFormat.Hls else StreamFormat.Progressive,
                headers = StreamHeaders,
                sourceLabel = "SoundCloud",
                qualityLabel = stream.qualityLabel,
                codec = stream.codec,
                sampleRateHz = 44_100,
                matched = MatchedTrack(
                    id = selected.id.toString(),
                    title = selected.catalog.title,
                    artist = selected.catalog.artist,
                    album = selected.catalog.album,
                    durationMs = selected.catalog.durationMs,
                    confidence = TrackMatcher.score(track, selected.catalog),
                ),
            ),
        )
    }

    private data class ResolvedScStream(
        val url: String,
        val isHls: Boolean,
        val codec: String,
        val qualityLabel: String,
    )

    private fun resolveStream(initial: ScTrack, formatPref: String): ResolvedScStream? {
        val fetched = apiGet("/tracks/${initial.id}")
        val trackObj = fetched?.first
        val clientId = fetched?.second ?: getClientId(forceRefresh = false) ?: return null
        val transcodings = trackObj?.obj("media")?.arr("transcodings")
            ?.mapNotNull { it as? JsonObject }
            ?.takeIf { it.isNotEmpty() }
            ?: initial.transcodings
        val auth = trackObj?.str("track_authorization") ?: initial.trackAuthorization
        val candidates = orderTranscodings(transcodings, formatPref)

        var activeClientId = clientId
        for (chosen in candidates) {
            val transcodeUrl = chosen.str("url") ?: continue
            val sep = if ("?" in transcodeUrl) "&" else "?"
            fun buildUrl(cid: String) = buildString {
                append(transcodeUrl).append(sep).append("client_id=").append(cid)
                if (!auth.isNullOrBlank()) {
                    append("&track_authorization=").append(enc(auth))
                }
            }

            var resp = rawGet(buildUrl(activeClientId))
            if (resp.code == 401 || resp.code == 403) {
                val freshId = getClientId(forceRefresh = true) ?: continue
                activeClientId = freshId
                resp = rawGet(buildUrl(freshId))
            }
            if (!resp.ok) continue

            val streamUrl = parseObj(resp.text)?.str("url")?.takeIf { it.startsWith("http") } ?: continue
            val fmt = chosen.obj("format")
            val protocol = fmt?.str("protocol").orEmpty()
            val isHls = protocol.equals("hls", ignoreCase = true)
            val rawMime = fmt?.str("mime_type").orEmpty().lowercase(Locale.ROOT)
            val preset = chosen.str("preset").orEmpty().lowercase(Locale.ROOT)
            val codec = when {
                rawMime.contains("opus") -> "OPUS"
                rawMime.contains("mp4a") || rawMime.contains("mp4") -> "AAC"
                else -> "MP3"
            }
            val kbps = when {
                "160" in preset -> 160
                "96" in preset -> 96
                isHls && codec == "OPUS" -> 64
                else -> 128
            }
            val label = buildString {
                append(codec)
                append(" ")
                append(kbps)
                if (isHls) append(" HLS")
            }
            return ResolvedScStream(url = streamUrl, isHls = isHls, codec = codec, qualityLabel = label)
        }
        return null
    }

    // ---- ServiceIntegrationModule --------------------------------------------------------------

    override suspend fun search(query: String, limit: Int): IntegrationSearchResult {
        val cleaned = query.trim()
        if (cleaned.isEmpty()) return IntegrationSearchResult()
        val maxItems = limit.coerceIn(1, 25)
        val tracksObj = apiGet("/search/tracks?q=${enc(cleaned)}&limit=$maxItems")?.first
        val tracks = tracksObj?.arr("collection").orEmpty()
            .mapNotNull { (it as? JsonObject)?.let(::parseTrack)?.toIntegrationTrack() }
        val playlistsObj = apiGet("/search/playlists_without_albums?q=${enc(cleaned)}&limit=${maxItems.coerceAtMost(15)}")?.first
        val playlists = playlistsObj?.arr("collection").orEmpty()
            .mapNotNull { elem -> (elem as? JsonObject)?.let(::parsePlaylist) }
        return IntegrationSearchResult(tracks = tracks, playlists = playlists)
    }

    override suspend fun personalizedShelves(): List<IntegrationShelf> {
        val genre = enc("soundcloud:genres:all-music")
        val root = apiGet("/charts?kind=trending&genre=$genre&limit=20&linked_partitioning=1")?.first
            ?: return emptyList()
        val tracks = root.arr("collection").orEmpty().mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val trackObj = obj.obj("track") ?: obj
            parseTrack(trackObj)?.toIntegrationTrack()
        }
        if (tracks.isEmpty()) return emptyList()
        return listOf(
            IntegrationShelf(
                id = "sc_trending",
                title = "Trending on SoundCloud",
                subtitle = "Top tracks right now",
                kind = "tracks",
                tracks = tracks,
            ),
        )
    }

    override suspend fun recommendations(
        seedTracks: List<String>,
        seedArtists: List<String>,
        limit: Int,
    ): List<IntegrationTrack> {
        val seedId = seedTracks.firstOrNull()
            ?.substringAfterLast(':')
            ?.trim()
            ?.takeIf { it.isNotEmpty() && it.all(Char::isDigit) }
            ?: return emptyList()
        val maxItems = limit.coerceIn(1, 30)
        val root = apiGet("/tracks/$seedId/related?limit=$maxItems")?.first ?: return emptyList()
        val parsed = root.arr("collection").orEmpty()
            .mapNotNull { (it as? JsonObject)?.let(::parseTrack) }
        val pool = parsed.filter { !it.isPreviewOnly }.ifEmpty { parsed }
        return pool.map { it.toIntegrationTrack() }
    }

    override suspend fun resolveLink(url: String): ResolvedLinkResult? {
        val hostName = runCatching { URI(url.trim()).host?.lowercase(Locale.ROOT) }.getOrNull() ?: return null
        val allowed = hostName == "soundcloud.com" ||
            hostName.endsWith(".soundcloud.com") ||
            hostName == "on.soundcloud.com"
        if (!allowed) return null
        val (root, activeClientId) = apiGet("/resolve?url=${enc(url.trim())}") ?: return null
        val kind = root.str("kind")?.lowercase(Locale.ROOT)
        return when (kind) {
            "track" -> {
                val track = parseTrack(root) ?: return null
                ResolvedLinkResult(
                    kind = "track",
                    id = track.id.toString(),
                    name = track.catalog.title,
                    ownerName = track.catalog.artist,
                    ownerUrl = root.obj("user")?.str("permalink_url"),
                    artworkUrl = track.artworkUrl,
                    shareUrl = track.permalinkUrl ?: url.trim(),
                    tracks = listOf(track.toIntegrationTrack()),
                )
            }
            "playlist" -> {
                val id = root.long("id")?.toString()
                val name = root.str("title")?.takeIf { it.isNotBlank() } ?: "SoundCloud Playlist"
                val owner = root.obj("user")
                val rawTracks = root.arr("tracks")?.mapNotNull { it as? JsonObject }.orEmpty()
                val ready = LinkedHashMap<Long, ScTrack>(rawTracks.size)
                val missingIds = mutableListOf<Long>()
                val orderedIds = mutableListOf<Long>()
                for (item in rawTracks) {
                    val tid = item.long("id") ?: continue
                    orderedIds += tid
                    val parsed = parseTrack(item)
                    if (parsed != null) ready[tid] = parsed else missingIds += tid
                }
                if (missingIds.isNotEmpty()) {
                    missingIds.chunked(50).forEach { chunk ->
                        val resp = rawGet("$ApiBase/tracks?ids=${chunk.joinToString(",")}&client_id=$activeClientId")
                        if (resp.ok) {
                            val arr = runCatching { json.parseToJsonElement(resp.text) as? JsonArray }.getOrNull().orEmpty()
                            arr.mapNotNull { (it as? JsonObject)?.let(::parseTrack) }
                                .forEach { ready[it.id] = it }
                        }
                    }
                }
                val tracks = orderedIds.mapNotNull { tid -> ready[tid]?.toIntegrationTrack() }
                ResolvedLinkResult(
                    kind = "playlist",
                    id = id,
                    name = name,
                    ownerName = owner?.str("username"),
                    ownerAvatarUrl = upgradeArt(owner?.str("avatar_url")),
                    ownerUrl = owner?.str("permalink_url"),
                    artworkUrl = upgradeArt(root.str("artwork_url")) ?: tracks.firstOrNull()?.artworkUrl,
                    shareUrl = root.str("permalink_url") ?: url.trim(),
                    tracks = tracks,
                )
            }
            else -> null
        }
    }

    override suspend fun matchTrackLink(
        title: String,
        artists: List<String>,
        album: String?,
        durationMs: Long?,
        isrc: String?,
    ): String? {
        if (title.isBlank()) return null
        val query = TrackQuery(title = title, artists = artists, album = album, durationMs = durationMs, isrc = isrc)
        val q = "${TrackMatcher.core(title)} ${artists.firstOrNull().orEmpty()}".trim()
        val root = apiGet("/search/tracks?q=${enc(q)}&limit=10")?.first ?: return null
        val best = root.arr("collection").orEmpty()
            .mapNotNull { (it as? JsonObject)?.let(::parseTrack) }
            .maxByOrNull { TrackMatcher.score(query, it.catalog) }
            ?.takeIf { TrackMatcher.score(query, it.catalog) >= 0.72f }
        return best?.permalinkUrl
    }

    override fun shareUrlFor(kind: String, id: String): String? =
        if (kind == "track" && id.isNotBlank() && id.all(Char::isDigit)) {
            "https://soundcloud.com/tracks/$id"
        } else {
            null
        }

    // ---- HTTP & client_id discovery ------------------------------------------------------------

    private fun apiGet(pathAndQuery: String): Pair<JsonObject, String>? {
        val initialId = getClientId(forceRefresh = false) ?: return null
        val sep = if ("?" in pathAndQuery) "&" else "?"
        val first = rawGet("$ApiBase$pathAndQuery${sep}client_id=$initialId")
        if (first.ok) {
            return (parseObj(first.text) ?: return null) to initialId
        }
        if (first.code == 401 || first.code == 403) {
            val freshId = getClientId(forceRefresh = true) ?: return null
            val retry = rawGet("$ApiBase$pathAndQuery${sep}client_id=$freshId")
            if (retry.ok) {
                return (parseObj(retry.text) ?: return null) to freshId
            }
        }
        return null
    }

    private fun rawGet(url: String): HttpResponse =
        runCatching { host.http(HttpRequest(url = url, headers = ApiHeaders)) }
            .getOrElse { HttpResponse(599, ByteArray(0)) }

    private fun getClientId(forceRefresh: Boolean): String? {
        val now = System.currentTimeMillis()
        val current = cachedClientId
        if (!forceRefresh && !current.isNullOrBlank() && now - cachedClientIdAtMs < ClientIdTtlMs) {
            return current
        }
        synchronized(clientIdLock) {
            val recheck = System.currentTimeMillis()
            val lockedCurrent = cachedClientId
            if (!forceRefresh && !lockedCurrent.isNullOrBlank() && recheck - cachedClientIdAtMs < ClientIdTtlMs) {
                return lockedCurrent
            }
            val discovered = discoverClientId()
            if (!discovered.isNullOrBlank()) {
                val ts = System.currentTimeMillis()
                cachedClientId = discovered
                cachedClientIdAtMs = ts
                host.storage.set(KeyClientId, discovered)
                host.storage.set(KeyClientIdAt, ts.toString())
                return discovered
            }
            if (forceRefresh) {
                cachedClientId = null
                cachedClientIdAtMs = 0L
                host.storage.set(KeyClientId, null)
                host.storage.set(KeyClientIdAt, null)
                return null
            }
            return lockedCurrent
        }
    }

    private fun discoverClientId(): String? {
        val html = fetchText(WebUrl) ?: return null
        extractClientId(html)?.let { return it }
        val scripts = ScriptRegex.findAll(html).map { it.value }.distinct().toList()
        if (scripts.isEmpty()) return null
        // SoundCloud places client_id in its final asset bundle, so scan backwards first
        for (url in scripts.asReversed().take(8)) {
            extractClientId(fetchText(url).orEmpty())?.let { return it }
        }
        return null
    }

    private fun fetchText(url: String): String? {
        val resp = runCatching {
            host.http(
                HttpRequest(
                    url = url,
                    headers = mapOf(
                        "User-Agent" to DesktopUserAgent,
                        "Accept" to "text/html,application/javascript,application/json,*/*",
                    ),
                ),
            )
        }.getOrNull() ?: return null
        return if (resp.ok) resp.text else null
    }

    private fun markUnreachable(reason: String) {
        host.storage.set(KeyUnreachable, reason)
        host.storage.set(KeyUnreachableAt, System.currentTimeMillis().toString())
    }

    // ---- JSON parsing --------------------------------------------------------------------------

    internal data class ScTrack(
        val id: Long,
        val catalog: CatalogTrack,
        val artworkUrl: String?,
        val permalinkUrl: String?,
        val trackAuthorization: String?,
        val transcodings: List<JsonObject>,
        val isPreviewOnly: Boolean,
    ) {
        fun toIntegrationTrack() = IntegrationTrack(
            id = id.toString(),
            title = catalog.title,
            artist = catalog.artist,
            album = catalog.album,
            durationMs = catalog.durationMs,
            artworkUrl = artworkUrl,
            shareUrl = permalinkUrl ?: "https://soundcloud.com/tracks/$id",
            sourceId = "soundcloud:track:$id",
        )
    }

    internal fun parseTrack(item: JsonObject): ScTrack? {
        val kind = item.str("kind")
        if (!kind.isNullOrBlank() && kind != "track") return null
        val id = item.long("id") ?: return null
        val title = item.str("title")?.takeIf { it.isNotBlank() } ?: return null
        val transcodings = item.obj("media")?.arr("transcodings")?.mapNotNull { it as? JsonObject }.orEmpty()
        if (transcodings.isEmpty()) return null
        val hasFull = transcodings.any { it.bool("snipped") != true } &&
            !item.str("policy").equals("SNIP", ignoreCase = true)
        val pub = item.obj("publisher_metadata")
        val user = item.obj("user")
        val artist = pub?.str("artist")?.takeIf { it.isNotBlank() }
            ?: user?.str("username")?.takeIf { it.isNotBlank() }
            ?: "Unknown Artist"
        val album = pub?.str("album_title")?.takeIf { it.isNotBlank() }
            ?: item.str("genre")?.takeIf { it.isNotBlank() }
            ?: "SoundCloud"
        val durationMs = item.long("full_duration") ?: item.long("duration")
        val rawArt = item.str("artwork_url")?.takeIf { it.isNotBlank() }
            ?: user?.str("avatar_url")?.takeIf { it.isNotBlank() }
        return ScTrack(
            id = id,
            catalog = CatalogTrack(
                id = id.toString(),
                title = title,
                artist = artist,
                album = album,
                durationMs = durationMs?.takeIf { it > 0L },
            ),
            artworkUrl = upgradeArt(rawArt),
            permalinkUrl = item.str("permalink_url")?.takeIf { it.isNotBlank() },
            trackAuthorization = item.str("track_authorization")?.takeIf { it.isNotBlank() },
            transcodings = transcodings,
            isPreviewOnly = !hasFull,
        )
    }

    private fun parsePlaylist(item: JsonObject): IntegrationPlaylist? {
        val id = item.long("id")?.toString() ?: return null
        val title = item.str("title")?.takeIf { it.isNotBlank() } ?: return null
        val user = item.obj("user")
        val rawArt = item.str("artwork_url")?.takeIf { it.isNotBlank() }
            ?: item.str("calculated_artwork_url")?.takeIf { it.isNotBlank() }
            ?: item.arr("tracks")?.firstOrNull()?.let { (it as? JsonObject)?.str("artwork_url") }
        return IntegrationPlaylist(
            id = id,
            name = title,
            description = item.str("description")?.takeIf { it.isNotBlank() },
            trackCount = item.int("track_count") ?: item.arr("tracks")?.size,
            ownerName = user?.str("username"),
            ownerUrl = user?.str("permalink_url"),
            artworkUrl = upgradeArt(rawArt),
            shareUrl = item.str("permalink_url"),
        )
    }

    private fun parseObj(raw: String): JsonObject? = runCatching {
        when (val elem = json.parseToJsonElement(raw.trim())) {
            is JsonObject -> elem
            is JsonArray -> JsonObject(mapOf("collection" to elem))
            else -> null
        }
    }.getOrNull()

    private fun upgradeArt(url: String?): String? =
        url?.takeIf { it.isNotBlank() }?.replace("-large.", "-t500x500.")

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    private fun JsonObject.obj(key: String): JsonObject? = this[key]?.takeIf { it !is JsonNull } as? JsonObject
    private fun JsonObject.arr(key: String): JsonArray? = this[key]?.takeIf { it !is JsonNull } as? JsonArray
    private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
    private fun JsonObject.long(key: String): Long? = (this[key] as? JsonPrimitive)?.let { it.longOrNull ?: it.contentOrNull?.toLongOrNull() }
    private fun JsonObject.int(key: String): Int? = (this[key] as? JsonPrimitive)?.let { it.intOrNull ?: it.contentOrNull?.toIntOrNull() }
    private fun JsonObject.bool(key: String): Boolean? = (this[key] as? JsonPrimitive)?.booleanOrNull

    companion object {
        const val Id = "soundcloud"
        const val ChoiceFormat = "format"
        const val OptionAuto = "auto"
        const val OptionMp3 = "mp3"
        const val OptionHls = "hls"

        private const val WebUrl = "https://soundcloud.com"
        private const val ApiBase = "https://api-v2.soundcloud.com"
        private const val ClientIdTtlMs = 6L * 60L * 60L * 1000L
        private const val MissMemoryMs = 30L * 60L * 1000L
        private const val UnreachableRetryMs = 10L * 60L * 1000L

        private const val KeyClientId = "sc_client_id"
        private const val KeyClientIdAt = "sc_client_id_at"
        private const val KeyUnreachable = "unreachable"
        private const val KeyUnreachableAt = "unreachable_at"

        private const val DesktopUserAgent =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/136.0.0.0 Safari/537.36"

        private val ApiHeaders = mapOf(
            "User-Agent" to DesktopUserAgent,
            "Accept" to "application/json, text/plain, */*",
            "Origin" to "https://soundcloud.com",
            "Referer" to "https://soundcloud.com/",
        )
        private val StreamHeaders = mapOf(
            "User-Agent" to DesktopUserAgent,
            "Origin" to "https://soundcloud.com",
            "Referer" to "https://soundcloud.com/",
        )

        private val ScriptRegex = Regex("""https://a-v2\.sndcdn\.com/assets/[^"'\s<>]+\.js""")
        private val ClientIdRegex = Regex("""client_id\s*[:=]\s*["']([a-zA-Z0-9]{32})["']""")
        private val ClientIdQueryRegex = Regex("""client_id=([a-zA-Z0-9]{32})""")

        internal fun extractClientId(text: String): String? {
            if (text.isBlank()) return null
            return ClientIdRegex.find(text)?.groupValues?.getOrNull(1)
                ?: ClientIdQueryRegex.find(text)?.groupValues?.getOrNull(1)
        }

        /**
         * Ranks SoundCloud transcodings according to user preference while pushing ABR
         * `audio/mpegurl` manifests last (matching `baseMime == "audio/mpeg"` strictly so
         * modern tracks select working `aac_160k` HLS streams instead of dead ABR URLs).
         */
        internal fun orderTranscodings(transcodings: List<JsonObject>, formatPref: String): List<JsonObject> {
            val nonSnipped = transcodings.filter { (it["snipped"] as? JsonPrimitive)?.booleanOrNull != true }
            val pool = nonSnipped.ifEmpty { transcodings }
            return pool.sortedBy { tr ->
                val fmt = tr["format"] as? JsonObject
                val protocol = (fmt?.get("protocol") as? JsonPrimitive)?.contentOrNull?.lowercase(Locale.ROOT).orEmpty()
                val rawMime = (fmt?.get("mime_type") as? JsonPrimitive)?.contentOrNull?.lowercase(Locale.ROOT).orEmpty()
                val baseMime = rawMime.substringBefore(";").trim()
                val preset = (tr["preset"] as? JsonPrimitive)?.contentOrNull?.lowercase(Locale.ROOT).orEmpty()
                val isAbr = baseMime == "audio/mpegurl" || preset.startsWith("abr_")
                when {
                    isAbr -> 90
                    formatPref == OptionHls -> when {
                        protocol == "hls" && (rawMime.contains("mp4a") || baseMime == "audio/mp4") -> when {
                            "160" in preset -> 0
                            "96" in preset -> 2
                            else -> 1
                        }
                        protocol == "hls" && baseMime == "audio/mpeg" -> 10
                        protocol == "hls" && rawMime.contains("opus") -> 15
                        protocol == "progressive" && baseMime == "audio/mpeg" -> 30
                        protocol == "progressive" -> 35
                        else -> 50
                    }
                    else -> when {
                        protocol == "progressive" && baseMime == "audio/mpeg" -> 0
                        protocol == "progressive" -> 10
                        protocol == "hls" && (rawMime.contains("mp4a") || baseMime == "audio/mp4") -> when {
                            "160" in preset -> 20
                            "96" in preset -> 22
                            else -> 21
                        }
                        protocol == "hls" && rawMime.contains("opus") -> 30
                        protocol == "hls" && baseMime == "audio/mpeg" -> 40
                        else -> 50
                    }
                }
            }
        }
    }
}
