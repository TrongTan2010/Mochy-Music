// HomeFeedCache.kt

package com.mochyy.mochymusic.viewmodels

import android.content.Context
import androidx.core.content.edit
import com.mochyy.mochymusic.db.entities.ArtistEntity
import com.mochyy.mochymusic.db.entities.Song
import com.mochyy.mochymusic.db.entities.SongEntity
import com.mochyy.mochymusic.models.ArtistGroup
import com.mochyy.mochymusic.utils.HomeVideo
import com.mochyy.mochymusic.module.catalog.CatalogItem
import com.mochyy.mochymusic.module.catalog.ExplorePage
import com.mochyy.mochymusic.module.catalog.HomePage
import com.mochyy.mochymusic.module.catalog.SongItem
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class CachedServiceArtistGroup(
    val artistName: String,
    val artistId: String? = null,
    val artistThumbnailUrl: String? = null,
    val items: List<CatalogItem> = emptyList(),
)

@Serializable
data class CachedServiceHomeFeed(
    val identity: String,
    val savedAtMs: Long,
    val serviceId: String,
    val serviceName: String,
    val discoverRecommendations: List<CatalogItem> = emptyList(),
    val categories: List<HomeCategory> = emptyList(),
    val homePage: HomePage,
    val allTimeHits: List<SongItem> = emptyList(),
    val artistGroups: List<CachedServiceArtistGroup> = emptyList(),
) {
    fun toServiceHomeFeed(): ServiceHomeFeed {
        val daily = discoverRecommendations.mapIndexed { idx, rec ->
            val seedSong = Song(
                song = SongEntity(
                    id = "svc:$serviceId:cached:$idx:${rec.id}",
                    title = rec.title,
                    duration = (rec as? SongItem)?.duration ?: -1,
                    thumbnailUrl = rec.thumbnail,
                ),
                unorderedArtists = (rec as? SongItem)?.artists?.mapIndexed { aIdx, ar ->
                    ArtistEntity(id = ar.id ?: "svc:$serviceId:ar:$idx:$aIdx", name = ar.name)
                }.orEmpty(),
            )
            DailyDiscoverItem(seed = seedSong, recommendation = rec, relatedEndpoint = null)
        }
        return ServiceHomeFeed(
            serviceId = serviceId,
            serviceName = serviceName,
            dailyDiscover = daily,
            categories = categories,
            homePage = homePage,
            allTimeHits = allTimeHits,
            artistGroups = artistGroups.map {
                ArtistGroup(
                    artistName = it.artistName,
                    artistId = it.artistId,
                    artistThumbnailUrl = it.artistThumbnailUrl,
                    items = it.items,
                )
            },
        )
    }
}

// stores each feed payload in its own cache file instead of SharedPreferences so megabytes of json aren't pinned in heap forever
class HomeFeedCache(context: Context) {
    private val appContext = context.applicationContext
    private val dir = File(appContext.cacheDir, "home_feed").apply { mkdirs() }
    private val json = Json { ignoreUnknownKeys = true }

    fun loadHomePage(): HomePage? = load(KEY_HOME_PAGE)
    fun saveHomePage(value: HomePage) = save(KEY_HOME_PAGE, value)

    fun loadCommunityPlaylists(): List<CommunityPlaylistItem>? = load(KEY_COMMUNITY_PLAYLISTS)
    fun saveCommunityPlaylists(value: List<CommunityPlaylistItem>) = save(KEY_COMMUNITY_PLAYLISTS, value)

    fun loadAllTimeHits(): List<CatalogItem>? = load(KEY_ALL_TIME_HITS)
    fun saveAllTimeHits(value: List<CatalogItem>) = save(KEY_ALL_TIME_HITS, value)

    fun loadExplorePage(): ExplorePage? = load(KEY_EXPLORE_PAGE)
    fun saveExplorePage(value: ExplorePage) = save(KEY_EXPLORE_PAGE, value)

    fun loadLiveShows(): List<HomeVideo>? = load(KEY_LIVE_SHOWS)
    fun saveLiveShows(value: List<HomeVideo>) = save(KEY_LIVE_SHOWS, value)

    fun loadMusicVideos(): List<HomeVideo>? = load(KEY_MUSIC_VIDEOS)
    fun saveMusicVideos(value: List<HomeVideo>) = save(KEY_MUSIC_VIDEOS, value)

    fun loadCategories(): List<HomeCategory>? = load(KEY_CATEGORIES)
    fun saveCategories(value: List<HomeCategory>) = save(KEY_CATEGORIES, value)

    fun loadServiceFeed(serviceId: String): CachedServiceHomeFeed? =
        load("${KEY_SERVICE_FEED_PREFIX}${serviceId.lowercase()}")

    fun saveServiceFeed(serviceId: String, identity: String, feed: ServiceHomeFeed) {
        val payload = CachedServiceHomeFeed(
            identity = identity,
            savedAtMs = System.currentTimeMillis(),
            serviceId = feed.serviceId,
            serviceName = feed.serviceName,
            discoverRecommendations = feed.dailyDiscover.map { it.recommendation }.take(16),
            categories = feed.categories,
            homePage = feed.homePage,
            allTimeHits = feed.allTimeHits,
            artistGroups = feed.artistGroups.map {
                CachedServiceArtistGroup(
                    artistName = it.artistName,
                    artistId = it.artistId,
                    artistThumbnailUrl = it.artistThumbnailUrl,
                    items = it.items,
                )
            },
        )
        save("${KEY_SERVICE_FEED_PREFIX}${serviceId.lowercase()}", payload)
    }

    private inline fun <reified T> load(key: String): T? {
        val file = File(dir, "$key.json")
        val raw = runCatching { if (file.isFile) file.readText() else null }.getOrNull()
            ?: migrateLegacy(key, file)
            ?: return null
        return try {
            json.decodeFromString<T>(raw)
        } catch (_: Exception) {
            null
        }
    }

    private inline fun <reified T> save(key: String, value: T) {
        try {
            val encoded = json.encodeToString(value)
            val tmp = File(dir, "$key.json.tmp")
            val target = File(dir, "$key.json")
            tmp.writeText(encoded)
            if (!tmp.renameTo(target)) {
                target.writeText(encoded)
                tmp.delete()
            }
        } catch (_: Exception) {
        }
    }

    // one-time migration from the old SharedPreferences store so upgrading users keep warm feeds while emptying the heap-pinned xml
    private fun migrateLegacy(key: String, target: File): String? {
        val legacyFile = File(appContext.filesDir.parentFile, "shared_prefs/home_feed_cache.xml")
        if (!legacyFile.exists()) return null
        val prefs = appContext.getSharedPreferences("home_feed_cache", Context.MODE_PRIVATE)
        val raw = prefs.getString(key, null) ?: return null
        runCatching {
            target.writeText(raw)
            prefs.edit { remove(key) }
            if (prefs.all.isEmpty() && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
                appContext.deleteSharedPreferences("home_feed_cache")
            }
        }
        return raw
    }

    private companion object {
        const val KEY_HOME_PAGE = "home_page"
        const val KEY_COMMUNITY_PLAYLISTS = "community_playlists"
        const val KEY_ALL_TIME_HITS = "all_time_hits"
        const val KEY_EXPLORE_PAGE = "explore_page"
        const val KEY_LIVE_SHOWS = "live_shows"
        const val KEY_MUSIC_VIDEOS = "music_videos"
        const val KEY_CATEGORIES = "categories"
        const val KEY_SERVICE_FEED_PREFIX = "service_feed_"
    }
}
