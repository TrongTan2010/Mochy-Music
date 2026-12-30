// ServiceLinkResolver.kt

package com.mochyy.mochymusic.backend

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import com.mochyy.mochymusic.linkresolver.StreamingPlatform
import com.mochyy.mochymusic.models.MediaMetadata
import com.mochyy.mochymusic.module.CatalogTrack
import com.mochyy.mochymusic.module.ServiceIds
import com.mochyy.mochymusic.module.TrackMatcher
import com.mochyy.mochymusic.module.TrackQuery
import com.mochyy.mochymusic.module.catalog.SearchFilter
import com.mochyy.mochymusic.module.catalog.SongItem
import com.mochyy.mochymusic.modules.graph.AppRoutes
import com.mochyy.mochymusic.modules.graph.SlotItems
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URI
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/** song links for spotify, soundcloud, apple music and youtube music, in the order the app graph's share stack sets, cached per song */
object ServiceLinkResolver {

    const val SOURCE_AUTO = "auto"
    const val SOURCE_YOUTUBE = "youtube"
    const val SOURCE_SPOTIFY = ServiceIds.SPOTIFY
    const val SOURCE_SOUNDCLOUD = ServiceIds.SOUNDCLOUD
    const val SOURCE_APPLE_MUSIC = ServiceIds.APPLE_MUSIC

    private const val MAX_CACHE = 256
    private const val MAX_DIRECT_LINKS = 512

    private val YouTubeVideoIdRegex = Regex("^[A-Za-z0-9_-]{11}$")
    private val SpotifyTrackIdRegex = Regex("^[A-Za-z0-9]{22}$")
    private val BrokenSoundCloudTrackUrlRegex = Regex(
        """^https?://(?:www\.|m\.)?soundcloud\.com/tracks/\d+(?:[/?#].*)?$""",
        RegexOption.IGNORE_CASE,
    )

    private val cache = ConcurrentHashMap<String, String>()
    private val directLinks = ConcurrentHashMap<String, String>()

    data class ServiceOrigin(
        val serviceId: String,
        val rawTrackId: String?,
    )

    fun trimMemory() {
        cache.clear()
        directLinks.clear()
    }

    fun isLocalSong(song: MediaMetadata): Boolean =
        song.localUri != null || song.id.startsWith("LOCAL_")

    fun isYouTubeVideoId(id: String): Boolean =
        YouTubeVideoIdRegex.matches(id)

    fun isBrokenSoundCloudTrackUrl(url: String): Boolean =
        BrokenSoundCloudTrackUrlRegex.matches(url.trim())

    fun isUsableShareUrl(url: String?): Boolean {
        val trimmed = url?.trim() ?: return false
        if (!trimmed.startsWith("https://", ignoreCase = true) && !trimmed.startsWith("http://", ignoreCase = true)) {
            return false
        }
        if (isBrokenSoundCloudTrackUrl(trimmed)) return false
        val host = runCatching { URI(trimmed).host }.getOrNull()
        return !host.isNullOrBlank()
    }

    /** extracts the originating service and canonical raw track id from synthetic `svc:<serviceId>:...` song ids */
    fun serviceOriginOf(songId: String): ServiceOrigin? {
        if (!songId.startsWith("svc:")) return null
        val rest = songId.removePrefix("svc:")
        val sep = rest.indexOf(':')
        if (sep <= 0) return null
        val serviceId = rest.substring(0, sep).lowercase(Locale.ROOT)
        val tail = rest.substring(sep + 1).trim()
        if (tail.isBlank()) return ServiceOrigin(serviceId, null)

        // Cached or seed home items look like `svc:spotify:cached:0:<id>` or `svc:soundcloud:seed:<id>`
        val candidate = when {
            tail.startsWith("cached:") -> tail.substringAfterLast(':')
            tail.startsWith("seed:") -> tail.substringAfterLast(':')
            tail.startsWith("ar:") || tail.startsWith("arn:") || tail.startsWith("alb:") -> null
            ':' in tail -> null
            else -> tail
        }
        val rawTrackId = when (serviceId) {
            SOURCE_SPOTIFY -> candidate?.takeIf { SpotifyTrackIdRegex.matches(it) }
            SOURCE_SOUNDCLOUD -> candidate?.takeIf { it.isNotEmpty() && it.all(Char::isDigit) }
            SOURCE_APPLE_MUSIC -> candidate?.takeIf { it.isNotEmpty() && it.all(Char::isDigit) }
            else -> candidate?.takeIf { it.isNotBlank() }
        }
        return ServiceOrigin(serviceId, rawTrackId)
    }

