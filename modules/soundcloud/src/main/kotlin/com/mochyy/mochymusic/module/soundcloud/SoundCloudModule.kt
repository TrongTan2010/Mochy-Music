package com.mochyy.mochymusic.module.soundcloud

import com.mochyy.mochymusic.module.AccountState
import com.mochyy.mochymusic.module.CatalogTrack
import com.mochyy.mochymusic.module.DiagnosticStep
import com.mochyy.mochymusic.module.HttpRequest
import com.mochyy.mochymusic.module.HttpResponse
import com.mochyy.mochymusic.module.IntegrationArtist
import com.mochyy.mochymusic.module.IntegrationCapability
import com.mochyy.mochymusic.module.IntegrationHistoryEntry
import com.mochyy.mochymusic.module.IntegrationPlaylist
import com.mochyy.mochymusic.module.IntegrationProfile
import com.mochyy.mochymusic.module.IntegrationSearchResult
import com.mochyy.mochymusic.module.IntegrationShelf
import com.mochyy.mochymusic.module.IntegrationTopStats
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
import com.mochyy.mochymusic.module.ServiceHeaders
import com.mochyy.mochymusic.module.ServiceIntegrationModule
import com.mochyy.mochymusic.module.SignInSpec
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
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** zero-login soundcloud audio source & discovery integration ported from BitChord's SoundCloud v2 client */
class SoundCloudModule : SourceModule, ServiceIntegrationModule, ModuleIdentity {

    override val info = ModuleInfo(
        id = Id,
        name = "SoundCloud",
        version = "1.3.7",
        description = "Stream, search, discover personalized mixes & trending charts, smart radio, and resolve SoundCloud links — optional sign-in for likes, history and playlists",
    )

    override val adds: Set<ModuleFeature> = setOf(ModuleFeature.AudioSource, ModuleFeature.Integration)

    override val category: String = "sources"

    override val flairs: List<String> = listOf("Stream", "Search", "Radio", "Account")

    override val integrationCapabilities: Set<IntegrationCapability> = setOf(
        IntegrationCapability.Search,
        IntegrationCapability.MadeForYou,
        IntegrationCapability.Radio,
        IntegrationCapability.History,
        IntegrationCapability.TopStats,
        IntegrationCapability.Playlists,
        IntegrationCapability.LikedSongs,
        IntegrationCapability.LinkResolve,
        IntegrationCapability.LinkCopy,
    )

