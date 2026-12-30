package com.mochyy.mochymusic.module.spotify

import com.mochyy.mochymusic.module.AccountState
import com.mochyy.mochymusic.module.CatalogTrack
import com.mochyy.mochymusic.module.DiagnosticStep
import com.mochyy.mochymusic.module.HttpRequest
import com.mochyy.mochymusic.module.HttpResponse
import com.mochyy.mochymusic.module.IntegrationAlbum
import com.mochyy.mochymusic.module.IntegrationArtist
import com.mochyy.mochymusic.module.IntegrationCapability
import com.mochyy.mochymusic.module.IntegrationPlaylist
import com.mochyy.mochymusic.module.IntegrationProfile
import com.mochyy.mochymusic.module.IntegrationSearchResult
import com.mochyy.mochymusic.module.IntegrationShelf
import com.mochyy.mochymusic.module.IntegrationTopStats
import com.mochyy.mochymusic.module.IntegrationTrack
import com.mochyy.mochymusic.module.LicenseServer
import com.mochyy.mochymusic.module.LyricsModule
import com.mochyy.mochymusic.module.MatchedTrack
import com.mochyy.mochymusic.module.ModuleChoice
import com.mochyy.mochymusic.module.ModuleFeature
import com.mochyy.mochymusic.module.ModuleHost
import com.mochyy.mochymusic.module.ModuleIdentity
import com.mochyy.mochymusic.module.ModuleInfo
import com.mochyy.mochymusic.module.ResolveResult
import com.mochyy.mochymusic.module.ResolvedLinkResult
import com.mochyy.mochymusic.module.ServiceHeaders
import com.mochyy.mochymusic.module.ServiceIds
import com.mochyy.mochymusic.module.ServiceIntegrationModule
import com.mochyy.mochymusic.module.SignInSpec
import com.mochyy.mochymusic.module.SourceModule
import com.mochyy.mochymusic.module.SourceStream
import com.mochyy.mochymusic.module.StreamDrm
import com.mochyy.mochymusic.module.StreamFormat
import com.mochyy.mochymusic.module.StreamOption
import com.mochyy.mochymusic.module.TrackMatcher
import com.mochyy.mochymusic.module.TrackQuery
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.io.IOException
import java.math.BigInteger
import java.net.URI
import java.net.URLEncoder
import java.time.Instant
import java.time.OffsetDateTime
import java.util.Base64
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** spotify for widevine audio streaming, importing, search, canvas, and synced color lyrics through your session */
class SpotifyModule : SourceModule, ServiceIntegrationModule, LyricsModule, ModuleIdentity {

    override val info = ModuleInfo(
        id = Id,
        name = "Spotify",
        version = "3.6.4",
        description = "Stream Spotify Widevine audio (AAC 256 / 128), import playlists, liked songs and albums, browse personalized Spotify home shelves & recommendations, search Spotify, use Spotify canvas, and fetch Spotify synced lyrics",
    )

    override val adds: Set<ModuleFeature> = setOf(ModuleFeature.AudioSource, ModuleFeature.Integration, ModuleFeature.Lyrics)

    override val category: String = "sources"

    override val flairs: List<String> = listOf("Stream", "Import", "Search", "Canvas", "Lyrics")

    // widevine playback, playlists, albums, search, personalized home/top stats/radio, canvas, and links; nothing is written back
    override val integrationCapabilities: Set<IntegrationCapability> = setOf(
        IntegrationCapability.Playback,
        IntegrationCapability.Playlists,
        IntegrationCapability.Albums,
        IntegrationCapability.LikedSongs,
        IntegrationCapability.MadeForYou,
        IntegrationCapability.TopStats,
        IntegrationCapability.Radio,
        IntegrationCapability.Search,
        IntegrationCapability.LinkCopy,
        IntegrationCapability.LinkResolve,
        IntegrationCapability.Canvas,
    )

    override val choices = listOf(
        ModuleChoice(
            id = ChoiceQuality,
            label = "Quality",
            options = listOf(
                StreamOption(OptionAuto, "Auto (AAC 256 / 128)", "Uses AAC 256 on Premium, falls back to AAC 128"),
                StreamOption(OptionAac256, "AAC 256", "High quality Spotify Web Player AAC 256 (Premium)"),
                StreamOption(OptionAac128, "AAC 128", "Standard Spotify Web Player AAC 128 (Free & Premium)"),
            ),
        ),
    )

    override val signIn = SignInSpec(
        startUrl = "https://accounts.spotify.com/login?continue=https%3A%2F%2Fopen.spotify.com%2F",
        origins = listOf(
            "https://accounts.spotify.com",
            "https://open.spotify.com",
            "https://www.spotify.com",
            "https://spotify.com",
            "https://challenge.spotify.com",
            "https://api.spotify.com",
            "https://api-partner.spotify.com",
        ),
        sessionOrigins = setOf("https://open.spotify.com"),
        desktopSite = false,
        title = "Sign in to Spotify",
        subtitle = "Import playlists and use canvas",
    )

    private lateinit var host: ModuleHost
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val anonymousTokens = ConcurrentHashMap.newKeySet<String>()
    private val pathfinderQueries = ConcurrentHashMap<String, SavedQuery>()
    private val matchCache = ConcurrentHashMap<String, CatalogTrack>()
    private val missCache = ConcurrentHashMap<String, Long>()
    private val lyricsCache = ConcurrentHashMap<String, String>()
    private val lyricsMissCache = ConcurrentHashMap<String, Long>()
    private val tokenLock = Any()
    private val clientTokenLock = Any()
    private val ioPool = Executors.newFixedThreadPool(6) { r ->
        Thread(r, "sp-home-io").apply { isDaemon = true }
    }

    private fun <T> asyncIo(block: () -> T): CompletableFuture<T?> =
        CompletableFuture.supplyAsync({ runCatching(block).getOrNull() }, ioPool)

    private fun <T> CompletableFuture<T?>.awaitUntil(deadlineMs: Long): T? {
        val remaining = (deadlineMs - System.currentTimeMillis()).coerceAtLeast(1L)
        return runCatching { get(remaining, TimeUnit.MILLISECONDS) }.getOrNull()
    }
    @Volatile private var cachedAnonToken: String? = null
    @Volatile private var cachedAnonExpiryMs: Long = 0L
    @Volatile private var cachedSpClientHost: String? = null
    @Volatile private var cachedSpClientHostAtMs: Long = 0L
    @Volatile private var cachedMelodyLicenseUrl: String? = null
    @Volatile private var cachedMelodyLicenseExpiresAtMs: Long = 0L

    @Serializable
    internal data class SavedQuery(
        val name: String,
        val hash: String,
        val url: String = "https://api-partner.spotify.com/pathfinder/v2/query",
        val post: Boolean = true,
        val guessed: Boolean = false,
    )

    override fun attach(host: ModuleHost) {
        this.host = host
        loadSavedQueries()
    }

    // ---- persisted encrypted credentials -------------------------------------------------------

    private var accessToken: String?
        get() = host.storage.get(KeyAccessToken)
        set(value) = host.storage.set(KeyAccessToken, value)

    private var accessTokenExpiresAtMs: Long
        get() = host.storage.get(KeyAccessTokenExpiresAt)?.toLongOrNull() ?: 0L
        set(value) = host.storage.set(KeyAccessTokenExpiresAt, if (value > 0L) value.toString() else null)

    private var spDc: String?
        get() = host.storage.get(KeySpDc)
        set(value) = host.storage.set(KeySpDc, value)

    private var clientToken: String?
        get() = host.storage.get(KeyClientToken)
        set(value) = host.storage.set(KeyClientToken, value)

    private var clientTokenExpiresAtMs: Long
        get() = host.storage.get(KeyClientTokenExpiresAt)?.toLongOrNull() ?: 0L
        set(value) = host.storage.set(KeyClientTokenExpiresAt, if (value > 0L) value.toString() else null)

    private var clientId: String?
        get() = host.storage.get(KeyClientId)
        set(value) = host.storage.set(KeyClientId, value)

    private var clientVersion: String?
        get() = host.storage.get(KeyClientVersion)
        set(value) = host.storage.set(KeyClientVersion, value)

    private var appPlatform: String?
        get() = host.storage.get(KeyAppPlatform)
        set(value) = host.storage.set(KeyAppPlatform, value)

    private var appVersion: String?
        get() = host.storage.get(KeyAppVersion)
        set(value) = host.storage.set(KeyAppVersion, value)

    private var tokenVerified: Boolean
        get() = host.storage.get(KeyVerified) == "1"
        set(value) = host.storage.set(KeyVerified, if (value) "1" else null)

    override fun accountState(): AccountState = when {
        accessToken == null && spDc == null -> AccountState.SignedOut
        // no !!: a background token refresh can clear this between the two reads (crashed on open)
        host.storage.get(KeyExpired) != null -> AccountState.Expired(host.storage.get(KeyExpired) ?: "Session expired")
        else -> AccountState.SignedIn(host.storage.get(KeyAccountLabel) ?: "Signed in")
    }

    override fun profile(): IntegrationProfile? {
        if (accountState() !is AccountState.SignedIn) return null
        return IntegrationProfile(
            displayName = host.storage.get(KeyProfileName),
            handle = host.storage.get(KeyProfileHandle),
            avatarUrl = host.storage.get(KeyProfileAvatar),
            region = host.storage.get(KeyProfileRegion),
            planLabel = host.storage.get(KeyProfilePlan),
            profileUrl = host.storage.get(KeyProfileUrl),
        )
    }

    override fun onSignInHeader(name: String, value: String, url: String): Boolean {
        val trimmed = value.trim()
        when (name.trim().lowercase()) {
            "authorization" -> {
                if (!trimmed.startsWith("Bearer ", ignoreCase = true)) return false
                val token = trimmed.substring(7).trim()
                if (token.length < 20 || token in anonymousTokens) return false
                accessToken = token
                host.storage.set(KeyExpired, null)
            }
            "client-token" -> if (trimmed.isNotBlank()) clientToken = trimmed
            "app-platform" -> if (trimmed.isNotBlank()) appPlatform = trimmed
            "spotify-app-version" -> if (trimmed.isNotBlank()) appVersion = trimmed
            HeaderSpotifyCookie -> {
                if (trimmed.length >= 16) {
                    spDc = trimmed
                    host.storage.set(KeyExpired, null)
                }
            }
            HeaderSpotifyToken -> {
                val obj = parseObj(trimmed) ?: return false
                obj.str("clientId")?.takeIf { it.isNotBlank() }?.let { clientId = it }
                obj.str("clientVersion")?.takeIf { it.isNotBlank() }?.let { clientVersion = it }
                val tok = obj.str("token")?.trim()?.takeIf { it.length >= 20 }
                val anon = (obj["anonymous"] as? JsonPrimitive)?.booleanOrNull
                if (tok != null) {
                    if (anon == true) {
                        anonymousTokens += tok
                        if (accessToken == tok) accessToken = null
                        return false
                    }
                    anonymousTokens.remove(tok)
                    accessToken = tok
                    obj.num("accessTokenExpirationTimestampMs")?.let { accessTokenExpiresAtMs = it }
                    host.storage.set(KeyExpired, null)
                    if (anon == false) tokenVerified = true
                }
            }
            HeaderWebPlayerQuery -> {
                val obj = parseObj(trimmed) ?: return false
                val qName = obj.str("name") ?: return false
                val hash = obj.str("hash") ?: return false
                val qUrl = obj.str("url")?.takeIf { it.startsWith("https://") }
                    ?: "https://api-partner.spotify.com/pathfinder/v2/query"
                val post = (obj["post"] as? JsonPrimitive)?.booleanOrNull ?: true
                val guessed = (obj["guessed"] as? JsonPrimitive)?.booleanOrNull ?: false
                val existing = pathfinderQueries[qName]
                if (existing == null || (existing.guessed && !guessed)) {
                    pathfinderQueries[qName] = SavedQuery(qName, hash, qUrl, post, guessed)
                    persistSavedQueries()
                }
            }
        }
        return (tokenVerified && accessToken != null) || (spDc != null && accessToken != null)
    }

    override suspend fun verifyAccount(): AccountState {
        if (accessToken == null && spDc == null) return AccountState.SignedOut
        if (accessToken == null) refreshAccessTokenFromCookie()

        var me = webApiGet("$ApiBase/me", retryRefresh = true)
        if (me != null && me.ok) {
            val obj = parseObj(me.text)
            val id = obj?.str("id")
            if (id != null) {
                val displayName = obj.str("display_name")?.takeIf { it.isNotBlank() } ?: id
                val avatar = largestImage(obj["images"] as? JsonArray)
                val region = obj.str("country")?.uppercase()
                val plan = obj.str("product")?.replaceFirstChar { it.uppercase() }
                val profileUrl = obj.obj("external_urls")?.str("spotify") ?: "https://open.spotify.com/user/$id"
                saveProfile(displayName, id, avatar, region, plan, profileUrl)
                return AccountState.SignedIn(formatAccountLabel(displayName, region, plan))
            }
        }

        // fallback: Pathfinder profileAttributes when Web API /me is restricted on web tokens
        val pfProfile = queryPathfinderProfile()
        if (pfProfile != null) {
            saveProfile(
                displayName = pfProfile.displayName ?: "Spotify",
                handle = pfProfile.handle,
                avatar = pfProfile.avatarUrl,
                region = pfProfile.region,
                plan = pfProfile.planLabel,
                profileUrl = pfProfile.profileUrl,
            )
            return AccountState.SignedIn(formatAccountLabel(pfProfile.displayName ?: "Spotify", pfProfile.region, pfProfile.planLabel))
        }

        // final check: try Pathfinder libraryV* to verify session is genuinely signed in
        val libQuery = bestLibraryQuery()
        if (libQuery != null) {
            val page = runPathfinder(libQuery, defaultLibraryVariables(offset = 0, limit = 1))
            if (page?.path("data", "me") is JsonObject) {
                val label = host.storage.get(KeyAccountLabel) ?: "Signed in"
                host.storage.set(KeyAccountLabel, label)
                host.storage.set(KeyExpired, null)
                tokenVerified = true
                return AccountState.SignedIn(label)
            }
        }

        if (me?.code == 401 || me?.code == 403) {
            host.storage.set(KeyExpired, "Spotify signed this session out")
            return AccountState.Expired("Spotify signed this session out")
        }
        return if (tokenVerified && (accessToken != null || spDc != null)) {
            AccountState.SignedIn(host.storage.get(KeyAccountLabel) ?: "Signed in")
        } else {
            AccountState.Expired("Spotify didn't confirm sign-in")
        }
    }

    override fun signOut() {
        AllStorageKeys.forEach { host.storage.set(it, null) }
        cachedMelodyLicenseUrl = null
        cachedMelodyLicenseExpiresAtMs = 0L
        anonymousTokens.clear()
        pathfinderQueries.clear()
        matchCache.clear()
        missCache.clear()
        lyricsCache.clear()
        lyricsMissCache.clear()
    }

    override fun trimMemory() {
        cachedAnonToken = null
        cachedAnonExpiryMs = 0L
        cachedMelodyLicenseUrl = null
        cachedMelodyLicenseExpiresAtMs = 0L
        anonymousTokens.clear()
        matchCache.clear()
        missCache.clear()
        lyricsCache.clear()
        lyricsMissCache.clear()
    }

    // ---- SourceModule (official Spotify WebPlayer Widevine streaming via user's signed-in session) ---

    override suspend fun resolve(track: TrackQuery, picks: Map<String, String>): ResolveResult =
        diagnose(track, picks) {}

    override suspend fun diagnose(
        track: TrackQuery,
        picks: Map<String, String>,
        report: (DiagnosticStep) -> Unit,
    ): ResolveResult {
        val token = ensureToken()
        if (token == null) {
            report(DiagnosticStep("Account", false, "Sign in to Spotify to stream"))
            return ResolveResult.Unavailable("Sign in to Spotify to stream")
        }
        val market = candidateMarkets().firstOrNull() ?: "US"
        report(DiagnosticStep("Find the song", null, "Matching on Spotify…"))

        val directId = track.videoId
            ?.trim()
            ?.removePrefix("svc:spotify:")
            ?.removePrefix("spotify:track:")
            ?.takeIf { SpotifyTrackIdRegex.matches(it) }

        val matched: CatalogTrack? = if (directId != null) {
            CatalogTrack(
                id = directId,
                title = track.title,
                artist = track.artists.joinToString(", "),
                album = track.album,
                durationMs = track.durationMs,
                isrc = track.isrc,
            )
        } else {
            findTrackForPlayback(track, market)
        }
        if (matched == null) {
            report(DiagnosticStep("Find the song", false, "Not found on Spotify"))
            return ResolveResult.NotFound("No matching track on Spotify")
        }
        report(DiagnosticStep("Find the song", true, "${matched.title} · ${matched.artist}"))
        report(DiagnosticStep("Stream", null, "Opening Spotify Widevine stream…"))

        val qualityPref = picks[ChoiceQuality] ?: OptionAuto
        return when (val attempt = resolveWebPlaybackStream(matched, track, qualityPref)) {
            is StreamAttempt.Ok -> {
                report(DiagnosticStep("Stream", true, attempt.stream.qualityLabel))
                ResolveResult.Found(attempt.stream)
            }
            is StreamAttempt.AuthExpired -> {
                report(DiagnosticStep("Stream", false, attempt.reason))
                ResolveResult.Unavailable(attempt.reason)
            }
            is StreamAttempt.Problem -> {
                report(DiagnosticStep("Stream", false, attempt.reason))
                ResolveResult.Unavailable(attempt.reason)
            }
        }
    }

    private sealed interface StreamAttempt {
        class Ok(val stream: SourceStream) : StreamAttempt
        class AuthExpired(val reason: String) : StreamAttempt
        class Problem(val reason: String) : StreamAttempt
    }