    /** remembers a track's real native share permalink (e.g. SoundCloud permalink_url or Spotify URL) for synthetic service tracks */
    fun rememberDirectLink(songId: String?, url: String?) {
        val cleanId = songId?.trim()?.takeIf { it.isNotEmpty() } ?: return
        if (isYouTubeVideoId(cleanId) || cleanId.startsWith("LOCAL_")) return
        val cleanUrl = url?.trim()?.takeIf(::isUsableShareUrl) ?: return
        if (directLinks.size >= MAX_DIRECT_LINKS) directLinks.clear()
        directLinks[cleanId] = cleanUrl
    }

    fun directLinkOf(songId: String): String? = directLinks[songId]

    /** display name for the track's native origin service (`Spotify`, `SoundCloud`, `Apple Music`), or null for YouTube/local tracks */
    fun nativeProviderDisplayName(song: MediaMetadata): String? {
        directLinks[song.id]?.let { providerDisplayName(it)?.let { name -> return name } }
        return when (serviceOriginOf(song.id)?.serviceId) {
            SOURCE_SPOTIFY -> "Spotify"
            SOURCE_SOUNDCLOUD -> "SoundCloud"
            SOURCE_APPLE_MUSIC -> "Apple Music"
            else -> null
        }
    }

    fun canResolveSongLink(song: MediaMetadata): Boolean = !isLocalSong(song)

    /** fast cached lookup without hitting the network (used for immediate UI display) */
    fun cachedLink(serviceId: String, song: MediaMetadata): String? =
        cache[cacheKey(serviceId, song)]

    /** best link available synchronously without network I/O when opening the share sheet */
    fun initialSongLink(song: MediaMetadata): String? {
        if (isLocalSong(song)) return null
        directLinks[song.id]?.let { return it }
        val origin = serviceOriginOf(song.id)
        if (origin != null) {
            when (origin.serviceId) {
                SOURCE_SPOTIFY -> origin.rawTrackId?.let { return "https://open.spotify.com/track/$it" }
                SOURCE_SOUNDCLOUD -> {
                    cachedLink(SOURCE_SOUNDCLOUD, song)?.let { return it }
                    origin.rawTrackId?.let { rawId ->
                        ServiceIntegrationBackend.module(SOURCE_SOUNDCLOUD)
                            ?.shareUrlFor("track", rawId)
                            ?.takeIf(::isUsableShareUrl)
                            ?.let { return it }
                    }
                }
                SOURCE_APPLE_MUSIC -> {
                    cachedLink(SOURCE_APPLE_MUSIC, song)?.let { return it }
                    origin.rawTrackId?.let { rawId ->
                        ServiceIntegrationBackend.module(SOURCE_APPLE_MUSIC)
                            ?.shareUrlFor("track", rawId)
                            ?.takeIf(::isUsableShareUrl)
                            ?.let { return it }
                    }
                }
                else -> cachedLink(origin.serviceId, song)?.let { return it }
            }
            return null
        }
        return youtubeFallback(song)
    }

    /** resolves the canonical link on the track's own originating service (Spotify, SoundCloud, Apple Music) */
    suspend fun resolveNativeLink(song: MediaMetadata): String? = withContext(Dispatchers.IO) {
        if (isLocalSong(song)) return@withContext null
        directLinks[song.id]?.let { return@withContext it }
        val origin = serviceOriginOf(song.id) ?: return@withContext null
        resolveForOrigin(origin, song)?.also { rememberDirectLink(song.id, it) }
    }

    /** the first link the app graph's share stack can make for [song], preserving native Spotify/SoundCloud links and never generating broken YouTube URLs */
    suspend fun resolvePreferredSongLink(context: Context, song: MediaMetadata): String? = withContext(Dispatchers.IO) {
        if (isLocalSong(song)) return@withContext null
        val sources = AppRoutes.shareSources()
        val origin = serviceOriginOf(song.id)
        val userPrefersServiceOverCatalog = sources.firstOrNull()?.let(AppRoutes::isService) == true

        // When sharing a native Spotify/SoundCloud/Apple Music track under the default catalog-first share stack,
        // keep its real native service link instead of falling back to YouTube.
        if (origin != null && !userPrefersServiceOverCatalog) {
            resolveNativeLink(song)?.let { return@withContext it }
        }

        val triedServices = HashSet<String>()
        for (source in sources) {
            if (source == SlotItems.Catalog) {
                youtubeFallback(song)?.let { return@withContext it }
            } else {
                triedServices += source
                resolveLinkFor(source, song)?.let { return@withContext it }
            }
        }

        // If the preferred stack couldn't answer (e.g. a SoundCloud remix not on Spotify), fall back to the track's native origin.
        if (origin != null) {
            resolveNativeLink(song)?.let { return@withContext it }
        }
        directLinks[song.id]?.let { return@withContext it }

        // For non-YouTube tracks whose native pack wasn't in the share stack, try installed link-capable services before giving up.
        if (youtubeFallback(song) == null) {
            for (fallbackService in listOf(SOURCE_SPOTIFY, SOURCE_SOUNDCLOUD, SOURCE_APPLE_MUSIC)) {
                if (fallbackService in triedServices) continue
                if (!ServiceIntegrationBackend.isInstalled(fallbackService)) continue
                resolveLinkFor(fallbackService, song)?.let { return@withContext it }
            }
        }

        youtubeFallback(song)
    }

