// ServiceHomeProvider.kt

package com.mochyy.mochymusic.viewmodels

import com.mochyy.mochymusic.modules.graph.AppRoutes

import android.content.Context
import com.mochyy.mochymusic.backend.CatalogBackend
import com.mochyy.mochymusic.backend.ServiceIntegrationBackend
import com.mochyy.mochymusic.db.MusicDatabase
import com.mochyy.mochymusic.db.entities.ArtistEntity
import com.mochyy.mochymusic.db.entities.Song
import com.mochyy.mochymusic.db.entities.SongEntity
import com.mochyy.mochymusic.importer.ImportMatches
import com.mochyy.mochymusic.importer.ImportSource
import com.mochyy.mochymusic.importer.TrackMatcher
import com.mochyy.mochymusic.importer.toImportedTrack
import com.mochyy.mochymusic.models.ArtistGroup
import com.mochyy.mochymusic.module.IntegrationAlbum
import com.mochyy.mochymusic.module.IntegrationArtist
import com.mochyy.mochymusic.module.IntegrationCapability
import com.mochyy.mochymusic.module.IntegrationTrack
import com.mochyy.mochymusic.module.ServiceIds
import com.mochyy.mochymusic.module.ServiceIntegrationModule
import com.mochyy.mochymusic.module.catalog.CatalogAlbumRef
import com.mochyy.mochymusic.module.catalog.CatalogArtistRef
import com.mochyy.mochymusic.module.catalog.HomePage
import com.mochyy.mochymusic.module.catalog.SongItem
import com.mochyy.mochymusic.module.catalog.filterExplicit
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap

data class ServiceHomeFeed(
    val serviceId: String,
    val serviceName: String,
    val dailyDiscover: List<DailyDiscoverItem>,
    val categories: List<HomeCategory>,
    val homePage: HomePage,
    val allTimeHits: List<SongItem>,
    val artistGroups: List<ArtistGroup>,
)

/**
 * Fully module-driven Home & Algorithm provider.
 * When any installed ServiceIntegrationModule (Spotify, Apple Music, etc.) is selected as the active
 * Home & Search provider, this replaces Mochy's entire Home feed, Hero carousel, recommendation shelves,
 * artist sections, and top hits with that module's live shelves & algorithm.
 */
object ServiceHomeProvider {

    private const val MAX_TRACKS_PER_ROW = 16

    /** the signed-in service that fills home ahead of the catalog, from the app graph's home stack */
    fun activeHomeModule(): ServiceIntegrationModule? = AppRoutes.homeServiceId()?.let(ServiceIntegrationBackend::module)

    /** the signed-in service search opens on, from the app graph's search stack */
    fun activeSearchModule(): ServiceIntegrationModule? = AppRoutes.searchServiceId()?.let(ServiceIntegrationBackend::module)

    fun isHomeActive(): Boolean = activeHomeModule() != null

    /** converts an IntegrationTrack directly to a playable SongItem (matched to catalog when available, or native module-backed) */
    suspend fun toPlayableSongItem(
        track: IntegrationTrack,
        serviceId: String,
        matcher: TrackMatcher?,
    ): SongItem {
        val preferDirectServiceAudio = serviceId == ServiceIds.SOUNDCLOUD && !track.id.isNullOrBlank()
        val matched = if (!preferDirectServiceAudio && matcher != null && CatalogBackend.isAvailable.value) {
            runCatching { matcher.match(track.toImportedTrack()) }.getOrNull()
        } else {
            null
        }
        if (matched != null) {
            return matched.copy(
                thumbnail = matched.thumbnail.ifBlank { track.artworkUrl.orEmpty() },
                externalShareUrl = track.shareUrl ?: matched.externalShareUrl,
            )
        }
        val syntheticId = "svc:$serviceId:${track.id ?: "${track.title}_${track.artist}".hashCode()}"
        val artistRefs = track.artist
            .split(",", "&", "feat.", "ft.")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .ifEmpty { listOf(track.artist.ifBlank { "Unknown" }) }
            .map { CatalogArtistRef(name = it, id = null) }
        return SongItem(
            id = syntheticId,
            title = track.title,
            artists = artistRefs,
            album = track.album?.takeIf { it.isNotBlank() }?.let { CatalogAlbumRef(name = it, id = "svc:$serviceId:alb:${it.hashCode()}") },
            duration = track.durationMs?.takeIf { it > 0 }?.let { (it / 1000L).toInt() },
            thumbnail = track.artworkUrl.orEmpty(),
            explicit = false,
            externalShareUrl = track.shareUrl,
        )
    }

