// ServiceArtistProvider.kt

package com.mochyy.mochymusic.viewmodels

import android.util.Base64
import com.mochyy.mochymusic.backend.ServiceIntegrationBackend
import com.mochyy.mochymusic.backend.ServiceLinkResolver
import com.mochyy.mochymusic.module.IntegrationArtist
import com.mochyy.mochymusic.module.IntegrationTrack
import com.mochyy.mochymusic.module.ServiceIds
import com.mochyy.mochymusic.module.catalog.ArtistItem
import com.mochyy.mochymusic.module.catalog.ArtistPage
import com.mochyy.mochymusic.module.catalog.ArtistSection
import com.mochyy.mochymusic.module.catalog.CatalogAlbumRef
import com.mochyy.mochymusic.module.catalog.CatalogArtistRef
import com.mochyy.mochymusic.module.catalog.SongItem
import com.mochyy.mochymusic.module.catalog.filterExplicit
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap

data class ParsedServiceArtist(
    val serviceId: String,
    val rawId: String?,
    val fallbackName: String?,
)

data class ServiceArtistLoaded(
    val page: ArtistPage,
    val bannerUrl: String? = null,
)

/**
 * Loads SoundCloud uploader / Spotify artist profiles into Mochy's native [ArtistPage] model
 * so every artist/uploader renders with Mochy's flagship ArtistScreen UI.
 */
object ServiceArtistProvider {

    private val avatarCache = ConcurrentHashMap<String, String>()

    fun isServiceArtistId(artistId: String?): Boolean =
        artistId != null && (artistId.startsWith("svc:") && (":ar:" in artistId || ":arn:" in artistId))

    fun encodeArtistId(serviceId: String, rawId: String?, name: String): String {
        val cleanId = rawId?.trim()?.removePrefix("name:")?.takeIf {
            it.isNotEmpty() && !it.startsWith("query:") && it.all { ch -> ch.isLetterOrDigit() || ch == '_' || ch == '-' }
        }
        if (cleanId != null) {
            return "svc:$serviceId:ar:$cleanId"
        }
        val cleanName = name.trim().ifBlank { serviceId }
        val encoded = Base64.encodeToString(
            cleanName.toByteArray(Charsets.UTF_8),
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING,
        )
        return "svc:$serviceId:arn:$encoded"
    }

    fun parseArtistId(artistId: String): ParsedServiceArtist? {
        if (!artistId.startsWith("svc:")) return null
        val rest = artistId.removePrefix("svc:")
        val serviceId = rest.substringBefore(':', "").takeIf { it.isNotBlank() } ?: return null
        val afterService = rest.substringAfter(':', "")
        return when {
            afterService.startsWith("ar:") -> {
                val raw = afterService.removePrefix("ar:").takeIf { it.isNotBlank() } ?: return null
                ParsedServiceArtist(serviceId = serviceId, rawId = raw, fallbackName = null)
            }
            afterService.startsWith("arn:") -> {
                val b64 = afterService.removePrefix("arn:").takeIf { it.isNotBlank() } ?: return null
                val decoded = runCatching {
                    String(Base64.decode(b64, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING), Charsets.UTF_8)
                }.getOrNull()?.takeIf { it.isNotBlank() } ?: return null
                ParsedServiceArtist(serviceId = serviceId, rawId = null, fallbackName = decoded)
            }
            else -> null
        }
    }

    fun rememberAvatar(artistId: String, url: String?) {
        if (!url.isNullOrBlank()) avatarCache[artistId] = url
    }

    suspend fun quickAvatar(artistId: String): String? {
        avatarCache[artistId]?.let { return it }
        val parsed = parseArtistId(artistId) ?: return null
        val mod = ServiceIntegrationBackend.module(parsed.serviceId) ?: return null
        val url = if (parsed.rawId != null) {
            artistLinkFor(parsed.serviceId, parsed.rawId, mod)?.let { link ->
                withTimeoutOrNull(3_000L) { runCatching { mod.resolveLink(link) }.getOrNull() }?.artworkUrl
            }
        } else {
            val q = parsed.fallbackName ?: return null
            val res = withTimeoutOrNull(3_000L) { runCatching { mod.search(q, limit = 6) }.getOrNull() }
            pickBestArtist(res?.artists.orEmpty(), q)?.artworkUrl
                ?: res?.tracks?.firstOrNull()?.artworkUrl
        }
        if (!url.isNullOrBlank()) avatarCache[artistId] = url
        return url
    }