    /** explicitly resolves a Spotify, SoundCloud or Apple Music link for [song] via direct id lookup or the installed service pack */
    suspend fun resolveLinkFor(serviceId: String, song: MediaMetadata): String? = withContext(Dispatchers.IO) {
        if (isLocalSong(song)) return@withContext null
        val normalizedService = serviceId.lowercase(Locale.ROOT)
        directLinks[song.id]?.takeIf { serviceIdOfUrl(it) == normalizedService }?.let { return@withContext it }

        val origin = serviceOriginOf(song.id)
        if (origin?.serviceId == normalizedService) {
            resolveExactOriginId(origin)?.let { exact ->
                rememberDirectLink(song.id, exact)
                putCache(normalizedService, song, exact)
                return@withContext exact
            }
        }

        val key = cacheKey(normalizedService, song)
        cache[key]?.takeIf(::isUsableShareUrl)?.let { return@withContext it }

        val url = ServiceIntegrationBackend.matchTrackLink(
            serviceId = normalizedService,
            title = song.title,
            artists = song.artists.map { it.name },
            album = song.album?.title,
            durationMs = song.duration.takeIf { it > 0 }?.times(1000L),
        )?.takeIf(::isUsableShareUrl)
        if (url != null) {
            putCache(normalizedService, song, url)
            if (origin?.serviceId == normalizedService) rememberDirectLink(song.id, url)
        }
        url
    }

    /** resolves a YouTube Music track link: direct for valid YouTube ids, otherwise cookie-free anonymous YouTube Music search */
    suspend fun resolveYouTubeMusicLink(song: MediaMetadata): String? = withContext(Dispatchers.IO) {
        if (isLocalSong(song)) return@withContext null
        youtubeFallback(song)?.let { return@withContext it }
        val key = cacheKey(SOURCE_YOUTUBE, song)
        cache[key]?.let { return@withContext it }

        val leadArtist = song.artists.firstOrNull()?.name.orEmpty()
        val cleanTitle = TrackMatcher.core(song.title).ifBlank { song.title.trim() }
        val queryText = "$cleanTitle $leadArtist".trim()
        if (queryText.isBlank()) return@withContext null

        val results = try {
            AnonymousYouTubeSearch.search(queryText, SearchFilter.FILTER_SONG, CatalogBackend.locale)
                .items
                .filterIsInstance<SongItem>()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            emptyList()
        }
        if (results.isEmpty()) return@withContext null

        val trackQuery = TrackQuery(
            title = song.title,
            artists = song.artists.map { it.name },
            album = song.album?.title,
            durationMs = song.duration.takeIf { it > 0 }?.times(1000L),
        )
        val best = results
            .filter { isYouTubeVideoId(it.id) }
            .maxByOrNull { item ->
                TrackMatcher.score(
                    trackQuery,
                    CatalogTrack(
                        id = item.id,
                        title = item.title,
                        artist = item.artists.joinToString(", ") { it.name },
                        album = item.album?.name,
                        durationMs = item.duration?.takeIf { it > 0 }?.times(1000L),
                    ),
                )
            } ?: return@withContext null

        val score = TrackMatcher.score(
            trackQuery,
            CatalogTrack(
                id = best.id,
                title = best.title,
                artist = best.artists.joinToString(", ") { it.name },
                album = best.album?.name,
                durationMs = best.duration?.takeIf { it > 0 }?.times(1000L),
            ),
        )
        if (score < 0.72f) return@withContext null
        val url = "https://music.youtube.com/watch?v=${best.id}"
        putCache(SOURCE_YOUTUBE, song, url)
        url
    }

    /** a song's id inside a service link: apple music puts it in ?i= after the album, spotify and the rest end the path with it */
    fun trackIdOf(url: String): String? {
        Regex("[?&]i=([^&#]+)").find(url)?.groupValues?.get(1)?.let { return it }
        return url.substringBefore('?').substringBefore('#').trimEnd('/').substringAfterLast('/').takeIf { it.isNotBlank() }
    }