    /** [mod] is home's own service, or one further down the home stack whose shelves go under the main feed */
    suspend fun loadHomeFeed(
        context: Context,
        database: MusicDatabase,
        hideExplicit: Boolean,
        mod: ServiceIntegrationModule? = activeHomeModule(),
    ): ServiceHomeFeed? {
        mod ?: return null
        val serviceId = mod.serviceId
        val serviceName = mod.info.name
        val caps = mod.integrationCapabilities
        val importSource = when (serviceId) {
            ServiceIds.SPOTIFY -> ImportSource.SPOTIFY
            ServiceIds.APPLE_MUSIC -> ImportSource.APPLE_MUSIC
            ServiceIds.NAVIDROME -> ImportSource.NAVIDROME
            else -> ImportSource.OTHER
        }
        val matcher = if (CatalogBackend.isAvailable.value) {
            TrackMatcher(ImportMatches.get(context), importSource)
        } else {
            null
        }
        val gate = Semaphore(4)
        val matchedCache = ConcurrentHashMap<String, SongItem>()

        suspend fun resolveTracks(tracks: List<IntegrationTrack>, limit: Int = MAX_TRACKS_PER_ROW): List<SongItem> =
            coroutineScope {
                tracks
                    .distinctBy { it.id ?: "${it.title.lowercase()}|${it.artist.lowercase()}" }
                    .take(limit)
                    .map { track ->
                        async {
                            val key = track.id ?: "${track.title.lowercase()}|${track.artist.lowercase()}"
                            matchedCache[key] ?: gate.withPermit {
                                toPlayableSongItem(track, serviceId, matcher).also { matchedCache[key] = it }
                            }
                        }
                    }
                    .awaitAll()
                    .distinctBy { it.id }
                    .let { list -> if (hideExplicit) list.filterExplicit(true) else list }
            }

        try {
            val localRecentSongs = runCatching { database.recentEvents(20).first().map { it.song } }.getOrDefault(emptyList())
            val localLikedSongs = runCatching { database.likedSongsByCreateDateAsc().first().takeLast(15).reversed() }.getOrDefault(emptyList())
            val localSeedSongs = (localRecentSongs + localLikedSongs).distinctBy { it.id }

            val (shelves, shortStats, longStats, recentHistory, userPlaylists) = coroutineScope {
                val shelvesDef = async { runCatching { mod.personalizedShelves() }.getOrDefault(emptyList()) }
                val shortDef = async {
                    if (IntegrationCapability.TopStats in caps) {
                        runCatching { mod.topStats("short_term", 12) }.getOrNull()
                    } else null
                }
                val longDef = async {
                    if (IntegrationCapability.TopStats in caps) {
                        runCatching { mod.topStats("long_term", 15) }.getOrNull()
                    } else null
                }
                val historyDef = async { runCatching { mod.listeningHistory(limit = 16) }.getOrDefault(emptyList()) }
                val playlistsDef = async { runCatching { mod.playlists(limit = 30) }.getOrDefault(emptyList()) }
                Tuple5(
                    shelvesDef.await(),
                    shortDef.await(),
                    longDef.await(),
                    historyDef.await(),
                    playlistsDef.await(),
                )
            }

            val categories = mutableListOf<HomeCategory>()
            val homeSections = mutableListOf<HomePage.Section>()

            // 1. Expand up to 6 Made For You / Listen Now personalized playlists into native Home rows
            var expandedPlaylistCount = 0
            for (shelf in shelves) {
                if (shelf.tracks.isNotEmpty()) {
                    val items = resolveTracks(shelf.tracks)
                    if (items.isNotEmpty()) {
                        homeSections += HomePage.Section(
                            title = shelf.title,
                            label = serviceName,
                            thumbnail = shelf.tracks.firstOrNull()?.artworkUrl,
                            items = items,
                        )
                    }
                }
                if (shelf.playlists.isNotEmpty() && expandedPlaylistCount < 6) {
                    val takeCount = minOf(2, 6 - expandedPlaylistCount)
                    for (pl in shelf.playlists.take(takeCount)) {
                        val plTracks = runCatching { mod.playlistTracks(pl) }.getOrDefault(emptyList())
                        val items = resolveTracks(plTracks)
                        if (items.isNotEmpty()) {
                            categories += HomeCategory(
                                id = "svc_${serviceId}_pl_${pl.id}",
                                kind = HomeCategory.Kind.ServiceShelf,
                                title = pl.name,
                                items = items,
                                thumbnailUrl = pl.artworkUrl ?: items.firstOrNull()?.thumbnail,
                                label = serviceName,
                            )
                            expandedPlaylistCount++
                        }
                    }
                }
                if (shelf.albums.isNotEmpty() && categories.none { it.kind == HomeCategory.Kind.NewFromArtists }) {
                    val featuredAlbumTracks = expandAlbumsSample(mod, shelf.albums.take(4))
                    val items = resolveTracks(featuredAlbumTracks)
                    if (items.isNotEmpty()) {
                        categories += HomeCategory(
                            id = "svc_${serviceId}_alb_${shelf.id}",
                            kind = HomeCategory.Kind.NewFromArtists,
                            title = shelf.title,
                            items = items,
                            thumbnailUrl = shelf.albums.firstOrNull()?.artworkUrl,
                            label = serviceName,
                        )
                    }
                }
            }

            // 2. Service Algorithm rows: More Like <Top Artist> + Because You Like <Top Track>
            // Prefer the service's own top stats / history / personalized shelves, falling back to the user's
            // local listening history so SoundCloud & Spotify are ALWAYS personalized to the user's taste.
            val personalShelfTracks = shelves
                .filterNot { it.subtitle.equals("SoundCloud Charts", ignoreCase = true) }
                .flatMap { it.tracks }
            val localFallbackArtists = localSeedSongs
                .mapNotNull { s -> s.artists.firstOrNull()?.name?.trim()?.takeIf { it.isNotBlank() && !it.equals("Unknown", ignoreCase = true) } }
                .groupingBy { it.lowercase() }
                .eachCount()
                .entries
                .sortedByDescending { it.value }
                .mapNotNull { (lower, _) ->
                    val sample = localSeedSongs.firstOrNull { it.artists.firstOrNull()?.name?.trim()?.lowercase() == lower }
                    val displayName = sample?.artists?.firstOrNull()?.name?.trim() ?: return@mapNotNull null
                    IntegrationArtist(
                        id = "name:$displayName",
                        name = displayName,
                        artworkUrl = sample.thumbnailUrl,
                    )
                }
                .take(3)
            val localFallbackTracks = localSeedSongs.take(4).mapNotNull { s ->
                val title = s.song.title.trim().takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val leadArtist = s.artists.firstOrNull()?.name?.trim().orEmpty()
                val directServiceId = if (s.id.startsWith("svc:$serviceId:")) s.id.substringAfter("svc:$serviceId:") else null
                IntegrationTrack(
                    id = directServiceId ?: "query:$title $leadArtist".trim(),
                    title = title,
                    artist = leadArtist,
                    artworkUrl = s.thumbnailUrl,
                )
            }

            val seedTopArtists = shortStats?.topArtists.orEmpty()
                .ifEmpty { longStats?.topArtists.orEmpty() }
                .ifEmpty { localFallbackArtists }
            val seedTopTracks = shortStats?.topTracks.orEmpty()
                .ifEmpty { recentHistory.map { it.track } }
                .ifEmpty { personalShelfTracks }
                .ifEmpty { localFallbackTracks }

            val personalizationCategories = mutableListOf<HomeCategory>()
            coroutineScope {
                val artistRowDefs = seedTopArtists.take(2).map { artist ->
                    async {
                        val recs = withTimeoutOrNull(8_000L) {
                            runCatching {
                                mod.recommendations(seedArtists = listOf(artist.id), limit = 14)
                            }.getOrDefault(emptyList())
                        }.orEmpty()
                        val items = resolveTracks(recs)
                        if (items.isNotEmpty()) {
                            HomeCategory(
                                id = "svc_${serviceId}_artist_${artist.id}",
                                kind = HomeCategory.Kind.MoreLikeArtist,
                                title = artist.name,
                                items = items,
                                thumbnailUrl = artist.artworkUrl,
                                label = "More like",
                            )
                        } else null
                    }
                }
                val trackSeeds = seedTopTracks.filter { !it.id.isNullOrBlank() }.distinctBy { it.title.lowercase() }.take(2)
                val trackRowDefs = trackSeeds.map { trackSeed ->
                    async {
                        val recs = withTimeoutOrNull(8_000L) {
                            runCatching {
                                mod.recommendations(seedTracks = listOf(trackSeed.id!!), limit = 14)
                            }.getOrDefault(emptyList())
                        }.orEmpty()
                        val items = resolveTracks(recs)
                        if (items.isNotEmpty()) {
                            HomeCategory(
                                id = "svc_${serviceId}_track_${trackSeed.id}",
                                kind = HomeCategory.Kind.BecauseYouLike,
                                title = trackSeed.title,
                                items = items,
                                thumbnailUrl = trackSeed.artworkUrl,
                                label = "Because you like",
                            )
                        } else null
                    }
                }
                trackRowDefs.awaitAll().filterNotNull().forEach { personalizationCategories += it }
                artistRowDefs.awaitAll().filterNotNull().forEach { personalizationCategories += it }
            }
            // Place direct personalized algorithm rows ("Because you like" / "More like") ahead of generic shelves
            if (personalizationCategories.isNotEmpty()) {
                categories.addAll(0, personalizationCategories)
            }

            // 3. Rotation, All-Time Favorites & Library fallback sections on HomePage
            val shortRotationItems = if (shortStats != null && shortStats.topTracks.isNotEmpty()) {
                resolveTracks(shortStats.topTracks)
            } else {
                emptyList()
            }
            if (shortRotationItems.isNotEmpty()) {
                homeSections.add(
                    0,
                    HomePage.Section(
                        title = "Your $serviceName Rotation",
                        label = serviceName,
                        thumbnail = shortRotationItems.firstOrNull()?.thumbnail,
                        items = shortRotationItems,
                    ),
                )
            }

            val longFavItems = if (longStats != null && longStats.topTracks.isNotEmpty()) {
                resolveTracks(longStats.topTracks)
            } else {
                emptyList()
            }
            if (longFavItems.isNotEmpty()) {
                homeSections += HomePage.Section(
                    title = "All-Time $serviceName Favorites",
                    label = serviceName,
                    thumbnail = longFavItems.firstOrNull()?.thumbnail,
                    items = longFavItems,
                )
            }

            // Always ensure rich content from user's own playlists/liked songs on that service if shelves were sparse
            if ((homeSections.isEmpty() && categories.isEmpty()) || homeSections.size < 2) {
                val ordered = listOfNotNull(userPlaylists.firstOrNull { it.isLiked }) + userPlaylists.filterNot { it.isLiked }
                val maxPlaylists = if (homeSections.isEmpty() && categories.isEmpty()) 3 else 1
                var added = 0
                for (pl in ordered) {
                    if (added >= maxPlaylists) break
                    val plTracks = runCatching { mod.playlistTracks(pl) }.getOrDefault(emptyList())
                    val items = resolveTracks(plTracks)
                    if (items.isNotEmpty()) {
                        homeSections += HomePage.Section(
                            title = pl.name,
                            label = serviceName,
                            thumbnail = pl.artworkUrl ?: items.firstOrNull()?.thumbnail,
                            items = items,
                        )
                        added++
                    }
                }
            }

            // 4. Hero Carousel (DailyDiscover): personalized algorithm picks from this service!
            val heroSeeds = seedTopTracks.take(4)
            val heroRecs = withTimeoutOrNull(8_000L) {
                runCatching {
                    mod.recommendations(
                        seedTracks = heroSeeds.mapNotNull { it.id }.take(2),
                        seedArtists = seedTopArtists.map { it.id }.take(2),
                        limit = 12,
                    )
                }.getOrDefault(emptyList())
            }.orEmpty()
                .ifEmpty { personalShelfTracks.ifEmpty { shelves.flatMap { it.tracks }.ifEmpty { recentHistory.map { it.track } } } }
            val resolvedHeroRecs = resolveTracks(heroRecs, limit = 10)
            val dailyDiscover = buildDailyDiscover(
                recommendations = resolvedHeroRecs,
                seedTracks = heroSeeds,
                localFallbackSeeds = localSeedSongs,
                serviceId = serviceId,
            )

            // 5. All-Time Hits row & Top Artist groups
            val allTimeHits = longFavItems.ifEmpty {
                homeSections.firstOrNull { "Top" in it.title || "Chart" in it.title }
                    ?.items?.filterIsInstance<SongItem>().orEmpty()
            }.ifEmpty { shortRotationItems }

            val artistGroups = buildArtistGroups(
                topArtists = seedTopArtists,
                allResolvedSongs = (resolvedHeroRecs + shortRotationItems + longFavItems + homeSections.flatMap { it.items.filterIsInstance<SongItem>() })
                    .distinctBy { it.id },
            )

            return ServiceHomeFeed(
                serviceId = serviceId,
                serviceName = serviceName,
                dailyDiscover = dailyDiscover,
                categories = categories,
                homePage = HomePage(chips = null, sections = homeSections, continuation = null),
                allTimeHits = allTimeHits,
                artistGroups = artistGroups,
            )
        } finally {
            matcher?.flush()
        }
    }