    override val signIn = SignInSpec(
        startUrl = "https://soundcloud.com/signin",
        origins = listOf(
            "https://soundcloud.com",
            "https://m.soundcloud.com",
            "https://secure.soundcloud.com",
            "https://api-v2.soundcloud.com",
            "https://api-auth.soundcloud.com",
        ),
        sessionOrigins = setOf(
            "https://soundcloud.com",
            "https://m.soundcloud.com",
            "https://secure.soundcloud.com",
        ),
        desktopSite = false,
        title = "Sign in to SoundCloud",
        subtitle = "Sync your SoundCloud likes, playlists and personalized home",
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
    private val tokenRefreshLock = Any()
    private val matches = ConcurrentHashMap<String, ScTrack>()
    private val misses = ConcurrentHashMap<String, Long>()
    private val trackPermalinks = ConcurrentHashMap<String, String>()
    private val userPermalinks = ConcurrentHashMap<String, String>()
    private val ioPool = Executors.newFixedThreadPool(8) { r ->
        Thread(r, "sc-home-io").apply { isDaemon = true }
    }

    private fun <T> asyncIo(block: () -> T): CompletableFuture<T?> =
        CompletableFuture.supplyAsync({ runCatching(block).getOrNull() }, ioPool)

    private fun <T> CompletableFuture<T?>.awaitUntil(deadlineMs: Long): T? {
        val remaining = (deadlineMs - System.currentTimeMillis()).coerceAtLeast(1L)
        return runCatching { get(remaining, TimeUnit.MILLISECONDS) }.getOrNull()
    }

    @Volatile private var cachedClientId: String? = null
    @Volatile private var cachedClientIdAtMs: Long = 0L
    @Volatile private var lastTokenRefreshAttemptMs: Long = 0L

    override fun attach(host: ModuleHost) {
        this.host = host
        val savedId = host.storage.get(KeyClientId)?.takeIf { it.isNotBlank() }
        val savedAt = host.storage.get(KeyClientIdAt)?.toLongOrNull() ?: 0L
        if (savedId != null && System.currentTimeMillis() - savedAt < ClientIdTtlMs) {
            cachedClientId = savedId
            cachedClientIdAtMs = savedAt
        }
    }

    private var oauthToken: String?
        get() = host.storage.get(KeyOAuthToken)?.takeIf { it.isNotBlank() }
        set(value) = host.storage.set(KeyOAuthToken, value)

    override fun accountState(): AccountState {
        val expired = host.storage.get(KeyExpired)
        if (oauthToken != null) {
            return if (expired != null) AccountState.Expired(expired)
            else AccountState.SignedIn(host.storage.get(KeyProfileName) ?: "SoundCloud")
        }
        if (expired != null) return AccountState.Expired(expired)
        val reason = host.storage.get(KeyUnreachable) ?: return AccountState.SignedIn(NO_ACCOUNT_LABEL)
        val markedAt = host.storage.get(KeyUnreachableAt)?.toLongOrNull() ?: 0L
        return if (System.currentTimeMillis() - markedAt < UnreachableRetryMs) {
            AccountState.Expired(reason)
        } else {
            AccountState.SignedIn(NO_ACCOUNT_LABEL)
        }
    }

    override fun profile(): IntegrationProfile? {
        if (oauthToken == null || host.storage.get(KeyExpired) != null) return null
        return IntegrationProfile(
            displayName = host.storage.get(KeyProfileName),
            handle = host.storage.get(KeyProfileHandle),
            avatarUrl = host.storage.get(KeyProfileAvatar),
            profileUrl = host.storage.get(KeyProfileUrl),
        )
    }

    override fun onSignInHeader(name: String, value: String, url: String): Boolean {
        val key = name.trim().lowercase(Locale.ROOT)
        // Ignore anonymous/client-credentials headers on auth-exchange endpoints
        if (key == "authorization" && url.contains("api-auth.soundcloud.com", ignoreCase = true)) {
            return false
        }
        val token = when (key) {
            "authorization" -> {
                val trimmed = value.trim()
                when {
                    trimmed.startsWith("OAuth ", ignoreCase = true) -> trimmed.substring(6).trim()
                    trimmed.startsWith("Bearer ", ignoreCase = true) -> trimmed.substring(7).trim()
                    else -> return false
                }
            }
            ServiceHeaders.SOUNDCLOUD_TOKEN -> value.trim()
            else -> return false
        }.trim('"', '\'')
        if (token.length <= 8 || token.equals("null", ignoreCase = true) || token.equals("undefined", ignoreCase = true)) {
            return false
        }
        oauthToken = token
        host.storage.set(KeyExpired, null)
        host.storage.set(KeyUnreachable, null)
        return true
    }

    /**
     * Silently refreshes a rotated SoundCloud OAuth token via host WebView / CookieManager.
     * Serialized with a cooldown so parallel requests share a single refresh attempt.
     */
    private fun tryRefreshOAuthToken(staleToken: String?, force: Boolean = false): String? {
        val current = oauthToken
        if (!staleToken.isNullOrBlank() && !current.isNullOrBlank() && current != staleToken) {
            return current
        }
        synchronized(tokenRefreshLock) {
            val recheck = oauthToken
            if (!staleToken.isNullOrBlank() && !recheck.isNullOrBlank() && recheck != staleToken) {
                return recheck
            }
            val now = System.currentTimeMillis()
            if (!force && now - lastTokenRefreshAttemptMs < TokenRefreshCooldownMs) {
                return null
            }
            lastTokenRefreshAttemptMs = now
            val refreshed = runCatching { host.refreshSoundCloudToken(staleToken) }
                .getOrNull()
                ?.trim()
                ?.trim('"', '\'')
                ?.takeIf {
                    it.length > 8 &&
                        !it.equals("null", ignoreCase = true) &&
                        !it.equals("undefined", ignoreCase = true) &&
                        it != staleToken
                }
                ?: return null
            oauthToken = refreshed
            host.storage.set(KeyExpired, null)
            host.storage.set(KeyUnreachable, null)
            return refreshed
        }
    }

    override suspend fun verifyAccount(): AccountState {
        var token = oauthToken
        if (token != null) {
            val cachedLabel = host.storage.get(KeyProfileName)?.takeIf { it.isNotBlank() } ?: "SoundCloud"
            var cid = getClientId(forceRefresh = false) ?: getClientId(forceRefresh = true)
            // Never call /me without client_id or falsely expire login when client_id scraping blips offline
            if (cid.isNullOrBlank()) {
                return AccountState.SignedIn(cachedLabel)
            }
            var resp = rawGet("$ApiBase/me?client_id=$cid", oauth = token)
            if (resp.code == 401 || resp.code == 403) {
                val freshCid = getClientId(forceRefresh = true)
                if (!freshCid.isNullOrBlank()) {
                    cid = freshCid
                    resp = rawGet("$ApiBase/me?client_id=$freshCid", oauth = token)
                }
            }
            if (resp.code == 401 && !cid.isNullOrBlank()) {
                val refreshed = tryRefreshOAuthToken(staleToken = token, force = true)
                if (refreshed != null) {
                    token = refreshed
                    resp = rawGet("$ApiBase/me?client_id=$cid", oauth = token)
                }
            }
            if (resp.ok) {
                val obj = parseObj(resp.text)
                val userId = obj?.long("id")?.toString()?.takeIf { it.isNotBlank() }
                val username = obj?.str("username")?.takeIf { it.isNotBlank() } ?: cachedLabel
                val handle = obj?.str("permalink")?.takeIf { it.isNotBlank() }
                val avatar = upgradeArt(obj?.str("avatar_url"))
                val profileUrl = obj?.str("permalink_url")?.takeIf { it.isNotBlank() }
                if (userId != null) host.storage.set(KeyProfileId, userId)
                host.storage.set(KeyProfileName, username)
                host.storage.set(KeyProfileHandle, handle)
                host.storage.set(KeyProfileAvatar, avatar)
                host.storage.set(KeyProfileUrl, profileUrl)
                host.storage.set(KeyExpired, null)
                host.storage.set(KeyUnreachable, null)
                return AccountState.SignedIn(username)
            }
            // Only expire session on confirmed 401 with a valid client_id after silent refresh failed;
            // NEVER wipe stored login on transient 403 Cloudflare challenges, 5xx, or offline errors!
            if (resp.code == 401 && !cid.isNullOrBlank()) {
                val reason = "SoundCloud session expired"
                host.storage.set(KeyExpired, reason)
                return AccountState.Expired(reason)
            }
            return AccountState.SignedIn(cachedLabel)
        }

        val cid = getClientId(forceRefresh = true)
        if (cid == null) {
            val reason = "SoundCloud didn't provide a client ID"
            markUnreachable(reason)
            return AccountState.Expired(reason)
        }
        val resp = apiGet("/charts?kind=trending&genre=soundcloud%3Agenres%3Aall-music&limit=1", useOAuth = false)
        return if (resp != null) {
            host.storage.set(KeyUnreachable, null)
            AccountState.SignedIn("$NO_ACCOUNT_LABEL · server reachable")
        } else {
            val reason = "SoundCloud didn't answer"
            markUnreachable(reason)
            return AccountState.Expired(reason)
        }
    }

    private fun currentUserId(): String? {
        if (oauthToken == null) return null
        host.storage.get(KeyProfileId)?.trim()?.takeIf { it.isNotEmpty() && it.all(Char::isDigit) }?.let { return it }
        val obj = apiGet("/me", useOAuth = true, requireOAuth = true)?.first ?: return null
        val userId = obj.long("id")?.toString()?.takeIf { it.isNotBlank() } ?: return null
        host.storage.set(KeyProfileId, userId)
        obj.str("username")?.takeIf { it.isNotBlank() }?.let { host.storage.set(KeyProfileName, it) }
        obj.str("permalink")?.takeIf { it.isNotBlank() }?.let { host.storage.set(KeyProfileHandle, it) }
        upgradeArt(obj.str("avatar_url"))?.let { host.storage.set(KeyProfileAvatar, it) }
        obj.str("permalink_url")?.takeIf { it.isNotBlank() }?.let { host.storage.set(KeyProfileUrl, it) }
        return userId
    }

    private fun fetchUserPlaylists(limit: Int, userId: String? = null): List<IntegrationPlaylist> {
        val maxItems = limit.coerceIn(1, 50)
        val seen = LinkedHashMap<String, IntegrationPlaylist>()
        val libraryRoot = apiGet("/me/library/all?limit=$maxItems&linked_partitioning=1", useOAuth = true, requireOAuth = true)?.first
        libraryRoot?.arr("collection").orEmpty().forEach { elem ->
            (elem as? JsonObject)?.let(::parseLibraryPlaylist)?.let { seen.putIfAbsent(it.id, it) }
        }
        if (seen.isEmpty()) {
            val uid = userId ?: currentUserId()
            if (uid != null) {
                val ownedRoot = apiGet("/users/$uid/playlists?limit=$maxItems&linked_partitioning=1", useOAuth = true, requireOAuth = true)?.first
                ownedRoot?.arr("collection").orEmpty().forEach { elem ->
                    (elem as? JsonObject)?.let(::parsePlaylist)?.let { seen.putIfAbsent(it.id, it) }
                }
            }
        }
        return seen.values.take(maxItems)
    }

    private fun fetchLikedTracks(limit: Int, userId: String? = null): List<ScTrack> {
        val uid = userId ?: currentUserId() ?: return emptyList()
        val maxItems = limit.coerceIn(1, 50)
        val root = apiGet("/users/$uid/track_likes?limit=$maxItems&linked_partitioning=1", useOAuth = true, requireOAuth = true)?.first
            ?: return emptyList()
        return root.arr("collection").orEmpty().mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            parseTrack(obj.obj("track") ?: obj)
        }
    }