    fun youtubeFallback(song: MediaMetadata): String? =
        if (isLocalSong(song) || !isYouTubeVideoId(song.id)) null
        else "https://music.youtube.com/watch?v=${song.id}"

    fun platformOf(url: String?): StreamingPlatform? {
        val host = url?.trim()?.let { runCatching { URI(it).host?.lowercase(Locale.ROOT) }.getOrNull() } ?: return null
        return when {
            host == "open.spotify.com" || host == "spotify.com" || host.endsWith(".spotify.com") || host == "spotify.link" ->
                StreamingPlatform.SPOTIFY
            host == "soundcloud.com" || host.endsWith(".soundcloud.com") || host == "on.soundcloud.com" ->
                StreamingPlatform.SOUNDCLOUD
            host == "music.apple.com" || host == "itunes.apple.com" ->
                StreamingPlatform.APPLE_MUSIC
            host == "music.youtube.com" || host == "youtube.com" || host.endsWith(".youtube.com") || host == "youtu.be" ->
                StreamingPlatform.YOUTUBE_MUSIC
            host == "tidal.com" || host.endsWith(".tidal.com") ->
                StreamingPlatform.TIDAL
            host == "deezer.com" || host.endsWith(".deezer.com") || host == "deezer.page.link" ->
                StreamingPlatform.DEEZER
            host == "bandcamp.com" || host.endsWith(".bandcamp.com") ->
                StreamingPlatform.BANDCAMP
            host == "beatport.com" || host.endsWith(".beatport.com") ->
                StreamingPlatform.BEATPORT
            host.startsWith("music.amazon.") ->
                StreamingPlatform.AMAZON_MUSIC
            else -> null
        }
    }

    fun providerDisplayName(url: String?): String? = platformOf(url)?.label

    /** the service share links come from first, null when it's YouTube Music */
    suspend fun preferredSourceLabel(context: Context): String? =
        AppRoutes.shareSources().firstOrNull()?.takeIf(AppRoutes::isService)?.let { ServiceIntegrationBackend.module(it)?.info?.name }

    fun copyToClipboard(context: Context, label: String, url: String): Boolean {
        val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return false
        clipboard.setPrimaryClip(ClipData.newPlainText(label, url))
        return true
    }

    private suspend fun resolveForOrigin(origin: ServiceOrigin, song: MediaMetadata): String? {
        resolveExactOriginId(origin)?.let { return it }
        return resolveLinkFor(origin.serviceId, song)
    }

    private suspend fun resolveExactOriginId(origin: ServiceOrigin): String? {
        val rawId = origin.rawTrackId ?: return null
        return when (origin.serviceId) {
            SOURCE_SPOTIFY -> "https://open.spotify.com/track/$rawId"
            SOURCE_SOUNDCLOUD -> {
                val mod = ServiceIntegrationBackend.module(SOURCE_SOUNDCLOUD)
                mod?.shareUrlFor("track", rawId)?.takeIf(::isUsableShareUrl)?.let { return it }
                ServiceIntegrationBackend.resolveLink(SOURCE_SOUNDCLOUD, "https://api-v2.soundcloud.com/tracks/$rawId")
                    ?.shareUrl
                    ?.takeIf(::isUsableShareUrl)
            }
            SOURCE_APPLE_MUSIC -> {
                ServiceIntegrationBackend.module(SOURCE_APPLE_MUSIC)
                    ?.shareUrlFor("track", rawId)
                    ?.takeIf(::isUsableShareUrl)
            }
            else -> {
                ServiceIntegrationBackend.module(origin.serviceId)
                    ?.shareUrlFor("track", rawId)
                    ?.takeIf(::isUsableShareUrl)
            }
        }
    }

    private fun serviceIdOfUrl(url: String): String? = when (platformOf(url)) {
        StreamingPlatform.SPOTIFY -> SOURCE_SPOTIFY
        StreamingPlatform.SOUNDCLOUD -> SOURCE_SOUNDCLOUD
        StreamingPlatform.APPLE_MUSIC -> SOURCE_APPLE_MUSIC
        StreamingPlatform.YOUTUBE_MUSIC -> SOURCE_YOUTUBE
        else -> null
    }

    private fun putCache(serviceId: String, song: MediaMetadata, url: String) {
        if (cache.size >= MAX_CACHE) cache.clear()
        cache[cacheKey(serviceId, song)] = url
    }

    private fun cacheKey(serviceId: String, song: MediaMetadata): String =
        "$serviceId|${song.id}|${song.title.lowercase(Locale.ROOT)}|${song.artists.firstOrNull()?.name?.lowercase(Locale.ROOT).orEmpty()}"
}