    suspend fun loadArtistPage(artistId: String, hideExplicit: Boolean): ServiceArtistLoaded? = coroutineScope {
        val parsed = parseArtistId(artistId) ?: return@coroutineScope null
        val mod = ServiceIntegrationBackend.module(parsed.serviceId) ?: return@coroutineScope null
        val serviceId = parsed.serviceId
        val serviceName = mod.info.name

        var effectiveRawId = parsed.rawId
        var matchedSearchArtist: IntegrationArtist? = null
        var initialSearchResult: com.mochyy.mochymusic.module.IntegrationSearchResult? = null

        var resolved = effectiveRawId?.let { rawId ->
            artistLinkFor(serviceId, rawId, mod)?.let { link ->
                withTimeoutOrNull(5_500L) { runCatching { mod.resolveLink(link) }.getOrNull() }
            }
        }

        if (resolved == null && !parsed.fallbackName.isNullOrBlank()) {
            val query = parsed.fallbackName
            initialSearchResult = withTimeoutOrNull(4_500L) {
                runCatching { mod.search(query, limit = 20) }.getOrNull()
            }
            matchedSearchArtist = pickBestArtist(initialSearchResult?.artists.orEmpty(), query)
            if (matchedSearchArtist != null) {
                effectiveRawId = matchedSearchArtist.id
                resolved = artistLinkFor(serviceId, matchedSearchArtist.id, mod)?.let { link ->
                    withTimeoutOrNull(5_000L) { runCatching { mod.resolveLink(link) }.getOrNull() }
                }
            }
        }

        val artistName = resolved?.name?.takeIf { it.isNotBlank() }
            ?: matchedSearchArtist?.name?.takeIf { it.isNotBlank() }
            ?: parsed.fallbackName
            ?: return@coroutineScope null

        val primaryTracks = resolved?.tracks.orEmpty().ifEmpty {
            initialSearchResult?.tracks.orEmpty().filter {
                it.artist.contains(artistName, ignoreCase = true) ||
                    (effectiveRawId != null && it.artistId == effectiveRawId)
            }.ifEmpty { initialSearchResult?.tracks.orEmpty() }
        }

        // Fetch related artists + extra recommended tracks in parallel (strict 3.5s cap)
        val searchDef = async {
            initialSearchResult ?: withTimeoutOrNull(3_500L) {
                runCatching { mod.search(artistName, limit = 15) }.getOrNull()
            }
        }
        val recsDef = async {
            val seed = effectiveRawId ?: "name:$artistName"
            withTimeoutOrNull(3_500L) {
                runCatching { mod.recommendations(seedArtists = listOf(seed), limit = 20) }.getOrDefault(emptyList())
            }.orEmpty()
        }

        val searchResult = searchDef.await()
        val recTracks = recsDef.await()

        val combinedPrimary = if (primaryTracks.isNotEmpty()) {
            primaryTracks
        } else {
            val byArtist = (searchResult?.tracks.orEmpty() + recTracks).filter {
                it.artist.contains(artistName, ignoreCase = true) ||
                    (effectiveRawId != null && it.artistId == effectiveRawId)
            }
            byArtist.ifEmpty { searchResult?.tracks.orEmpty().ifEmpty { recTracks } }
        }

        val fallbackAlbum = CatalogAlbumRef(
            name = serviceName,
            id = "svc:$serviceId:alb:${effectiveRawId ?: artistName.hashCode()}",
        )
        val topSongItems = combinedPrimary
            .distinctBy { it.id ?: "${it.title.lowercase()}|${it.artist.lowercase()}" }
            .take(40)
            .map { track -> toArtistSongItem(track, serviceId, serviceName, effectiveRawId, artistName, fallbackAlbum) }
            .distinctBy { it.id }
            .let { list -> if (hideExplicit) list.filterExplicit(true) else list }

        val topIds = topSongItems.mapTo(HashSet()) { it.id }
        val extraRecItems = recTracks
            .distinctBy { it.id ?: "${it.title.lowercase()}|${it.artist.lowercase()}" }
            .map { track -> toArtistSongItem(track, serviceId, serviceName, null, null, fallbackAlbum) }
            .filter { it.id !in topIds }
            .distinctBy { it.id }
            .take(20)
            .let { list -> if (hideExplicit) list.filterExplicit(true) else list }

        val relatedArtistItems = searchResult?.artists.orEmpty()
            .filterNot {
                (effectiveRawId != null && it.id == effectiveRawId) ||
                    it.name.equals(artistName, ignoreCase = true)
            }
            .distinctBy { it.id }
            .take(12)
            .map { a ->
                val encodedId = encodeArtistId(serviceId, a.id, a.name)
                rememberAvatar(encodedId, a.artworkUrl)
                ArtistItem(
                    id = encodedId,
                    title = a.name,
                    thumbnail = a.artworkUrl,
                    externalShareUrl = a.shareUrl,
                )
            }

        val avatarUrl = resolved?.artworkUrl
            ?: matchedSearchArtist?.artworkUrl
            ?: searchResult?.artists?.firstOrNull { it.name.equals(artistName, ignoreCase = true) }?.artworkUrl
            ?: topSongItems.firstOrNull()?.thumbnail?.takeIf { it.isNotBlank() }
        rememberAvatar(artistId, avatarUrl)

        val statsParts = buildList {
            add(serviceName)
            resolved?.ownerUrl?.takeIf { it.isNotBlank() }?.let { add(it) }
                ?: matchedSearchArtist?.genres?.firstOrNull()?.takeIf { it.isNotBlank() }?.let { add(it) }
        }
        val sections = buildList {
            if (topSongItems.isNotEmpty()) {
                add(ArtistSection(title = "Songs", items = topSongItems))
            }
            if (extraRecItems.isNotEmpty()) {
                add(ArtistSection(title = "More on $serviceName", items = extraRecItems))
            }
            if (relatedArtistItems.isNotEmpty()) {
                add(ArtistSection(title = "Similar", items = relatedArtistItems))
            }
        }
        if (sections.isEmpty() && avatarUrl.isNullOrBlank()) return@coroutineScope null

        val shareUrl = resolved?.shareUrl
            ?: matchedSearchArtist?.shareUrl
            ?: effectiveRawId?.let { artistLinkFor(serviceId, it, mod) }

        val page = ArtistPage(
            artist = ArtistItem(
                id = artistId,
                title = artistName,
                thumbnail = avatarUrl,
                externalShareUrl = shareUrl,
            ),
            sections = sections,
            description = resolved?.ownerName?.takeIf { it.isNotBlank() },
            subscriberCountText = statsParts.joinToString(" · "),
        )
        ServiceArtistLoaded(
            page = page,
            bannerUrl = resolved?.ownerAvatarUrl?.takeIf { it.isNotBlank() },
        )
    }

