// ServiceHomeProvider.kt

package com.mochyy.mochymusic.viewmodels

import com.mochyy.mochymusic.modules.graph.AppRoutes

import android.content.Context
import com.mochyy.mochymusic.backend.CatalogBackend
import com.mochyy.mochymusic.backend.ServiceIntegrationBackend
import com.mochyy.mochymusic.backend.ServiceLinkResolver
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
import com.mochyy.mochymusic.R
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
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

    private const val MAX_TRACKS_PER_ROW = 25
    private const val HOME_PREVIEW_MARKER = "__mochy_home_preview__"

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
        unknownArtist: String = "Unknown",
    ): SongItem {
        // SoundCloud & Spotify tracks play on-demand via MusicService svc: routing (Monochrome/SoundCloud/JioSaavn/YouTube)
        // so Home loads in ~1-2s instead of stalling on 150+ YouTube TrackMatcher searches.
        val preferDirectServiceAudio =
            (serviceId == ServiceIds.SOUNDCLOUD || serviceId == ServiceIds.SPOTIFY) && !track.id.isNullOrBlank()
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
        ServiceLinkResolver.rememberDirectLink(syntheticId, track.shareUrl)
        val artistRefs = ServiceArtistProvider.buildArtistRefs(
            artistText = track.artist.ifBlank { unknownArtist },
            primaryArtistId = track.artistId,
            serviceId = serviceId,
        )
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
        fastHome: Boolean = false,
        onPartial: ((ServiceHomeFeed) -> Unit)? = null,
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
        val matcher = if (
            serviceId != ServiceIds.SOUNDCLOUD &&
            serviceId != ServiceIds.SPOTIFY &&
            CatalogBackend.isAvailable.value
        ) {
            TrackMatcher(ImportMatches.get(context), importSource)
        } else {
            null
        }
        val gate = Semaphore(4)
        val matchedCache = ConcurrentHashMap<String, SongItem>()

        fun toDirectSongItem(track: IntegrationTrack): SongItem {
            val syntheticId = "svc:$serviceId:${track.id ?: "${track.title}_${track.artist}".hashCode()}"
            ServiceLinkResolver.rememberDirectLink(syntheticId, track.shareUrl)
            val artistRefs = ServiceArtistProvider.buildArtistRefs(
                artistText = track.artist,
                primaryArtistId = track.artistId,
                serviceId = serviceId,
            )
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

        suspend fun resolveTracks(tracks: List<IntegrationTrack>, limit: Int = MAX_TRACKS_PER_ROW): List<SongItem> {
            val deduped = tracks
                .distinctBy { it.id ?: "${it.title.lowercase()}|${it.artist.lowercase()}" }
                .take(limit)
            if (matcher == null) {
                return deduped
                    .map { track ->
                        val key = track.id ?: "${track.title.lowercase()}|${track.artist.lowercase()}"
                        matchedCache.getOrPut(key) { toDirectSongItem(track) }
                    }
                    .distinctBy { it.id }
                    .let { list -> if (hideExplicit) list.filterExplicit(true) else list }
            }
            return coroutineScope {
                deduped
                    .map { track ->
                        async {
                            val key = track.id ?: "${track.title.lowercase()}|${track.artist.lowercase()}"
                            matchedCache[key] ?: gate.withPermit {
                                toPlayableSongItem(track, serviceId, matcher, context.getString(R.string.unknown)).also { matchedCache[key] = it }
                            }
                        }
                    }
                    .awaitAll()
                    .distinctBy { it.id }
                    .let { list -> if (hideExplicit) list.filterExplicit(true) else list }
            }
        }

        try {
            val localRecentSongs = runCatching { database.recentEvents(20).first().map { it.song } }.getOrDefault(emptyList())
            val localLikedSongs = runCatching { database.likedSongsByCreateDateAsc().first().takeLast(15).reversed() }.getOrDefault(emptyList())
            val localSeedSongs = (localRecentSongs + localLikedSongs).distinctBy { it.id }

            return coroutineScope {
                // Kick off shelves, stats, and history concurrently, but NEVER block Stage 1 UI on stats/history!
                val shelvesDef = async {
                    withTimeoutOrNull(4_500L) {
                        runCatching { mod.personalizedShelves() }.getOrDefault(emptyList())
                    }.orEmpty()
                }
                val shortDef = async {
                    if (IntegrationCapability.TopStats in caps) {
                        withTimeoutOrNull(3_500L) {
                            runCatching { mod.topStats("short_term", 20) }.getOrNull()
                        }
                    } else null
                }
                val longDef = async {
                    if (!fastHome && IntegrationCapability.TopStats in caps) {
                        withTimeoutOrNull(5_000L) {
                            runCatching { mod.topStats("long_term", 20) }.getOrNull()
                        }
                    } else null
                }
                val historyDef = async {
                    if (IntegrationCapability.History in caps) {
                        withTimeoutOrNull(3_000L) {
                            runCatching { mod.listeningHistory(limit = 25) }.getOrDefault(emptyList())
                        }.orEmpty()
                    } else emptyList()
                }
                val playlistsDef = async {
                    if (!fastHome) {
                        withTimeoutOrNull(5_000L) {
                            runCatching { mod.playlists(limit = 25) }.getOrDefault(emptyList())
                        }.orEmpty()
                    } else emptyList()
                }

                val categories = mutableListOf<HomeCategory>()
                val homeSections = mutableListOf<HomePage.Section>()
                val emitMutex = Mutex()
                var emittedCount = 0

                suspend fun emitSnapshot(
                    daily: List<DailyDiscoverItem> = emptyList(),
                    hits: List<SongItem> = emptyList(),
                    artists: List<ArtistGroup> = emptyList(),
                ) {
                    val cb = onPartial ?: return
                    val snapshot = emitMutex.withLock {
                        if (homeSections.isEmpty() && categories.isEmpty() && daily.isEmpty()) return@withLock null
                        emittedCount++
                        ServiceHomeFeed(
                            serviceId = serviceId,
                            serviceName = serviceName,
                            dailyDiscover = daily,
                            categories = categories.toList(),
                            homePage = HomePage(chips = null, sections = homeSections.toList(), continuation = null),
                            allTimeHits = hits,
                            artistGroups = artists,
                        )
                    }
                    if (snapshot != null) cb(snapshot)
                }

                // Stage 1 (~0.6-1.5s): Await ONLY shelves first and push every ready track shelf immediately!
                val shelves = shelvesDef.await()
                val playlistsToExpand = mutableListOf<com.mochyy.mochymusic.module.IntegrationPlaylist>()
                val seenPlaylistIds = HashSet<String>()
                val albumShelvesToExpand = mutableListOf<com.mochyy.mochymusic.module.IntegrationShelf>()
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
                    if (shelf.playlists.isNotEmpty() && playlistsToExpand.size < 10) {
                        val remaining = 10 - playlistsToExpand.size
                        playlistsToExpand += shelf.playlists
                            .filter { seenPlaylistIds.add(it.id) }
                            .take(minOf(3, remaining))
                    }
                    if (shelf.albums.isNotEmpty() && albumShelvesToExpand.size < 3) {
                        albumShelvesToExpand += shelf
                    }
                }
                if (playlistsToExpand.size < 10) {
                    for (shelf in shelves) {
                        if (playlistsToExpand.size >= 10) break
                        val remaining = 10 - playlistsToExpand.size
                        playlistsToExpand += shelf.playlists
                            .filter { seenPlaylistIds.add(it.id) }
                            .take(remaining)
                    }
                }

                if (homeSections.isNotEmpty()) {
                    emitSnapshot()
                }

                // Stage 2: Expand playlists & album shelves in parallel and STREAM rows to UI as each finishes!
                // Using HOME_PREVIEW_MARKER tells Spotify/SoundCloud to fetch just 1 page (25 tracks) instead of 200 pages.
                val expandGate = Semaphore(6)
                var streamedExpansions = 0
                coroutineScope {
                    val plDefs = playlistsToExpand.map { pl ->
                        async {
                            val previewPl = pl.copy(description = HOME_PREVIEW_MARKER)
                            val plTracks = expandGate.withPermit {
                                withTimeoutOrNull(3_500L) {
                                    runCatching { mod.playlistTracks(previewPl) }.getOrDefault(emptyList())
                                }.orEmpty()
                            }
                            val items = resolveTracks(plTracks)
                            if (items.isNotEmpty()) {
                                val cat = HomeCategory(
                                    id = "svc_${serviceId}_pl_${pl.id}",
                                    kind = HomeCategory.Kind.ServiceShelf,
                                    title = pl.name,
                                    items = items,
                                    thumbnailUrl = pl.artworkUrl ?: items.firstOrNull()?.thumbnail,
                                    label = serviceName,
                                )
                                val shouldEmit = emitMutex.withLock {
                                    categories += cat
                                    streamedExpansions++
                                    emittedCount == 0 || streamedExpansions == 2 || streamedExpansions % 3 == 0
                                }
                                if (shouldEmit) emitSnapshot()
                            }
                        }
                    }
                    val albDefs = albumShelvesToExpand.map { shelf ->
                        async {
                            val featuredAlbumTracks = expandGate.withPermit {
                                withTimeoutOrNull(3_500L) {
                                    expandAlbumsSample(mod, shelf.albums.take(4))
                                }.orEmpty()
                            }
                            val items = resolveTracks(featuredAlbumTracks)
                            if (items.isNotEmpty()) {
                                val cat = HomeCategory(
                                    id = "svc_${serviceId}_alb_${shelf.id}",
                                    kind = HomeCategory.Kind.NewFromArtists,
                                    title = shelf.title,
                                    items = items,
                                    thumbnailUrl = shelf.albums.firstOrNull()?.artworkUrl,
                                    label = serviceName,
                                )
                                val shouldEmit = emitMutex.withLock {
                                    categories += cat
                                    streamedExpansions++
                                    emittedCount == 0 || streamedExpansions % 3 == 0
                                }
                                if (shouldEmit) emitSnapshot()
                            }
                        }
                    }
                    plDefs.awaitAll()
                    albDefs.awaitAll()
                }

                // Collect background stats/history (already finished or nearly done while Stage 1+2 ran)
                val shortStats = shortDef.await()
                val longStats = longDef.await()
                val recentHistory = historyDef.await()
                val userPlaylists = playlistsDef.await()

                val shortRotationItems = if (shortStats != null && shortStats.topTracks.isNotEmpty()) {
                    resolveTracks(shortStats.topTracks)
                } else {
                    emptyList()
                }
                if (shortRotationItems.isNotEmpty()) {
                    emitMutex.withLock {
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
                }
                emitSnapshot(hits = shortRotationItems)

                // Stage 3: Service Algorithm rows ("Because you like" / "More like"), streamed in parallel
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
                    .take(5)
                val localFallbackTracks = localSeedSongs.take(6).mapNotNull { s ->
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
                val recGate = Semaphore(6)
                coroutineScope {
                    val artistRowDefs = seedTopArtists.take(4).map { artist ->
                        async {
                            val recs = recGate.withPermit {
                                withTimeoutOrNull(3_000L) {
                                    runCatching {
                                        mod.recommendations(seedArtists = listOf(artist.id), limit = 20)
                                    }.getOrDefault(emptyList())
                                }.orEmpty()
                            }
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
                    val trackSeeds = seedTopTracks.filter { !it.id.isNullOrBlank() }.distinctBy { it.title.lowercase() }.take(4)
                    val trackRowDefs = trackSeeds.map { trackSeed ->
                        async {
                            val recs = recGate.withPermit {
                                withTimeoutOrNull(3_000L) {
                                    runCatching {
                                        mod.recommendations(seedTracks = listOf(trackSeed.id!!), limit = 20)
                                    }.getOrDefault(emptyList())
                                }.orEmpty()
                            }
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
                if (personalizationCategories.isNotEmpty()) {
                    emitMutex.withLock {
                        categories.addAll(0, personalizationCategories)
                    }
                }

                // 3. All-Time Favorites & Library fallback sections on HomePage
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

                if (homeSections.isEmpty() && categories.isEmpty()) {
                    val fallbackPlaylists = userPlaylists.ifEmpty {
                        withTimeoutOrNull(4_000L) { runCatching { mod.playlists(limit = 10) }.getOrDefault(emptyList()) }.orEmpty()
                    }
                    val ordered = listOfNotNull(fallbackPlaylists.firstOrNull { it.isLiked }) + fallbackPlaylists.filterNot { it.isLiked }
                    var added = 0
                    for (pl in ordered) {
                        if (added >= 2) break
                        val plTracks = withTimeoutOrNull(3_500L) {
                            runCatching { mod.playlistTracks(pl.copy(description = HOME_PREVIEW_MARKER)) }.getOrDefault(emptyList())
                        }.orEmpty()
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

                // 4. Hero Carousel (DailyDiscover): reuse already-computed personalized tracks or quick recommendation call
                val heroSeeds = seedTopTracks.take(6)
                val alreadyPersonalized = personalizationCategories.flatMap { it.items.filterIsInstance<SongItem>() }.distinctBy { it.id }
                val resolvedHeroRecs = if (alreadyPersonalized.size >= 12) {
                    alreadyPersonalized.take(16)
                } else {
                    val heroRecs = withTimeoutOrNull(3_000L) {
                        runCatching {
                            mod.recommendations(
                                seedTracks = heroSeeds.mapNotNull { it.id }.take(2),
                                seedArtists = seedTopArtists.map { it.id }.take(2),
                                limit = 18,
                            )
                        }.getOrDefault(emptyList())
                    }.orEmpty()
                        .ifEmpty { personalShelfTracks.ifEmpty { shelves.flatMap { it.tracks }.ifEmpty { recentHistory.map { it.track } } } }
                    (alreadyPersonalized + resolveTracks(heroRecs, limit = 16)).distinctBy { it.id }.take(16)
                }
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
                    serviceId = serviceId,
                    topArtists = seedTopArtists,
                    allResolvedSongs = (
                        resolvedHeroRecs +
                            shortRotationItems +
                            longFavItems +
                            homeSections.flatMap { it.items.filterIsInstance<SongItem>() } +
                            categories.flatMap { it.items.filterIsInstance<SongItem>() }
                        ).distinctBy { it.id },
                    context = context,
                )

                ServiceHomeFeed(
                    serviceId = serviceId,
                    serviceName = serviceName,
                    dailyDiscover = dailyDiscover,
                    categories = categories.toList(),
                    homePage = HomePage(chips = null, sections = homeSections.toList(), continuation = null),
                    allTimeHits = allTimeHits,
                    artistGroups = artistGroups,
                )
            }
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
                runCatching { mod.albumTracks(album).take(4) }.getOrDefault(emptyList())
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
            .distinctBy { it.id }
            .take(16)
            .mapIndexed { idx, rec ->
                DailyDiscoverItem(
                    seed = seeds[idx % seeds.size],
                    recommendation = rec,
                    relatedEndpoint = null,
                )
            }
    }

    private fun buildArtistGroups(
        serviceId: String,
        topArtists: List<IntegrationArtist>,
        allResolvedSongs: List<SongItem>,
        context: Context,
    ): List<ArtistGroup> {
        if (allResolvedSongs.isEmpty()) return emptyList()
        val byArtistName = allResolvedSongs.groupBy { it.artists.firstOrNull()?.name?.trim()?.lowercase().orEmpty() }
        val fromTop = topArtists.mapNotNull { artist ->
            val songs = byArtistName[artist.name.trim().lowercase()].orEmpty().take(12)
            if (songs.size < 2) null else ArtistGroup(
                artistName = artist.name,
                artistId = songs.firstOrNull()?.artists?.firstOrNull()?.id
                    ?: ServiceArtistProvider.encodeArtistId(serviceId, artist.id, artist.name),
                artistThumbnailUrl = artist.artworkUrl,
                items = songs,
            )
        }
        if (fromTop.isNotEmpty()) return fromTop.take(8)
        return byArtistName.entries
            .filter { (k, v) -> k.isNotBlank() && v.size >= 2 }
            .sortedByDescending { it.value.size }
            .take(8)
            .map { (_, songs) ->
                val leadArtist = songs.first().artists.firstOrNull()
                val displayName = leadArtist?.name ?: context.getString(R.string.item_kind_artist)
                ArtistGroup(
                    artistName = displayName,
                    artistId = leadArtist?.id ?: ServiceArtistProvider.encodeArtistId(serviceId, null, displayName),
                    artistThumbnailUrl = songs.first().thumbnail,
                    items = songs.take(12),
                )
            }
    }

    private data class Tuple5<A, B, C, D, E>(val a: A, val b: B, val c: C, val d: D, val e: E)
}