    private fun resolveWebPlaybackStream(
        song: CatalogTrack,
        query: TrackQuery,
        qualityPref: String,
    ): StreamAttempt {
        val gid = spotifyIdToGid(song.id) ?: return StreamAttempt.Problem("Invalid Spotify track ID")
        val spHost = activeSpClientHost()

        // Ensure plan tier (Free vs Premium) is known when Auto quality is selected so Free accounts pick MP4_128 (10) first
        if (qualityPref == OptionAuto && host.storage.get(KeyProfilePlan).isNullOrBlank()) {
            detectAccountProduct()?.let { host.storage.set(KeyProfilePlan, it) }
        }

        // 1. Primary 2026 Web Player manifest endpoint: /track-playback/v1/media/spotify:track:<id>?manifestFileFormat=file_ids_mp4
        val collected = LinkedHashMap<String, String>()
        var sawAuthExpired = false
        var lastMetaCode = 0
        val playbackResp = spClientGet(
            spHost,
            "/track-playback/v1/media/spotify:track:${song.id}?manifestFileFormat=file_ids_mp4",
        )
        if (playbackResp != null) {
            if (playbackResp.code == 401) {
                sawAuthExpired = true
            } else if (playbackResp.ok) {
                parseObj(playbackResp.text)?.let(::collectPlaybackManifestFiles)?.forEach { (fid, fmt) ->
                    collected.putIfAbsent(fid, fmt)
                }
            } else {
                lastMetaCode = playbackResp.code
            }
        }

        // 2. Fallback: legacy /metadata/4/track/<gid> (and alternative track GIDs when relinked)
        if (orderAudioFiles(collected.entries.map { it.key to it.value }, qualityPref).isEmpty()) {
            var metaResp = spClientGet(spHost, "/metadata/4/track/$gid?market=from_token")
            if (metaResp == null || metaResp.code == 400 || metaResp.code == 404) {
                metaResp = spClientGet(spHost, "/metadata/4/track/$gid") ?: metaResp
            }
            if (metaResp?.code == 401) {
                sawAuthExpired = true
            } else if (metaResp != null && metaResp.ok) {
                val metaObj = parseObj(metaResp.text)
                if (metaObj != null) {
                    collectTrackFiles(metaObj).forEach { (fid, fmt) -> collected.putIfAbsent(fid, fmt) }
                    if (orderAudioFiles(collected.entries.map { it.key to it.value }, qualityPref).isEmpty()) {
                        val altGids = extractAlternativeGids(metaObj).take(2)
                        for (altGid in altGids) {
                            val altResp = spClientGet(spHost, "/metadata/4/track/$altGid?market=from_token") ?: continue
                            if (altResp.ok) {
                                parseObj(altResp.text)?.let(::collectTrackFiles)?.forEach { (fid, fmt) ->
                                    collected.putIfAbsent(fid, fmt)
                                }
                                if (orderAudioFiles(collected.entries.map { it.key to it.value }, qualityPref).isNotEmpty()) break
                            }
                        }
                    }
                }
            } else if (metaResp != null && lastMetaCode == 0) {
                lastMetaCode = metaResp.code
            }
        }

        if (collected.isEmpty() && sawAuthExpired) {
            return StreamAttempt.AuthExpired("Spotify session expired — sign in again")
        }

        val allFiles = collected.entries.map { it.key to it.value }
        val ordered = orderAudioFiles(allFiles, qualityPref)
        if (ordered.isEmpty()) {
            val detail = when {
                allFiles.isNotEmpty() -> "No Widevine MP4 audio files (only ${allFiles.map { it.second }.distinct().take(4).joinToString()})"
                lastMetaCode > 0 -> "Spotify playback metadata answered $lastMetaCode"
                else -> "No Widevine MP4 audio files available for this track"
            }
            return StreamAttempt.Problem(detail)
        }

        var lastErr = "Spotify storage-resolve returned no playable CDN URL"
        var fallbackWithoutPssh: StreamAttempt.Ok? = null
        for ((fileId, formatName) in ordered) {
            val psshFuture = asyncIo { fetchSeektablePssh(fileId) }
            val storageResp = resolveStorageForFile(spHost, fileId, formatName) ?: continue
            if (storageResp.code == 401) {
                return StreamAttempt.AuthExpired("Spotify session expired — sign in again")
            }
            if (!storageResp.ok) {
                lastErr = "Spotify storage-resolve answered ${storageResp.code} for $formatName"
                continue
            }
            val cdnUrls = parseStorageCdnUrls(storageResp.text)
            val chosenUrl = pickAllowedCdnUrl(cdnUrls) ?: continue
            val pssh = psshFuture.awaitUntil(System.currentTimeMillis() + 2_500L)
                ?: buildSpotifyWidevinePssh(fileId)
            val qualityLabel = when {
                "FLAC_24" in formatName -> "FLAC 24-bit"
                "FLAC" in formatName -> "FLAC"
                "256" in formatName -> "AAC 256"
                "128" in formatName -> "AAC 128"
                else -> "AAC"
            }
            val codecLabel = if ("FLAC" in formatName) "FLAC" else "AAC"
            val initData = if (pssh != null) listOf(pssh) else emptyList()
            val license = LicenseServer { challenge -> acquireWidevineLicense(spHost, challenge) }
            val attempt = StreamAttempt.Ok(
                SourceStream(
                    url = chosenUrl,
                    format = StreamFormat.Progressive,
                    headers = mapOf(
                        "Origin" to "https://open.spotify.com",
                        "Referer" to "https://open.spotify.com/",
                        "User-Agent" to DesktopUserAgent,
                    ),
                    drm = StreamDrm.Widevine(license, initData),
                    sourceLabel = "Spotify",
                    qualityLabel = qualityLabel,
                    codec = codecLabel,
                    sampleRateHz = 44_100,
                    matched = MatchedTrack(
                        id = song.id,
                        title = song.title,
                        artist = song.artist,
                        album = song.album,
                        durationMs = song.durationMs,
                        confidence = if (query.videoId?.endsWith(song.id) == true) 1f else TrackMatcher.score(query, song),
                    ),
                ),
            )
            if (pssh != null) return attempt
            if (fallbackWithoutPssh == null) fallbackWithoutPssh = attempt
        }
        return fallbackWithoutPssh ?: StreamAttempt.Problem(lastErr)
    }

    private fun detectAccountProduct(): String? {
        val query = pathfinderQueries["accountAttributes"]
            ?: SavedQuery("accountAttributes", HASH_ACCOUNT_ATTRIBUTES, guessed = true)
        val root = runCatching { runPathfinder(query, JsonObject(emptyMap()), sendAppVersion = false) }.getOrNull()
        val product = (root?.path("data", "me", "account") as? JsonObject)?.str("product")?.trim()
        return when {
            product.equals("PREMIUM", ignoreCase = true) -> "Premium"
            !product.isNullOrBlank() -> product.lowercase(Locale.ROOT).replaceFirstChar { it.uppercase() }
            else -> null
        }
    }

