// AnonymousYouTubeSearch.kt
// Stateless, cookie-free YouTube Music InnerTube search client used when privateSearch is enabled so
// neither explicit searches nor background lookups (SongVersions, MV sync, suggestions, cross-source matching)
// ever pollute the signed-in Google account's YouTube Search History.

package com.mochyy.mochymusic.backend

import com.mochyy.mochymusic.module.catalog.AlbumItem
import com.mochyy.mochymusic.module.catalog.ArtistItem
import com.mochyy.mochymusic.module.catalog.BrowseEndpoint
import com.mochyy.mochymusic.module.catalog.CatalogAlbumRef
import com.mochyy.mochymusic.module.catalog.CatalogArtistRef
import com.mochyy.mochymusic.module.catalog.CatalogItem
import com.mochyy.mochymusic.module.catalog.CatalogLocale
import com.mochyy.mochymusic.module.catalog.PlaylistItem
import com.mochyy.mochymusic.module.catalog.SearchFilter
import com.mochyy.mochymusic.module.catalog.SearchResult
import com.mochyy.mochymusic.module.catalog.SearchSuggestions
import com.mochyy.mochymusic.module.catalog.SearchSummary
import com.mochyy.mochymusic.module.catalog.SearchSummaryPage
import com.mochyy.mochymusic.module.catalog.SongItem
import com.mochyy.mochymusic.module.catalog.WatchEndpoint
import com.mochyy.mochymusic.utils.AppProxy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.CookieJar
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

internal object AnonymousYouTubeSearch {

    private const val BaseUrl = "https://music.youtube.com/youtubei/v1/"
    private const val ClientName = "WEB_REMIX"
    private const val ClientNameId = "67"
    private const val ClientVersion = "1.20250317.01.00"
    private const val UserAgent =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/133.0.0.0 Safari/537.36"

    private val JsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val visitorMutex = Mutex()

    @Volatile
    private var guestVisitorData: String? = null

    private val client: OkHttpClient by lazy {
        AppProxy.sharedClient.newBuilder()
            .cookieJar(CookieJar.NO_COOKIES)
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(12, TimeUnit.SECONDS)
            .build()
    }

    fun clearGuestVisitorData() {
        guestVisitorData = null
    }

    suspend fun searchSuggestions(query: String, locale: CatalogLocale): SearchSuggestions = withContext(Dispatchers.IO) {
        val visitor = ensureGuestVisitorData(locale)
        val payload = buildPayload(locale, visitor) { put("input", query) }
        val root = postJson("music/get_search_suggestions", payload, locale)
        parseSuggestions(root)
    }

    suspend fun search(query: String, filter: SearchFilter, locale: CatalogLocale): SearchResult = withContext(Dispatchers.IO) {
        val visitor = ensureGuestVisitorData(locale)
        val payload = buildPayload(locale, visitor) {
            put("query", query)
            put("params", filter.value)
        }
        val root = postJson("search", payload, locale)
        parseFilteredSearch(root, filter)
    }

    suspend fun searchContinuation(
        continuation: String,
        locale: CatalogLocale,
        filter: SearchFilter? = null,
    ): SearchResult = withContext(Dispatchers.IO) {
        val visitor = ensureGuestVisitorData(locale)
        val payload = buildPayload(locale, visitor) {
            put("continuation", continuation)
        }
        val root = postJson("search", payload, locale)
        parseContinuation(root, filter)
    }

    suspend fun searchSummary(query: String, locale: CatalogLocale): SearchSummaryPage = withContext(Dispatchers.IO) {
        val visitor = ensureGuestVisitorData(locale)
        val payload = buildPayload(locale, visitor) {
            put("query", query)
        }
        val root = postJson("search", payload, locale)
        parseSummary(root, locale)
    }

    internal fun buildAnonymousRequest(endpoint: String, payload: String, locale: CatalogLocale): Request {
        return Request.Builder()
            .url("${BaseUrl}$endpoint?prettyPrint=false")
            .post(payload.toRequestBody(JsonMediaType))
            .header("Content-Type", "application/json; charset=utf-8")
            .header("Accept", "*/*")
            .header("Accept-Language", "${locale.hl},${locale.hl.substringBefore('-')};q=0.9,en;q=0.8")
            .header("Origin", "https://music.youtube.com")
            .header("Referer", "https://music.youtube.com/")
            .header("User-Agent", UserAgent)
            .header("X-YouTube-Client-Name", ClientNameId)
            .header("X-YouTube-Client-Version", ClientVersion)
            .build()
    }