    private suspend fun expandAlbumsSample(
        mod: ServiceIntegrationModule,
        albums: List<IntegrationAlbum>,
    ): List<IntegrationTrack> = coroutineScope {
        albums.map { album ->
            async {
                runCatching { mod.albumTracks(album).take(3) }.getOrDefault(emptyList())
            }
        }.awaitAll().flatten()
    }

    private fun buildDailyDiscover(
        recommendations: List<SongItem>,
        seedTracks: List<IntegrationTrack>,
        localFallbackSeeds: List<Song>,
        serviceId: String,
    ): List<DailyDiscoverItem> {
        if (recommendations.isEmpty()) return emptyList()
        val seeds = seedTracks.mapIndexed { idx, track ->
            val syntheticId = "svc:$serviceId:seed:${track.id ?: idx}"
            Song(
                song = SongEntity(
                    id = syntheticId,
                    title = track.title,
                    duration = track.durationMs?.let { (it / 1000L).toInt() } ?: -1,
                    thumbnailUrl = track.artworkUrl,
                ),
                unorderedArtists = listOf(ArtistEntity(id = "svc:$serviceId:ar:$idx", name = track.artist)),
            )
        }.ifEmpty { localFallbackSeeds }
        if (seeds.isEmpty()) return emptyList()

        return recommendations
            .distinctBy { it.artists.firstOrNull()?.name?.lowercase() ?: it.id }
            .take(6)
            .mapIndexed { idx, rec ->
                DailyDiscoverItem(
                    seed = seeds[idx % seeds.size],
                    recommendation = rec,
                    relatedEndpoint = null,
                )
            }
    }