    private fun parseStorageCdnUrls(body: String): List<String> =
        (parseObj(body)?.get("cdnurl") as? JsonArray).orEmpty()
            .mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.takeIf { u -> u.startsWith("https://") } }

    private fun resolveStorageForFile(spHost: String, fileId: String, formatName: String): HttpResponse? {
        val primaryProfile = storageFormatId(formatName)
        val secondaryProfile = if (primaryProfile == 11) 10 else 11
        val paths = listOf(
            "/storage-resolve/v2/files/audio/interactive/$primaryProfile/$fileId?version=10000000&product=9&platform=39&alt=json",
            "/storage-resolve/v2/files/audio/interactive/$secondaryProfile/$fileId?version=10000000&product=9&platform=39&alt=json",
            "/storage-resolve/files/audio/interactive/$fileId?version=10000000&product=9&platform=39&alt=json",
        ).distinct()
        var lastResp: HttpResponse? = null
        for (path in paths) {
            val resp = spClientGet(spHost, path) ?: continue
            if (resp.code == 401) return resp
            if (resp.ok && parseStorageCdnUrls(resp.text).isNotEmpty()) return resp
            lastResp = resp
        }
        return lastResp
    }

    private fun activeSpClientHost(): String {
        val now = System.currentTimeMillis()
        cachedSpClientHost?.takeIf { now - cachedSpClientHostAtMs < SpClientTtlMs }?.let { return it }
        val future = asyncIo {
            val resp = host.http(
                HttpRequest(
                    url = "https://apresolve.spotify.com/?type=spclient",
                    headers = mapOf("Accept" to "application/json", "User-Agent" to DesktopUserAgent),
                ),
            )
            if (!resp.ok) return@asyncIo null
            val resolved = (parseObj(resp.text)?.get("spclient") as? JsonArray).orEmpty()
                .mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.substringBefore(':')?.trim()?.lowercase(Locale.ROOT) }
                .firstOrNull(::isAllowedSpClientHost)
            if (resolved != null) {
                cachedSpClientHost = resolved
                cachedSpClientHostAtMs = System.currentTimeMillis()
            }
            resolved
        }
        val resolved = future.awaitUntil(now + 700L)
        return resolved ?: cachedSpClientHost ?: PreferredSpClientHost
    }

    private fun spClientHeaders(token: String, accept: String = "application/json"): Map<String, String> = buildMap {
        put("Authorization", "Bearer $token")
        put("Accept", accept)
        put("Accept-Language", "en-US")
        put("app-platform", appPlatform ?: "WebPlayer")
        put("spotify-app-version", appVersion ?: clientVersion ?: FallbackClientVersion)
        put("Origin", "https://open.spotify.com")
        put("Referer", "https://open.spotify.com/")
        put("User-Agent", DesktopUserAgent)
        ensureClientToken()?.takeIf { it.isNotBlank() }?.let { put("Client-Token", it) }
    }

    private fun spClientHosts(primary: String): List<String> =
        listOf(primary, "gue1-spclient.spotify.com", PreferredSpClientHost, DefaultSpClientHost).distinct().take(3)

    private fun spClientGet(spHost: String, pathAndQuery: String): HttpResponse? {
        var token = ensureToken() ?: return null
        val hosts = spClientHosts(spHost)
        var lastResp: HttpResponse? = null
        var retriedClientToken = false
        var retriedTokenOn403 = false
        for (h in hosts) {
            var resp = runCatching {
                host.http(HttpRequest(url = "https://$h$pathAndQuery", headers = spClientHeaders(token)))
            }.getOrNull() ?: continue
            if (resp.code == 401 && refreshAccessTokenFromCookie()) {
                token = accessToken ?: return resp
                resp = runCatching {
                    host.http(HttpRequest(url = "https://$h$pathAndQuery", headers = spClientHeaders(token)))
                }.getOrNull() ?: continue
            } else if (resp.code == 403 && !retriedClientToken) {
                retriedClientToken = true
                clientToken = null
                clientTokenExpiresAtMs = 0L
                ensureClientToken()
                resp = runCatching {
                    host.http(HttpRequest(url = "https://$h$pathAndQuery", headers = spClientHeaders(token)))
                }.getOrNull() ?: continue
                if (resp.code == 403 && !retriedTokenOn403 && spDc != null && refreshAccessTokenFromCookie()) {
                    retriedTokenOn403 = true
                    token = accessToken ?: return resp
                    resp = runCatching {
                        host.http(HttpRequest(url = "https://$h$pathAndQuery", headers = spClientHeaders(token)))
                    }.getOrNull() ?: continue
                }
            }
            if (resp.ok) return resp
            lastResp = resp
            if (resp.code == 401) break
        }
        return lastResp
    }

    private fun resolveWidevineLicenseUrl(spHost: String): String? {
        val now = System.currentTimeMillis()
        cachedMelodyLicenseUrl?.takeIf { now < cachedMelodyLicenseExpiresAtMs - 10_000L }?.let { return it }
        val resp = spClientGet(
            spHost,
            "/melody/v1/license_url?keysystem=com.widevine.alpha&mediatype=audio&sdk_name=harmony&sdk_version=4.51.0",
        ) ?: return null
        if (!resp.ok) return null
        val rawUri = parseObj(resp.text)?.str("uri")?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val resolved = when {
            rawUri.startsWith("https://") -> rawUri
            rawUri.startsWith("/") -> "https://$spHost$rawUri"
            else -> "https://$spHost/$rawUri"
        }
        val expSec = Regex("""(?:[?&])exp=(\d+)""").find(resolved)?.groupValues?.get(1)?.toLongOrNull()
        val expiryMs = expSec?.times(1000L)?.takeIf { it > now } ?: (now + 90_000L)
        cachedMelodyLicenseUrl = resolved
        cachedMelodyLicenseExpiresAtMs = expiryMs
        return resolved
    }

    private fun acquireWidevineLicense(spHost: String, challenge: ByteArray): ByteArray {
        // Widevine privacy-mode service certificate probe (2-byte CAQ=): fetch Spotify's application-certificate
        if (challenge.contentEquals(WidevineCertProbe)) {
            val certResp = spClientGet(spHost, "/widevine-license/v1/application-certificate")
            if (certResp != null && certResp.ok && certResp.body.isNotEmpty()) return certResp.body
        }
        var token = ensureToken() ?: throw IOException("Spotify session expired")
        val melodyUrl = runCatching { resolveWidevineLicenseUrl(spHost) }.getOrNull()
        val candidateUrls = buildList {
            if (melodyUrl != null) add(melodyUrl)
            spClientHosts(spHost).forEach { h -> add("https://$h/widevine-license/v1/audio/license") }
        }.distinct()
        var lastCode = 0
        var retriedClientToken = false
        var retriedTokenOn403 = false
        for (url in candidateUrls) {
            var resp = runCatching {
                host.http(
                    HttpRequest(
                        url = url,
                        method = "POST",
                        headers = spClientHeaders(token, accept = "*/*"),
                        body = challenge,
                        contentType = "application/octet-stream",
                    ),
                )
            }.getOrNull() ?: continue
            if (resp.code == 401 && refreshAccessTokenFromCookie()) {
                cachedMelodyLicenseUrl = null
                cachedMelodyLicenseExpiresAtMs = 0L
                token = accessToken ?: throw IOException("Spotify session expired")
                val retryUrl = if (url == melodyUrl) runCatching { resolveWidevineLicenseUrl(spHost) }.getOrNull() ?: url else url
                resp = runCatching {
                    host.http(
                        HttpRequest(
                            url = retryUrl,
                            method = "POST",
                            headers = spClientHeaders(token, accept = "*/*"),
                            body = challenge,
                            contentType = "application/octet-stream",
                        ),
                    )
                }.getOrNull() ?: continue
            } else if (resp.code == 403 && !retriedClientToken) {
                cachedMelodyLicenseUrl = null
                cachedMelodyLicenseExpiresAtMs = 0L
                retriedClientToken = true
                clientToken = null
                clientTokenExpiresAtMs = 0L
                ensureClientToken()
                val retryUrl = if (url == melodyUrl) runCatching { resolveWidevineLicenseUrl(spHost) }.getOrNull() ?: url else url
                resp = runCatching {
                    host.http(
                        HttpRequest(
                            url = retryUrl,
                            method = "POST",
                            headers = spClientHeaders(token, accept = "*/*"),
                            body = challenge,
                            contentType = "application/octet-stream",
                        ),
                    )
                }.getOrNull() ?: continue
                if (resp.code == 403 && !retriedTokenOn403 && spDc != null && refreshAccessTokenFromCookie()) {
                    cachedMelodyLicenseUrl = null
                    cachedMelodyLicenseExpiresAtMs = 0L
                    retriedTokenOn403 = true
                    token = accessToken ?: throw IOException("Spotify session expired")
                    val freshUrl = if (url == melodyUrl) runCatching { resolveWidevineLicenseUrl(spHost) }.getOrNull() ?: url else url
                    resp = runCatching {
                        host.http(
                            HttpRequest(
                                url = freshUrl,
                                method = "POST",
                                headers = spClientHeaders(token, accept = "*/*"),
                                body = challenge,
                                contentType = "application/octet-stream",
                            ),
                        )
                    }.getOrNull() ?: continue
                }
            }
            if (resp.ok && resp.body.isNotEmpty()) return resp.body
            lastCode = resp.code
            if (resp.code == 401) break
        }
        throw IOException("Spotify Widevine license answered $lastCode")
    }

    private fun fetchSeektablePssh(fileId: String): ByteArray? {
        val resp = runCatching {
            host.http(
                HttpRequest(
                    url = "https://seektables.scdn.co/seektable/$fileId.json",
                    headers = mapOf(
                        "Accept" to "application/json",
                        "Origin" to "https://open.spotify.com",
                        "Referer" to "https://open.spotify.com/",
                        "User-Agent" to DesktopUserAgent,
                    ),
                ),
            )
        }.getOrNull() ?: return null
        if (!resp.ok) return null
        val obj = parseObj(resp.text) ?: return null
        val psshB64 = (obj.str("pssh_widevine") ?: obj.str("pssh"))?.takeIf { it.isNotBlank() } ?: return null
        val raw = runCatching { Base64.getDecoder().decode(psshB64) }.getOrNull()?.takeIf { it.isNotEmpty() } ?: return null
        return ensureWidevinePsshBox(raw)
    }

    private fun collectPlaybackManifestFiles(root: JsonObject): List<Pair<String, String>> {
        val out = LinkedHashMap<String, String>()
        fun readManifest(manifest: JsonObject?) {
            if (manifest == null) return
            listOf("file_ids_mp4", "file_ids_mp4flac").forEach { key ->
                (manifest[key] as? JsonArray).orEmpty().forEach { elem ->
                    val obj = elem as? JsonObject ?: return@forEach
                    val fid = (obj.str("file_id") ?: obj.str("fileId"))?.trim()?.takeIf { it.isNotBlank() } ?: return@forEach
                    val rawFmt = obj.str("format")?.trim()?.takeIf { it.isNotBlank() } ?: return@forEach
                    val normalized = normalizeMp4Format(rawFmt) ?: return@forEach
                    out.putIfAbsent(fid, normalized)
                }
            }
        }
        val mediaObj = root.obj("media")
        if (mediaObj != null) {
            mediaObj.values.forEach { entryEl ->
                val entry = entryEl as? JsonObject ?: return@forEach
                readManifest(entry.obj("item")?.obj("manifest"))
                readManifest(entry.obj("manifest"))
            }
        }
        readManifest(root.obj("item")?.obj("manifest"))
        readManifest(root.obj("manifest"))
        return out.entries.map { it.key to it.value }
    }

    private fun collectTrackFiles(meta: JsonObject): List<Pair<String, String>> {
        val out = LinkedHashMap<String, String>()
        fun readFiles(arr: JsonArray?) {
            arr.orEmpty().forEach { elem ->
                val obj = elem as? JsonObject ?: return@forEach
                val fid = (obj.str("file_id") ?: obj.str("fileId"))?.trim()?.takeIf { it.isNotBlank() } ?: return@forEach
                val rawFmt = obj.str("format")?.trim()?.takeIf { it.isNotBlank() } ?: return@forEach
                val fmt = normalizeMp4Format(rawFmt) ?: rawFmt
                out.putIfAbsent(fid, fmt)
            }
        }
        readFiles(meta["file"] as? JsonArray)
        (meta["alternative"] as? JsonArray).orEmpty().forEach { alt ->
            readFiles((alt as? JsonObject)?.get("file") as? JsonArray)
        }
        return out.entries.map { it.key to it.value }
    }

    private fun extractAlternativeGids(meta: JsonObject): List<String> =
        (meta["alternative"] as? JsonArray).orEmpty().mapNotNull { alt ->
            (alt as? JsonObject)?.str("gid")?.trim()?.takeIf { it.length == 32 }
        }.distinct()

    private fun orderAudioFiles(files: List<Pair<String, String>>, qualityPref: String): List<Pair<String, String>> {
        val mp4Only = files.mapNotNull { (fid, rawFmt) ->
            val fmt = normalizeMp4Format(rawFmt) ?: return@mapNotNull null
            fid to fmt
        }
        val isKnownPremium = host.storage.get(KeyProfilePlan).equals("premium", ignoreCase = true)
        val rank = when {
            qualityPref == OptionAac128 || (qualityPref == OptionAuto && !isKnownPremium) ->
                listOf("MP4_128", "MP4_128_DUAL", "MP4_256", "MP4_256_DUAL", "MP4_128_CBCS", "MP4_256_CBCS")
            else ->
                listOf("MP4_256", "MP4_256_DUAL", "MP4_128", "MP4_128_DUAL", "MP4_256_CBCS", "MP4_128_CBCS")
        }
        return mp4Only.sortedBy { (_, fmt) ->
            val idx = rank.indexOfFirst { it.equals(fmt, ignoreCase = true) }
            if (idx >= 0) idx else rank.size
        }
    }

    private fun pickAllowedCdnUrl(urls: List<String>): String? {
        if (urls.isEmpty()) return null
        return urls.firstOrNull { url ->
            val host = runCatching { URI(url).host?.lowercase(Locale.ROOT) }.getOrNull()
            host != null && host in AllowedAudioCdnHosts
        } ?: urls.firstOrNull()
    }

    private fun findTrackForPlayback(query: TrackQuery, market: String): CatalogTrack? {
        val cacheKey = "${query.isrc.orEmpty()}|${query.title.lowercase()}|${query.artists.joinToString(",").lowercase()}|$market"
        matchCache[cacheKey]?.let { return it }

        val candidates = LinkedHashMap<String, CatalogTrack>()
        fun addAll(items: List<CatalogTrack>) {
            for (item in items) candidates.putIfAbsent(item.id, item)
        }

        // 1. Exact ISRC lookup when available (fastest & highest confidence)
        val isrc = query.isrc?.trim()?.takeIf { it.length >= 10 }
        if (isrc != null) {
            val isrcRes = webApiGetJson("$ApiBase/search?q=${enc("isrc:$isrc")}&type=track&limit=5&market=$market")
                ?: webApiGetJson("$ApiBase/search?q=${enc("isrc:$isrc")}&type=track&limit=5")
            addAll(
                (isrcRes?.path("tracks", "items") as? JsonArray).orEmpty()
                    .mapNotNull { (it as? JsonObject)?.toCatalogTrack() },
            )
            pickBestPlaybackCandidate(query, candidates.values.toList(), hasIsrc = true)?.let { best ->
                cachePlaybackMatch(cacheKey, best)
                return best
            }
        }

        // 2. Build clean title + artist query variants (including segment before " - " for CJK/subtitle titles)
        val leadArtist = query.artists.firstOrNull()?.trim().orEmpty()
        val coreTitle = TrackMatcher.core(query.title).ifBlank { query.title.trim() }
        val beforeSep = query.title.split(" - ", " | ", " / ").firstOrNull()?.trim().orEmpty()
        val searchQueries = buildList {
            if (coreTitle.isNotBlank()) add("$coreTitle $leadArtist".trim())
            if (beforeSep.isNotBlank() && !beforeSep.equals(coreTitle, ignoreCase = true) && beforeSep.length >= 2) {
                add("$beforeSep $leadArtist".trim())
            }
            if (isEmpty() && query.title.isNotBlank()) add(query.title.trim())
        }.distinct().take(2)

        for (q in searchQueries) {
            addAll(searchTracksFast(q, market, limit = 10))
            pickBestPlaybackCandidate(query, candidates.values.toList(), hasIsrc = false)?.let { best ->
                cachePlaybackMatch(cacheKey, best)
                return best
            }
        }
        return null
    }

    private fun pickBestPlaybackCandidate(
        query: TrackQuery,
        candidates: List<CatalogTrack>,
        hasIsrc: Boolean,
    ): CatalogTrack? {
        if (candidates.isEmpty()) return null
        TrackMatcher.ranked(query, candidates).firstOrNull()?.track?.let { return it }
        val best = candidates.maxByOrNull { TrackMatcher.score(query, it) } ?: return null
        val score = TrackMatcher.score(query, best)
        if (score >= 0.72f || (hasIsrc && score >= 0.50f)) return best
        val titleSim = TrackMatcher.titleSimilarity(query.title, best.title)
        val durOk = query.durationMs == null || best.durationMs == null ||
            kotlin.math.abs(query.durationMs!! - best.durationMs!!) <= 15_000L
        if (titleSim >= 0.70f && durOk) return best
        return null
    }

    private fun cachePlaybackMatch(cacheKey: String, best: CatalogTrack) {
        if (matchCache.size > 512) matchCache.clear()
        matchCache[cacheKey] = best
    }

    private fun searchTracksFast(query: String, market: String, limit: Int): List<CatalogTrack> {
        val maxItems = limit.coerceIn(1, 10)
        // 1. Single tracks-only Pathfinder call (avoids 4 sequential artists/albums/playlists calls)
        val vars = buildJsonObject {
            put("searchTerm", query)
            put("offset", 0)
            put("limit", maxItems)
            put("numberOfTopResults", 10)
            put("includeAudiobooks", false)
            put("includePreReleases", false)
            put("includeAlbumPreReleases", false)
            put("includeAuthors", false)
            put("includeEpisodeContentRatingsV2", false)
        }
        val tracksQuery = pathfinderQueries["searchTracks"] ?: SavedQuery("searchTracks", HASH_SEARCH_TRACKS, guessed = true)
        val pfRoot = runPathfinder(tracksQuery, vars, sendAppVersion = false)
            ?: runPathfinder(
                pathfinderQueries["searchDesktop"] ?: SavedQuery("searchDesktop", HASH_SEARCH_DESKTOP, guessed = true),
                buildJsonObject {
                    put("searchTerm", query)
                    put("offset", 0)
                    put("limit", maxItems)
                    put("numberOfTopResults", 10)
                    put("includeAudiobooks", false)
                    put("includeArtistHasConcertsField", false)
                    put("includePreReleases", false)
                    put("includeAlbumPreReleases", false)
                    put("includeAuthors", false)
                    put("includeEpisodeContentRatingsV2", false)
                },
                sendAppVersion = false,
            )
        val pfTracks = pfRoot?.let(::parseGqlSearchTracks).orEmpty().mapNotNull { t ->
            val tid = t.id?.takeIf { SpotifyTrackIdRegex.matches(it) } ?: return@mapNotNull null
            CatalogTrack(
                id = tid,
                title = t.title,
                artist = t.artist,
                album = t.album,
                durationMs = t.durationMs,
                isrc = t.isrc,
            )
        }
        if (pfTracks.isNotEmpty()) return pfTracks

        // 2. Fallback: REST Web API tracks-only search (clamp limit<=10, retry bare without market on 400/403)
        val token = ensureToken() ?: fetchAnonymousWebToken() ?: return emptyList()
        val marketUrl = "$ApiBase/search?q=${enc(query)}&type=track&limit=$maxItems&market=$market"
        val bareUrl = "$ApiBase/search?q=${enc(query)}&type=track&limit=$maxItems"
        var resp = httpGetWithToken(marketUrl, token)
        if (resp.code == 400 || resp.code == 403) {
            resp = httpGetWithToken(bareUrl, token)
        }
        if (!resp.ok) return emptyList()
        return (parseObj(resp.text)?.path("tracks", "items") as? JsonArray).orEmpty()
            .mapNotNull { (it as? JsonObject)?.toCatalogTrack() }
    }

    private fun matchCatalogTrack(query: TrackQuery, market: String): CatalogTrack? {
        val cacheKey = "${query.isrc.orEmpty()}|${query.title.lowercase()}|${query.artists.joinToString(",").lowercase()}|$market"
        matchCache[cacheKey]?.let { return it }
        missCache[cacheKey]?.let { if (System.currentTimeMillis() - it < MissTtlMs) return null }

        val candidates = mutableListOf<CatalogTrack>()
        // 1. Exact ISRC lookup when available
        val isrc = query.isrc?.trim()?.takeIf { it.length >= 10 }
        if (isrc != null) {
            val isrcRes = webApiGetJson("$ApiBase/search?q=${enc("isrc:$isrc")}&type=track&limit=5&market=$market")
            (isrcRes?.path("tracks", "items") as? JsonArray).orEmpty().forEach { elem ->
                (elem as? JsonObject)?.toCatalogTrack()?.let { candidates += it }
            }
        }
        // 2. Title + lead artist search: try REST Web API first (with market, then bare without market),
        // then fall back to Spotify WebPlayer Pathfinder searchV2 when REST search rejects web-player tokens.
        if (candidates.isEmpty()) {
            val leadArtist = query.artists.firstOrNull().orEmpty()
            val cleanTitle = query.title.replace(Regex("""\s*[\[(].*?[\])]"""), "").trim().ifBlank { query.title }
            val q = "$cleanTitle $leadArtist".trim()
            val searchRes = webApiGetJson("$ApiBase/search?q=${enc(q)}&type=track&limit=10&market=$market")
                ?: webApiGetJson("$ApiBase/search?q=${enc(q)}&type=track&limit=10")
            (searchRes?.path("tracks", "items") as? JsonArray).orEmpty().forEach { elem ->
                (elem as? JsonObject)?.toCatalogTrack()?.let { candidates += it }
            }
            if (candidates.isEmpty()) {
                candidates += searchTracksFast(q, market, 10)
            }
        }

        val best = candidates.maxByOrNull { TrackMatcher.score(query, it) }
        val score = best?.let { TrackMatcher.score(query, it) } ?: 0f
        if (best != null && (score >= 0.72f || (isrc != null && score >= 0.50f))) {
            if (matchCache.size > 512) matchCache.clear()
            matchCache[cacheKey] = best
            return best
        }
        if (missCache.size > 512) missCache.clear()
        missCache[cacheKey] = System.currentTimeMillis()
        return null
    }

    private fun JsonObject.toCatalogTrack(): CatalogTrack? {
        if (str("type") == "episode") return null
        val id = str("id") ?: return null
        val title = str("name") ?: return null
        val artist = (this["artists"] as? JsonArray).orEmpty()
            .mapNotNull { (it as? JsonObject)?.str("name") }
            .joinToString(", ")
        val albumObj = obj("album")
        return CatalogTrack(
            id = id,
            title = title,
            artist = artist,
            album = albumObj?.str("name"),
            durationMs = num("duration_ms"),
            isrc = obj("external_ids")?.str("isrc"),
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
        val token = ensureToken() ?: fetchAnonymousWebToken() ?: return null
        val market = candidateMarkets().firstOrNull() ?: "US"
        val query = TrackQuery(title = title, artists = artists, album = album, durationMs = durationMs, isrc = isrc)
        val matched = if (accessToken != null) {
            matchCatalogTrack(query, market)
        } else {
            val cleanTitle = title.replace(Regex("""\s*[\[(].*?[\])]"""), "").trim().ifBlank { title }
            val q = "$cleanTitle ${artists.firstOrNull().orEmpty()}".trim()
            var res = httpGetWithToken("$ApiBase/search?q=${enc(q)}&type=track&limit=10&market=$market", token)
            if (res.code == 400 || res.code == 403) {
                res = httpGetWithToken("$ApiBase/search?q=${enc(q)}&type=track&limit=10", token)
            }
            if (!res.ok) null
            else (parseObj(res.text)?.path("tracks", "items") as? JsonArray).orEmpty()
                .mapNotNull { (it as? JsonObject)?.toCatalogTrack() }
                .maxByOrNull { TrackMatcher.score(query, it) }
                ?.takeIf { TrackMatcher.score(query, it) >= 0.72f }
        }
        return matched?.id?.let { shareUrlFor("track", it) }
    }

    override suspend fun search(query: String, limit: Int): IntegrationSearchResult {
        val cleaned = query.trim()
        if (cleaned.isEmpty()) return IntegrationSearchResult()
        val maxItems = limit.coerceIn(1, 25)

        // 1. Prefer Spotify WebPlayer Pathfinder searchV2 (matches BitChord; works with web-player tokens)
        if (ensureToken() != null) {
            val pfResult = searchViaPathfinder(cleaned, maxItems)
            if (pfResult != null && (
                    pfResult.tracks.isNotEmpty() ||
                        pfResult.albums.isNotEmpty() ||
                        pfResult.artists.isNotEmpty() ||
                        pfResult.playlists.isNotEmpty()
                    )
            ) {
                return pfResult
            }
        }

        // 2. Fallback: Spotify REST Web API search (clamp limit<=10 per Spotify's 2026 search limit + retry without market)
        var token = ensureToken() ?: fetchAnonymousWebToken() ?: return IntegrationSearchResult()
        val restLimit = maxItems.coerceAtMost(10)
        val market = candidateMarkets().firstOrNull() ?: "US"
        val marketUrl = "$ApiBase/search?q=${enc(cleaned)}&type=track,album,artist,playlist&limit=$restLimit&market=$market"
        val bareUrl = "$ApiBase/search?q=${enc(cleaned)}&type=track,album,artist,playlist&limit=$restLimit"
        var resp = httpGetWithToken(marketUrl, token)
        if (resp.code == 401 && accessToken != null && refreshAccessTokenFromCookie()) {
            token = accessToken ?: return IntegrationSearchResult()
            resp = httpGetWithToken(marketUrl, token)
        }
        if (resp.code == 400 || resp.code == 403) {
            resp = httpGetWithToken(bareUrl, token)
        }
        if (!resp.ok) return IntegrationSearchResult()
        val root = parseObj(resp.text) ?: return IntegrationSearchResult()

        val tracks = (root.path("tracks", "items") as? JsonArray).orEmpty().mapNotNull { elem ->
            (elem as? JsonObject)?.let(::parseWebApiTrack)
        }
        val albums = (root.path("albums", "items") as? JsonArray).orEmpty().mapNotNull { elem ->
            val a = elem as? JsonObject ?: return@mapNotNull null
            val id = a.str("id") ?: return@mapNotNull null
            val name = a.str("name") ?: return@mapNotNull null
            val artist = (a["artists"] as? JsonArray).orEmpty()
                .mapNotNull { (it as? JsonObject)?.str("name") }
                .joinToString(", ")
            IntegrationAlbum(
                id = id,
                name = name,
                artist = artist,
                trackCount = a.num("total_tracks")?.toInt(),
                releaseYear = a.str("release_date")?.take(4),
                artworkUrl = largestImage(a["images"] as? JsonArray),
                shareUrl = a.obj("external_urls")?.str("spotify") ?: shareUrlFor("album", id),
            )
        }
        val artists = (root.path("artists", "items") as? JsonArray).orEmpty().mapNotNull { elem ->
            val a = elem as? JsonObject ?: return@mapNotNull null
            val id = a.str("id") ?: return@mapNotNull null
            val name = a.str("name") ?: return@mapNotNull null
            val genres = (a["genres"] as? JsonArray).orEmpty()
                .mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank) }
            IntegrationArtist(
                id = id,
                name = name,
                genres = genres,
                followers = a.obj("followers")?.num("total"),
                artworkUrl = largestImage(a["images"] as? JsonArray),
                shareUrl = a.obj("external_urls")?.str("spotify") ?: "https://open.spotify.com/artist/$id",
            )
        }
        val playlists = (root.path("playlists", "items") as? JsonArray).orEmpty().mapNotNull { elem ->
            val p = elem as? JsonObject ?: return@mapNotNull null
            val id = p.str("id") ?: return@mapNotNull null
            val name = p.str("name") ?: return@mapNotNull null
            val owner = p.obj("owner")
            IntegrationPlaylist(
                id = id,
                name = name,
                description = p.str("description")?.takeIf(String::isNotBlank),
                trackCount = (p.obj("tracks") ?: p.obj("items"))?.num("total")?.toInt(),
                ownerName = owner?.str("display_name") ?: owner?.str("id"),
                ownerUrl = owner?.obj("external_urls")?.str("spotify"),
                artworkUrl = largestImage(p["images"] as? JsonArray),
                shareUrl = p.obj("external_urls")?.str("spotify") ?: shareUrlFor("playlist", id),
            )
        }
        return IntegrationSearchResult(
            tracks = tracks,
            albums = albums,
            artists = artists,
            playlists = playlists,
        )
    }

    private fun searchViaPathfinder(query: String, limit: Int): IntegrationSearchResult? {
        val desktopVars = buildJsonObject {
            put("searchTerm", query)
            put("offset", 0)
            put("limit", limit)
            put("numberOfTopResults", 20)
            put("includeAudiobooks", false)
            put("includeArtistHasConcertsField", false)
            put("includePreReleases", false)
            put("includeAlbumPreReleases", false)
            put("includeAuthors", false)
            put("includeEpisodeContentRatingsV2", false)
        }
        val desktopQuery = pathfinderQueries["searchDesktop"]
            ?: SavedQuery("searchDesktop", HASH_SEARCH_DESKTOP, guessed = true)
        val desktopRoot = runPathfinder(desktopQuery, desktopVars, sendAppVersion = false)
        if (desktopRoot != null) {
            val tracks = parseGqlSearchTracks(desktopRoot)
            val artists = parseGqlSearchArtists(desktopRoot)
            val albums = parseGqlSearchAlbums(desktopRoot)
            val playlists = parseGqlSearchPlaylists(desktopRoot)
            if (tracks.isNotEmpty() || artists.isNotEmpty() || albums.isNotEmpty() || playlists.isNotEmpty()) {
                return IntegrationSearchResult(
                    tracks = tracks,
                    albums = albums,
                    artists = artists,
                    playlists = playlists,
                )
            }
        }

        val vars = buildJsonObject {
            put("searchTerm", query)
            put("offset", 0)
            put("limit", limit)
            put("numberOfTopResults", 20)
            put("includeAudiobooks", false)
            put("includePreReleases", false)
            put("includeAlbumPreReleases", false)
            put("includeAuthors", false)
            put("includeEpisodeContentRatingsV2", false)
        }
        val tracksQuery = pathfinderQueries["searchTracks"] ?: SavedQuery("searchTracks", HASH_SEARCH_TRACKS, guessed = true)
        val artistsQuery = pathfinderQueries["searchArtists"] ?: SavedQuery("searchArtists", HASH_SEARCH_ARTISTS, guessed = true)
        val albumsQuery = pathfinderQueries["searchAlbums"] ?: SavedQuery("searchAlbums", HASH_SEARCH_ALBUMS, guessed = true)
        val playlistsQuery = pathfinderQueries["searchPlaylists"] ?: SavedQuery("searchPlaylists", HASH_SEARCH_PLAYLISTS, guessed = true)

        val tracksRoot = runPathfinder(tracksQuery, vars, sendAppVersion = false)
            ?: runPathfinder(
                SavedQuery(
                    name = "searchTracks",
                    hash = HASH_SEARCH_TRACKS_V1,
                    url = "https://api-partner.spotify.com/pathfinder/v1/query",
                    post = false,
                    guessed = true,
                ),
                buildJsonObject {
                    put("searchTerm", query)
                    put("offset", 0)
                    put("limit", limit)
                    put("numberOfTopResults", 5)
                    put("includeAudiobooks", false)
                    put("includePreReleases", false)
                },
                sendAppVersion = false,
            )
        val artistsRoot = runPathfinder(artistsQuery, vars, sendAppVersion = false)
        val albumsRoot = runPathfinder(albumsQuery, vars, sendAppVersion = false)
        val playlistsRoot = runPathfinder(playlistsQuery, vars, sendAppVersion = false)
        if (tracksRoot == null && artistsRoot == null && albumsRoot == null && playlistsRoot == null) return null

        val tracks = tracksRoot?.let(::parseGqlSearchTracks).orEmpty()
        val artists = artistsRoot?.let(::parseGqlSearchArtists).orEmpty()
        val albums = albumsRoot?.let(::parseGqlSearchAlbums).orEmpty()
        val playlists = playlistsRoot?.let(::parseGqlSearchPlaylists).orEmpty()
        return IntegrationSearchResult(
            tracks = tracks,
            albums = albums,
            artists = artists,
            playlists = playlists,
        )
    }

    override suspend fun personalizedShelves(): List<IntegrationShelf> {
        if (ensureToken() == null) return emptyList()
        // Prime client-token once before spawning parallel IO threads so they never race
        ensureClientToken()
        val shelves = mutableListOf<IntegrationShelf>()
        val seenTitles = HashSet<String>()

        fun addShelf(shelf: IntegrationShelf) {
            val hasContent = shelf.tracks.isNotEmpty() || shelf.albums.isNotEmpty() || shelf.playlists.isNotEmpty()
            if (hasContent && seenTitles.add(shelf.title.trim().lowercase(Locale.ROOT))) {
                shelves += shelf
            }
        }

        // Single shared wall-clock deadline (3.2s max total) across all 6 parallel requests so slow endpoints never stall UI
        val deadlineMs = System.currentTimeMillis() + 3_200L
        val homeVars = buildJsonObject {
            put("timeZone", TimeZone.getDefault().id)
            put("sp_t", "")
            put("facet", "")
            put("sectionItemsLimit", 20)
            put("includeHomeChapterVideoCards", false)
            put("homeEndUserIntegration", "INTEGRATION_WEB_PLAYER")
            put("includeEpisodeContentRatingsV2", false)
        }
        val homeQuery = pathfinderQueries["home"] ?: SavedQuery("home", HASH_HOME, guessed = true)
        val homeFuture = asyncIo {
            val root = runPathfinder(homeQuery, homeVars)
                ?: runPathfinder(homeQuery, homeVars, sendAppVersion = false)
            root?.let(::parsePathfinderHomeShelves).orEmpty()
        }
        val recentFuture = asyncIo {
            val recent = webApiGetJson("$ApiBase/me/player/recently-played?limit=25")
            (recent?.get("items") as? JsonArray).orEmpty().mapNotNull { elem ->
                val obj = elem as? JsonObject ?: return@mapNotNull null
                val trackObj = obj.obj("track") ?: return@mapNotNull null
                parseWebApiTrack(trackObj)
            }
        }
        val topFuture = asyncIo {
            val top = webApiGetJson("$ApiBase/me/top/tracks?limit=25&time_range=short_term")
            (top?.get("items") as? JsonArray).orEmpty().mapNotNull { elem ->
                (elem as? JsonObject)?.let(::parseWebApiTrack)
            }
        }
        val mediumTopFuture = asyncIo {
            val top = webApiGetJson("$ApiBase/me/top/tracks?limit=25&time_range=medium_term")
            (top?.get("items") as? JsonArray).orEmpty().mapNotNull { elem ->
                (elem as? JsonObject)?.let(::parseWebApiTrack)
            }
        }
        val playlistsAndLikedFuture = asyncIo {
            val playlists = fetchPlaylistsSync(limit = 25)
            val liked = playlists.firstOrNull { it.isLiked }
            val likedTracks = if (liked != null) {
                runCatching { fetchPlaylistTracksSync(liked, maxTracks = 25) }.getOrDefault(emptyList())
            } else {
                emptyList()
            }
            playlists to likedTracks
        }
        val albumsFuture = asyncIo {
            fetchSavedAlbumsSync(limit = 20)
        }

        homeFuture.awaitUntil(deadlineMs).orEmpty().forEach(::addShelf)

        val recentTracks = recentFuture.awaitUntil(deadlineMs).orEmpty()
        if (recentTracks.isNotEmpty()) {
            addShelf(
                IntegrationShelf(
                    id = "spotify_recent",
                    title = "Recently Played on Spotify",
                    subtitle = "Picked up from your session",
                    kind = "tracks",
                    tracks = recentTracks,
                ),
            )
        }

        val topTracks = topFuture.awaitUntil(deadlineMs).orEmpty()
        if (topTracks.isNotEmpty()) {
            addShelf(
                IntegrationShelf(
                    id = "spotify_top_tracks",
                    title = "Your Top Tracks on Spotify",
                    subtitle = "Short-term favorites",
                    kind = "tracks",
                    tracks = topTracks,
                ),
            )
        }

        val mediumTopTracks = mediumTopFuture.awaitUntil(deadlineMs).orEmpty()
        val topTrackIds = topTracks.mapNotNull { it.id }.toSet()
        val distinctMediumTracks = mediumTopTracks.filter { it.id == null || it.id !in topTrackIds }
        if (distinctMediumTracks.size >= 4) {
            addShelf(
                IntegrationShelf(
                    id = "spotify_medium_top_tracks",
                    title = "Your Medium-Term Favorites",
                    subtitle = "Tracks you keep coming back to",
                    kind = "tracks",
                    tracks = mediumTopTracks,
                ),
            )
        }

        // 3. Liked songs, user playlists & saved albums
        val (playlists, likedTracks) = playlistsAndLikedFuture.awaitUntil(deadlineMs)
            ?: (emptyList<IntegrationPlaylist>() to emptyList())
        if (likedTracks.isNotEmpty()) {
            addShelf(
                IntegrationShelf(
                    id = "spotify_liked",
                    title = "Spotify Liked Songs",
                    subtitle = "Your saved favorites",
                    kind = "tracks",
                    tracks = likedTracks,
                ),
            )
        }
        val userPlaylists = playlists.filterNot { it.isLiked }
        if (userPlaylists.isNotEmpty()) {
            addShelf(
                IntegrationShelf(
                    id = "spotify_playlists",
                    title = "Your Spotify Playlists",
                    subtitle = "Ready to browse or import",
                    kind = "playlists",
                    playlists = userPlaylists,
                ),
            )
        }
        val albums = albumsFuture.awaitUntil(deadlineMs).orEmpty()
        if (albums.isNotEmpty()) {
            addShelf(
                IntegrationShelf(
                    id = "spotify_albums",
                    title = "Saved Spotify Albums",
                    subtitle = "Albums from your library",
                    kind = "albums",
                    albums = albums,
                ),
            )
        }
        return shelves
    }

    override suspend fun topStats(timeRange: String, limit: Int): IntegrationTopStats {
        if (ensureToken() == null) return IntegrationTopStats(timeRange)
        val maxItems = limit.coerceIn(1, 30)
        val range = when (timeRange.lowercase(Locale.ROOT)) {
            "long_term", "medium_term", "short_term" -> timeRange.lowercase(Locale.ROOT)
            else -> "short_term"
        }
        val deadlineMs = System.currentTimeMillis() + 2_500L
        val tracksFut = asyncIo {
            val root = webApiGetJson("$ApiBase/me/top/tracks?limit=$maxItems&time_range=$range")
            (root?.get("items") as? JsonArray).orEmpty().mapNotNull { elem ->
                (elem as? JsonObject)?.let(::parseWebApiTrack)
            }
        }
        val artistsFut = asyncIo {
            val root = webApiGetJson("$ApiBase/me/top/artists?limit=${maxItems.coerceAtMost(15)}&time_range=$range")
            (root?.get("items") as? JsonArray).orEmpty().mapNotNull { elem ->
                val a = elem as? JsonObject ?: return@mapNotNull null
                val id = a.str("id") ?: return@mapNotNull null
                val name = a.str("name") ?: return@mapNotNull null
                val genres = (a["genres"] as? JsonArray).orEmpty()
                    .mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank) }
                IntegrationArtist(
                    id = id,
                    name = name,
                    genres = genres,
                    followers = a.obj("followers")?.num("total"),
                    artworkUrl = largestImage(a["images"] as? JsonArray),
                    shareUrl = a.obj("external_urls")?.str("spotify") ?: shareUrlFor("artist", id),
                )
            }
        }
        val topTracks = tracksFut.awaitUntil(deadlineMs).orEmpty().toMutableList()
        val topArtists = artistsFut.awaitUntil(deadlineMs).orEmpty().toMutableList()

        // Fallback when web-player token cannot access /me/top/*: derive rotation from recently played + Liked Songs
        if (topTracks.isEmpty()) {
            runCatching {
                val recent = webApiGetJson("$ApiBase/me/player/recently-played?limit=$maxItems")
                (recent?.get("items") as? JsonArray).orEmpty().forEach { elem ->
                    val trackObj = (elem as? JsonObject)?.obj("track") ?: return@forEach
                    parseWebApiTrack(trackObj)?.let { topTracks += it }
                }
            }
        }
        if (topTracks.isEmpty()) {
            val liked = runCatching { fetchPlaylistsSync(limit = 10).firstOrNull { it.isLiked } }.getOrNull()
            if (liked != null) {
                topTracks += runCatching { fetchPlaylistTracksSync(liked, maxTracks = maxItems) }.getOrDefault(emptyList())
            }
        }

        val dedupTracks = topTracks.distinctBy { it.id ?: "${it.title.lowercase(Locale.ROOT)}|${it.artist.lowercase(Locale.ROOT)}" }.take(maxItems)
        if (topArtists.isEmpty() && dedupTracks.isNotEmpty()) {
            val counts = LinkedHashMap<String, Pair<IntegrationArtist, Int>>()
            for (t in dedupTracks) {
                val lead = t.artist.split(",", "&", "feat.", "ft.").firstOrNull()?.trim().orEmpty()
                if (lead.isBlank() || lead.equals("Spotify", ignoreCase = true)) continue
                val key = lead.lowercase(Locale.ROOT)
                val cur = counts[key]
                if (cur != null) {
                    counts[key] = cur.first to (cur.second + 1)
                } else {
                    counts[key] = IntegrationArtist(
                        id = "name:$lead",
                        name = lead,
                        artworkUrl = t.artworkUrl,
                    ) to 1
                }
            }
            topArtists += counts.values.sortedByDescending { it.second }.take(maxItems.coerceAtMost(10)).map { it.first }
        }
        return IntegrationTopStats(
            timeRange = range,
            topTracks = dedupTracks,
            topArtists = topArtists.distinctBy { it.id }.take(maxItems),
        )
    }

    override suspend fun recommendations(
        seedTracks: List<String>,
        seedArtists: List<String>,
        limit: Int,
    ): List<IntegrationTrack> {
        if (ensureToken() == null) return emptyList()
        val maxItems = limit.coerceIn(1, 25)
        val market = candidateMarkets().firstOrNull() ?: "US"
        val collected = LinkedHashMap<String, IntegrationTrack>()
        val excludedTrackIds = HashSet<String>()

        fun addTrack(track: IntegrationTrack) {
            val key = track.id ?: "${track.title.lowercase(Locale.ROOT)}|${track.artist.lowercase(Locale.ROOT)}"
            if (track.id != null && track.id in excludedTrackIds) return
            collected.putIfAbsent(key, track)
        }

        val spotifyIdRegex = Regex("^[A-Za-z0-9]{22}$")
        val realTrackIds = seedTracks.map { it.substringAfterLast(':').trim() }.filter { spotifyIdRegex.matches(it) }.take(2)
        val realArtistIds = seedArtists.map { it.substringAfterLast(':').trim() }.filter { spotifyIdRegex.matches(it) }.take(3)
        excludedTrackIds += realTrackIds

        // 1. Try Spotify Web API /v1/recommendations when real Spotify IDs are provided
        if (realTrackIds.isNotEmpty() || realArtistIds.isNotEmpty()) {
            val params = buildList {
                if (realTrackIds.isNotEmpty()) add("seed_tracks=${realTrackIds.joinToString(",")}")
                if (realArtistIds.isNotEmpty()) add("seed_artists=${realArtistIds.joinToString(",")}")
                add("limit=$maxItems")
                add("market=$market")
            }.joinToString("&")
            runCatching {
                val recObj = webApiGetJson("$ApiBase/recommendations?$params")
                (recObj?.get("tracks") as? JsonArray).orEmpty().forEach { elem ->
                    (elem as? JsonObject)?.let(::parseWebApiTrack)?.let(::addTrack)
                }
            }
        }

        // 2. Fallback: artist top-tracks + Pathfinder/Web API search for artist/track seeds
        if (collected.size < maxItems) {
            for (artistId in realArtistIds) {
                if (collected.size >= maxItems) break
                runCatching {
                    val topObj = webApiGetJson("$ApiBase/artists/$artistId/top-tracks?market=$market")
                    (topObj?.get("tracks") as? JsonArray).orEmpty().forEach { elem ->
                        (elem as? JsonObject)?.let(::parseWebApiTrack)?.let(::addTrack)
                    }
                }
            }
        }

        if (collected.size < maxItems) {
            for (trackId in realTrackIds) {
                if (collected.size >= maxItems) break
                runCatching {
                    val trackObj = webApiGetJson("$ApiBase/tracks/$trackId?market=$market")
                    val leadArtist = (trackObj?.get("artists") as? JsonArray)?.firstOrNull() as? JsonObject
                    val leadArtistId = leadArtist?.str("id")
                    val leadArtistName = leadArtist?.str("name")
                    if (!leadArtistId.isNullOrBlank()) {
                        val topObj = webApiGetJson("$ApiBase/artists/$leadArtistId/top-tracks?market=$market")
                        (topObj?.get("tracks") as? JsonArray).orEmpty().forEach { elem ->
                            (elem as? JsonObject)?.let(::parseWebApiTrack)?.let(::addTrack)
                        }
                    }
                    if (collected.size < maxItems && !leadArtistName.isNullOrBlank()) {
                        search(leadArtistName, limit = maxItems).tracks.forEach(::addTrack)
                    }
                }
            }
        }

        if (collected.size < maxItems) {
            val textSeeds = (
                seedArtists.map { it.removePrefix("name:").trim() } +
                    seedTracks.map { it.removePrefix("query:").trim() }
                ).filter { it.isNotBlank() && !spotifyIdRegex.matches(it.substringAfterLast(':')) }.distinct().take(2)
            for (q in textSeeds) {
                if (collected.size >= maxItems) break
                runCatching { search(q, limit = maxItems).tracks.forEach(::addTrack) }
            }
        }

        return collected.values.take(maxItems)
    }

    override suspend fun lyrics(track: TrackQuery): String? {
        if (track.title.isBlank()) return null
        val cacheKey = "${track.isrc.orEmpty()}|${track.title.lowercase(Locale.ROOT)}|${track.artists.joinToString(",").lowercase(Locale.ROOT)}"
        lyricsCache[cacheKey]?.let { return it }
        lyricsMissCache[cacheKey]?.let { if (System.currentTimeMillis() - it < MissTtlMs) return null }

        var token = ensureToken() ?: return null
        val market = candidateMarkets().firstOrNull() ?: "US"
        val matched = matchCatalogTrack(track, market)
        if (matched == null) {
            recordLyricsMiss(cacheKey)
            return null
        }

        val url = "https://spclient.wg.spotify.com/color-lyrics/v2/track/${matched.id}?format=json&vocalRemoval=false&market=from_token"
        fun fetch(tok: String): HttpResponse {
            val headers = buildMap {
                put("Authorization", "Bearer $tok")
                put("Accept", "application/json")
                put("app-platform", "WebPlayer")
                put("Origin", "https://open.spotify.com")
                put("Referer", "https://open.spotify.com/")
                put("User-Agent", DesktopUserAgent)
                ensureClientToken()?.let { put("client-token", it) }
            }
            return runCatching { host.http(HttpRequest(url, headers = headers)) }
                .getOrElse { HttpResponse(599, ByteArray(0)) }
        }

        var resp = fetch(token)
        if (resp.code == 401 && refreshAccessTokenFromCookie()) {
            token = accessToken ?: run {
                recordLyricsMiss(cacheKey)
                return null
            }
            resp = fetch(token)
        }
        if (!resp.ok) {
            if (resp.code == 404) recordLyricsMiss(cacheKey)
            return null
        }
        val parsed = parseColorLyrics(resp.text)
        if (parsed.isNullOrBlank()) {
            recordLyricsMiss(cacheKey)
            return null
        }
        if (lyricsCache.size > 256) lyricsCache.clear()
        lyricsCache[cacheKey] = parsed
        return parsed
    }

    private fun recordLyricsMiss(key: String) {
        if (lyricsMissCache.size > 256) lyricsMissCache.clear()
        lyricsMissCache[key] = System.currentTimeMillis()
    }

    /** exposes current verified bearer token for host importers reusing this module's session */
    fun currentAccessToken(): String? = accessToken?.takeIf { accountState() is AccountState.SignedIn }

    /** exposes sp_dc cookie so host Canvas/importer can keep sessions unified */
    fun currentSpDcCookie(): String? = spDc

    // ---- playlists -----------------------------------------------------------------------------

    override suspend fun playlists(limit: Int): List<IntegrationPlaylist> = fetchPlaylistsSync(limit)

    private fun fetchPlaylistsSync(limit: Int): List<IntegrationPlaylist> {
        ensureToken() ?: return emptyList()
        val maxItems = limit.coerceIn(1, 500)

        // try Pathfinder first (works even on restricted web-player tokens & returns folders flattened)
        for (query in libraryQueries()) {
            val pf = readPlaylistsViaPathfinder(query, maxItems)
            if (pf != null && pf.size > 1) return pf
        }

        // fallback: Spotify Web API
        val result = mutableListOf<IntegrationPlaylist>()
        val likedTotal = webApiGetJson("$ApiBase/me/tracks?limit=1")?.num("total")?.toInt()
        result += IntegrationPlaylist(
            id = LikedId,
            name = "Liked Songs",
            trackCount = likedTotal,
            shareUrl = "https://open.spotify.com/collection/tracks",
            isLiked = true,
            isEditable = true,
        )

        var next: String? = "$ApiBase/me/playlists?limit=50"
        var pages = 0
        while (next != null && pages++ < MaxPages && result.size < maxItems + 1) {
            val page = webApiGetJson(next) ?: break
            (page["items"] as? JsonArray).orEmpty().forEach { element ->
                val p = element as? JsonObject ?: return@forEach
                val id = p.str("id") ?: return@forEach
                val name = p.str("name") ?: "Untitled playlist"
                val owner = p.obj("owner")
                val ownerName = owner?.str("display_name") ?: owner?.str("id")
                val ownerUrl = owner?.obj("external_urls")?.str("spotify")
                val count = (p.obj("tracks") ?: p.obj("items"))?.num("total")?.toInt()
                val myHandle = host.storage.get(KeyProfileHandle)
                result += IntegrationPlaylist(
                    id = id,
                    name = name,
                    description = p.str("description")?.takeIf { it.isNotBlank() },
                    trackCount = count,
                    ownerName = ownerName,
                    ownerUrl = ownerUrl,
                    artworkUrl = largestImage(p["images"] as? JsonArray),
                    shareUrl = p.obj("external_urls")?.str("spotify") ?: shareUrlFor("playlist", id),
                    isEditable = myHandle != null && owner?.str("id") == myHandle,
                )
            }
            next = page.str("next")?.takeIf { it.startsWith(ApiBase) }
        }
        return result
    }

    override suspend fun playlistTracks(playlist: IntegrationPlaylist): List<IntegrationTrack> =
        fetchPlaylistTracksSync(
            playlist = playlist,
            maxTracks = if (playlist.description == HOME_PREVIEW_MARKER) 25 else Int.MAX_VALUE,
        )

    private fun fetchPlaylistTracksSync(
        playlist: IntegrationPlaylist,
        maxTracks: Int = Int.MAX_VALUE,
    ): List<IntegrationTrack> {
        ensureToken()

        // 1. Pathfinder when captured
        val pfCandidates = if (playlist.isLiked) likedQueries() else playlistQueries()
        for (query in pfCandidates) {
            val tracks = readTracksViaPathfinder(query, playlist, maxTracks)
            if (tracks != null && (tracks.isNotEmpty() || (playlist.trackCount ?: 0) == 0)) {
                return if (maxTracks < Int.MAX_VALUE) tracks.take(maxTracks) else tracks
            }
        }

        // 2. Spotify Web API (trying /tracks and /items, plus market fallbacks)
        val webTracks = readPlaylistTracksViaWebApi(playlist, maxTracks)
        if (webTracks.isNotEmpty()) return if (maxTracks < Int.MAX_VALUE) webTracks.take(maxTracks) else webTracks

        // 3. Public embed fallback for non-liked playlists
        if (!playlist.isLiked) {
            val embed = resolveViaEmbed("playlist", playlist.id)
            if (embed != null && embed.tracks.isNotEmpty()) {
                return if (maxTracks < Int.MAX_VALUE) embed.tracks.take(maxTracks) else embed.tracks
            }
        }
        return emptyList()
    }

    // ---- saved albums --------------------------------------------------------------------------

    override suspend fun savedAlbums(limit: Int): List<IntegrationAlbum> = fetchSavedAlbumsSync(limit)

    private fun fetchSavedAlbumsSync(limit: Int): List<IntegrationAlbum> {
        ensureToken() ?: return emptyList()
        val maxItems = limit.coerceIn(1, 500)
        val out = LinkedHashMap<String, IntegrationAlbum>()

        // 1. Spotify Web API /me/albums (includes added_at, release_date, total_tracks, shareUrl)
        var next: String? = "$ApiBase/me/albums?limit=50"
        var pages = 0
        while (next != null && pages++ < MaxPages && out.size < maxItems) {
            val page = webApiGetJson(next) ?: break
            (page["items"] as? JsonArray).orEmpty().forEach { element ->
                val entry = element as? JsonObject ?: return@forEach
                val album = entry.obj("album") ?: return@forEach
                val id = album.str("id") ?: return@forEach
                val name = album.str("name") ?: return@forEach
                val artists = (album["artists"] as? JsonArray).orEmpty()
                    .mapNotNull { (it as? JsonObject)?.str("name") }
                    .joinToString(", ")
                out[id] = IntegrationAlbum(
                    id = id,
                    name = name,
                    artist = artists,
                    trackCount = album.num("total_tracks")?.toInt(),
                    releaseYear = album.str("release_date")?.take(4)?.takeIf { it.length == 4 },
                    artworkUrl = largestImage(album["images"] as? JsonArray),
                    shareUrl = album.obj("external_urls")?.str("spotify") ?: shareUrlFor("album", id),
                    addedAtMs = parseIsoMs(entry.str("added_at")),
                )
            }
            next = page.str("next")?.takeIf { it.startsWith(ApiBase) }
        }
        if (out.isNotEmpty()) return out.values.toList()

        // 2. Fallback: extract saved albums from Pathfinder libraryV*
        bestLibraryQuery()?.let { query ->
            var offset = 0
            var pfPages = 0
            while (pfPages++ < 20 && out.size < maxItems) {
                val page = runPathfinder(query, defaultLibraryVariables(offset, 50)) ?: break
                val before = out.size
                collectPathfinderAlbums(page, out)
                val count = libraryPageSize(page, query.name)
                if (count <= 0 || out.size == before && pfPages > 2) break
                offset += count
            }
        }
        return out.values.toList()
    }

    override suspend fun albumTracks(album: IntegrationAlbum): List<IntegrationTrack> {
        val tracks = fetchAlbumTracksWithMarketFallback(album.id, album.name, album.artworkUrl)
        if (tracks.isNotEmpty()) return tracks
        return resolveViaEmbed("album", album.id)?.tracks.orEmpty()
    }

    // ---- country-resilient link resolving & copyable share URLs --------------------------------

    override fun shareUrlFor(kind: String, id: String): String {
        val cleanKind = when (kind.lowercase()) {
            "playlist" -> "playlist"
            "album" -> "album"
            "artist" -> "artist"
            else -> "track"
        }
        return "https://open.spotify.com/$cleanKind/$id"
    }

    override suspend fun resolveLink(url: String): ResolvedLinkResult? {
        val match = SpotifyUrlRegex.find(url.trim()) ?: return null
        val kind = match.groupValues[1].lowercase()
        val id = match.groupValues[2]

        // 1. Try signed-in / refreshed token OR anonymous Spotify web token against Web API (unlimited pagination + multi-market)
        val token = ensureToken() ?: fetchAnonymousWebToken()
        if (token != null) {
            val apiResult = when (kind) {
                "playlist" -> resolvePlaylistViaApi(id, token)
                "album" -> resolveAlbumViaApi(id, token)
                "track" -> resolveTrackViaApi(id, token)
                "artist" -> resolveArtistViaApi(id, token)
                else -> null
            }
            if (apiResult != null && (apiResult.tracks.isNotEmpty() || kind == "artist")) return apiResult
        }

        // 2. If signed in with Pathfinder playlist query, try Pathfinder for full pagination
        if (kind == "playlist" && accessToken != null) {
            val stub = IntegrationPlaylist(id = id, name = "Spotify playlist", shareUrl = shareUrlFor("playlist", id))
            for (q in playlistQueries()) {
                val tracks = readTracksViaPathfinder(q, stub)
                if (!tracks.isNullOrEmpty()) {
                    val meta = resolveViaEmbed(kind, id)
                    return ResolvedLinkResult(
                        kind = kind,
                        id = id,
                        name = meta?.name ?: "Spotify playlist",
                        ownerName = meta?.ownerName,
                        ownerAvatarUrl = meta?.ownerAvatarUrl,
                        ownerUrl = meta?.ownerUrl,
                        artworkUrl = meta?.artworkUrl,
                        shareUrl = shareUrlFor("playlist", id),
                        tracks = tracks,
                    )
                }
            }
        }

        // 3. Universal public embed fallback (works in any country, supports __NEXT_DATA__ and initial-state)
        return resolveViaEmbed(kind, id)
    }

    private fun resolvePlaylistViaApi(id: String, token: String): ResolvedLinkResult? {
        val markets = candidateMarkets()
        var meta: JsonObject? = null
        var chosenMarket = "US"
        for (market in markets) {
            val res = httpGetWithToken("$ApiBase/playlists/$id?market=$market&fields=id,name,owner,images,external_urls,tracks.total", token)
            if (res.ok) {
                meta = parseObj(res.text)
                chosenMarket = market
                break
            }
            if (res.code == 401) break
        }
        val name = meta?.str("name") ?: return null
        val owner = meta.obj("owner")
        val ownerName = owner?.str("display_name") ?: owner?.str("id")
        val ownerUrl = owner?.obj("external_urls")?.str("spotify")
        val cover = largestImage(meta["images"] as? JsonArray)
        val tracks = mutableListOf<IntegrationTrack>()
        var next: String? = "$ApiBase/playlists/$id/tracks?limit=100&market=$chosenMarket"
        var triedItems = false
        var pages = 0
        while (next != null && pages++ < MaxPages) {
            val res = httpGetWithToken(next, token)
            if ((res.code == 403 || res.code == 404) && !triedItems) {
                triedItems = true
                next = "$ApiBase/playlists/$id/items?limit=100&market=$chosenMarket"
                continue
            }
            if (!res.ok) break
            triedItems = true
            val page = parseObj(res.text) ?: break
            (page["items"] as? JsonArray).orEmpty().forEach { elem ->
                val entry = elem as? JsonObject ?: return@forEach
                val tObj = entry.obj("track") ?: entry.obj("item") ?: return@forEach
                parseWebApiTrack(tObj, addedAtMs = parseIsoMs(entry.str("added_at")))?.let { tracks += it }
            }
            next = page.str("next")?.takeIf { it.startsWith(ApiBase) }
        }
        if (tracks.isEmpty()) return null
        return ResolvedLinkResult(
            kind = "playlist",
            id = id,
            name = name,
            ownerName = ownerName,
            ownerUrl = ownerUrl,
            artworkUrl = cover,
            shareUrl = shareUrlFor("playlist", id),
            tracks = tracks,
        )
    }

    private fun resolveAlbumViaApi(id: String, token: String): ResolvedLinkResult? {
        for (market in candidateMarkets()) {
            val res = httpGetWithToken("$ApiBase/albums/$id?market=$market", token)
            if (!res.ok) {
                if (res.code == 401) break
                continue
            }
            val album = parseObj(res.text) ?: continue
            val name = album.str("name") ?: continue
            val cover = largestImage(album["images"] as? JsonArray)
            val artist = (album["artists"] as? JsonArray).orEmpty()
                .mapNotNull { (it as? JsonObject)?.str("name") }
                .joinToString(", ")
            val tracks = mutableListOf<IntegrationTrack>()
            val firstTracks = album.obj("tracks")
            (firstTracks?.get("items") as? JsonArray).orEmpty().forEach { elem ->
                val tObj = elem as? JsonObject ?: return@forEach
                parseWebApiTrack(tObj, fallbackAlbum = name, fallbackCover = cover)?.let { tracks += it }
            }
            var next = firstTracks?.str("next")?.takeIf { it.startsWith(ApiBase) }
            var pages = 0
            while (next != null && pages++ < 40) {
                val pRes = httpGetWithToken(next, token)
                if (!pRes.ok) break
                val page = parseObj(pRes.text) ?: break
                (page["items"] as? JsonArray).orEmpty().forEach { elem ->
                    val tObj = elem as? JsonObject ?: return@forEach
                    parseWebApiTrack(tObj, fallbackAlbum = name, fallbackCover = cover)?.let { tracks += it }
                }
                next = page.str("next")?.takeIf { it.startsWith(ApiBase) }
            }
            if (tracks.isNotEmpty()) {
                return ResolvedLinkResult(
                    kind = "album",
                    id = id,
                    name = name,
                    ownerName = artist.ifBlank { null },
                    artworkUrl = cover,
                    shareUrl = shareUrlFor("album", id),
                    tracks = tracks,
                )
            }
        }
        return null
    }

    private fun resolveTrackViaApi(id: String, token: String): ResolvedLinkResult? {
        for (market in candidateMarkets()) {
            val res = httpGetWithToken("$ApiBase/tracks/$id?market=$market", token)
            if (!res.ok) {
                if (res.code == 401) break
                continue
            }
            val obj = parseObj(res.text) ?: continue
            val track = parseWebApiTrack(obj) ?: continue
            return ResolvedLinkResult(
                kind = "track",
                id = id,
                name = track.title,
                ownerName = track.artist.ifBlank { null },
                artworkUrl = track.artworkUrl,
                shareUrl = shareUrlFor("track", id),
                tracks = listOf(track),
            )
        }
        return null
    }

    private fun resolveArtistViaApi(id: String, token: String): ResolvedLinkResult? {
        val market = candidateMarkets().firstOrNull() ?: "US"
        val deadlineMs = System.currentTimeMillis() + 3_800L
        val artistFut = asyncIo {
            val res = httpGetWithToken("$ApiBase/artists/$id", token)
            if (res.ok) parseObj(res.text) else null
        }
        val topTracksFut = asyncIo {
            val res = httpGetWithToken("$ApiBase/artists/$id/top-tracks?market=$market", token)
            if (!res.ok) return@asyncIo emptyList()
            val obj = parseObj(res.text) ?: return@asyncIo emptyList()
            (obj["tracks"] as? JsonArray).orEmpty().mapNotNull { elem ->
                (elem as? JsonObject)?.let(::parseWebApiTrack)
            }
        }
        val artistObj = artistFut.awaitUntil(deadlineMs)
        val apiTracks = topTracksFut.awaitUntil(deadlineMs).orEmpty()

        val embed = if (artistObj == null || apiTracks.isEmpty()) resolveViaEmbed("artist", id) else null
        val name = artistObj?.str("name")?.takeIf { it.isNotBlank() }
            ?: embed?.name?.takeIf { it.isNotBlank() && it != "Spotify artist" }
            ?: return null
        val avatar = largestImage(artistObj?.get("images") as? JsonArray) ?: embed?.artworkUrl
        val genres = (artistObj?.get("genres") as? JsonArray).orEmpty()
            .mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank) }
        val followers = artistObj?.obj("followers")?.num("total")
        val followersText = followers?.takeIf { it > 0L }?.let { "${formatCompactCount(it)} followers" }
        val tracks = LinkedHashMap<String, IntegrationTrack>()
        (apiTracks + embed?.tracks.orEmpty()).forEach { t ->
            val key = t.id ?: "${t.title.lowercase(Locale.ROOT)}|${t.artist.lowercase(Locale.ROOT)}"
            tracks.putIfAbsent(key, t.copy(artistId = t.artistId ?: id))
        }
        return ResolvedLinkResult(
            kind = "artist",
            id = id,
            name = name,
            ownerName = genres.take(4).joinToString(" · ").ifBlank { null },
            ownerUrl = followersText,
            artworkUrl = avatar ?: tracks.values.firstOrNull()?.artworkUrl,
            shareUrl = artistObj?.obj("external_urls")?.str("spotify") ?: shareUrlFor("artist", id),
            tracks = tracks.values.toList(),
        )
    }

    private fun formatCompactCount(count: Long): String = when {
        count >= 1_000_000L -> String.format(Locale.US, "%.1f", count / 1_000_000.0).removeSuffix(".0") + "M"
        count >= 1_000L -> String.format(Locale.US, "%.1f", count / 1_000.0).removeSuffix(".0") + "K"
        else -> count.toString()
    }

    internal fun resolveViaEmbed(kind: String, id: String): ResolvedLinkResult? {
        val resp = runCatching {
            host.http(
                HttpRequest(
                    url = "https://open.spotify.com/embed/$kind/$id",
                    headers = mapOf(
                        "User-Agent" to DesktopUserAgent,
                        "Accept-Language" to "en-US,en;q=0.9",
                    ),
                ),
            )
        }.getOrNull() ?: return null
        if (!resp.ok) return null
        return parseEmbedHtml(resp.text, kind, id)
    }

    internal fun parseEmbedHtml(html: String, kind: String, id: String): ResolvedLinkResult? {
        val entity = extractNextDataEntity(html) ?: extractInitialStateEntity(html) ?: return null
        val name = entity.str("name") ?: entity.str("title") ?: "Spotify $kind"
        val cover = largestImage(entity.path("coverArt", "sources") as? JsonArray)
            ?: largestImage(entity.path("visualIdentity", "image") as? JsonArray)
        val owner = entity.str("subtitle")?.replace('\u00A0', ' ')

        if (kind == "track") {
            val artist = (entity["artists"] as? JsonArray).orEmpty()
                .mapNotNull { (it as? JsonObject)?.str("name") }
                .joinToString(", ")
                .ifBlank { owner.orEmpty() }
            val track = IntegrationTrack(
                id = id,
                title = name,
                artist = artist,
                durationMs = entity.num("duration"),
                artworkUrl = cover,
                shareUrl = shareUrlFor("track", id),
                sourceId = "spotify:track:$id",
            )
            return ResolvedLinkResult(
                kind = "track",
                id = id,
                name = name,
                ownerName = artist.ifBlank { null },
                artworkUrl = cover,
                shareUrl = shareUrlFor("track", id),
                tracks = listOf(track),
            )
        }

        val albumName = if (kind == "album") name else null
        val tracks = (entity["trackList"] as? JsonArray).orEmpty().mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val title = obj.str("title") ?: return@mapNotNull null
            val uri = obj.str("uri")
            val trackId = uri?.removePrefix("spotify:track:")?.takeIf { uri.startsWith("spotify:track:") }
            val trackCover = largestImage(obj.path("coverArt", "sources") as? JsonArray)
            IntegrationTrack(
                id = trackId,
                title = title,
                artist = obj.str("subtitle").orEmpty().replace('\u00A0', ' '),
                album = albumName,
                durationMs = obj.num("duration"),
                artworkUrl = trackCover ?: if (kind == "album" || kind == "artist") cover else null,
                shareUrl = trackId?.let { shareUrlFor("track", it) },
                sourceId = uri?.takeIf { it.startsWith("spotify:track:") },
                artistId = if (kind == "artist") id else null,
            )
        }
        if (tracks.isEmpty()) return null
        val warnings = buildList {
            if (kind == "playlist" && tracks.size >= 100) {
                add("Public Spotify links only include the first 100 songs. Sign in to the Spotify integration for full playlists.")
            }
        }
        return ResolvedLinkResult(
            kind = kind,
            id = id,
            name = name,
            ownerName = owner,
            artworkUrl = cover,
            shareUrl = shareUrlFor(kind, id),
            tracks = tracks,
            warnings = warnings,
        )
    }

    private fun extractNextDataEntity(html: String): JsonObject? {
        val raw = NextDataRegex.find(html)?.groupValues?.get(1) ?: return null
        return parseObj(raw)?.path("props", "pageProps", "state", "data", "entity") as? JsonObject
    }

    private fun extractInitialStateEntity(html: String): JsonObject? {
        val raw = InitialStateRegex.find(html)?.groupValues?.get(1)?.trim() ?: return null
        val decoded = runCatching { String(Base64.getDecoder().decode(raw), Charsets.UTF_8) }.getOrNull() ?: return null
        val root = parseObj(decoded) ?: return null
        return root.path("data", "entity") as? JsonObject
            ?: root.obj("entity")
    }

    // ---- Web API & Pathfinder helpers ----------------------------------------------------------

    private fun readPlaylistTracksViaWebApi(
        playlist: IntegrationPlaylist,
        maxTracks: Int = Int.MAX_VALUE,
    ): List<IntegrationTrack> {
        val markets = if (maxTracks < Int.MAX_VALUE) candidateMarkets().take(2) else candidateMarkets()
        val pageLimit = if (maxTracks < Int.MAX_VALUE) {
            maxTracks.coerceIn(1, if (playlist.isLiked) 50 else 100)
        } else {
            if (playlist.isLiked) 50 else 100
        }
        for (market in markets) {
            val tracks = mutableListOf<IntegrationTrack>()
            var next: String? = if (playlist.isLiked) {
                "$ApiBase/me/tracks?limit=$pageLimit&market=$market"
            } else {
                "$ApiBase/playlists/${playlist.id}/tracks?limit=$pageLimit&market=$market"
            }
            var triedItems = playlist.isLiked
            var pages = 0
            while (next != null && pages++ < MaxPages && tracks.size < maxTracks) {
                val res = webApiGet(next, retryRefresh = true) ?: break
                if ((res.code == 403 || res.code == 404) && !triedItems) {
                    triedItems = true
                    next = "$ApiBase/playlists/${playlist.id}/items?limit=$pageLimit&market=$market"
                    continue
                }
                if (!res.ok) break
                triedItems = true
                val page = parseObj(res.text) ?: break
                (page["items"] as? JsonArray).orEmpty().forEach { elem ->
                    if (tracks.size >= maxTracks) return@forEach
                    val entry = elem as? JsonObject ?: return@forEach
                    val tObj = entry.obj("track") ?: entry.obj("item") ?: return@forEach
                    parseWebApiTrack(tObj, addedAtMs = parseIsoMs(entry.str("added_at")))?.let { tracks += it }
                }
                next = if (tracks.size >= maxTracks) null else page.str("next")?.takeIf { it.startsWith(ApiBase) }
            }
            if (tracks.isNotEmpty()) return tracks
        }
        return emptyList()
    }

    private fun fetchAlbumTracksWithMarketFallback(
        albumId: String,
        albumName: String,
        albumCover: String?,
    ): List<IntegrationTrack> {
        val token = ensureToken() ?: fetchAnonymousWebToken() ?: return emptyList()
        for (market in candidateMarkets()) {
            val tracks = mutableListOf<IntegrationTrack>()
            var next: String? = "$ApiBase/albums/$albumId/tracks?limit=50&market=$market"
            var pages = 0
            while (next != null && pages++ < 40) {
                val res = httpGetWithToken(next, token)
                if (!res.ok) break
                val page = parseObj(res.text) ?: break
                (page["items"] as? JsonArray).orEmpty().forEach { elem ->
                    val tObj = elem as? JsonObject ?: return@forEach
                    parseWebApiTrack(tObj, fallbackAlbum = albumName, fallbackCover = albumCover)?.let { tracks += it }
                }
                next = page.str("next")?.takeIf { it.startsWith(ApiBase) }
            }
            if (tracks.isNotEmpty()) return tracks
        }
        return emptyList()
    }

    private fun readPlaylistsViaPathfinder(query: SavedQuery, maxItems: Int): List<IntegrationPlaylist>? {
        val playlists = LinkedHashMap<String, IntegrationPlaylist>()
        var likedCount: Int? = null
        var offset = 0
        var pages = 0
        while (pages++ < 40 && playlists.size < maxItems) {
            val page = runPathfinder(query, defaultLibraryVariables(offset, 50)) ?: return if (pages == 1) null else break
            val before = playlists.size
            collectPathfinderPlaylists(page, null, playlists) { likedCount = it }
            val count = libraryPageSize(page, query.name)
            if (count <= 0 || (playlists.size == before && count < 50)) break
            offset += count
        }
        val liked = IntegrationPlaylist(
            id = LikedId,
            name = "Liked Songs",
            trackCount = likedCount,
            shareUrl = "https://open.spotify.com/collection/tracks",
            isLiked = true,
            isEditable = true,
        )
        return listOf(liked) + playlists.values
    }

    private fun readTracksViaPathfinder(
        query: SavedQuery,
        playlist: IntegrationPlaylist,
        maxTracks: Int = Int.MAX_VALUE,
    ): List<IntegrationTrack>? {
        val uri = if (playlist.isLiked) null else "spotify:playlist:${playlist.id}"
        val tracks = mutableListOf<IntegrationTrack>()
        var offset = 0
        var pages = 0
        val pageLimit = if (maxTracks < Int.MAX_VALUE) maxTracks.coerceIn(1, 100) else 100
        while (pages++ < MaxPages && tracks.size < maxTracks) {
            val vars = buildJsonObject {
                put("offset", offset)
                put("limit", pageLimit)
                if (uri != null) put("uri", uri)
                if (query.name == "fetchPlaylist" || query.name == "fetchPlaylistWithGatedEntityRelations") {
                    put("enableWatchFeedEntrypoint", false)
                }
            }
            val page = runPathfinder(query, vars) ?: return if (pages == 1) null else tracks
            val items = trackPageItems(page, playlist.isLiked)
            val found = mutableListOf<IntegrationTrack>()
            if (items != null) {
                items.forEach { item ->
                    val addedAt = parseIsoMs(item.path("addedAt")?.let { (it as? JsonObject)?.str("isoString") ?: (it as? JsonPrimitive)?.contentOrNull })
                    val sub = mutableListOf<IntegrationTrack>()
                    collectPathfinderTracks(item, null, sub)
                    sub.forEach { found += it.copy(addedAtMs = addedAt) }
                }
            } else {
                collectPathfinderTracks(page["data"] ?: page, null, found)
            }
            if (found.isEmpty()) break
            tracks += found
            if (tracks.size >= maxTracks) break
            val pageCount = items?.size ?: found.size
            val total = trackPageTotal(page, playlist.isLiked)
            offset += pageCount
            if (pageCount == 0 || (total != null && offset >= total)) break
        }
        return tracks
    }

    private fun queryPathfinderProfile(): IntegrationProfile? {
        val query = pathfinderQueries["profileAttributes"] ?: return null
        val page = runPathfinder(query, JsonObject(emptyMap())) ?: return null
        val prof = page.path("data", "me", "profile") as? JsonObject ?: return null
        val name = prof.str("name") ?: prof.str("username") ?: return null
        val handle = prof.str("username")
        val avatar = largestImage(prof.path("avatar", "sources") as? JsonArray)
        return IntegrationProfile(
            displayName = name,
            handle = handle,
            avatarUrl = avatar,
            profileUrl = handle?.let { "https://open.spotify.com/user/$it" },
        )
    }

    private fun runPathfinder(
        query: SavedQuery,
        variables: JsonObject,
        allowRetry: Boolean = true,
        sendAppVersion: Boolean = true,
    ): JsonObject? {
        val token = ensureToken() ?: return null
        val ct = ensureClientToken()
        val extensions = buildJsonObject {
            putJsonObject("persistedQuery") {
                put("version", 1)
                put("sha256Hash", query.hash)
            }
        }
        val headers = buildMap {
            put("Authorization", "Bearer $token")
            put("Accept", "application/json")
            put("Origin", "https://open.spotify.com")
            put("Referer", "https://open.spotify.com/")
            put("User-Agent", DesktopUserAgent)
            put("app-platform", appPlatform ?: "WebPlayer")
            if (sendAppVersion) {
                put("spotify-app-version", appVersion ?: DEFAULT_APP_VERSION)
            } else {
                appVersion?.takeIf { it.isNotBlank() }?.let { put("spotify-app-version", it) }
            }
            ct?.let { put("Client-Token", it) }
        }
        val resp = runCatching {
            if (query.post) {
                val body = buildJsonObject {
                    put("variables", variables)
                    put("operationName", query.name)
                    put("extensions", extensions)
                }.toString().toByteArray()
                host.http(HttpRequest(query.url, method = "POST", headers = headers, body = body, contentType = "application/json"))
            } else {
                val url = "${query.url}?operationName=${enc(query.name)}&variables=${enc(variables.toString())}&extensions=${enc(extensions.toString())}"
                host.http(HttpRequest(url, headers = headers))
            }
        }.getOrNull() ?: return null
        if ((resp.code == 401 || resp.code == 403 || resp.code == 400) && allowRetry) {
            clientToken = null
            if ((resp.code == 401 || resp.code == 403) && spDc != null) {
                refreshAccessTokenFromCookie()
            }
            if (resp.code != 400 || ct != null) {
                return runPathfinder(query, variables, allowRetry = false, sendAppVersion = sendAppVersion)
            }
        }
        if (!resp.ok) return null
        val obj = parseObj(resp.text) ?: return null
        val errMsg = (obj["errors"] as? JsonArray)?.firstOrNull()?.let { (it as? JsonObject)?.str("message") }
        if (!errMsg.isNullOrBlank() && errMsg.contains("PersistedQueryNotFound", ignoreCase = true)) return null
        return if (obj["data"] is JsonObject) obj else null
    }

    private fun ensureToken(): String? {
        val tok = accessToken
        val exp = accessTokenExpiresAtMs
        if (tok != null && (exp == 0L || System.currentTimeMillis() < exp - 30_000L)) {
            return tok
        }
        synchronized(tokenLock) {
            val reTok = accessToken
            val reExp = accessTokenExpiresAtMs
            if (reTok != null && (reExp == 0L || System.currentTimeMillis() < reExp - 30_000L)) {
                return reTok
            }
            if (refreshAccessTokenFromCookie()) return accessToken
            return reTok?.takeIf { reExp == 0L || System.currentTimeMillis() < reExp }
        }
    }

    private fun refreshAccessTokenFromCookie(): Boolean {
        val cookie = spDc ?: return false
        // 1. Mint real WebPlayer /api/token via host offscreen WebView (handles Spotify's bundle TOTP)
        val mintedRaw = runCatching { host.mintSpotifyWebToken(cookie) }.getOrNull()
        if (!mintedRaw.isNullOrBlank()) {
            val obj = parseObj(mintedRaw)
            val tok = obj?.str("accessToken")?.takeIf { it.length >= 20 }
            val anon = (obj?.get("isAnonymous") as? JsonPrimitive)?.booleanOrNull
            if (tok != null && anon != true) {
                val newCid = obj.str("clientId")?.takeIf { it.isNotBlank() }
                if (newCid != null && newCid != clientId) clientToken = null
                newCid?.let { clientId = it }
                accessToken = tok
                accessTokenExpiresAtMs = obj.num("accessTokenExpirationTimestampMs") ?: (System.currentTimeMillis() + 45 * 60_000L)
                host.storage.set(KeyExpired, null)
                tokenVerified = true
                return true
            }
        }
        val headers = mapOf(
            "Cookie" to "sp_dc=$cookie",
            "User-Agent" to DesktopUserAgent,
            "Accept" to "application/json",
            "Origin" to "https://open.spotify.com",
            "Referer" to "https://open.spotify.com/",
        )
        // 2. Fallback: legacy /get_access_token
        val res = runCatching {
            host.http(HttpRequest("https://open.spotify.com/get_access_token?reason=transport&productType=web-player", headers = headers))
        }.getOrNull()
        if (res != null && res.ok) {
            val obj = parseObj(res.text)
            val tok = obj?.str("accessToken")?.takeIf { it.length >= 20 }
            val anon = (obj?.get("isAnonymous") as? JsonPrimitive)?.booleanOrNull
            if (tok != null && anon != true) {
                accessToken = tok
                obj.str("clientId")?.let { clientId = it }
                accessTokenExpiresAtMs = obj.num("accessTokenExpirationTimestampMs") ?: (System.currentTimeMillis() + 45 * 60_000L)
                host.storage.set(KeyExpired, null)
                tokenVerified = true
                return true
            }
        }
        // 3. Fallback: inline <script id="session"> on open.spotify.com
        val page = runCatching {
            host.http(HttpRequest("https://open.spotify.com/", headers = headers + ("Accept" to "text/html")))
        }.getOrNull()
        if (page != null && page.ok) {
            val sessionRaw = SessionScriptRegex.find(page.text)?.groupValues?.get(1)
            val session = sessionRaw?.let(::parseObj)
            val tok = session?.str("accessToken")?.takeIf { it.length >= 20 }
            val anon = (session?.get("isAnonymous") as? JsonPrimitive)?.booleanOrNull
            if (tok != null && anon != true) {
                accessToken = tok
                session.str("clientId")?.let { clientId = it }
                accessTokenExpiresAtMs = session.num("accessTokenExpirationTimestampMs") ?: (System.currentTimeMillis() + 45 * 60_000L)
                host.storage.set(KeyExpired, null)
                tokenVerified = true
                return true
            }
        }
        return false
    }

    private fun fetchAnonymousWebToken(): String? {
        val now = System.currentTimeMillis()
        cachedAnonToken?.takeIf { now < cachedAnonExpiryMs - 30_000 }?.let { return it }
        val res = runCatching {
            host.http(
                HttpRequest(
                    "https://open.spotify.com/get_access_token?reason=transport&productType=web-player",
                    headers = mapOf("User-Agent" to DesktopUserAgent, "Accept" to "application/json"),
                ),
            )
        }.getOrNull() ?: return null
        if (!res.ok) return null
        val obj = parseObj(res.text) ?: return null
        val tok = obj.str("accessToken")?.takeIf { it.length >= 20 } ?: return null
        cachedAnonToken = tok
        cachedAnonExpiryMs = obj.num("accessTokenExpirationTimestampMs") ?: (now + 20 * 60_000L)
        return tok
    }

    private fun ensureClientToken(): String? {
        val now = System.currentTimeMillis()
        val exp = clientTokenExpiresAtMs
        clientToken?.takeIf { it.isNotBlank() && (exp == 0L || now < exp - 60_000L) }?.let { return it }
        synchronized(clientTokenLock) {
            val reExp = clientTokenExpiresAtMs
            clientToken?.takeIf { it.isNotBlank() && (reExp == 0L || System.currentTimeMillis() < reExp - 60_000L) }?.let { return it }
            val cid = clientId
                ?: run {
                    if (spDc != null) refreshAccessTokenFromCookie()
                    clientId
                }
                ?: DefaultWebPlayerClientId
            val ver = clientVersion ?: fetchClientVersion() ?: FallbackClientVersion
            val body = buildJsonObject {
                putJsonObject("client_data") {
                    put("client_version", ver)
                    put("client_id", cid)
                    putJsonObject("js_sdk_data") {
                        put("device_brand", "unknown")
                        put("device_model", "unknown")
                        put("os", "windows")
                        put("os_version", "NT 10.0")
                        put("device_id", UUID.randomUUID().toString())
                        put("device_type", "computer")
                    }
                }
            }.toString().toByteArray()
            val resp = runCatching {
                host.http(
                    HttpRequest(
                        "https://clienttoken.spotify.com/v1/clienttoken",
                        method = "POST",
                        headers = mapOf("Accept" to "application/json", "User-Agent" to DesktopUserAgent),
                        body = body,
                        contentType = "application/json",
                    ),
                )
            }.getOrNull() ?: return null
            if (!resp.ok) return null
            val grantedObj = parseObj(resp.text)?.path("granted_token") as? JsonObject ?: return null
            val granted = grantedObj.str("token")?.takeIf { it.isNotBlank() } ?: return null
            val refreshSec = grantedObj.num("refresh_after_seconds")
                ?: grantedObj.num("expires_after_seconds")
                ?: (12L * 3600L)
            clientToken = granted
            clientTokenExpiresAtMs = System.currentTimeMillis() + refreshSec.coerceIn(300L, 14L * 86_400L) * 1000L
            return granted
        }
    }

    private fun fetchClientVersion(): String? {
        val resp = runCatching {
            host.http(HttpRequest("https://open.spotify.com/", headers = mapOf("User-Agent" to DesktopUserAgent)))
        }.getOrNull() ?: return null
        val raw = AppServerConfigRegex.find(resp.text)?.groupValues?.get(1)?.trim() ?: return null
        val decoded = runCatching { String(Base64.getDecoder().decode(raw), Charsets.UTF_8) }.getOrNull() ?: return null
        return parseObj(decoded)?.str("clientVersion")?.takeIf { it.isNotBlank() }?.also { clientVersion = it }
    }

    private fun webApiGet(url: String, retryRefresh: Boolean): HttpResponse? {
        val tok = accessToken ?: return null
        val first = httpGetWithToken(url, tok)
        if (first.code == 401 && retryRefresh && refreshAccessTokenFromCookie()) {
            val fresh = accessToken ?: return first
            return httpGetWithToken(url, fresh)
        }
        return first
    }

    private fun webApiGetJson(url: String): JsonObject? {
        val res = webApiGet(url, retryRefresh = true) ?: return null
        return if (res.ok) parseObj(res.text) else null
    }

    private fun httpGetWithToken(url: String, token: String): HttpResponse =
        runCatching {
            val headers = buildMap {
                put("Authorization", "Bearer $token")
                put("Accept", "application/json")
                put("User-Agent", DesktopUserAgent)
                put("app-platform", appPlatform ?: "WebPlayer")
                put("Origin", "https://open.spotify.com")
                put("Referer", "https://open.spotify.com/")
                clientToken?.takeIf { it.isNotBlank() }?.let { put("Client-Token", it) }
            }
            host.http(HttpRequest(url = url, headers = headers))
        }.getOrElse { HttpResponse(599, ByteArray(0)) }

    private fun candidateMarkets(): List<String> = buildList {
        host.storage.get(KeyProfileRegion)?.takeIf { it.length == 2 }?.let { add(it.uppercase()) }
        add("US")
        add("GB")
        add("JP")
    }.distinct()

    // ---- JSON parsing helpers ------------------------------------------------------------------

    private fun parseWebApiTrack(
        obj: JsonObject,
        addedAtMs: Long? = null,
        fallbackAlbum: String? = null,
        fallbackCover: String? = null,
    ): IntegrationTrack? {
        if (obj.str("type") == "episode") return null
        val title = obj.str("name") ?: return null
        val id = obj.str("id")
        val artistArray = (obj["artists"] as? JsonArray).orEmpty()
        val artists = artistArray
            .mapNotNull { (it as? JsonObject)?.str("name") }
            .joinToString(", ")
        val primaryArtistId = artistArray.firstOrNull()?.let { (it as? JsonObject)?.str("id") }
        val albumObj = obj.obj("album")
        val album = albumObj?.str("name") ?: fallbackAlbum
        val cover = largestImage(albumObj?.get("images") as? JsonArray) ?: fallbackCover
        val isrc = obj.obj("external_ids")?.str("isrc")
        val shareUrl = obj.obj("external_urls")?.str("spotify") ?: id?.let { shareUrlFor("track", it) }
        return IntegrationTrack(
            id = id,
            title = title,
            artist = artists,
            album = album,
            durationMs = obj.num("duration_ms"),
            artworkUrl = cover,
            shareUrl = shareUrl,
            isrc = isrc,
            addedAtMs = addedAtMs,
            sourceId = id?.let { "spotify:track:$it" },
            artistId = primaryArtistId,
        )
    }

    private fun collectPathfinderPlaylists(
        element: JsonElement,
        parentUri: String?,
        out: MutableMap<String, IntegrationPlaylist>,
        onLikedCount: (Int) -> Unit,
    ) {
        when (element) {
            is JsonArray -> element.forEach { collectPathfinderPlaylists(it, null, out, onLikedCount) }
            is JsonObject -> {
                val uri = element.str("uri") ?: parentUri
                val name = element.str("name")
                val typename = element.str("__typename")
                if (uri == "spotify:collection:tracks" || (uri != null && uri.endsWith(":collection")) || typename == "PseudoPlaylist") {
                    element.num("count")?.let { onLikedCount(it.toInt()) }
                }
                val pid = uri?.let { PlaylistUriRegex.matchEntire(it)?.groupValues?.get(1) }
                if (pid != null && name != null) {
                    val owner = element.path("ownerV2", "data")?.let { (it as? JsonObject)?.str("name") }
                        ?: element.obj("owner")?.str("display_name")
                        ?: element.obj("owner")?.str("name")
                    val cover = largestImage((element.path("images", "items") as? JsonArray)?.firstOrNull()?.path("sources") as? JsonArray)
                        ?: largestImage(element["images"] as? JsonArray)
                    val count = (element.obj("content") ?: element.obj("tracks"))?.num("totalCount")?.toInt()
                    out.getOrPut(pid) {
                        IntegrationPlaylist(
                            id = pid,
                            name = name,
                            trackCount = count,
                            ownerName = owner,
                            artworkUrl = cover,
                            shareUrl = shareUrlFor("playlist", pid),
                        )
                    }
                    return
                }
                element.forEach { (key, value) ->
                    val childUri = if (key == "data") element.str("_uri") else null
                    collectPathfinderPlaylists(value, childUri, out, onLikedCount)
                }
            }
            else -> Unit
        }
    }

    private fun collectPathfinderAlbums(element: JsonElement, out: MutableMap<String, IntegrationAlbum>) {
        when (element) {
            is JsonArray -> element.forEach { collectPathfinderAlbums(it, out) }
            is JsonObject -> {
                val uri = element.str("uri")
                val typename = element.str("__typename")
                val albumId = uri?.takeIf { it.startsWith("spotify:album:") }?.removePrefix("spotify:album:")
                val name = element.str("name")
                if (albumId != null && name != null && (typename == null || "Album" in typename)) {
                    val artist = (element.path("artists", "items") as? JsonArray).orEmpty()
                        .mapNotNull { it.path("profile")?.let { p -> (p as? JsonObject)?.str("name") } ?: (it as? JsonObject)?.str("name") }
                        .joinToString(", ")
                    val cover = largestImage(element.path("coverArt", "sources") as? JsonArray)
                        ?: largestImage(element["images"] as? JsonArray)
                    out.getOrPut(albumId) {
                        IntegrationAlbum(
                            id = albumId,
                            name = name,
                            artist = artist,
                            artworkUrl = cover,
                            shareUrl = shareUrlFor("album", albumId),
                        )
                    }
                    return
                }
                element.values.forEach { collectPathfinderAlbums(it, out) }
            }
            else -> Unit
        }
    }

    private fun collectPathfinderTracks(element: JsonElement, parentUri: String?, out: MutableList<IntegrationTrack>) {
        when (element) {
            is JsonArray -> element.forEach { collectPathfinderTracks(it, null, out) }
            is JsonObject -> {
                val uri = element.str("uri") ?: parentUri
                val typename = element.str("__typename")
                if (typename == "Episode" || uri?.startsWith("spotify:episode:") == true) return
                val name = element.str("name")
                val isLocal = typename == "LocalTrack" || uri?.startsWith("spotify:local:") == true
                val isTrack = typename == "Track" || uri?.startsWith("spotify:track:") == true || isLocal
                if (isTrack && name != null) {
                    val artist = if (isLocal) {
                        element.str("artistName").orEmpty()
                    } else {
                        (element.path("artists", "items") as? JsonArray).orEmpty()
                            .mapNotNull {
                                (it.path("profile") as? JsonObject)?.str("name")
                                    ?: (it.path("data", "profile") as? JsonObject)?.str("name")
                                    ?: (it as? JsonObject)?.str("name")
                            }
                            .joinToString(", ")
                            .ifEmpty { element.str("artistName").orEmpty() }
                    }
                    val albumObj = element.obj("albumOfTrack") ?: element.obj("album")
                    val album = albumObj?.str("name") ?: element.str("albumName")
                    val cover = largestImage(albumObj?.path("coverArt", "sources") as? JsonArray)
                        ?: largestImage(albumObj?.get("images") as? JsonArray)
                    val dur = (element.path("trackDuration") ?: element.path("duration") ?: element.path("localTrackDuration"))
                        ?.let { (it as? JsonObject)?.num("totalMilliseconds") }
                        ?: element.num("duration_ms")
                    val trackId = uri?.takeIf { it.startsWith("spotify:track:") }?.removePrefix("spotify:track:")
                    out += IntegrationTrack(
                        id = trackId,
                        title = name,
                        artist = artist,
                        album = album,
                        durationMs = dur,
                        artworkUrl = cover,
                        shareUrl = trackId?.let { shareUrlFor("track", it) },
                        sourceId = uri?.takeIf { it.startsWith("spotify:track:") },
                        artistId = if (isLocal) null else gqlFirstArtistId(element.obj("artists")),
                    )
                    return
                }
                element.forEach { (key, value) ->
                    val childUri = if (key == "data") element.str("_uri") else null
                    collectPathfinderTracks(value, childUri, out)
                }
            }
            else -> Unit
        }
    }

    private fun gqlArtists(artistsObj: JsonObject?): String =
        (artistsObj?.get("items") as? JsonArray).orEmpty().mapNotNull { artist ->
            (artist.path("profile") as? JsonObject)?.str("name")?.takeIf(String::isNotBlank)
        }.joinToString(", ")

    private fun gqlFirstArtistId(artistsObj: JsonObject?): String? {
        val first = (artistsObj?.get("items") as? JsonArray)?.firstOrNull() as? JsonObject ?: return null
        val uri = first.str("uri") ?: first.obj("data")?.str("uri") ?: first.str("_uri")
        return uri?.substringAfterLast(":")?.takeIf { it.isNotBlank() } ?: first.str("id")?.takeIf { it.isNotBlank() }
    }

    private fun parseGqlSearchTracks(root: JsonObject): List<IntegrationTrack> {
        val items = root.path("data", "searchV2", "tracksV2", "items") as? JsonArray ?: return emptyList()
        return items.mapNotNull { entry ->
            val obj = entry as? JsonObject ?: return@mapNotNull null
            val data = obj.obj("item")?.obj("data") ?: obj.obj("data") ?: return@mapNotNull null
            val typeName = data.str("__typename")
            if (typeName != null && !typeName.contains("Track", ignoreCase = true)) return@mapNotNull null
            val title = data.str("name")?.takeIf(String::isNotBlank) ?: return@mapNotNull null
            val uri = data.str("uri") ?: data.str("_uri")
            val id = uri?.substringAfterLast(":")?.takeIf(String::isNotBlank) ?: data.str("id")?.takeIf(String::isNotBlank) ?: return@mapNotNull null
            val album = data.obj("albumOfTrack")
            val cover = largestImage(album?.path("coverArt", "sources") as? JsonArray)
            val dur = data.obj("duration")?.num("totalMilliseconds")
            IntegrationTrack(
                id = id,
                title = title,
                artist = gqlArtists(data.obj("artists")).ifBlank { "Unknown Artist" },
                album = album?.str("name"),
                durationMs = dur,
                artworkUrl = cover,
                shareUrl = shareUrlFor("track", id),
                sourceId = "spotify:track:$id",
                artistId = gqlFirstArtistId(data.obj("artists")),
            )
        }
    }

    private fun parseGqlSearchArtists(root: JsonObject): List<IntegrationArtist> {
        val items = root.path("data", "searchV2", "artists", "items") as? JsonArray ?: return emptyList()
        return items.mapNotNull { entry ->
            val obj = entry as? JsonObject ?: return@mapNotNull null
            val data = obj.obj("data") ?: obj.obj("item")?.obj("data") ?: return@mapNotNull null
            val typeName = data.str("__typename")
            if (typeName != null && !typeName.contains("Artist", ignoreCase = true)) return@mapNotNull null
            val uri = data.str("uri") ?: data.str("_uri")
            val id = uri?.substringAfterLast(":")?.takeIf(String::isNotBlank) ?: data.str("id")?.takeIf(String::isNotBlank) ?: return@mapNotNull null
            val name = (data.obj("profile")?.str("name") ?: data.str("name"))?.takeIf(String::isNotBlank) ?: return@mapNotNull null
            val cover = largestImage(data.path("visuals", "avatarImage", "sources") as? JsonArray)
            IntegrationArtist(
                id = id,
                name = name,
                artworkUrl = cover,
                shareUrl = "https://open.spotify.com/artist/$id",
            )
        }
    }

    private fun parseGqlSearchAlbums(root: JsonObject): List<IntegrationAlbum> {
        val items = root.path("data", "searchV2", "albumsV2", "items") as? JsonArray ?: return emptyList()
        return items.mapNotNull { entry ->
            val obj = entry as? JsonObject ?: return@mapNotNull null
            val data = obj.obj("data") ?: obj.obj("item")?.obj("data") ?: return@mapNotNull null
            val typeName = data.str("__typename")
            if (typeName != null && !typeName.contains("Album", ignoreCase = true)) return@mapNotNull null
            val uri = data.str("uri") ?: data.str("_uri")
            val id = uri?.substringAfterLast(":")?.takeIf(String::isNotBlank) ?: data.str("id")?.takeIf(String::isNotBlank) ?: return@mapNotNull null
            val name = data.str("name")?.takeIf(String::isNotBlank) ?: return@mapNotNull null
            val year = data.obj("date")?.num("year")?.toString()
            val cover = largestImage(data.path("coverArt", "sources") as? JsonArray)
            IntegrationAlbum(
                id = id,
                name = name,
                artist = gqlArtists(data.obj("artists")).ifBlank { "Spotify" },
                releaseYear = year,
                artworkUrl = cover,
                shareUrl = shareUrlFor("album", id),
            )
        }
    }

    private fun parseGqlSearchPlaylists(root: JsonObject): List<IntegrationPlaylist> {
        val items = root.path("data", "searchV2", "playlists", "items") as? JsonArray ?: return emptyList()
        return items.mapNotNull { entry ->
            val obj = entry as? JsonObject ?: return@mapNotNull null
            val data = obj.obj("data") ?: obj.obj("item")?.obj("data") ?: return@mapNotNull null
            val typeName = data.str("__typename")
            if (typeName != null && !typeName.contains("Playlist", ignoreCase = true)) return@mapNotNull null
            val uri = data.str("uri") ?: data.str("_uri")
            val id = uri?.substringAfterLast(":")?.takeIf(String::isNotBlank) ?: data.str("id")?.takeIf(String::isNotBlank) ?: return@mapNotNull null
            val name = data.str("name")?.takeIf(String::isNotBlank) ?: return@mapNotNull null
            val owner = data.path("ownerV2", "data")?.let { (it as? JsonObject)?.str("name") }
            val cover = largestImage((data.path("images", "items") as? JsonArray)?.firstOrNull()?.path("sources") as? JsonArray)
            IntegrationPlaylist(
                id = id,
                name = name,
                ownerName = owner,
                artworkUrl = cover,
                shareUrl = shareUrlFor("playlist", id),
            )
        }
    }

    private fun parsePathfinderHomeShelves(root: JsonObject): List<IntegrationShelf> {
        val sections = root.path("data", "home", "sectionContainer", "sections", "items") as? JsonArray ?: return emptyList()
        return sections.mapIndexedNotNull { idx, sectionEl ->
            val section = sectionEl as? JsonObject ?: return@mapIndexedNotNull null
            val sectionData = section.obj("data")
            val sectionType = sectionData?.str("__typename").orEmpty()
            val rawTitle = sectionData?.path("title")?.let { (it as? JsonObject)?.str("transformedLabel") }?.trim().orEmpty()
            val title = when {
                rawTitle.isNotBlank() -> rawTitle
                sectionType == "HomeShortsSectionData" -> "Jump back in"
                else -> return@mapIndexedNotNull null
            }
            val rawItems = section.path("sectionItems", "items") as? JsonArray ?: return@mapIndexedNotNull null
            val tracks = mutableListOf<IntegrationTrack>()
            val albums = mutableListOf<IntegrationAlbum>()
            val playlists = mutableListOf<IntegrationPlaylist>()
            for (itemEl in rawItems) {
                val wrapper = (itemEl as? JsonObject)?.obj("content") ?: continue
                val data = wrapper.obj("data") ?: continue
                val dataType = data.str("__typename").orEmpty()
                if (dataType == "Episode" || dataType == "Podcast") continue
                val uri = data.str("uri") ?: wrapper.str("_uri") ?: continue
                if (uri.startsWith("spotify:episode:") || uri.startsWith("spotify:show:")) continue
                val id = uri.substringAfterLast(":").takeIf(String::isNotBlank) ?: continue
                when {
                    dataType == "Track" || uri.startsWith("spotify:track:") -> {
                        val name = data.str("name")?.takeIf(String::isNotBlank) ?: continue
                        val albumObj = data.obj("albumOfTrack")
                        val cover = largestImage(albumObj?.path("coverArt", "sources") as? JsonArray)
                        tracks += IntegrationTrack(
                            id = id,
                            title = name,
                            artist = gqlArtists(data.obj("artists")).ifBlank { "Spotify" },
                            album = albumObj?.str("name"),
                            durationMs = data.obj("duration")?.num("totalMilliseconds"),
                            artworkUrl = cover,
                            shareUrl = shareUrlFor("track", id),
                            sourceId = "spotify:track:$id",
                            artistId = gqlFirstArtistId(data.obj("artists")),
                        )
                    }
                    dataType == "Album" || uri.startsWith("spotify:album:") -> {
                        val name = data.str("name")?.takeIf(String::isNotBlank) ?: continue
                        val cover = largestImage(data.path("coverArt", "sources") as? JsonArray)
                        albums += IntegrationAlbum(
                            id = id,
                            name = name,
                            artist = gqlArtists(data.obj("artists")).ifBlank { "Album" },
                            artworkUrl = cover,
                            shareUrl = shareUrlFor("album", id),
                        )
                    }
                    dataType == "Playlist" || uri.startsWith("spotify:playlist:") -> {
                        val name = data.str("name")?.takeIf(String::isNotBlank) ?: continue
                        val owner = data.path("ownerV2", "data")?.let { (it as? JsonObject)?.str("name") }
                        val cover = largestImage((data.path("images", "items") as? JsonArray)?.firstOrNull()?.path("sources") as? JsonArray)
                        playlists += IntegrationPlaylist(
                            id = id,
                            name = name,
                            ownerName = owner,
                            artworkUrl = cover,
                            shareUrl = shareUrlFor("playlist", id),
                        )
                    }
                }
            }
            if (tracks.isEmpty() && albums.isEmpty() && playlists.isEmpty()) null
            else IntegrationShelf(
                id = "spotify_home_$idx",
                title = title,
                kind = when {
                    tracks.isNotEmpty() -> "tracks"
                    playlists.isNotEmpty() -> "playlists"
                    else -> "albums"
                },
                tracks = tracks,
                albums = albums,
                playlists = playlists,
            )
        }
    }

    private fun bestLibraryQuery(): SavedQuery? = libraryQueries().firstOrNull()

    private fun libraryQueries(): List<SavedQuery> {
        val captured = pathfinderQueries.values
            .filter { LibraryQueryRegex.matches(it.name) }
            .sortedWith(
                compareBy<SavedQuery> { it.guessed }
                    .thenByDescending { LibraryQueryRegex.find(it.name)?.groupValues?.get(1)?.toIntOrNull() ?: 0 },
            )
        val builtIn = listOf(
            SavedQuery("libraryV3", HASH_LIBRARY, guessed = true),
            SavedQuery("libraryV3", HASH_LIBRARY_LEGACY, guessed = true),
        )
        return (captured + builtIn).distinctBy { "${it.name}:${it.hash}" }
    }

    private fun likedQueries(): List<SavedQuery> {
        val captured = pathfinderQueries.values
            .filter { it.name == "fetchLibraryTracks" || "LibraryTracks" in it.name || "LikedSongs" in it.name }
            .sortedWith(compareBy<SavedQuery> { it.guessed }.thenBy { if (it.name == "fetchLibraryTracks") 0 else 1 })
        val builtIn = listOf(SavedQuery("fetchLibraryTracks", HASH_LIKED, guessed = true))
        return (captured + builtIn).distinctBy { "${it.name}:${it.hash}" }
    }

    private fun playlistQueries(): List<SavedQuery> {
        val captured = pathfinderQueries.values
            .filter { it.name.startsWith("fetchPlaylist") && "Metadata" !in it.name }
            .sortedWith(
                compareBy<SavedQuery> { it.guessed }
                    .thenBy {
                        when (it.name) {
                            "fetchPlaylistContents" -> 0
                            "fetchPlaylist" -> 1
                            "fetchPlaylistWithGatedEntityRelations" -> 2
                            else -> 3
                        }
                    },
            )
        val builtIn = listOf(
            SavedQuery("fetchPlaylist", HASH_PLAYLIST, guessed = true),
            SavedQuery("fetchPlaylist", HASH_PLAYLIST_LEGACY, guessed = true),
        )
        return (captured + builtIn).distinctBy { "${it.name}:${it.hash}" }
    }

    private fun defaultLibraryVariables(offset: Int, limit: Int): JsonObject = buildJsonObject {
        put("filters", JsonArray(emptyList()))
        put("order", JsonNull)
        put("textFilter", "")
        put("features", JsonArray(listOf("LIKED_SONGS", "YOUR_EPISODES_V2").map(::JsonPrimitive)))
        put("limit", limit)
        put("offset", offset)
        put("flatten", true)
        put("expandedFolders", JsonArray(emptyList()))
        put("folderUri", JsonNull)
        put("includeFoldersWhenFlattening", true)
    }

    private fun libraryPageSize(page: JsonObject, queryName: String): Int {
        val candidates = listOf(queryName, "libraryV3", "libraryV2", "library")
        for (c in candidates) {
            val items = page.path("data", "me", c, "items") as? JsonArray
            if (items != null) return items.size
        }
        return 0
    }

    private fun trackPageItems(page: JsonObject, isLiked: Boolean): JsonArray? {
        val paths = if (isLiked) {
            listOf(
                arrayOf("data", "me", "library", "tracks", "items"),
                arrayOf("data", "me", "libraryV3", "tracks", "items"),
                arrayOf("data", "me", "tracks", "items"),
            )
        } else {
            listOf(
                arrayOf("data", "playlistV2", "content", "items"),
                arrayOf("data", "playlist", "content", "items"),
                arrayOf("data", "playlistV2", "tracks", "items"),
                arrayOf("data", "playlist", "tracks", "items"),
            )
        }
        return paths.firstNotNullOfOrNull { page.path(*it) as? JsonArray }
    }

    private fun trackPageTotal(page: JsonObject, isLiked: Boolean): Int? {
        val paths = if (isLiked) {
            listOf(
                arrayOf("data", "me", "library", "tracks"),
                arrayOf("data", "me", "libraryV3", "tracks"),
                arrayOf("data", "me", "tracks"),
            )
        } else {
            listOf(
                arrayOf("data", "playlistV2", "content"),
                arrayOf("data", "playlist", "content"),
                arrayOf("data", "playlistV2", "tracks"),
                arrayOf("data", "playlist", "tracks"),
            )
        }
        return paths.firstNotNullOfOrNull { (page.path(*it) as? JsonObject)?.num("totalCount")?.toInt() }
    }

    private fun saveProfile(
        displayName: String,
        handle: String?,
        avatar: String?,
        region: String?,
        plan: String?,
        profileUrl: String?,
    ) {
        host.storage.set(KeyProfileName, displayName)
        host.storage.set(KeyProfileHandle, handle)
        host.storage.set(KeyProfileAvatar, avatar)
        host.storage.set(KeyProfileRegion, region)
        host.storage.set(KeyProfilePlan, plan)
        host.storage.set(KeyProfileUrl, profileUrl)
        host.storage.set(KeyAccountLabel, formatAccountLabel(displayName, region, plan))
        host.storage.set(KeyExpired, null)
        tokenVerified = true
    }

    private fun formatAccountLabel(name: String, region: String?, plan: String?): String =
        listOfNotNull(name.takeIf { it.isNotBlank() }, plan, region).joinToString(" · ").ifBlank { "Signed in" }

    private fun loadSavedQueries() {
        val raw = host.storage.get(KeyQueries) ?: return
        runCatching {
            json.decodeFromString<List<SavedQuery>>(raw).forEach { pathfinderQueries[it.name] = it }
        }
    }

    private fun persistSavedQueries() {
        runCatching {
            host.storage.set(KeyQueries, json.encodeToString(pathfinderQueries.values.toList()))
        }
    }

    private fun parseObj(raw: String): JsonObject? =
        runCatching { json.parseToJsonElement(raw) as? JsonObject }.getOrNull()

    private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
    private fun JsonObject.num(key: String): Long? = (this[key] as? JsonPrimitive)?.longOrNull
    private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject

    private fun JsonElement.path(vararg keys: String): JsonElement? {
        var cur: JsonElement? = this
        for (k in keys) {
            cur = (cur as? JsonObject)?.get(k) ?: return null
        }
        return cur
    }

    private fun largestImage(array: JsonArray?): String? = array.orEmpty()
        .mapNotNull { it as? JsonObject }
        .maxByOrNull { it.num("width") ?: 0L }
        ?.str("url")

    private fun parseIsoMs(iso: String?): Long? {
        if (iso.isNullOrBlank()) return null
        return runCatching { Instant.parse(iso).toEpochMilli() }.getOrNull()
            ?: runCatching { OffsetDateTime.parse(iso).toInstant().toEpochMilli() }.getOrNull()
    }

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")

    companion object {
        const val Id = ServiceIds.SPOTIFY
        const val LikedId = "spotify:liked"
        const val ChoiceQuality = "quality"
        const val OptionAuto = "auto"
        const val OptionAac256 = "high"
        const val OptionAac128 = "standard"
        const val HeaderSpotifyToken = "mochy-spotify-token"
        const val HeaderWebPlayerQuery = "mochy-web-player-query"
        const val HeaderSpotifyCookie = ServiceHeaders.SPOTIFY_COOKIE

        private const val Base62Chars = "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ"
        private val SpotifyTrackIdRegex = Regex("^[A-Za-z0-9]{22}$")
        private const val PreferredSpClientHost = "gae2-spclient.spotify.com"
        private const val DefaultSpClientHost = "spclient.wg.spotify.com"
        private const val DefaultWebPlayerClientId = "d8a5ed958d274c1e8ee71fcdc6b423b8"
        private const val FallbackClientVersion = "1.2.87.27.ga2033a72"
        private const val SpClientTtlMs = 30L * 60L * 1000L
        private val WidevineCertProbe = byteArrayOf(0x08, 0x04)

        private val SpClientHostRegex = Regex("""^(?:[a-z0-9-]+-spclient|spclient\.wg)\.spotify\.com$""")
        private val WidevineSystemId = byteArrayOf(
            0xed.toByte(), 0xef.toByte(), 0x8b.toByte(), 0xa9.toByte(),
            0x79, 0xd6.toByte(), 0x4a, 0xce.toByte(),
            0xa3.toByte(), 0xc8.toByte(), 0x27, 0xdc.toByte(),
            0xd5.toByte(), 0x1d, 0x21, 0xed.toByte(),
        )

        internal fun normalizeMp4Format(raw: String): String? = when (raw.trim().uppercase(Locale.ROOT)) {
            "10", "MP4_128" -> "MP4_128"
            "11", "MP4_256" -> "MP4_256"
            "12", "MP4_128_DUAL" -> "MP4_128_DUAL"
            "13", "MP4_256_DUAL" -> "MP4_256_DUAL"
            "14", "MP4_128_CBCS" -> "MP4_128_CBCS"
            "15", "MP4_256_CBCS" -> "MP4_256_CBCS"
            "17", "MP4_FLAC" -> "MP4_FLAC"
            "23", "MP4_FLAC_24BIT" -> "MP4_FLAC_24BIT"
            else -> raw.trim().uppercase(Locale.ROOT).takeIf {
                it.startsWith("MP4_") || it.startsWith("AAC_")
            }
        }

        internal fun storageFormatId(formatName: String): Int = when (formatName.uppercase(Locale.ROOT)) {
            "MP4_128" -> 10
            "MP4_256" -> 11
            "MP4_128_DUAL" -> 12
            "MP4_256_DUAL" -> 13
            "MP4_128_CBCS" -> 14
            "MP4_256_CBCS" -> 15
            "MP4_FLAC" -> 17
            "MP4_FLAC_24BIT" -> 23
            else -> if ("256" in formatName) 11 else 10
        }

        /**
         * Deterministically constructs Spotify's Widevine PSSH box from a 40-hex-char [fileId]
         * (`algorithm=AESCTR`, `key_ids=[fileId[:32]]`, `provider="spotify"`, `content_id=fileId`,
         * `protection_scheme='cenc'`) so playback works even when `seektables.scdn.co` omits `pssh`.
         */
        internal fun buildSpotifyWidevinePssh(fileId: String): ByteArray? {
            val clean = fileId.trim()
            if (clean.length < 32 || clean.length % 2 != 0) return null
            val contentId = hexToBytesOrNull(clean) ?: return null
            val keyId = contentId.copyOfRange(0, 16)
            val provider = "spotify".toByteArray(Charsets.US_ASCII)
            val proto = java.io.ByteArrayOutputStream(64).apply {
                // field 1: algorithm = AESCTR (1)
                write(0x08); write(0x01)
                // field 2: key_ids = [fileId[:32]] (16 bytes)
                write(0x12); write(keyId.size); write(keyId)
                // field 3: provider = "spotify"
                write(0x1A); write(provider.size); write(provider)
                // field 4: content_id = bytes.fromhex(fileId)
                write(0x22); writeVarint(this, contentId.size); write(contentId)
                // field 9: protection_scheme = 'cenc' (0x63656E63 = 1667591779)
                write(0x48); writeVarint(this, 0x63656E63)
            }.toByteArray()
            return ensureWidevinePsshBox(proto)
        }

        private fun writeVarint(out: java.io.ByteArrayOutputStream, value: Int) {
            var v = value
            while ((v and 0x7F.inv()) != 0) {
                out.write((v and 0x7F) or 0x80)
                v = v ushr 7
            }
            out.write(v and 0x7F)
        }

        private fun hexToBytesOrNull(hex: String): ByteArray? {
            val out = ByteArray(hex.length / 2)
            for (i in out.indices) {
                val hi = Character.digit(hex[i * 2], 16)
                val lo = Character.digit(hex[i * 2 + 1], 16)
                if (hi < 0 || lo < 0) return null
                out[i] = ((hi shl 4) or lo).toByte()
            }
            return out
        }

        internal fun isAllowedSpClientHost(host: String): Boolean =
            host in AllowedSpClientHosts || SpClientHostRegex.matches(host)

        internal fun ensureWidevinePsshBox(raw: ByteArray): ByteArray {
            if (raw.size >= 32 &&
                raw[4] == 'p'.code.toByte() &&
                raw[5] == 's'.code.toByte() &&
                raw[6] == 's'.code.toByte() &&
                raw[7] == 'h'.code.toByte()
            ) {
                return raw
            }
            val size = 32 + raw.size
            return java.nio.ByteBuffer.allocate(size)
                .putInt(size)
                .put('p'.code.toByte())
                .put('s'.code.toByte())
                .put('s'.code.toByte())
                .put('h'.code.toByte())
                .putInt(0)
                .put(WidevineSystemId)
                .putInt(raw.size)
                .put(raw)
                .array()
        }

        private val AllowedSpClientHosts = setOf(
            "spclient.wg.spotify.com",
            "gue1-spclient.spotify.com",
            "gue4-spclient.spotify.com",
            "gae2-spclient.spotify.com",
            "gae1-spclient.spotify.com",
            "gew4-spclient.spotify.com",
            "gew1-spclient.spotify.com",
            "gew2-spclient.spotify.com",
            "guc3-spclient.spotify.com",
            "guc2-spclient.spotify.com",
            "guc1-spclient.spotify.com",
            "guc-spclient.spotify.com",
            "ap-spclient.spotify.com",
        )

        private val AllowedAudioCdnHosts = setOf(
            "audio-fa.scdn.co",
            "audio-fa-tls13.scdn.co",
            "audio4-fa.scdn.co",
            "audio4-fa-tls13.scdn.co",
            "audio-fa.spotifycdn.com",
            "audio4-fa.spotifycdn.com",
            "audio-ak-spotify-com.akamaized.net",
            "audio-akp-spotify-com.akamaized.net",
            "audio-akp-quic-spotify-com.akamaized.net",
            "audio-ak-quic-spotify-com.akamaized.net",
            "audio4-ak-spotify-com.akamaized.net",
            "audio4-akp-spotify-com.akamaized.net",
            "audio4-ak.spotify.com.edgesuite.net",
            "audio-gm-off.spotifycdn.com",
            "audio-gm-fb.spotifycdn.com",
            "audio4-gm-fb.spotifycdn.com",
            "audio4-gm-t2.spotifycdn.com",
            "audio4-gm-off.spotifycdn.com",
            "audio4-gm-fb-dual.spotifycdn.com",
            "audio-sp-sin.pscdn.co",
            "audio-sp-tyo.pscdn.co",
            "audio-sp-hkg.pscdn.co",
            "audio-sp-sgn.pscdn.co",
            "audio-sp-han.pscdn.co",
            "audio-sp-bkk.pscdn.co",
            "audio-sp-kul.pscdn.co",
            "audio-sp-mnl.pscdn.co",
            "audio-sp-cgk.pscdn.co",
            "audio-sp-tpe.pscdn.co",
            "audio-sp-icn.pscdn.co",
            "audio-sp-bom.pscdn.co",
            "audio-sp-syd.pscdn.co",
            "audio-sp-iad.pscdn.co",
            "audio-sp-dca.pscdn.co",
            "audio-sp-sjc.pscdn.co",
            "audio-sp-ord.pscdn.co",
            "audio-sp-lax.pscdn.co",
            "audio-sp-sea.pscdn.co",
            "audio-sp-dfw.pscdn.co",
            "audio-sp-atl.pscdn.co",
            "audio-sp-fra.pscdn.co",
            "audio-sp-ams.pscdn.co",
            "audio-sp-lhr.pscdn.co",
            "audio-sp-sto.pscdn.co",
            "audio-sp-cdg.pscdn.co",
            "audio-sp-gru.pscdn.co",
            "heads-fa.scdn.co",
            "heads4-ak-spotify-com.akamaized.net",
        )

        /** converts a 22-character base62 Spotify ID to its 32-character lowercase hex GID */
        internal fun spotifyIdToGid(id: String): String? {
            if (!SpotifyTrackIdRegex.matches(id)) return null
            var value = BigInteger.ZERO
            val base = BigInteger.valueOf(62L)
            for (ch in id) {
                val digit = Base62Chars.indexOf(ch)
                if (digit < 0) return null
                value = value.multiply(base).add(BigInteger.valueOf(digit.toLong()))
            }
            val hex = value.toString(16)
            if (hex.length > 32) return null
            return hex.padStart(32, '0')
        }

        private val lyricsJson = Json { ignoreUnknownKeys = true; isLenient = true }

        internal fun parseColorLyrics(body: String): String? {
            val root = runCatching { lyricsJson.parseToJsonElement(body) as? JsonObject }.getOrNull() ?: return null
            val lyrics = root["lyrics"] as? JsonObject ?: return null
            val syncType = (lyrics["syncType"] as? JsonPrimitive)?.contentOrNull.orEmpty()
            val lines = lyrics["lines"] as? JsonArray ?: return null
            if (syncType.equals("LINE_SYNCED", ignoreCase = true)) {
                val out = buildList {
                    for (elem in lines) {
                        val line = elem as? JsonObject ?: continue
                        val words = (line["words"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                        if (words.isEmpty()) continue
                        val rawMs = (line["startTimeMs"] as? JsonPrimitive)?.let { it.longOrNull ?: it.contentOrNull?.toLongOrNull() } ?: continue
                        val ms = rawMs.coerceAtLeast(0L)
                        val minutes = ms / 60_000L
                        val seconds = (ms % 60_000L) / 1_000L
                        val centis = (ms % 1_000L) / 10L
                        add("[%02d:%02d.%02d]%s".format(Locale.US, minutes, seconds, centis, words))
                    }
                }
                return out.takeIf { it.isNotEmpty() }?.joinToString("\n")
            }
            val plain = lines.mapNotNull { elem ->
                ((elem as? JsonObject)?.get("words") as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
            }
            return plain.takeIf { it.isNotEmpty() }?.joinToString("\n")
        }

        private const val ApiBase = "https://api.spotify.com/v1"
        private const val HOME_PREVIEW_MARKER = "__mochy_home_preview__"
        private const val MaxPages = 200
        private const val MissTtlMs = 20L * 60 * 1000
        private const val DEFAULT_APP_VERSION = "896000000"
        private const val HASH_ACCOUNT_ATTRIBUTES = "24aaa3057b69fa91492de26841ad199bd0b330ca95817b7a4d6715150de01827"
        private const val HASH_HOME = "b15801631eddd11480e2ffff75f2e7e68678c3f2fa4e9893829ee6b7dff1ff0b"
        private const val HASH_SEARCH_DESKTOP = "dd4baf2c2759133c5422531bda654eadd8363589991778e0496abb8b9d9a40bc"
        private const val HASH_SEARCH_TRACKS = "b02683192a98dde7966b5e6655a79eeb62713eab703eda9902c932818dd52751"
        private const val HASH_SEARCH_TRACKS_V1 = "bc1ca2fcd0ba1013a0fc88e6cc4f190af501851e3dafd3e1ef85840297694428"
        private const val HASH_SEARCH_ARTISTS = "7bf95d754fdbe32c8b161fbbe54d1ae50974900df4dce4c8f1afcbcad153224d"
        private const val HASH_SEARCH_ALBUMS = "202cb3305e31e5a0767ba7925f28bd728cf8f8b0217e6da43909056071cd70e9"
        private const val HASH_SEARCH_PLAYLISTS = "d520014e748f9ea44f7707d8df1819867ac1205e8b7f3e28f22fe5fc858921b1"
        private const val HASH_LIBRARY = "83c39c86ce0bd2f045ba068154ef1bf7a75483951fa1c7f1bf28a77b9540f38c"
        private const val HASH_LIBRARY_LEGACY = "973e511ca44261fda7eebac8b653155e7caee3675abb4fb110cc1b8c78b091c3"
        private const val HASH_PLAYLIST = "9d10e82a075b6d371a5a8161fc8b1b802ca55971d52bb79d127a0251a432c57e"
        private const val HASH_PLAYLIST_LEGACY = "346811f856fb0b7e4f6c59f8ebea78dd081c6e2fb01b77c954b26259d5fc6763"
        private const val HASH_LIKED = "087278b20b743578a6262c2b0b4bcd20d879c503cc359a2285baf083ef944240"
        private const val HASH_GET_ALBUM = "0b6ce3511e1b02e4a40fa95440f992acbe85080eb308af9194322d708fc1914f"
        private const val DesktopUserAgent =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/136.0.0.0 Safari/537.36"

        private val LibraryQueryRegex = Regex("""^libraryV(\d+)$""")
        private val PlaylistUriRegex = Regex("""^spotify:(?:user:[^:]+:)?playlist:([A-Za-z0-9]+)$""")
        internal val SpotifyUrlRegex = Regex(
            """(?:open\.spotify\.com/(?:intl-[a-zA-Z-]+/)?(?:embed/)?(?:user/[^/?#]+/)?|spotify:(?:user:[^:]+:)?)(playlist|album|track|artist)[/:]([A-Za-z0-9]{22})""",
            RegexOption.IGNORE_CASE,
        )
        private val NextDataRegex = Regex(
            """<script[^>]*id="?_?_NEXT_DATA__"?[^>]*>(.*?)</script>""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
        )
        private val InitialStateRegex = Regex(
            """<script[^>]*id="?initial-state"?[^>]*>(.*?)</script>""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
        )
        private val SessionScriptRegex = Regex(
            """<script[^>]*id="?session"?[^>]*>(.*?)</script>""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
        )
        private val AppServerConfigRegex = Regex(
            """<script[^>]*id="?appServerConfig"?[^>]*>([^<]+)</script>""",
            RegexOption.IGNORE_CASE,
        )

        private const val KeyAccessToken = "access_token"
        private const val KeyAccessTokenExpiresAt = "access_token_expires_at"
        private const val KeySpDc = "sp_dc"
        private const val KeyClientToken = "client_token"
        private const val KeyClientTokenExpiresAt = "client_token_expires_at"
        private const val KeyClientId = "client_id"
        private const val KeyClientVersion = "client_version"
        private const val KeyAppPlatform = "app_platform"
        private const val KeyAppVersion = "app_version"
        private const val KeyVerified = "verified"
        private const val KeyExpired = "expired"
        private const val KeyAccountLabel = "account_label"
        private const val KeyProfileName = "profile_name"
        private const val KeyProfileHandle = "profile_handle"
        private const val KeyProfileAvatar = "profile_avatar"
        private const val KeyProfileRegion = "profile_region"
        private const val KeyProfilePlan = "profile_plan"
        private const val KeyProfileUrl = "profile_url"
        private const val KeyQueries = "queries_json"

        private val AllStorageKeys = listOf(
            KeyAccessToken, KeyAccessTokenExpiresAt, KeySpDc, KeyClientToken, KeyClientTokenExpiresAt, KeyClientId, KeyClientVersion,
            KeyAppPlatform, KeyAppVersion, KeyVerified, KeyExpired, KeyAccountLabel,
            KeyProfileName, KeyProfileHandle, KeyProfileAvatar, KeyProfileRegion,
            KeyProfilePlan, KeyProfileUrl, KeyQueries,
        )

    }
}