    private fun artistLinkFor(
        serviceId: String,
        rawId: String,
        mod: com.mochyy.mochymusic.module.ServiceIntegrationModule,
    ): String? = when (serviceId) {
        ServiceIds.SOUNDCLOUD -> if (rawId.all(Char::isDigit)) "https://soundcloud.com/users/$rawId" else null
        ServiceIds.SPOTIFY -> "https://open.spotify.com/artist/$rawId"
        else -> mod.shareUrlFor("artist", rawId)
    }

    private fun pickBestArtist(artists: List<IntegrationArtist>, query: String): IntegrationArtist? {
        val norm = query.trim().lowercase()
        return artists.firstOrNull { it.name.trim().lowercase() == norm }
            ?: artists.firstOrNull { it.name.trim().lowercase().contains(norm) || norm.contains(it.name.trim().lowercase()) }
            ?: artists.firstOrNull()
    }

    private fun toArtistSongItem(
        track: IntegrationTrack,
        serviceId: String,
        serviceName: String,
        fallbackArtistId: String?,
        fallbackArtistName: String?,
        fallbackAlbum: CatalogAlbumRef,
    ): SongItem {
        val syntheticId = "svc:$serviceId:${track.id ?: "${track.title}_${track.artist}".hashCode()}"
        ServiceLinkResolver.rememberDirectLink(syntheticId, track.shareUrl)
        val artistRefs = buildArtistRefs(
            artistText = track.artist.ifBlank { fallbackArtistName ?: serviceName },
            primaryArtistId = track.artistId ?: fallbackArtistId,
            serviceId = serviceId,
        )
        val albumRef = track.album?.takeIf { it.isNotBlank() }?.let {
            CatalogAlbumRef(name = it, id = "svc:$serviceId:alb:${it.hashCode()}")
        } ?: fallbackAlbum
        return SongItem(
            id = syntheticId,
            title = track.title,
            artists = artistRefs,
            album = albumRef,
            duration = track.durationMs?.takeIf { it > 0L }?.let { (it / 1000L).toInt() },
            thumbnail = track.artworkUrl.orEmpty(),
            explicit = false,
            externalShareUrl = track.shareUrl,
        )
    }

    fun buildArtistRefs(
        artistText: String,
        primaryArtistId: String?,
        serviceId: String,
    ): List<CatalogArtistRef> {
        val cleaned = artistText.trim().ifBlank { "Unknown" }
        // On SoundCloud, an uploader username often contains "&" or "," (e.g. "DJ A & B Remix"),
        // so keep the uploader as one clickable entity tied to its exact SoundCloud user ID.
        if (serviceId == ServiceIds.SOUNDCLOUD && !primaryArtistId.isNullOrBlank()) {
            return listOf(
                CatalogArtistRef(
                    name = cleaned,
                    id = encodeArtistId(serviceId, primaryArtistId, cleaned),
                ),
            )
        }
        val names = cleaned
            .split(",", "&", "feat.", "ft.")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .ifEmpty { listOf(cleaned) }
        return names.mapIndexed { idx, name ->
            val rawId = if (idx == 0) primaryArtistId else null
            CatalogArtistRef(
                name = name,
                id = encodeArtistId(serviceId, rawId, name),
            )
        }
    }
}