    private fun buildArtistGroups(
        topArtists: List<IntegrationArtist>,
        allResolvedSongs: List<SongItem>,
    ): List<ArtistGroup> {
        if (allResolvedSongs.isEmpty()) return emptyList()
        val byArtistName = allResolvedSongs.groupBy { it.artists.firstOrNull()?.name?.trim()?.lowercase().orEmpty() }
        val fromTop = topArtists.mapNotNull { artist ->
            val songs = byArtistName[artist.name.trim().lowercase()].orEmpty().take(5)
            if (songs.isEmpty()) null else ArtistGroup(
                artistName = artist.name,
                artistId = null,
                artistThumbnailUrl = artist.artworkUrl,
                items = songs,
            )
        }
        if (fromTop.isNotEmpty()) return fromTop.take(10)
        return byArtistName.entries
            .filter { (k, v) -> k.isNotBlank() && v.isNotEmpty() }
            .take(10)
            .map { (_, songs) ->
                val displayName = songs.first().artists.firstOrNull()?.name ?: "Artist"
                ArtistGroup(
                    artistName = displayName,
                    artistId = null,
                    artistThumbnailUrl = songs.first().thumbnail,
                    items = songs.take(5),
                )
            }
    }

    private data class Tuple5<A, B, C, D, E>(val a: A, val b: B, val c: C, val d: D, val e: E)
}
