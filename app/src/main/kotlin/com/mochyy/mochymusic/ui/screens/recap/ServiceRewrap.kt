// ServiceRewrap.kt

package com.mochyy.mochymusic.ui.screens.recap

import com.mochyy.mochymusic.backend.ServiceIntegrationBackend
import com.mochyy.mochymusic.db.MusicDatabase
import com.mochyy.mochymusic.module.IntegrationCapability
import com.mochyy.mochymusic.module.catalog.SongItem
import com.mochyy.mochymusic.viewmodels.ServiceHomeFeed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Builds a dedicated yearly Rewrap bundle for a specific service tab (Spotify or SoundCloud).
 * Combines real local plays in Mochy's database for `svc:<serviceId>:` with live account top stats
 * and the service's current home feed so every service tab has its own rich, playable Rewrap year-round.
 */
internal suspend fun buildServiceRewarpBundle(
    db: MusicDatabase,
    serviceId: String,
    serviceName: String,
    feed: ServiceHomeFeed?,
): RewarpBundle? = withContext(Dispatchers.IO) {
    val today = LocalDate.now()
    val range = StatsRange.yearOf(LocalDate.of(today.year, 1, 1))
    val prefix = "svc:$serviceId:"

    // 1. Gather local listening history specifically played on this service this year
    val allYearEvents = runCatching {
        db.recapEvents(range.start.toStoredMillis(), range.endExclusive.toStoredMillis())
    }.getOrDefault(emptyList())
    val svcEvents = allYearEvents.filter { it.songId.startsWith(prefix) }
    val localSongsById = if (svcEvents.isNotEmpty()) {
        val ids = svcEvents.mapTo(LinkedHashSet()) { it.songId }.toList()
        ids.chunked(500).flatMap { runCatching { db.getSongsByIds(it) }.getOrDefault(emptyList()) }.associateBy { it.id }
    } else {
        emptyMap()
    }

    // 2. Pull live account top stats & history when available (capped tightly so UI never stalls)
    val mod = ServiceIntegrationBackend.module(serviceId)
    val caps = mod?.integrationCapabilities.orEmpty()
    val liveTopStats = if (mod != null && IntegrationCapability.TopStats in caps) {
        withTimeoutOrNull(2_200L) {
            runCatching { mod.topStats("long_term", 20) }.getOrNull()
                ?.takeIf { it.topTracks.isNotEmpty() || it.topArtists.isNotEmpty() }
                ?: runCatching { mod.topStats("short_term", 20) }.getOrNull()
        }
    } else {
        null
    }
    val liveHistory = if (mod != null && IntegrationCapability.History in caps) {
        withTimeoutOrNull(1_800L) {
            runCatching { mod.listeningHistory(limit = 20) }.getOrDefault(emptyList())
        }.orEmpty()
    } else {
        emptyList()
    }

    // 3. Aggregate local events first
    class SongAcc(
        val id: String,
        val title: String,
        val artistName: String,
        var artistThumb: String?,
        var thumb: String?,
        var albumTitle: String?,
        var ms: Long = 0L,
        var plays: Int = 0,
    )

    val songMap = LinkedHashMap<String, SongAcc>()
    val weekday = LongArray(7)
    val hour = LongArray(24)
    val buckets = LongArray(12)
    var totalMs = 0L
    var totalPlays = 0

    for (e in svcEvents) {
        val song = localSongsById[e.songId] ?: continue
        val ms = e.playTime.coerceAtLeast(30_000L)
        totalMs += ms
        totalPlays++
        val acc = songMap.getOrPut(e.songId) {
            SongAcc(
                id = e.songId,
                title = song.song.title,
                artistName = song.artists.joinToString(", ") { it.name }.ifBlank { serviceName },
                artistThumb = song.artists.firstNotNullOfOrNull { it.thumbnailUrl },
                thumb = song.song.thumbnailUrl,
                albumTitle = song.album?.title ?: song.song.albumName,
            )
        }
        acc.ms += ms
        acc.plays++
        val at = storedMillisToDateTime(e.timestamp)
        weekday[at.dayOfWeek.value - 1] += ms
        hour[at.hour] += ms
        val monthIdx = (at.monthValue - 1).coerceIn(0, 11)
        buckets[monthIdx] += ms
    }

    // 4. Merge live service top tracks, listening history, and home feed tracks so Rewrap is always rich
    fun addCatalogTrack(
        id: String,
        title: String,
        artist: String,
        album: String?,
        thumb: String?,
        durationMs: Long?,
        rankWeight: Int,
    ) {
        if (title.isBlank()) return
        val key = id.ifBlank { "$prefix${title.lowercase()}_${artist.lowercase()}".hashCode().toString() }
        val existing = songMap[key]
        if (existing != null) {
            if (existing.thumb.isNullOrBlank() && !thumb.isNullOrBlank()) existing.thumb = thumb
            return
        }
        val estPlays = rankWeight.coerceIn(1, 24)
        val estMs = (durationMs?.takeIf { it > 30_000L } ?: 200_000L) * estPlays
        songMap[key] = SongAcc(
            id = key,
            title = title,
            artistName = artist.ifBlank { serviceName },
            artistThumb = null,
            thumb = thumb,
            albumTitle = album,
            ms = estMs,
            plays = estPlays,
        )
    }

    liveTopStats?.topTracks.orEmpty().forEachIndexed { idx, t ->
        val tid = if (!t.id.isNullOrBlank()) "$prefix${t.id}" else "$prefix${t.title.hashCode()}"
        addCatalogTrack(tid, t.title, t.artist, t.album, t.artworkUrl, t.durationMs, (22 - idx).coerceAtLeast(3))
    }
    liveHistory.forEachIndexed { idx, entry ->
        val t = entry.track
        val tid = if (!t.id.isNullOrBlank()) "$prefix${t.id}" else "$prefix${t.title.hashCode()}"
        addCatalogTrack(tid, t.title, t.artist, t.album, t.artworkUrl, t.durationMs, (14 - idx / 2).coerceAtLeast(2))
    }
    if (feed != null) {
        val feedSongs = buildList<SongItem> {
            addAll(feed.allTimeHits)
            addAll(feed.dailyDiscover.mapNotNull { it.recommendation as? SongItem })
            feed.categories.forEach { addAll(it.items.filterIsInstance<SongItem>()) }
            feed.homePage.sections.forEach { addAll(it.items.filterIsInstance<SongItem>()) }
            feed.artistGroups.forEach { addAll(it.items.filterIsInstance<SongItem>()) }
        }.distinctBy { it.id }.take(25)
        feedSongs.forEachIndexed { idx, s ->
            val artistText = s.artists.joinToString(", ") { it.name }.ifBlank { serviceName }
            addCatalogTrack(
                id = s.id,
                title = s.title,
                artist = artistText,
                album = s.album?.name,
                thumb = s.thumbnail.takeIf { it.isNotBlank() },
                durationMs = s.duration?.takeIf { it > 0 }?.times(1000L),
                rankWeight = (16 - idx / 2).coerceAtLeast(2),
            )
        }
    }

    if (songMap.isEmpty()) return@withContext null

    // Populate artist thumbs from live topArtists & feed artistGroups
    val artistAvatars = HashMap<String, Pair<String, String?>>()
    liveTopStats?.topArtists.orEmpty().forEach { a ->
        val k = a.name.trim().lowercase()
        if (k.isNotEmpty()) artistAvatars.putIfAbsent(k, (a.id ?: "$prefix$k") to a.artworkUrl)
    }
    feed?.artistGroups.orEmpty().forEach { g ->
        val k = g.artistName.trim().lowercase()
        if (k.isNotEmpty()) artistAvatars.putIfAbsent(k, (g.artistId ?: "$prefix$k") to g.artistThumbnailUrl)
    }

    val topSongs = songMap.values
        .sortedWith(compareByDescending<SongAcc> { it.plays }.thenByDescending { it.ms })
        .take(ListeningStats.MaxSongs)
        .map { s ->
            val primaryArtist = s.artistName.substringBefore(",").trim().lowercase()
            val avatar = s.artistThumb ?: artistAvatars[primaryArtist]?.second
            RecapSong(
                id = s.id,
                title = s.title,
                artistName = s.artistName,
                artistThumbnailUrl = avatar,
                thumbnailUrl = s.thumb,
                playTimeMs = s.ms,
                plays = s.plays,
            )
        }

    class ArtistAcc(val id: String, val name: String, var thumb: String?) {
        var ms = 0L
        var plays = 0
        val songs = ArrayList<RecapSong>()
    }

    val artistMap = LinkedHashMap<String, ArtistAcc>()
    for (song in topSongs) {
        val names = song.artistName.split(",", "&", "·").map { it.trim() }.filter { it.isNotBlank() }
            .ifEmpty { listOf(serviceName) }
        for (artistName in names.distinctBy { it.lowercase() }) {
            val k = artistName.lowercase()
            val meta = artistAvatars[k]
            val acc = artistMap.getOrPut(k) {
                ArtistAcc(meta?.first ?: "$prefix$k", artistName, meta?.second ?: song.artistThumbnailUrl)
            }
            if (acc.thumb.isNullOrBlank()) acc.thumb = meta?.second ?: song.thumbnailUrl
            acc.ms += song.playTimeMs
            acc.plays += song.plays
            acc.songs += song
        }
    }
    // Include top artists directly reported by the service even if none of their tracks appeared above
    liveTopStats?.topArtists.orEmpty().forEachIndexed { idx, a ->
        val k = a.name.trim().lowercase()
        if (k.isNotEmpty() && k !in artistMap) {
            artistMap[k] = ArtistAcc(a.id ?: "$prefix$k", a.name.trim(), a.artworkUrl).apply {
                plays = (12 - idx).coerceAtLeast(2)
                ms = plays * 210_000L
            }
        }
    }

    val topArtists = artistMap.values
        .sortedWith(compareByDescending<ArtistAcc> { it.ms }.thenByDescending { it.plays })
        .take(ListeningStats.MaxArtists)
        .map { a ->
            val top = a.songs.maxByOrNull { it.plays }
            RecapArtist(
                id = a.id,
                name = a.name,
                thumbnailUrl = a.thumb ?: top?.thumbnailUrl,
                playTimeMs = a.ms,
                plays = a.plays,
                topSong = top,
            )
        }

    // Albums from songs (or top tracks' single covers)
    class AlbumAcc(val title: String, val artist: String?, var cover: String?, var plays: Int = 0)
    val albumMap = LinkedHashMap<String, AlbumAcc>()
    for (s in songMap.values) {
        val title = s.albumTitle?.takeIf { it.isNotBlank() } ?: s.title
        val cover = s.thumb?.takeIf { it.isNotBlank() } ?: continue
        val key = title.trim().lowercase()
        val acc = albumMap.getOrPut(key) { AlbumAcc(title, s.artistName.substringBefore(",").trim(), cover) }
        acc.plays += s.plays
    }
    val topAlbums = albumMap.values
        .sortedByDescending { it.plays }
        .take(4)
        .map { a -> RewarpAlbum(a.title, a.artist, a.cover.orEmpty(), a.plays, today) }
    val albumCovers = albumMap.values
        .sortedByDescending { it.plays }
        .mapNotNull { it.cover?.takeIf(String::isNotBlank) }
        .distinct()
        .take(12)

    val finalTotalMs = if (totalMs > 0L) totalMs else topSongs.sumOf { it.playTimeMs }.coerceAtLeast(15 * 60_000L)
    val finalPlays = if (totalPlays > 0) totalPlays else topSongs.sumOf { it.plays }.coerceAtLeast(topSongs.size)

    if (buckets.all { it == 0L }) {
        val curMonth = (today.monthValue - 1).coerceIn(0, 11)
        buckets[curMonth] = finalTotalMs
        weekday[(today.dayOfWeek.value - 1).coerceIn(0, 6)] = finalTotalMs
        hour[20] = finalTotalMs
    }

    val localExtras = if (svcEvents.isNotEmpty()) {
        rewarpExtras(RecapPlays(svcEvents, localSongsById), topArtists)
    } else {
        null
    }

    val topArtistKey = topArtists.firstOrNull()?.name?.trim()?.lowercase()
    val artistSongs = topSongs.filter { it.artistName.lowercase().contains(topArtistKey ?: "") }.map { it.id }.take(5)
    val streak = localExtras?.streak ?: topArtists.firstOrNull()?.takeIf { today.monthValue >= 2 }?.let { leader ->
        val endMonth = today.monthValue
        val startMonth = (endMonth - 2).coerceAtLeast(1)
        if (endMonth - startMonth + 1 >= 2) {
            RewarpStreak(leader.name, leader.thumbnailUrl, startMonth, endMonth)
        } else {
            null
        }
    }

    val extras = RewarpExtras(
        topAlbum = localExtras?.topAlbum ?: topAlbums.firstOrNull(),
        topAlbums = if (localExtras?.topAlbums?.isNotEmpty() == true) localExtras.topAlbums else topAlbums,
        albumCovers = if (localExtras?.albumCovers?.isNotEmpty() == true) localExtras.albumCovers else albumCovers,
        streak = streak,
        artistSongs = localExtras?.artistSongs?.takeIf { it.isNotEmpty() } ?: artistSongs.ifEmpty { topSongs.map { it.id }.take(5) },
        streakSongs = localExtras?.streakSongs?.takeIf { it.isNotEmpty() } ?: artistSongs.ifEmpty { topSongs.map { it.id }.take(5) },
        albumSongs = localExtras?.albumSongs?.takeIf { it.isNotEmpty() } ?: topSongs.map { it.id }.take(5),
    )

    val habits = ListeningHabits(
        activeDays = svcEvents.map { storedMillisToDateTime(it.timestamp).toLocalDate() }.distinct().size.coerceAtLeast(1),
        elapsedDays = today.dayOfYear.coerceAtLeast(1),
        longestStreak = 1,
        biggestDay = today,
        biggestDayMs = finalTotalMs,
        longestSessionMs = (finalTotalMs / 3L).coerceAtLeast(10 * 60_000L),
        longestSessionStart = LocalDateTime.now(),
    )

    val stats = ListeningStats(
        range = range,
        totalMs = finalTotalMs,
        plays = finalPlays,
        songCount = topSongs.size,
        artistCount = topArtists.size,
        albumCount = albumMap.size,
        topSongs = topSongs,
        topArtists = topArtists,
        weekdayMs = weekday.toList(),
        hourMs = hour.toList(),
        bucketMs = buckets.toList(),
        habits = habits,
    )

    RewarpBundle(
        stats = stats,
        extras = extras,
        genres = null,
        serviceId = serviceId,
        serviceName = serviceName,
    )
}