    private fun clearAccountStorage() {
        listOf(KeyOAuthToken, KeyProfileId, KeyProfileName, KeyProfileHandle, KeyProfileAvatar, KeyProfileUrl, KeyExpired)
            .forEach { host.storage.set(it, null) }
    }

    override fun signOut() {
        clearAccountStorage()
        trimMemory()
    }

    override fun trimMemory() {
        matches.clear()
        misses.clear()
        trackPermalinks.clear()
        userPermalinks.clear()
    }

    // ---- SourceModule --------------------------------------------------------------------------

    override suspend fun resolve(track: TrackQuery, picks: Map<String, String>): ResolveResult =
        diagnose(track, picks) {}

    override suspend fun diagnose(
        track: TrackQuery,
        picks: Map<String, String>,
        report: (DiagnosticStep) -> Unit,
    ): ResolveResult {
        val directId = track.videoId
            ?.trim()
            ?.removePrefix("svc:soundcloud:")
            ?.takeIf { it.isNotEmpty() && it.all(Char::isDigit) }
        val key = directId?.let { "id:$it" }
            ?: "${track.title.lowercase(Locale.ROOT)}|${track.artists.joinToString(",").lowercase(Locale.ROOT)}"
        val missedAt = misses[key]
        if (directId == null && missedAt != null && System.currentTimeMillis() - missedAt < MissMemoryMs) {
            report(DiagnosticStep("Find the song", false, "Not on SoundCloud"))
            return ResolveResult.NotFound("Not on SoundCloud")
        }

        report(DiagnosticStep("Find the song", null, "Searching SoundCloud…"))
        var freshlyFetched = false
        val selected = matches[key] ?: run {
            freshlyFetched = true
            if (directId != null) {
                val fetched = apiGet("/tracks/$directId")?.first?.let(::parseTrack)
                if (fetched != null) {
                    host.storage.set(KeyUnreachable, null)
                    if (matches.size > 256) matches.clear()
                    matches[key] = fetched
                    return@run fetched
                }
            }
            val coreTitle = TrackMatcher.core(track.title)
            val leadArtist = track.artists.firstOrNull().orEmpty()
            val primaryQuery = "$coreTitle $leadArtist".trim()
            val queries = buildList {
                if (primaryQuery.isNotEmpty()) add(primaryQuery)
                val rawTitle = track.title.trim()
                if (rawTitle.isNotEmpty() && !rawTitle.equals(primaryQuery, ignoreCase = true)) add(rawTitle)
                if (coreTitle.isNotEmpty() && !coreTitle.equals(primaryQuery, ignoreCase = true) && !coreTitle.equals(rawTitle, ignoreCase = true)) {
                    add(coreTitle)
                }
            }
            if (queries.isEmpty()) {
                report(DiagnosticStep("Find the song", false, "Missing track title"))
                return ResolveResult.NotFound("Missing track title")
            }
            var answeredAny = false
            var best: ScTrack? = null
            val seenIds = HashSet<Long>()
            val allParsed = mutableListOf<ScTrack>()
            for (q in queries) {
                val result = apiGet("/search/tracks?q=${enc(q)}&limit=25") ?: continue
                answeredAny = true
                host.storage.set(KeyUnreachable, null)
                val parsed = result.first.arr("collection").orEmpty()
                    .mapNotNull { (it as? JsonObject)?.let(::parseTrack) }
                    .filter { seenIds.add(it.id) }
                allParsed += parsed
                val pool = allParsed.filter { !it.isPreviewOnly }.ifEmpty { allParsed }
                best = TrackMatcher.ranked(track, pool.map { it.catalog }).firstOrNull()
                    ?.let { scored -> pool.firstOrNull { it.catalog === scored.track } }
                if (best != null) break
            }
            if (!answeredAny) {
                report(DiagnosticStep("Find the song", false, "SoundCloud didn't answer"))
                markUnreachable("SoundCloud didn't answer")
                return ResolveResult.Unavailable("SoundCloud didn't answer")
            }
            if (best == null && allParsed.isNotEmpty()) {
                val pool = allParsed.filter { !it.isPreviewOnly }.ifEmpty { allParsed }
                val targetTitle = TrackMatcher.core(track.title)
                val targetDur = track.durationMs?.takeIf { it > 0L }
                best = pool.mapNotNull { cand ->
                    val titleSim = TrackMatcher.titleSimilarity(targetTitle, TrackMatcher.core(cand.catalog.title))
                    if (titleSim < 0.72f) return@mapNotNull null
                    val durOk = targetDur == null || cand.catalog.durationMs == null ||
                        kotlin.math.abs(targetDur - cand.catalog.durationMs!!) <= 12_000L
                    if (!durOk) return@mapNotNull null
                    cand to titleSim
                }.maxByOrNull { it.second }?.first
            }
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

        val stream = resolveStream(selected, picks[ChoiceFormat] ?: OptionAuto, freshTrack = freshlyFetched)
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

    private fun resolveStream(
        initial: ScTrack,
        formatPref: String,
        freshTrack: Boolean = false,
    ): ResolvedScStream? {
        val hasFreshMedia = freshTrack && initial.transcodings.isNotEmpty() && !initial.trackAuthorization.isNullOrBlank()
        val fetched = if (hasFreshMedia) null else apiGet("/tracks/${initial.id}")
        val trackObj = fetched?.first
        val clientId = fetched?.second ?: getClientId(forceRefresh = false) ?: return null
        val transcodings = trackObj?.obj("media")?.arr("transcodings")
            ?.mapNotNull { it as? JsonObject }
            ?.takeIf { it.isNotEmpty() }
            ?: initial.transcodings
        val auth = trackObj?.str("track_authorization") ?: initial.trackAuthorization
        val ordered = orderTranscodings(transcodings, formatPref)
        // Modern SoundCloud tracks expose abr_sq (audio/mpegurl) entries that consistently return HTTP 404;
        // never probe dead ABR endpoints when working progressive/HLS transcodings exist.
        val nonAbr = ordered.filterNot { isAbrTranscoding(it) }
        val candidates = nonAbr.ifEmpty { ordered }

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
        val maxItems = limit.coerceIn(1, 50)
        getClientId(forceRefresh = false)
        val deadlineMs = System.currentTimeMillis() + 3_500L
        val tracksFut = asyncIo {
            val tracksObj = apiGet("/search/tracks?q=${enc(cleaned)}&limit=$maxItems")?.first
            tracksObj?.arr("collection").orEmpty()
                .mapNotNull { (it as? JsonObject)?.let(::parseTrack)?.toIntegrationTrack() }
        }
        val usersFut = asyncIo {
            val usersObj = apiGet("/search/users?q=${enc(cleaned)}&limit=${maxItems.coerceAtMost(15)}")?.first
            usersObj?.arr("collection").orEmpty()
                .mapNotNull { (it as? JsonObject)?.let(::parseUser) }
        }
        val playlistsFut = asyncIo {
            val playlistsObj = apiGet("/search/playlists_without_albums?q=${enc(cleaned)}&limit=${maxItems.coerceAtMost(20)}")?.first
            playlistsObj?.arr("collection").orEmpty()
                .mapNotNull { elem -> (elem as? JsonObject)?.let(::parsePlaylist) }
        }
        val tracks = tracksFut.awaitUntil(deadlineMs).orEmpty()
        val artists = usersFut.awaitUntil(deadlineMs).orEmpty()
        val playlists = playlistsFut.awaitUntil(deadlineMs).orEmpty()
        return IntegrationSearchResult(tracks = tracks, artists = artists, playlists = playlists)
    }

    override suspend fun playlists(limit: Int): List<IntegrationPlaylist> {
        if (oauthToken == null) return emptyList()
        val maxItems = limit.coerceIn(1, 50)
        val result = mutableListOf(
            IntegrationPlaylist(
                id = LikedId,
                name = "Liked on SoundCloud",
                shareUrl = "https://soundcloud.com/you/likes",
                isLiked = true,
            ),
        )
        result += fetchUserPlaylists(maxItems)
        return result
    }

    override suspend fun playlistTracks(playlist: IntegrationPlaylist): List<IntegrationTrack> {
        val maxTracks = if (playlist.description == HOME_PREVIEW_MARKER) 25 else Int.MAX_VALUE
        if (playlist.isLiked) {
            if (oauthToken == null) return emptyList()
            val limit = if (maxTracks < Int.MAX_VALUE) maxTracks else 50
            return fetchLikedTracks(limit).map { it.toIntegrationTrack() }
        }
        val cleanId = playlist.id.trim()
        val path = if (cleanId.startsWith("soundcloud:system-playlists:")) {
            "/system-playlists/${enc(cleanId)}"
        } else {
            "/playlists/$cleanId"
        }
        val (root, activeClientId) = apiGet(path, useOAuth = true) ?: return emptyList()
        return hydratePlaylistTracks(root, activeClientId, maxTracks)
    }

    override suspend fun listeningHistory(limit: Int): List<IntegrationHistoryEntry> {
        if (oauthToken == null) return emptyList()
        val maxItems = limit.coerceIn(1, 50)
        val root = apiGet("/me/play-history/tracks?limit=$maxItems", useOAuth = true, requireOAuth = true)?.first
            ?: return emptyList()
        return root.arr("collection").orEmpty().mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val trackObj = obj.obj("track") ?: obj
            val parsed = parseTrack(trackObj) ?: return@mapNotNull null
            val playedAt = obj.long("played_at")
            IntegrationHistoryEntry(
                track = parsed.toIntegrationTrack().copy(playedAtMs = playedAt),
                playedAtMs = playedAt,
            )
        }
    }

    override suspend fun topStats(timeRange: String, limit: Int): IntegrationTopStats {
        if (oauthToken == null) return IntegrationTopStats(timeRange)
        val maxItems = limit.coerceIn(1, 50)
        val uid = currentUserId()
        val deadlineMs = System.currentTimeMillis() + 3_000L
        val histFut = asyncIo {
            val hist = apiGet("/me/play-history/tracks?limit=30", useOAuth = true, requireOAuth = true)?.first
            hist?.arr("collection").orEmpty().mapNotNull { elem ->
                val obj = elem as? JsonObject ?: return@mapNotNull null
                parseTrack(obj.obj("track") ?: obj)
            }
        }
        val likesFut = asyncIo {
            fetchLikedTracks(limit = 30, userId = uid)
        }
        val combined = mutableListOf<ScTrack>()
        combined += histFut.awaitUntil(deadlineMs).orEmpty()
        combined += likesFut.awaitUntil(deadlineMs).orEmpty()
        if (combined.isEmpty()) {
            runCatching {
                val stream = apiGet("/stream?limit=25", useOAuth = true, requireOAuth = true)?.first
                stream?.arr("collection").orEmpty().forEach { elem ->
                    val obj = elem as? JsonObject ?: return@forEach
                    parseTrack(obj.obj("track") ?: obj)?.let { combined += it }
                }
            }
        }
        if (combined.isEmpty()) return IntegrationTopStats(timeRange)

        val uniqueTracks = combined.distinctBy { it.id }
        val topTracks = uniqueTracks.take(maxItems).map { it.toIntegrationTrack() }
        val artistCounts = LinkedHashMap<String, Pair<IntegrationArtist, Int>>()
        for (track in combined) {
            val artistName = track.catalog.artist.trim()
            if (artistName.isBlank() || artistName.equals("Unknown Artist", ignoreCase = true)) continue
            val key = track.userId?.toString() ?: "name:${artistName.lowercase(Locale.ROOT)}"
            val existing = artistCounts[key]
            if (existing != null) {
                artistCounts[key] = existing.first to (existing.second + 1)
            } else {
                artistCounts[key] = IntegrationArtist(
                    id = track.userId?.toString() ?: "name:$artistName",
                    name = artistName,
                    artworkUrl = track.userAvatarUrl ?: track.artworkUrl,
                    shareUrl = track.userPermalinkUrl,
                ) to 1
            }
        }
        val topArtists = artistCounts.values
            .sortedByDescending { it.second }
            .take(maxItems.coerceAtMost(12))
            .map { it.first }
        return IntegrationTopStats(
            timeRange = timeRange,
            topTracks = topTracks,
            topArtists = topArtists,
        )
    }

    override suspend fun personalizedShelves(): List<IntegrationShelf> {
        val shelves = mutableListOf<IntegrationShelf>()
        val seenTitles = HashSet<String>()
        fun addShelf(shelf: IntegrationShelf) {
            val hasContent = shelf.tracks.isNotEmpty() || shelf.playlists.isNotEmpty()
            if (hasContent && seenTitles.add(shelf.title.trim().lowercase(Locale.ROOT))) {
                shelves += shelf
            }
        }

        // Prime client_id (and signed-in user id) once before parallel requests so they reuse cached values without racing
        getClientId(forceRefresh = false)
        val hasOAuth = oauthToken != null
        val uid = if (hasOAuth) currentUserId() else null
        // Single shared wall-clock deadline across all parallel requests so slow endpoints never stall UI
        val deadlineMs = System.currentTimeMillis() + 5_500L

        val histFuture = if (hasOAuth) asyncIo {
            val histRoot = apiGet("/me/play-history/tracks?limit=30", useOAuth = true, requireOAuth = true)?.first
            histRoot?.arr("collection").orEmpty().mapNotNull { elem ->
                val obj = elem as? JsonObject ?: return@mapNotNull null
                parseTrack(obj.obj("track") ?: obj)
            }
        } else null
        val streamFuture = if (hasOAuth) asyncIo {
            val streamRoot = apiGet("/stream?limit=30", useOAuth = true, requireOAuth = true)?.first
            streamRoot?.arr("collection").orEmpty().mapNotNull { elem ->
                val obj = elem as? JsonObject ?: return@mapNotNull null
                parseTrack(obj.obj("track") ?: obj)
            }
        } else null
        val likesFuture = if (hasOAuth && uid != null) asyncIo {
            fetchLikedTracks(limit = 30, userId = uid)
        } else null
        val playlistsFuture = if (hasOAuth) asyncIo {
            fetchUserPlaylists(limit = 25, userId = uid)
        } else null
        val mixedFuture = asyncIo {
            parseSelectionShelves(
                root = apiGet("/mixed-selections?limit=12", useOAuth = true)?.first,
                idPrefix = "sc_mixed",
                subtitle = "SoundCloud",
            )
        }
        val chartSelectionsFuture = asyncIo {
            parseSelectionShelves(
                root = apiGet("/charts/selections", useOAuth = true)?.first,
                idPrefix = "sc_charts_sel",
                subtitle = "SoundCloud Charts",
            )
        }
        val trendingChartFuture = asyncIo {
            val root = apiGet(
                "/charts?kind=trending&genre=${enc("soundcloud:genres:all-music")}&limit=25&linked_partitioning=1",
                useOAuth = true,
            )?.first
            val tracks = root?.arr("collection").orEmpty().mapNotNull { elem ->
                val obj = elem as? JsonObject ?: return@mapNotNull null
                parseTrack(obj.obj("track") ?: obj)?.toIntegrationTrack()
            }
            if (tracks.isEmpty()) null else IntegrationShelf(
                id = "sc_trending",
                title = "Trending on SoundCloud",
                subtitle = "SoundCloud Charts",
                kind = "tracks",
                tracks = tracks,
            )
        }
        // SoundCloud retired genre-specific /charts?kind=top|trending&genre=... endpoints (HTTP 404);
        // use the live /system-playlists/soundcloud:system-playlists:trending-by-genre:* feeds instead.
        val systemGenreSpecs = listOf(
            Triple("sc_all_genres", "All Genres Trending", "soundcloud:system-playlists:trending-by-genre:all-genres"),
            Triple("sc_edm", "Electronic & Remix Trending", "soundcloud:system-playlists:trending-by-genre:electronic"),
            Triple("sc_pop", "Pop Trending on SoundCloud", "soundcloud:system-playlists:trending-by-genre:pop"),
            Triple("sc_hiphop", "Hip-Hop Trending", "soundcloud:system-playlists:trending-by-genre:hip-hop"),
            Triple("sc_trap", "Trap & Bass Trending", "soundcloud:system-playlists:trending-by-genre:trap"),
        )
        val systemGenreFutures = systemGenreSpecs.map { (id, title, urn) ->
            asyncIo {
                val (root, activeClientId) = apiGet("/system-playlists/${enc(urn)}", useOAuth = true) ?: return@asyncIo null
                val tracks = hydratePlaylistTracks(root, activeClientId, maxTracks = 25)
                if (tracks.isEmpty()) null else IntegrationShelf(
                    id = id,
                    title = title,
                    subtitle = "SoundCloud Trending",
                    kind = "tracks",
                    tracks = tracks,
                )
            }
        }

        if (hasOAuth) {
            val histTracks = histFuture?.awaitUntil(deadlineMs).orEmpty()
            val streamTracks = streamFuture?.awaitUntil(deadlineMs).orEmpty()
            val likedTracks = likesFuture?.awaitUntil(deadlineMs).orEmpty()
            val pls = playlistsFuture?.awaitUntil(deadlineMs).orEmpty()

            if (histTracks.isNotEmpty()) {
                addShelf(
                    IntegrationShelf(
                        id = "sc_recent",
                        title = "Recently Played on SoundCloud",
                        subtitle = "Picked up from your SoundCloud listening",
                        kind = "tracks",
                        tracks = histTracks.map { it.toIntegrationTrack() },
                    ),
                )
            }
            if (streamTracks.isNotEmpty()) {
                addShelf(
                    IntegrationShelf(
                        id = "sc_stream",
                        title = "SoundCloud Feed",
                        subtitle = "Latest from people you follow",
                        kind = "tracks",
                        tracks = streamTracks.map { it.toIntegrationTrack() },
                    ),
                )
            }
            if (likedTracks.isNotEmpty()) {
                addShelf(
                    IntegrationShelf(
                        id = "sc_liked",
                        title = "Liked on SoundCloud",
                        subtitle = "Your saved favorites",
                        kind = "tracks",
                        tracks = likedTracks.map { it.toIntegrationTrack() },
                    ),
                )
            }
            if (pls.isNotEmpty()) {
                addShelf(
                    IntegrationShelf(
                        id = "sc_playlists",
                        title = "Your SoundCloud Playlists",
                        subtitle = "From your SoundCloud library",
                        kind = "playlists",
                        playlists = pls,
                    ),
                )
            }
        }

        mixedFuture.awaitUntil(deadlineMs).orEmpty().forEach(::addShelf)
        trendingChartFuture.awaitUntil(deadlineMs)?.let(::addShelf)
        systemGenreFutures.forEach { fut -> fut.awaitUntil(deadlineMs)?.let(::addShelf) }
        chartSelectionsFuture.awaitUntil(deadlineMs).orEmpty().forEach(::addShelf)
        return shelves
    }

    private fun parseSelectionShelves(
        root: JsonObject?,
        idPrefix: String,
        subtitle: String,
    ): List<IntegrationShelf> = root?.arr("collection").orEmpty().mapIndexedNotNull { idx, selEl ->
        val sel = selEl as? JsonObject ?: return@mapIndexedNotNull null
        val title = sel.str("title")?.takeIf { it.isNotBlank() } ?: return@mapIndexedNotNull null
        val pls = sel.obj("items")?.arr("collection").orEmpty().mapNotNull { itemEl ->
            (itemEl as? JsonObject)?.let(::parsePlaylist)
        }
        if (pls.isEmpty()) null else IntegrationShelf(
            id = "${idPrefix}_$idx",
            title = title,
            subtitle = subtitle,
            kind = "playlists",
            playlists = pls,
        )
    }

    override suspend fun recommendations(
        seedTracks: List<String>,
        seedArtists: List<String>,
        limit: Int,
    ): List<IntegrationTrack> {
        val maxItems = limit.coerceIn(1, 30)
        val collected = LinkedHashMap<Long, ScTrack>()
        val excludedIds = HashSet<Long>()

        fun addParsed(items: List<ScTrack>) {
            val pool = items.filter { !it.isPreviewOnly }.ifEmpty { items }
            for (t in pool) {
                if (t.id !in excludedIds) {
                    collected.putIfAbsent(t.id, t)
                }
            }
        }

        for (rawSeed in seedTracks.take(3)) {
            if (collected.size >= maxItems) break
            val cleaned = rawSeed.trim()
            if (cleaned.isEmpty()) continue
            val numericId = cleaned.substringAfterLast(':').trim().takeIf { it.isNotEmpty() && it.all(Char::isDigit) }
            if (numericId != null) {
                numericId.toLongOrNull()?.let { excludedIds += it }
                val root = apiGet("/tracks/$numericId/related?limit=$maxItems", useOAuth = true)?.first
                val parsed = root?.arr("collection").orEmpty().mapNotNull { (it as? JsonObject)?.let(::parseTrack) }
                addParsed(parsed)
            } else {
                val queryText = cleaned.removePrefix("query:").trim()
                if (queryText.isEmpty()) continue
                val searchRoot = apiGet("/search/tracks?q=${enc(queryText)}&limit=10", useOAuth = true)?.first
                val found = searchRoot?.arr("collection").orEmpty().mapNotNull { (it as? JsonObject)?.let(::parseTrack) }
                val anchor = found.firstOrNull { !it.isPreviewOnly } ?: found.firstOrNull()
                if (anchor != null) {
                    excludedIds += anchor.id
                    val relRoot = apiGet("/tracks/${anchor.id}/related?limit=$maxItems", useOAuth = true)?.first
                    val related = relRoot?.arr("collection").orEmpty().mapNotNull { (it as? JsonObject)?.let(::parseTrack) }
                    addParsed(related)
                    if (collected.size < maxItems) addParsed(found)
                }
            }
        }

        for (rawArtist in seedArtists.take(2)) {
            if (collected.size >= maxItems) break
            val cleaned = rawArtist.trim()
            if (cleaned.isEmpty()) continue
            val numericUserId = cleaned.substringAfterLast(':').trim().takeIf { it.isNotEmpty() && it.all(Char::isDigit) }
            if (numericUserId != null) {
                val root = apiGet("/users/$numericUserId/tracks?limit=$maxItems", useOAuth = true)?.first
                val parsed = root?.arr("collection").orEmpty().mapNotNull { (it as? JsonObject)?.let(::parseTrack) }
                addParsed(parsed)
            } else {
                val artistName = cleaned.removePrefix("name:").trim()
                if (artistName.isEmpty()) continue
                val root = apiGet("/search/tracks?q=${enc(artistName)}&limit=$maxItems", useOAuth = true)?.first
                val parsed = root?.arr("collection").orEmpty().mapNotNull { (it as? JsonObject)?.let(::parseTrack) }
                addParsed(parsed)
            }
        }

        return collected.values.take(maxItems).map { it.toIntegrationTrack() }
    }

    override suspend fun resolveLink(url: String): ResolvedLinkResult? {
        val trimmed = url.trim()
        val hostName = runCatching { URI(trimmed).host?.lowercase(Locale.ROOT) }.getOrNull() ?: return null
        val allowed = hostName == "soundcloud.com" ||
            hostName.endsWith(".soundcloud.com") ||
            hostName == "on.soundcloud.com"
        if (!allowed) return null

        // Fast-path canonical SoundCloud track ID URL: https://api-v2.soundcloud.com/tracks/<id> or https://soundcloud.com/tracks/<id>
        TrackUrlIdRegex.find(trimmed)?.groupValues?.getOrNull(1)?.let { directTrackId ->
            val track = apiGet("/tracks/$directTrackId")?.first?.let(::parseTrack) ?: return null
            return ResolvedLinkResult(
                kind = "track",
                id = track.id.toString(),
                name = track.catalog.title,
                ownerName = track.catalog.artist,
                ownerUrl = track.userPermalinkUrl,
                artworkUrl = track.artworkUrl,
                shareUrl = track.permalinkUrl,
                tracks = listOf(track.toIntegrationTrack()),
            )
        }

        // Fast-path canonical SoundCloud user/uploader URL: https://soundcloud.com/users/<numericId>
        UserUrlIdRegex.find(trimmed)?.groupValues?.getOrNull(1)?.let { directUserId ->
            return resolveUserProfile(userObjOpt = null, userId = directUserId)
        }

        val (root, activeClientId) = apiGet("/resolve?url=${enc(trimmed)}") ?: return null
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
                    shareUrl = track.permalinkUrl ?: trimmed,
                    tracks = listOf(track.toIntegrationTrack()),
                )
            }
            "playlist", "system-playlist" -> {
                val id = root.long("id")?.toString()
                    ?: root.str("id")?.takeIf { it.isNotBlank() }
                    ?: root.str("urn")?.takeIf { it.isNotBlank() }
                val name = root.str("title")?.takeIf { it.isNotBlank() } ?: "SoundCloud Playlist"
                val owner = root.obj("user")
                val tracks = hydratePlaylistTracks(root, activeClientId)
                ResolvedLinkResult(
                    kind = "playlist",
                    id = id,
                    name = name,
                    ownerName = owner?.str("username"),
                    ownerAvatarUrl = upgradeArt(owner?.str("avatar_url")),
                    ownerUrl = owner?.str("permalink_url"),
                    artworkUrl = upgradeArt(root.str("artwork_url") ?: root.str("calculated_artwork_url"))
                        ?: tracks.firstOrNull()?.artworkUrl,
                    shareUrl = root.str("permalink_url") ?: trimmed,
                    tracks = tracks,
                )
            }
            "user" -> {
                val uid = root.long("id")?.toString() ?: return null
                resolveUserProfile(userObjOpt = root, userId = uid)
            }
            else -> null
        }
    }

    private fun resolveUserProfile(userObjOpt: JsonObject?, userId: String): ResolvedLinkResult? {
        getClientId(forceRefresh = false)
        val deadlineMs = System.currentTimeMillis() + 4_000L
        val userFut = if (userObjOpt != null) null else asyncIo {
            apiGet("/users/$userId", useOAuth = true)?.first
        }
        val topTracksFut = asyncIo {
            val root = apiGet("/users/$userId/toptracks?limit=25&linked_partitioning=1", useOAuth = true)?.first
            root?.arr("collection").orEmpty().mapNotNull { (it as? JsonObject)?.let(::parseTrack) }
        }
        val uploadsFut = asyncIo {
            val root = apiGet("/users/$userId/tracks?limit=40&linked_partitioning=1", useOAuth = true)?.first
            root?.arr("collection").orEmpty().mapNotNull { (it as? JsonObject)?.let(::parseTrack) }
        }
        val userObj = userObjOpt ?: userFut?.awaitUntil(deadlineMs)
        val topTracks = topTracksFut.awaitUntil(deadlineMs).orEmpty()
        val uploads = uploadsFut.awaitUntil(deadlineMs).orEmpty()
        val combined = LinkedHashMap<Long, ScTrack>()
        topTracks.forEach { combined.putIfAbsent(it.id, it) }
        uploads.forEach { combined.putIfAbsent(it.id, it) }
        val tracks = combined.values.map { it.toIntegrationTrack() }
        if (userObj == null && tracks.isEmpty()) return null

        val name = userObj?.str("username")?.takeIf { it.isNotBlank() }
            ?: userObj?.str("full_name")?.takeIf { it.isNotBlank() }
            ?: tracks.firstOrNull()?.artist?.takeIf { it.isNotBlank() }
            ?: "SoundCloud"
        val avatar = upgradeArt(userObj?.str("avatar_url")) ?: tracks.firstOrNull()?.artworkUrl
        val banner = userObj?.obj("visuals")?.arr("visuals")?.firstOrNull()
            ?.let { (it as? JsonObject)?.str("visual_url") }
            ?.takeIf { it.isNotBlank() }
        val bio = userObj?.str("description")?.trim()?.takeIf { it.isNotBlank() }
        val followers = userObj?.long("followers_count")
        val trackCount = userObj?.int("track_count")
        val statsText = listOfNotNull(
            followers?.takeIf { it > 0L }?.let { "${formatCompactCount(it)} followers" },
            trackCount?.takeIf { it > 0 }?.let { "$it tracks" },
        ).joinToString(" · ")
        val permalink = userObj?.str("permalink_url")?.takeIf { it.isNotBlank() }
            ?: "https://soundcloud.com/users/$userId"

        return ResolvedLinkResult(
            kind = "artist",
            id = userId,
            name = name,
            ownerName = bio,
            ownerAvatarUrl = banner,
            ownerUrl = statsText.ifBlank { null },
            artworkUrl = avatar,
            shareUrl = permalink,
            tracks = tracks,
        )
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
        val leadArtist = artists.firstOrNull().orEmpty()
        val coreTitle = TrackMatcher.core(title)
        val rawTitle = title.trim()
        val queries = buildList {
            val coreQuery = "$coreTitle $leadArtist".trim()
            if (coreQuery.isNotEmpty()) add(coreQuery)
            val rawQuery = "$rawTitle $leadArtist".trim()
            if (rawQuery.isNotEmpty() && !rawQuery.equals(coreQuery, ignoreCase = true)) add(rawQuery)
            if (rawTitle.isNotEmpty() && !rawTitle.equals(coreQuery, ignoreCase = true) && !rawTitle.equals(rawQuery, ignoreCase = true)) {
                add(rawTitle)
            }
        }
        var bestTrack: ScTrack? = null
        var bestScore = 0f
        for (q in queries) {
            val root = apiGet("/search/tracks?q=${enc(q)}&limit=10")?.first ?: continue
            val candidates = root.arr("collection").orEmpty()
                .mapNotNull { (it as? JsonObject)?.let(::parseTrack) }
                .filter { isPublicTrackPermalink(it.permalinkUrl) }
            val top = candidates.maxByOrNull { TrackMatcher.score(query, it.catalog) } ?: continue
            val score = TrackMatcher.score(query, top.catalog)
            if (score > bestScore) {
                bestScore = score
                bestTrack = top
            }
            if (bestScore >= 0.78f) break
        }
        return bestTrack?.takeIf { bestScore >= 0.72f }?.permalinkUrl
    }

    override fun shareUrlFor(kind: String, id: String): String? = when (kind.lowercase(Locale.ROOT)) {
        // SoundCloud's /tracks/<id> URL returns 404 on web; only return a real cached permalink_url
        "track" -> trackPermalinks[id]?.takeIf(::isPublicTrackPermalink)
        "artist", "user" -> userPermalinks[id]
            ?: id.takeIf { it.isNotBlank() && it.all(Char::isDigit) }?.let { "https://soundcloud.com/users/$it" }
        else -> null
    }

    // ---- HTTP & client_id discovery ------------------------------------------------------------

    private fun hydratePlaylistTracks(
        root: JsonObject,
        activeClientId: String,
        maxTracks: Int = Int.MAX_VALUE,
    ): List<IntegrationTrack> {
        val rawTracks = root.arr("tracks")?.mapNotNull { it as? JsonObject }.orEmpty()
            .let { list -> if (maxTracks < Int.MAX_VALUE) list.take(maxTracks) else list }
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
            val tok = oauthToken
            missingIds.chunked(50).forEach { chunk ->
                val resp = rawGet("$ApiBase/tracks?ids=${chunk.joinToString(",")}&client_id=$activeClientId", oauth = tok)
                if (resp.ok) {
                    val arr = runCatching { json.parseToJsonElement(resp.text) as? JsonArray }.getOrNull().orEmpty()
                    arr.mapNotNull { (it as? JsonObject)?.let(::parseTrack) }
                        .forEach { ready[it.id] = it }
                }
            }
        }
        return orderedIds.mapNotNull { tid -> ready[tid]?.toIntegrationTrack() }
    }

    private fun apiGet(
        pathAndQuery: String,
        useOAuth: Boolean = true,
        requireOAuth: Boolean = false,
    ): Pair<JsonObject, String>? {
        val initialId = getClientId(forceRefresh = false) ?: return null
        val sep = if ("?" in pathAndQuery) "&" else "?"
        val token = if (useOAuth) oauthToken else null
        if (requireOAuth && token == null) return null

        val first = rawGet("$ApiBase$pathAndQuery${sep}client_id=$initialId", oauth = token)
        if (first.ok) {
            return (parseObj(first.text) ?: return null) to initialId
        }
        if (first.code == 401 || first.code == 403) {
            val freshId = getClientId(forceRefresh = true) ?: initialId
            var activeToken = token

            // 1. Retry with refreshed client_id while keeping user OAuth intact
            if (freshId != initialId) {
                val retryWithCid = rawGet("$ApiBase$pathAndQuery${sep}client_id=$freshId", oauth = activeToken)
                if (retryWithCid.ok) {
                    return (parseObj(retryWithCid.text) ?: return null) to freshId
                }
            }

            // 2. On 401 with an active user token, silently refresh rotated OAuth token from WebView/cookies
            if (first.code == 401 && activeToken != null) {
                val refreshed = tryRefreshOAuthToken(staleToken = activeToken)
                if (refreshed != null) {
                    activeToken = refreshed
                    val retryWithFreshToken = rawGet("$ApiBase$pathAndQuery${sep}client_id=$freshId", oauth = activeToken)
                    if (retryWithFreshToken.ok) {
                        return (parseObj(retryWithFreshToken.text) ?: return null) to freshId
                    }
                }
            }

            // 3. For public endpoints, gracefully fall back to anonymous request without touching saved login
            if (!requireOAuth && token != null) {
                val publicRetry = rawGet("$ApiBase$pathAndQuery${sep}client_id=$freshId", oauth = null)
                if (publicRetry.ok) {
                    return (parseObj(publicRetry.text) ?: return null) to freshId
                }
            }
        }
        return null
    }

    private fun rawGet(url: String, oauth: String? = null): HttpResponse {
        val headers = if (!oauth.isNullOrBlank()) {
            ApiHeaders + ("Authorization" to "OAuth $oauth")
        } else {
            ApiHeaders
        }
        return runCatching { host.http(HttpRequest(url = url, headers = headers)) }
            .getOrElse { HttpResponse(599, ByteArray(0)) }
    }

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
        // SoundCloud places client_id in its later asset bundles, so scan backwards through all bundles
        for (url in scripts.asReversed()) {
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
        val userId: Long? = null,
        val userAvatarUrl: String? = null,
        val userPermalinkUrl: String? = null,
    ) {
        fun toIntegrationTrack() = IntegrationTrack(
            id = id.toString(),
            title = catalog.title,
            artist = catalog.artist,
            album = catalog.album,
            durationMs = catalog.durationMs,
            artworkUrl = artworkUrl,
            shareUrl = permalinkUrl?.takeIf(::isPublicTrackPermalink),
            sourceId = "soundcloud:track:$id",
            artistId = userId?.toString(),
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
        val permalinkUrl = item.str("permalink_url")?.takeIf { it.isNotBlank() }
        val userId = user?.long("id")
        val userPermalinkUrl = user?.str("permalink_url")?.takeIf { it.isNotBlank() }
        if (isPublicTrackPermalink(permalinkUrl)) {
            if (trackPermalinks.size > 1024) trackPermalinks.clear()
            trackPermalinks[id.toString()] = permalinkUrl!!
        }
        if (userId != null && !userPermalinkUrl.isNullOrBlank() && !UserUrlIdRegex.containsMatchIn(userPermalinkUrl)) {
            if (userPermalinks.size > 1024) userPermalinks.clear()
            userPermalinks[userId.toString()] = userPermalinkUrl
        }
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
            permalinkUrl = permalinkUrl,
            trackAuthorization = item.str("track_authorization")?.takeIf { it.isNotBlank() },
            transcodings = transcodings,
            isPreviewOnly = !hasFull,
            userId = userId,
            userAvatarUrl = upgradeArt(user?.str("avatar_url")),
            userPermalinkUrl = userPermalinkUrl,
        )
    }

    private fun parseUser(item: JsonObject): IntegrationArtist? {
        val id = item.long("id")?.toString() ?: return null
        val name = item.str("username")?.takeIf { it.isNotBlank() }
            ?: item.str("full_name")?.takeIf { it.isNotBlank() }
            ?: return null
        val cityCountry = listOfNotNull(
            item.str("city")?.takeIf { it.isNotBlank() },
            item.str("country_code")?.takeIf { it.isNotBlank() },
        ).joinToString(", ")
        val followersText = item.long("followers_count")?.takeIf { it > 0L }?.let { "${formatCompactCount(it)} followers" }
        val trackCountText = item.int("track_count")?.takeIf { it > 0 }?.let { "$it tracks" }
        val tags = listOfNotNull(followersText, trackCountText, cityCountry.takeIf { it.isNotBlank() })
        val userPermalink = item.str("permalink_url")?.takeIf { it.isNotBlank() }
        if (userPermalink != null && !UserUrlIdRegex.containsMatchIn(userPermalink)) {
            if (userPermalinks.size > 1024) userPermalinks.clear()
            userPermalinks[id] = userPermalink
        }
        return IntegrationArtist(
            id = id,
            name = name,
            genres = tags,
            followers = item.long("followers_count"),
            artworkUrl = upgradeArt(item.str("avatar_url")),
            shareUrl = userPermalink ?: "https://soundcloud.com/users/$id",
        )
    }

    private fun formatCompactCount(count: Long): String = when {
        count >= 1_000_000L -> String.format(Locale.US, "%.1f", count / 1_000_000.0).removeSuffix(".0") + "M"
        count >= 1_000L -> String.format(Locale.US, "%.1f", count / 1_000.0).removeSuffix(".0") + "K"
        else -> count.toString()
    }

    private fun parseLibraryPlaylist(item: JsonObject): IntegrationPlaylist? {
        val unwrapped = item.obj("playlist") ?: item.obj("system_playlist") ?: item
        return parsePlaylist(unwrapped)
    }

    private fun parsePlaylist(item: JsonObject): IntegrationPlaylist? {
        val id = item.long("id")?.toString()
            ?: item.str("id")?.takeIf { it.isNotBlank() }
            ?: item.str("urn")?.takeIf { it.isNotBlank() }
            ?: return null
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
            ownerName = user?.str("username") ?: if (id.startsWith("soundcloud:system-playlists:")) "SoundCloud" else null,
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
        const val LikedId = "soundcloud:liked"
        const val ChoiceFormat = "format"
        const val OptionAuto = "auto"
        const val OptionMp3 = "mp3"
        const val OptionHls = "hls"

        private const val WebUrl = "https://soundcloud.com"
        private const val ApiBase = "https://api-v2.soundcloud.com"
        private const val ClientIdTtlMs = 6L * 60L * 60L * 1000L
        private const val TokenRefreshCooldownMs = 45_000L
        private const val MissMemoryMs = 30L * 60L * 1000L
        private const val UnreachableRetryMs = 10L * 60L * 1000L

        private const val KeyClientId = "sc_client_id"
        private const val KeyClientIdAt = "sc_client_id_at"
        private const val KeyUnreachable = "unreachable"
        private const val KeyUnreachableAt = "unreachable_at"
        private const val KeyOAuthToken = "sc_oauth_token"
        private const val KeyExpired = "expired"
        private const val KeyProfileId = "profile_id"
        private const val KeyProfileName = "profile_name"
        private const val KeyProfileHandle = "profile_handle"
        private const val KeyProfileAvatar = "profile_avatar"
        private const val KeyProfileUrl = "profile_url"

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

        private const val HOME_PREVIEW_MARKER = "__mochy_home_preview__"
        private val TrackUrlIdRegex = Regex("""soundcloud\.com/tracks/(\d+)""", RegexOption.IGNORE_CASE)
        private val UserUrlIdRegex = Regex("""soundcloud\.com/users/(\d+)""", RegexOption.IGNORE_CASE)

        internal fun isPublicTrackPermalink(url: String?): Boolean {
            val trimmed = url?.trim() ?: return false
            return (trimmed.startsWith("https://soundcloud.com/", ignoreCase = true) ||
                trimmed.startsWith("https://m.soundcloud.com/", ignoreCase = true) ||
                trimmed.startsWith("https://on.soundcloud.com/", ignoreCase = true)) &&
                !TrackUrlIdRegex.containsMatchIn(trimmed)
        }
        private val ScriptRegex = Regex("""https://a-v2\.sndcdn\.com/assets/[^"'\s<>]+\.js""")
        private val ClientIdRegex = Regex("""client_id\s*[:=]\s*["']([a-zA-Z0-9]{32})["']""")
        private val ClientIdQueryRegex = Regex("""client_id=([a-zA-Z0-9]{32})""")

        internal fun extractClientId(text: String): String? {
            if (text.isBlank()) return null
            return ClientIdRegex.find(text)?.groupValues?.getOrNull(1)
                ?: ClientIdQueryRegex.find(text)?.groupValues?.getOrNull(1)
        }

        internal fun isAbrTranscoding(tr: JsonObject): Boolean {
            val fmt = tr["format"] as? JsonObject
            val rawMime = (fmt?.get("mime_type") as? JsonPrimitive)?.contentOrNull?.lowercase(Locale.ROOT).orEmpty()
            val baseMime = rawMime.substringBefore(";").trim()
            val preset = (tr["preset"] as? JsonPrimitive)?.contentOrNull?.lowercase(Locale.ROOT).orEmpty()
            return baseMime == "audio/mpegurl" || preset.startsWith("abr_")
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
                val isAbr = isAbrTranscoding(tr)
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