    private suspend fun ensureGuestVisitorData(locale: CatalogLocale): String? {
        guestVisitorData?.let { return it }
        return visitorMutex.withLock {
            guestVisitorData?.let { return@withLock it }
            try {
                val payload = buildPayload(locale, visitorData = null) {}
                val root = postJson("visitor_id", payload, locale)
                root.obj("responseContext")?.str("visitorData")?.takeIf { it.isNotBlank() }?.also {
                    guestVisitorData = it
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
            }
        }
    }

    private fun buildPayload(
        locale: CatalogLocale,
        visitorData: String?,
        extra: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit,
    ): String {
        val body = buildJsonObject {
            put(
                "context",
                buildJsonObject {
                    put(
                        "client",
                        buildJsonObject {
                            put("clientName", ClientName)
                            put("clientVersion", ClientVersion)
                            put("hl", locale.hl.ifBlank { "en" })
                            put("gl", locale.gl.ifBlank { "US" })
                            if (!visitorData.isNullOrBlank()) {
                                put("visitorData", visitorData)
                            }
                        },
                    )
                },
            )
            extra()
        }
        return body.toString()
    }

    private fun postJson(endpoint: String, payload: String, locale: CatalogLocale): JsonObject {
        val req = buildAnonymousRequest(endpoint, payload, locale)
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IOException("Anonymous YouTube search failed ($endpoint): HTTP ${resp.code}")
            }
            val text = resp.body?.string().orEmpty()
            if (text.isBlank()) throw IOException("Anonymous YouTube search returned empty body ($endpoint)")
            return json.parseToJsonElement(text).jsonObject
        }
    }

    // ---- parsers (internal for unit tests) -----------------------------------------------------

    internal fun parseSuggestions(root: JsonObject): SearchSuggestions {
        val queries = mutableListOf<String>()
        val items = mutableListOf<CatalogItem>()
        root.arr("contents")?.forEach { secEl ->
            val section = secEl.asObj()?.obj("searchSuggestionsSectionRenderer") ?: return@forEach
            section.arr("contents")?.forEach { entryEl ->
                val entry = entryEl.asObj() ?: return@forEach
                entry.obj("searchSuggestionRenderer")?.let { sr ->
                    val q = sr.obj("navigationEndpoint")?.obj("searchEndpoint")?.str("query")
                        ?: sr.obj("suggestion")?.runsText()
                    if (!q.isNullOrBlank()) queries += q
                }
                entry.obj("musicResponsiveListItemRenderer")?.let { mr ->
                    parseResponsiveItem(mr, filterHint = null)?.let { items += it }
                }
            }
        }
        return SearchSuggestions(
            queries = queries.distinct(),
            recommendedItems = items.distinctBy { it.id },
        )
    }

    internal fun parseFilteredSearch(root: JsonObject, filter: SearchFilter): SearchResult {
        val sections = searchSections(root)
        val shelf = sections.firstNotNullOfOrNull { sec ->
            sec.obj("musicShelfRenderer")
                ?: sec.obj("itemSectionRenderer")?.arr("contents")?.firstNotNullOfOrNull { it.asObj()?.obj("musicShelfRenderer") }
        }
        if (shelf != null) {
            val items = shelf.arr("contents").orEmpty().mapNotNull { el ->
                el.asObj()?.obj("musicResponsiveListItemRenderer")?.let { parseResponsiveItem(it, filter) }
            }
            val continuation = extractContinuation(shelf.arr("continuations"))
            return SearchResult(items = items, continuation = continuation)
        }
        // handle flat itemSectionRenderer fallback if YouTube omits musicShelfRenderer
        val flatItems = sections.flatMap { sec ->
            sec.obj("itemSectionRenderer")?.arr("contents").orEmpty().mapNotNull { el ->
                el.asObj()?.obj("musicResponsiveListItemRenderer")?.let { parseResponsiveItem(it, filter) }
            }
        }
        return SearchResult(items = flatItems, continuation = null)
    }

    internal fun parseContinuation(root: JsonObject, filter: SearchFilter? = null): SearchResult {
        val shelf = root.obj("continuationContents")?.obj("musicShelfContinuation") ?: return SearchResult()
        val items = shelf.arr("contents").orEmpty().mapNotNull { el ->
            el.asObj()?.obj("musicResponsiveListItemRenderer")?.let { parseResponsiveItem(it, filterHint = filter) }
        }
        val next = extractContinuation(shelf.arr("continuations"))
        return SearchResult(items = items, continuation = next)
    }

    internal fun parseSummary(root: JsonObject, locale: CatalogLocale = CatalogLocale("US", "en")): SearchSummaryPage {
        val sections = searchSections(root)
        val summaries = mutableListOf<SearchSummary>()
        val flatSongs = mutableListOf<CatalogItem>()
        val flatVideos = mutableListOf<CatalogItem>()
        val flatAlbums = mutableListOf<CatalogItem>()
        val flatArtists = mutableListOf<CatalogItem>()
        val flatPlaylists = mutableListOf<CatalogItem>()

        for (sec in sections) {
            sec.obj("musicCardShelfRenderer")?.let { card ->
                val title = card.obj("header")?.obj("musicCardShelfHeaderBasicRenderer")?.obj("title")?.runsText()
                    ?.takeIf { it.isNotBlank() }
                    ?: if (locale.hl.startsWith("vi", ignoreCase = true)) "Kết quả hàng đầu" else "Top result"
                val cardItems = mutableListOf<CatalogItem>()
                parseCardShelfMain(card)?.let { cardItems += it }
                card.arr("contents").orEmpty().forEach { el ->
                    el.asObj()?.obj("musicResponsiveListItemRenderer")?.let { mr ->
                        parseResponsiveItem(mr, filterHint = null)?.let { cardItems += it }
                    }
                }
                if (cardItems.isNotEmpty()) {
                    summaries += SearchSummary(title = title, items = cardItems.distinctBy { it.id })
                }
            }

            sec.obj("musicShelfRenderer")?.let { shelf ->
                val title = shelf.obj("title")?.runsText()?.takeIf { it.isNotBlank() }
                    ?: if (locale.hl.startsWith("vi", ignoreCase = true)) "Khác" else "Other"
                val shelfItems = shelf.arr("contents").orEmpty().mapNotNull { el ->
                    el.asObj()?.obj("musicResponsiveListItemRenderer")?.let { parseResponsiveItem(it, filterHint = null) }
                }
                if (shelfItems.isNotEmpty()) {
                    summaries += SearchSummary(title = title, items = shelfItems.distinctBy { it.id })
                }
            }

            sec.obj("itemSectionRenderer")?.arr("contents").orEmpty().forEach { el ->
                val obj = el.asObj() ?: return@forEach
                obj.obj("musicShelfRenderer")?.let { innerShelf ->
                    val title = innerShelf.obj("title")?.runsText()?.takeIf { it.isNotBlank() }
                        ?: if (locale.hl.startsWith("vi", ignoreCase = true)) "Khác" else "Other"
                    val shelfItems = innerShelf.arr("contents").orEmpty().mapNotNull { row ->
                        row.asObj()?.obj("musicResponsiveListItemRenderer")?.let { parseResponsiveItem(it, filterHint = null) }
                    }
                    if (shelfItems.isNotEmpty()) {
                        summaries += SearchSummary(title = title, items = shelfItems.distinctBy { it.id })
                    }
                }
                obj.obj("musicResponsiveListItemRenderer")?.let { mr ->
                    when (val item = parseResponsiveItem(mr, filterHint = null)) {
                        is SongItem -> if (item.isVideoSong) flatVideos += item else flatSongs += item
                        is AlbumItem -> flatAlbums += item
                        is ArtistItem -> flatArtists += item
                        is PlaylistItem -> flatPlaylists += item
                        null -> Unit
                    }
                }
            }
        }

        val vi = locale.hl.startsWith("vi", ignoreCase = true)
        if (flatSongs.isNotEmpty()) summaries += SearchSummary(if (vi) "Bài hát" else "Songs", flatSongs.distinctBy { it.id })
        if (flatVideos.isNotEmpty()) summaries += SearchSummary("Video", flatVideos.distinctBy { it.id })
        if (flatAlbums.isNotEmpty()) summaries += SearchSummary("Album", flatAlbums.distinctBy { it.id })
        if (flatArtists.isNotEmpty()) summaries += SearchSummary(if (vi) "Nghệ sĩ" else "Artists", flatArtists.distinctBy { it.id })
        if (flatPlaylists.isNotEmpty()) summaries += SearchSummary(if (vi) "Danh sách phát" else "Playlists", flatPlaylists.distinctBy { it.id })

        return SearchSummaryPage(summaries = summaries)
    }

    private fun parseCardShelfMain(card: JsonObject): CatalogItem? {
        val titleRun = card.obj("title")?.arr("runs")?.firstOrNull()?.asObj()
        val title = card.obj("title")?.runsText()?.takeIf { it.isNotBlank() } ?: return null
        val thumb = extractThumb(card.obj("thumbnail")) ?: return null
        val subtitleRuns = card.obj("subtitle")?.arr("runs").orEmpty().mapNotNull { it.asObj() }
        val explicit = hasExplicitBadge(card.arr("subtitleBadges"))
        val nav = card.obj("onTap") ?: titleRun?.obj("navigationEndpoint")
        val watch = nav?.obj("watchEndpoint")
            ?: extractButtonWatchEndpoint(card.arr("buttons"))
        val browse = nav?.obj("browseEndpoint")

        if (browse != null) {
            val browseId = browse.str("browseId").orEmpty()
            val pageType = browse.pageType()
            val (playEp, shuffleEp, radioEp) = extractCardEndpoints(card)
            return when {
                pageType == BrowseEndpoint.MUSIC_PAGE_TYPE_ARTIST || browseId.startsWith("UC") -> ArtistItem(
                    id = browseId,
                    title = title,
                    thumbnail = thumb,
                    channelId = browseId,
                    playEndpoint = playEp,
                    shuffleEndpoint = shuffleEp,
                    radioEndpoint = radioEp,
                    externalShareUrl = "https://music.youtube.com/channel/$browseId",
                )
                pageType == BrowseEndpoint.MUSIC_PAGE_TYPE_ALBUM ||
                    pageType == BrowseEndpoint.MUSIC_PAGE_TYPE_AUDIOBOOK ||
                    browseId.startsWith("MPRE") -> {
                    val playlistId = playEp?.playlistId ?: shuffleEp?.playlistId ?: browseId
                    AlbumItem(
                        browseId = browseId,
                        playlistId = playlistId,
                        id = browseId,
                        title = title,
                        artists = extractArtists(subtitleRuns),
                        year = extractYear(subtitleRuns),
                        thumbnail = thumb,
                        explicit = explicit,
                        externalShareUrl = "https://music.youtube.com/playlist?list=$playlistId",
                    )
                }
                pageType == BrowseEndpoint.MUSIC_PAGE_TYPE_PLAYLIST || browseId.startsWith("VL") -> {
                    val cleanId = browseId.removePrefix("VL")
                    PlaylistItem(
                        id = cleanId,
                        title = title,
                        author = extractArtists(subtitleRuns).firstOrNull(),
                        songCountText = extractCountSegment(subtitleRuns),
                        thumbnail = thumb,
                        playEndpoint = playEp,
                        shuffleEndpoint = shuffleEp,
                        radioEndpoint = radioEp,
                        externalShareUrl = "https://music.youtube.com/playlist?list=$cleanId",
                    )
                }
                else -> null
            }
        }

        val videoId = watch?.str("videoId")?.takeIf { it.isNotBlank() } ?: return null
        val watchEndpoint = parseWatchEndpoint(watch)
        val musicVideoType = watchEndpoint.musicVideoType ?: inferMusicVideoType(subtitleRuns, filterHint = null)
        return SongItem(
            id = videoId,
            title = title,
            artists = extractArtists(subtitleRuns),
            album = extractAlbum(subtitleRuns),
            duration = extractDurationSeconds(subtitleRuns),
            musicVideoType = musicVideoType,
            thumbnail = thumb,
            explicit = explicit,
            endpoint = watchEndpoint,
            externalShareUrl = "https://music.youtube.com/watch?v=$videoId",
        )
    }

    private fun parseResponsiveItem(item: JsonObject, filterHint: SearchFilter?): CatalogItem? {
        val cols = item.arr("flexColumns").orEmpty().mapNotNull {
            it.asObj()?.obj("musicResponsiveListItemFlexColumnRenderer")?.obj("text")
        }
        val col0 = cols.getOrNull(0) ?: return null
        val title = col0.runsText().takeIf { it.isNotBlank() } ?: return null
        val col0Runs = col0.arr("runs").orEmpty().mapNotNull { it.asObj() }
        val col1Runs = cols.getOrNull(1)?.arr("runs").orEmpty().mapNotNull { it.asObj() }
        val col2Runs = cols.getOrNull(2)?.arr("runs").orEmpty().mapNotNull { it.asObj() }
        val metaRuns = col1Runs + col2Runs

        val thumb = extractThumb(item.obj("thumbnail"))
        val explicit = hasExplicitBadge(item.arr("badges"))

        val overlayPlayNav = item.obj("overlay")
            ?.obj("musicItemThumbnailOverlayRenderer")
            ?.obj("content")
            ?.obj("musicPlayButtonRenderer")
            ?.obj("playNavigationEndpoint")

        val watchObj = col0Runs.firstOrNull()?.obj("navigationEndpoint")?.obj("watchEndpoint")
            ?: overlayPlayNav?.obj("watchEndpoint")
            ?: item.obj("navigationEndpoint")?.obj("watchEndpoint")

        val videoId = item.obj("playlistItemData")?.str("videoId")?.takeIf { it.isNotBlank() }
            ?: watchObj?.str("videoId")?.takeIf { it.isNotBlank() }

        val browseObj = item.obj("navigationEndpoint")?.obj("browseEndpoint")
            ?: col0Runs.firstOrNull()?.obj("navigationEndpoint")?.obj("browseEndpoint")

        if (videoId != null && (browseObj == null || filterHint == SearchFilter.FILTER_SONG || filterHint == SearchFilter.FILTER_VIDEO)) {
            val watchEp = watchObj?.let(::parseWatchEndpoint) ?: WatchEndpoint(videoId = videoId)
            val musicVideoType = watchEp.musicVideoType ?: inferMusicVideoType(metaRuns, filterHint)
            return SongItem(
                id = videoId,
                title = title,
                artists = extractArtists(metaRuns),
                album = extractAlbum(metaRuns),
                duration = extractDurationSeconds(metaRuns),
                musicVideoType = musicVideoType,
                thumbnail = thumb.orEmpty(),
                explicit = explicit,
                endpoint = watchEp,
                externalShareUrl = "https://music.youtube.com/watch?v=$videoId",
            )
        }

        val browseId = browseObj?.str("browseId")?.takeIf { it.isNotBlank() } ?: return null
        val pageType = browseObj.pageType()
        val (playEp, shuffleEp, radioEp) = extractMenuEndpoints(item, overlayPlayNav)

        return when {
            pageType == BrowseEndpoint.MUSIC_PAGE_TYPE_ARTIST ||
                pageType == BrowseEndpoint.MUSIC_PAGE_TYPE_LIBRARY_ARTIST ||
                pageType == BrowseEndpoint.MUSIC_PAGE_TYPE_USER_CHANNEL ||
                filterHint == SearchFilter.FILTER_ARTIST ||
                browseId.startsWith("UC") -> ArtistItem(
                id = browseId,
                title = title,
                thumbnail = thumb,
                channelId = browseId,
                playEndpoint = playEp,
                shuffleEndpoint = shuffleEp,
                radioEndpoint = radioEp,
                externalShareUrl = "https://music.youtube.com/channel/$browseId",
            )
            pageType == BrowseEndpoint.MUSIC_PAGE_TYPE_ALBUM ||
                pageType == BrowseEndpoint.MUSIC_PAGE_TYPE_AUDIOBOOK ||
                filterHint == SearchFilter.FILTER_ALBUM ||
                browseId.startsWith("MPRE") -> {
                val playlistId = playEp?.playlistId
                    ?: overlayPlayNav?.obj("watchPlaylistEndpoint")?.str("playlistId")
                    ?: shuffleEp?.playlistId
                    ?: browseId
                AlbumItem(
                    browseId = browseId,
                    playlistId = playlistId,
                    id = browseId,
                    title = title,
                    artists = extractArtists(metaRuns),
                    year = extractYear(metaRuns),
                    thumbnail = thumb.orEmpty(),
                    explicit = explicit,
                    externalShareUrl = "https://music.youtube.com/playlist?list=$playlistId",
                )
            }
            pageType == BrowseEndpoint.MUSIC_PAGE_TYPE_PLAYLIST ||
                filterHint == SearchFilter.FILTER_COMMUNITY_PLAYLIST ||
                filterHint == SearchFilter.FILTER_FEATURED_PLAYLIST ||
                browseId.startsWith("VL") -> {
                val cleanId = browseId.removePrefix("VL")
                PlaylistItem(
                    id = cleanId,
                    title = title,
                    author = extractArtists(metaRuns).firstOrNull(),
                    songCountText = extractCountSegment(metaRuns),
                    thumbnail = thumb,
                    playEndpoint = playEp ?: WatchEndpoint(playlistId = cleanId),
                    shuffleEndpoint = shuffleEp,
                    radioEndpoint = radioEp,
                    externalShareUrl = "https://music.youtube.com/playlist?list=$cleanId",
                )
            }
            else -> null
        }
    }

    private fun searchSections(root: JsonObject): List<JsonObject> {
        val tabs = root.obj("contents")?.obj("tabbedSearchResultsRenderer")?.arr("tabs").orEmpty()
        val firstTab = tabs.firstOrNull()?.asObj()?.obj("tabRenderer") ?: return emptyList()
        return firstTab.obj("content")?.obj("sectionListRenderer")?.arr("contents").orEmpty().mapNotNull { it.asObj() }
    }

    private fun extractContinuation(continuations: JsonArray?): String? =
        continuations?.firstOrNull()?.asObj()?.obj("nextContinuationData")?.str("continuation")?.takeIf { it.isNotBlank() }

    private fun extractThumb(thumbnailObj: JsonObject?): String? {
        val list = thumbnailObj?.obj("musicThumbnailRenderer")?.obj("thumbnail")?.arr("thumbnails")
            ?: thumbnailObj?.arr("thumbnails")
            ?: return null
        return list.lastOrNull()?.asObj()?.str("url")?.takeIf { it.isNotBlank() }
    }

    private fun hasExplicitBadge(badges: JsonArray?): Boolean =
        badges.orEmpty().any { el ->
            el.asObj()?.obj("musicInlineBadgeRenderer")?.obj("icon")?.str("iconType") == "MUSIC_EXPLICIT_BADGE"
        }

    private fun parseWatchEndpoint(obj: JsonObject): WatchEndpoint = WatchEndpoint(
        videoId = obj.str("videoId"),
        playlistId = obj.str("playlistId"),
        params = obj.str("params"),
        musicVideoType = obj.obj("watchEndpointMusicSupportedConfigs")
            ?.obj("watchEndpointMusicConfig")
            ?.str("musicVideoType"),
    )

    private fun extractButtonWatchEndpoint(buttons: JsonArray?): JsonObject? =
        buttons.orEmpty().firstNotNullOfOrNull { el ->
            el.asObj()?.obj("buttonRenderer")?.obj("command")?.obj("watchEndpoint")
        }

    private fun extractCardEndpoints(card: JsonObject): Triple<WatchEndpoint?, WatchEndpoint?, WatchEndpoint?> {
        var play: WatchEndpoint? = null
        var shuffle: WatchEndpoint? = null
        var radio: WatchEndpoint? = null
        card.arr("buttons").orEmpty().forEach { el ->
            val btn = el.asObj()?.obj("buttonRenderer") ?: return@forEach
            val cmd = btn.obj("command") ?: return@forEach
            val ep = cmd.obj("watchEndpoint")?.let(::parseWatchEndpoint)
                ?: cmd.obj("watchPlaylistEndpoint")?.let {
                    WatchEndpoint(playlistId = it.str("playlistId"), params = it.str("params"))
                }
                ?: return@forEach
            val icon = btn.obj("icon")?.str("iconType").orEmpty()
            when {
                icon.contains("SHUFFLE", ignoreCase = true) -> if (shuffle == null) shuffle = ep
                icon.contains("MIX", ignoreCase = true) || icon.contains("RADIO", ignoreCase = true) -> if (radio == null) radio = ep
                else -> if (play == null) play = ep
            }
        }
        return Triple(play, shuffle, radio)
    }

    private fun extractMenuEndpoints(item: JsonObject, overlayPlayNav: JsonObject?): Triple<WatchEndpoint?, WatchEndpoint?, WatchEndpoint?> {
        var play: WatchEndpoint? = overlayPlayNav?.obj("watchEndpoint")?.let(::parseWatchEndpoint)
            ?: overlayPlayNav?.obj("watchPlaylistEndpoint")?.let {
                WatchEndpoint(playlistId = it.str("playlistId"), params = it.str("params"))
            }
        var shuffle: WatchEndpoint? = null
        var radio: WatchEndpoint? = null
        val menuItems = item.obj("menu")?.obj("menuRenderer")?.arr("items").orEmpty()
        for (el in menuItems) {
            val nav = el.asObj()?.obj("menuNavigationItemRenderer") ?: continue
            val icon = nav.obj("icon")?.str("iconType").orEmpty()
            val end = nav.obj("navigationEndpoint") ?: continue
            val ep = end.obj("watchEndpoint")?.let(::parseWatchEndpoint)
                ?: end.obj("watchPlaylistEndpoint")?.let {
                    WatchEndpoint(playlistId = it.str("playlistId"), params = it.str("params"))
                }
                ?: continue
            when {
                icon.contains("SHUFFLE", ignoreCase = true) -> if (shuffle == null) shuffle = ep
                icon.contains("MIX", ignoreCase = true) || icon.contains("RADIO", ignoreCase = true) -> if (radio == null) radio = ep
                icon.contains("PLAY", ignoreCase = true) -> if (play == null) play = ep
            }
        }
        return Triple(play, shuffle, radio)
    }

    private fun extractArtists(runs: List<JsonObject>): List<CatalogArtistRef> {
        val linked = runs.mapNotNull { run ->
            val text = run.str("text")?.trim().orEmpty()
            if (text.isBlank() || isSeparator(text)) return@mapNotNull null
            val browse = run.obj("navigationEndpoint")?.obj("browseEndpoint") ?: return@mapNotNull null
            val id = browse.str("browseId") ?: return@mapNotNull null
            val pt = browse.pageType()
            if (pt == BrowseEndpoint.MUSIC_PAGE_TYPE_ARTIST || pt == BrowseEndpoint.MUSIC_PAGE_TYPE_USER_CHANNEL || id.startsWith("UC")) {
                CatalogArtistRef(name = text, id = id)
            } else null
        }
        if (linked.isNotEmpty()) return linked.distinctBy { it.id ?: it.name }

        // fallback for unlinked artist names (common on UGC videos and flat summary rows)
        val plain = runs.mapNotNull { run ->
            val text = run.str("text")?.trim().orEmpty()
            if (text.isBlank() || isSeparator(text) || isTypeLabel(text) || isStatsOrDuration(text) || YearRegex.matches(text)) {
                return@mapNotNull null
            }
            if (run.obj("navigationEndpoint")?.obj("browseEndpoint")?.pageType() == BrowseEndpoint.MUSIC_PAGE_TYPE_ALBUM) {
                return@mapNotNull null
            }
            CatalogArtistRef(name = text, id = null)
        }
        return plain.take(2)
    }

    private fun extractAlbum(runs: List<JsonObject>): CatalogAlbumRef? = runs.firstNotNullOfOrNull { run ->
        val browse = run.obj("navigationEndpoint")?.obj("browseEndpoint") ?: return@firstNotNullOfOrNull null
        val id = browse.str("browseId") ?: return@firstNotNullOfOrNull null
        val pt = browse.pageType()
        if (pt == BrowseEndpoint.MUSIC_PAGE_TYPE_ALBUM || id.startsWith("MPRE")) {
            val name = run.str("text")?.trim().orEmpty()
            if (name.isNotBlank()) CatalogAlbumRef(name = name, id = id) else null
        } else null
    }

    private fun extractDurationSeconds(runs: List<JsonObject>): Int? {
        for (run in runs.asReversed()) {
            val text = run.str("text")?.trim() ?: continue
            parseDuration(text)?.let { return it }
        }
        return null
    }

    private fun extractYear(runs: List<JsonObject>): Int? {
        for (run in runs.asReversed()) {
            val text = run.str("text")?.trim() ?: continue
            if (YearRegex.matches(text)) return text.toIntOrNull()
        }
        return null
    }

    private fun extractCountSegment(runs: List<JsonObject>): String? {
        return runs.asReversed().firstNotNullOfOrNull { run ->
            val text = run.str("text")?.trim().orEmpty()
            if (text.isNotBlank() && !isSeparator(text) && (CountHintRegex.containsMatchIn(text))) text else null
        }
    }

    private fun inferMusicVideoType(runs: List<JsonObject>, filterHint: SearchFilter?): String? {
        if (filterHint == SearchFilter.FILTER_SONG) return WatchEndpoint.MUSIC_VIDEO_TYPE_ATV
        if (filterHint == SearchFilter.FILTER_VIDEO) return WatchEndpoint.MUSIC_VIDEO_TYPE_OMV
        val first = runs.firstOrNull()?.str("text")?.trim()?.lowercase().orEmpty()
        return when {
            first == "song" || first == "bài hát" -> WatchEndpoint.MUSIC_VIDEO_TYPE_ATV
            first == "video" -> WatchEndpoint.MUSIC_VIDEO_TYPE_OMV
            else -> null
        }
    }

    private fun parseDuration(text: String): Int? {
        if (!DurationRegex.matches(text)) return null
        val parts = text.split(':').mapNotNull { it.toIntOrNull() }
        return when (parts.size) {
            2 -> parts[0] * 60 + parts[1]
            3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
            else -> null
        }
    }

    private fun isSeparator(text: String): Boolean =
        text == "•" || text == "·" || text == "," || text == "&" || text == "|" ||
            text.equals("và", ignoreCase = true) || text.equals("and", ignoreCase = true)

    private fun isTypeLabel(text: String): Boolean = text.lowercase() in TypeLabels

    private fun isStatsOrDuration(text: String): Boolean =
        DurationRegex.matches(text) || CountHintRegex.containsMatchIn(text)

    private val DurationRegex = Regex("""^\d{1,2}:\d{2}(:\d{2})?$""")
    private val YearRegex = Regex("""^(19|20)\d{2}$""")
    private val CountHintRegex = Regex("""\b(views?|plays?|songs?|tracks?|episodes?|subscribers?|monthly|lượt xem|lượt phát|bài hát|người đăng ký|khán giả)\b""", RegexOption.IGNORE_CASE)
    private val TypeLabels = setOf(
        "song", "video", "album", "single", "ep", "artist", "playlist", "podcast", "episode", "profile",
        "bài hát", "đĩa đơn", "nghệ sĩ", "danh sách phát", "hồ sơ", "tập",
    )

    // ---- tiny Json helpers ---------------------------------------------------------------------

    private fun JsonElement?.asObj(): JsonObject? = this as? JsonObject
    private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject
    private fun JsonObject.arr(key: String): JsonArray? = this[key] as? JsonArray
    private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
    private fun JsonObject.runsText(): String =
        arr("runs").orEmpty().mapNotNull { it.asObj()?.str("text") }.joinToString("").trim()

    private fun JsonObject.pageType(): String? =
        obj("browseEndpointContextSupportedConfigs")?.obj("browseEndpointContextMusicConfig")?.str("pageType")
}
