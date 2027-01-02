// HomeScreen.kt

package com.mochyy.mochymusic.ui.screens

import com.mochyy.mochymusic.ui.component.BarGlass
import com.mochyy.mochymusic.ui.component.lookCover
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.theme.ExactCornerShape
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.ui.theme.squarable
import com.mochyy.mochymusic.ui.utils.stableSystemBars
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import com.mochyy.mochymusic.ui.component.GlassState
import com.mochyy.mochymusic.ui.component.glassRoot
import com.mochyy.mochymusic.ui.component.GlassPillBackground
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.LazyGridPrefetchStrategy
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListPrefetchStrategy
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberOverscrollEffect
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.em
import com.mochyy.mochymusic.ui.component.BlurEffectCache
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.graphics.TransformOrigin

import androidx.compose.ui.text.font.FontWeight

import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import androidx.compose.animation.core.tween
import com.mochyy.mochymusic.module.catalog.AlbumItem
import com.mochyy.mochymusic.module.catalog.ArtistItem
import com.mochyy.mochymusic.module.catalog.PlaylistItem
import com.mochyy.mochymusic.module.catalog.SongItem
import com.mochyy.mochymusic.module.catalog.WatchEndpoint
import com.mochyy.mochymusic.module.catalog.CatalogItem
import com.mochyy.mochymusic.constants.HomeStyle
import com.mochyy.mochymusic.constants.HomeStyleKey
import com.mochyy.mochymusic.constants.HomeHiddenSectionsKey
import com.mochyy.mochymusic.constants.HomeSectionOrderKey
import com.mochyy.mochymusic.constants.HomeSourceAccentKey
import com.mochyy.mochymusic.constants.ProfilePicUriKey
import com.mochyy.mochymusic.constants.ShowHomeRewrapBannerKey
import com.mochyy.mochymusic.constants.ShowHomeSourceSwitcherKey
import com.mochyy.mochymusic.ui.screens.profiles.rememberProfilePopupAnchor
import com.mochyy.mochymusic.constants.ThumbnailCornerRadius
import com.mochyy.mochymusic.db.entities.Album
import com.mochyy.mochymusic.db.entities.Artist
import com.mochyy.mochymusic.db.entities.LocalItem
import com.mochyy.mochymusic.db.entities.Playlist
import com.mochyy.mochymusic.db.entities.Song
import com.mochyy.mochymusic.extensions.toMediaItem
import com.mochyy.mochymusic.LocalPlayerAwareWindowInsets
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.models.ArtistGroup
import com.mochyy.mochymusic.models.toMediaMetadata
import com.mochyy.mochymusic.playback.queues.ListQueue
import com.mochyy.mochymusic.playback.queues.YouTubeQueue
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.ui.component.ArtistListCard
import com.mochyy.mochymusic.ui.component.BonesHost
import com.mochyy.mochymusic.ui.component.coverTintBackground
import com.mochyy.mochymusic.ui.component.HeroCarousel
import com.mochyy.mochymusic.ui.holiday.HolidayLogoBackCharm
import com.mochyy.mochymusic.ui.holiday.HolidayLogoFrontCharm
import com.mochyy.mochymusic.ui.component.ListeningPickItem
import com.mochyy.mochymusic.ui.component.RewrapPillBanner
import com.mochyy.mochymusic.ui.component.rememberServiceRewrapHero
import com.mochyy.mochymusic.ui.screens.recap.showRewarpStory
import com.mochyy.mochymusic.ui.screens.recap.showRewrapCard
import com.mochyy.mochymusic.ui.screens.recap.showServiceRewarpStory
import com.mochyy.mochymusic.ui.component.SpeedDialSheet
import com.mochyy.mochymusic.ui.screens.library.openLibraryItem
import com.mochyy.mochymusic.ui.component.HomeCardCornerRadius
import com.mochyy.mochymusic.ui.component.HomeCardSpacing
import com.mochyy.mochymusic.ui.component.HomeContentInset
import com.mochyy.mochymusic.ui.component.HomeCardHighlight
import com.mochyy.mochymusic.ui.component.HomeCompactTopBones
import com.mochyy.mochymusic.ui.component.HomeCoverCard
import com.mochyy.mochymusic.ui.component.HomeHopInCard
import com.mochyy.mochymusic.ui.component.HomeTopGlow
import com.mochyy.mochymusic.ui.component.homeRowHeight
import com.mochyy.mochymusic.ui.component.HomeSectionBones
import com.mochyy.mochymusic.ui.component.HeroCarouselBones
import com.mochyy.mochymusic.ui.launch.launchMarkTarget
import com.mochyy.mochymusic.ui.launch.launchRise
import com.mochyy.mochymusic.ui.launch.rememberLaunchHold
import com.mochyy.mochymusic.ui.launch.ReportLaunchHomeComposed
import com.mochyy.mochymusic.ui.component.HomeSectionTitle
import com.mochyy.mochymusic.ui.component.HomeTrackRow
import com.mochyy.mochymusic.ui.component.HomeVideoCard
import com.mochyy.mochymusic.utils.FeedVideoKind
import com.mochyy.mochymusic.utils.HomeVideo
import com.mochyy.mochymusic.utils.rememberEnumPreference
import com.mochyy.mochymusic.viewmodels.HomeCategory
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.flow.drop
import com.mochyy.mochymusic.ui.component.LikedSongsThumbnail
import com.mochyy.mochymusic.ui.component.LocalBottomSheetPageState
import com.mochyy.mochymusic.ui.component.LocalMenuState
import com.mochyy.mochymusic.ui.component.PlaylistThumbnail
import com.mochyy.mochymusic.ui.component.RevealSeenState
import com.mochyy.mochymusic.ui.component.containerTransformSource
import com.mochyy.mochymusic.ui.component.rememberRevealSeenState
import com.mochyy.mochymusic.ui.component.revealOnAppear
import com.mochyy.mochymusic.ui.menu.AlbumMenu
import com.mochyy.mochymusic.ui.menu.ArtistMenu
import com.mochyy.mochymusic.ui.menu.SongMenu
import com.mochyy.mochymusic.ui.menu.YouTubeAlbumMenu
import com.mochyy.mochymusic.ui.menu.YouTubeArtistMenu
import com.mochyy.mochymusic.ui.menu.PlaylistMenu
import com.mochyy.mochymusic.ui.menu.YouTubePlaylistMenu
import com.mochyy.mochymusic.ui.menu.YouTubeSongMenu
import com.mochyy.mochymusic.ui.utils.SnapLayoutInfoProvider
import com.mochyy.mochymusic.ui.utils.pulledDown
import com.mochyy.mochymusic.ui.utils.resize
import com.mochyy.mochymusic.utils.joinByBullet
import com.mochyy.mochymusic.utils.rememberPreference
import com.mochyy.mochymusic.viewmodels.CommunityPlaylistItem
import com.mochyy.mochymusic.viewmodels.HomeViewModel
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.mochyy.mochymusic.ui.component.navigateToTab

sealed class HomeSection(val id: String) {
    data object RecentlyPlayed : HomeSection("recently_played")
    data object MostPlayed : HomeSection("most_played")
    data object History : HomeSection("history")
    data object DontForgetTheseSongs : HomeSection("dont_forget_these_songs")
    data object AccountPlaylists : HomeSection("account_playlists")
    data object Pinned : HomeSection("pinned")
    data object FromTheCommunity : HomeSection("from_the_community")
    data object ArtistList : HomeSection("artist_list")
    data object AllTimeHits : HomeSection("all_time_hits")
    data object LiveShows : HomeSection("live_shows")
    data object MusicVideos : HomeSection("music_videos")
    data object RecommendedForYou : HomeSection("recommended_for_you")
    data class Category(val categoryId: String) : HomeSection("category_$categoryId")

    data class HomePageSection(val index: Int, val title: String) : HomeSection("home_page_section_${index}_$title")
}

/** a Home row that fades and slides up the first time it scrolls into view */
private fun LazyListScope.homeItem(
    key: String,
    revealSeen: RevealSeenState,
    contentType: String,
    content: @Composable () -> Unit,
) {
    item(key = key, contentType = contentType) {
        Box(modifier = Modifier.revealOnAppear(key, revealSeen, cascade = true)) {
            content()
        }
    }
}

// a row scrolling into view prefetches 2 cards by default, but 3 to 4 are showing, so the rest composed in the frame that revealed them
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun rememberCardRowState(): LazyListState =
    rememberLazyListState(prefetchStrategy = remember { LazyListPrefetchStrategy(nestedPrefetchItemCount = 4) })

// same for the song grids, which show about two columns of three rows
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun rememberTrackGridState(): LazyGridState =
    rememberLazyGridState(prefetchStrategy = remember { LazyGridPrefetchStrategy(nestedPrefetchItemCount = 6) })

/** a horizontally scrolling row of cards, lined up with the section title. cards cascade in once. */
@Composable
private fun <T> HomeCardRow(
    rowKey: String,
    items: List<T>,
    revealSeen: RevealSeenState,
    key: (T) -> Any,
    content: @Composable (T) -> Unit,
) {
    LazyRow(
        state = rememberCardRowState(),
        contentPadding = PaddingValues(horizontal = HomeContentInset),
        horizontalArrangement = Arrangement.spacedBy(HomeCardSpacing),
    ) {
        itemsIndexed(
            items = items,
            key = { _, item -> key(item) },
            contentType = { _, _ -> rowKey },
        ) { index, item ->
            Box(
                modifier = Modifier.revealOnAppear(
                    key = "$rowKey/${key(item)}",
                    seenState = revealSeen,
                    delayMillis = min(index, 4) * 60,
                )
            ) {
                content(item)
            }
        }
    }
}

/** the paged "list" and "Rank" sections: columns of three song rows */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun <T> HomeTrackGrid(
    items: List<T>,
    state: LazyGridState,
    rowSpacing: Dp,
    columnWidth: Dp,
    key: (Int, T) -> Any,
    content: @Composable (index: Int, item: T) -> Unit,
) {
    val rows = min(3, items.size)
    val snapLayoutInfoProvider = remember(state) {
        SnapLayoutInfoProvider(lazyGridState = state, positionInLayout = { _, _ -> 0f })
    }
    LazyHorizontalGrid(
        state = state,
        rows = GridCells.Fixed(rows),
        flingBehavior = rememberSnapFlingBehavior(snapLayoutInfoProvider),
        contentPadding = PaddingValues(horizontal = HomeContentInset),
        horizontalArrangement = Arrangement.spacedBy(39.dp),
        verticalArrangement = Arrangement.spacedBy(rowSpacing),
        modifier = Modifier
            .fillMaxWidth()
            .height(homeRowHeight() * rows + rowSpacing * (rows - 1)),
    ) {
        itemsIndexed(
            items = items,
            key = key,
            contentType = { _, _ -> "home_track_grid" },
        ) { index, item ->
            Box(modifier = Modifier.width(columnWidth)) {
                content(index, item)
            }
        }
    }
}

/** the listen now and hop in tops: room for the top bar, then the section over a glow of its own covers' colours */
@Composable
private fun HomeCompactTop(
    glowCoverUrls: List<String>,
    glowVisibility: () -> Float,
    content: @Composable ColumnScope.() -> Unit,
) {
    val topInset = WindowInsets.stableSystemBars.asPaddingValues().calculateTopPadding()
    Box {
        // outside the launch rise, so the glow never slides down off the top edge while the intro plays
        HomeTopGlow(
            coverUrls = glowCoverUrls,
            depth = topInset + 150.dp,
            visibility = glowVisibility,
            modifier = Modifier.matchParentSize(),
        )
        Column(modifier = Modifier.launchRise(order = 1)) {
            Spacer(Modifier.height(topInset + 78.dp))
            content()
            Spacer(Modifier.height(34.dp))
        }
    }
}

private val HomeCardShape by squarable { ExactCornerShape(HomeCardCornerRadius) }
private val CommunityThumbShape by squarable { RoundedCornerShape(12.dp) }
private val CommunityCardScrim = Brush.verticalGradient(
    colors = listOf(
        Color.Transparent,
        Color.Transparent,
        Color.Black.copy(alpha = 0.7f),
        Color.Black.copy(alpha = 0.9f),
    )
)

@Composable
fun CommunityPlaylistCard(
    item: CommunityPlaylistItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tintCovers = remember(item.songs) { item.songs.take(3).mapNotNull { it.thumbnail } }

    Card(
        modifier = modifier
            .width(276.dp)
            .height(344.dp)
            .containerTransformSource("playlist-${item.playlist.id}", coverUrl = item.playlist.thumbnail)
            .clip(HomeCardShape),
        shape = HomeCardShape,
        onClick = onClick
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .coverTintBackground(tintCovers, seed = item.playlist.id)
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            rotationZ = 35f
                            scaleX = 1.3f
                            scaleY = 1.3f
                            translationX = 40.dp.toPx()
                            translationY = -30.dp.toPx()
                        }
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxSize()
                            .wrapContentSize(Alignment.Center)
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item.songs.take(3).forEach { song ->
                                AsyncImage(
                                    model = song.thumbnail.resize(256, 256),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.lookCover()
                                        .size(84.dp)
                                        .clip(CommunityThumbShape)
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item.songs.drop(3).take(2).forEach { song ->
                                AsyncImage(
                                    model = song.thumbnail.resize(256, 256),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.lookCover()
                                        .size(84.dp)
                                        .clip(CommunityThumbShape)
                                )
                            }
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(brush = CommunityCardScrim)
            )

            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 24.dp, bottom = 28.dp, end = 16.dp, top = 16.dp)
            ) {
                Text(
                    text = item.playlist.title,
                    style = MaterialTheme.typography.titleLarge,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
                Text(
                    text = item.playlist.songCountText ?: "",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.75f),
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
            }
        }
    }
}

private val AllTimeHitsGradient = Brush.verticalGradient(
    colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f)),
)

@Composable
fun AllTimeHitsCard(
    item: CatalogItem,
    modifier: Modifier = Modifier,
) {
    val artistName = remember(item) {
        when (item) {
            is SongItem -> item.artists.joinToString(", ") { it.name }
            is AlbumItem -> item.artists?.joinToString(", ") { it.name } ?: ""
            is ArtistItem -> item.title
            is PlaylistItem -> item.author?.name ?: ""
        }
    }

    Box(
        modifier = modifier
            .height(160.dp)
            .clip(ExactCornerShape(HomeCardCornerRadius))
    ) {
        val context = LocalContext.current
        val request = remember(context, item.thumbnail) {
            item.thumbnail?.let { url ->
                val resized = url.resize(320, 320)
                ImageRequest.Builder(context).data(resized).memoryCacheKey("$resized@320").size(320).build()
            }
        }
        AsyncImage(
            model = request,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.lookCover().fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(brush = AllTimeHitsGradient)
        )
        Text(
            text = artistName,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = Color.White,
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(12.dp)
        )
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
private val HomeMarkWidth = 31.dp
private val HomeMarkHeight = 34.dp
private val HomeTopBarRise = 16.dp

// home before the player service is up, the top bar, hero and bones in exactly the same places so the swap to the real thing can't be seen
@Composable
private fun HomeShell() {
    val homeStyle by rememberEnumPreference(HomeStyleKey, defaultValue = HomeStyle.MOCHYY)
    val profilePicUri by rememberPreference(ProfilePicUriKey, "")
    val profileImageUrl = profilePicUri
        .takeIf { it.isNotBlank() }
        ?.let { if (it.contains("://")) it else "file://$it" }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (homeStyle == HomeStyle.MOCHYY) {
                HeroCarouselBones(modifier = Modifier.launchRise(order = 1))
            } else {
                Spacer(Modifier.height(WindowInsets.stableSystemBars.asPaddingValues().calculateTopPadding() + 82.dp))
                BonesHost(modifier = Modifier.launchRise(order = 1)) {
                    HomeCompactTopBones(isHopIn = homeStyle == HomeStyle.HOP_IN)
                }
                Spacer(Modifier.height(34.dp))
            }
            BonesHost(modifier = Modifier.launchRise(order = 2)) {
                repeat(2) {
                    HomeSectionBones()
                    Spacer(modifier = Modifier.height(34.dp))
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    top = WindowInsets.stableSystemBars.asPaddingValues().calculateTopPadding() + 14.dp,
                    bottom = 16.dp,
                    start = HomeContentInset,
                    end = 30.dp
                ),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_mochy_mark),
                contentDescription = stringResource(R.string.app_name),
                tint = Color.White,
                modifier = Modifier
                    .launchMarkTarget()
                    .size(HomeMarkWidth, HomeMarkHeight)
            )
            Box(
                modifier = Modifier
                    .launchRise(order = 0, distance = HomeTopBarRise)
                    .height(44.dp),
                contentAlignment = Alignment.Center
            ) {
                if (profileImageUrl != null) {
                    AsyncImage(
                        model = profileImageUrl,
                        placeholder = painterResource(R.drawable.person),
                        error = painterResource(R.drawable.person),
                        contentDescription = stringResource(R.string.profile_label),
                        modifier = Modifier.lookCover()
                            .size(36.dp)
                            .clip(CircleShape),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.person),
                            contentDescription = stringResource(R.string.profile_label),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun HomeScreen(
    navController: NavController,
    snackbarHostState: SnackbarHostState,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val menuState = LocalMenuState.current
    val bottomSheetPageState = LocalBottomSheetPageState.current
    val playerBottomSheetState = com.mochyy.mochymusic.ui.component.LocalPlayerBottomSheetState.current
    // the player service comes up a beat after the first frame; Home's skeleton doesn't wait for it
    val playerConnection = LocalPlayerConnection.current ?: run {
        HomeShell()
        return
    }
    val haptic = LocalHapticFeedback.current

    // read only where they're used inside each card, track row and the hero, never out here, a play or pause used to recompose the whole of home and hitched mid scroll
    val isPlayingState = playerConnection.isEffectivelyPlaying.collectAsState()
    val mediaMetadataState = playerConnection.mediaMetadata.collectAsState()
    // handed to the cards as a lambda so only the active cover's indicator reads it
    val isPlayingNow: () -> Boolean = remember(isPlayingState) { { isPlayingState.value } }

    val forgottenFavorites by viewModel.forgottenFavorites.collectAsStateWithLifecycle()
    val keepListening by viewModel.keepListening.collectAsStateWithLifecycle()
    val accountPlaylists by viewModel.accountPlaylists.collectAsStateWithLifecycle()
    val localPlaylists by viewModel.localPlaylists.collectAsStateWithLifecycle()
    val homeStyle by rememberEnumPreference(HomeStyleKey, defaultValue = HomeStyle.MOCHYY)
    val usesHero = homeStyle == HomeStyle.MOCHYY
    val (showSourceSwitcher) = rememberPreference(ShowHomeSourceSwitcherKey, defaultValue = true)
    val (showRewrapBanner) = rememberPreference(ShowHomeRewrapBannerKey, defaultValue = true)
    val (homeSourceAccent) = rememberPreference(HomeSourceAccentKey, defaultValue = true)
    // route playlist loading through viewmodel instead of querying room directly in composition
    val playlistPicks = if (!usesHero) emptyList() else remember(localPlaylists, viewModel, playerConnection) {
        localPlaylists.orEmpty()
            .filter { it.playlist.isEditable && it.songCount > 0 && it.id != "liked" }
            .shuffled()
            .take(2)
            .map { playlist ->
                com.mochyy.mochymusic.ui.component.PlaylistPickItem(
                    id = playlist.id,
                    name = playlist.playlist.name,
                    thumbnailUrl = playlist.playlist.thumbnailUrl ?: playlist.thumbnails.firstOrNull(),
                ) {
                    viewModel.loadPlaylistSongs(playlist.id) { loaded ->
                        val songs = loaded.sortedBy { it.map.position }.map { it.song.toMediaItem() }
                        if (songs.isEmpty()) return@loadPlaylistSongs
                        playerConnection.playQueue(
                            ListQueue(
                                title = playlist.playlist.name,
                                items = songs,
                                playlistId = playlist.id,
                                disableShuffle = playlist.playlist.mixItEnabled,
                            ),
                        )
                    }
                }
            }
    }
    val context = LocalContext.current
    // a new install's hero, what was just imported or else a song from each artist picked in onboarding, or the artists themselves if their songs couldn't be fetched
    val starterSongs = if (usesHero) viewModel.starterSongs.collectAsStateWithLifecycle().value else null
    // only the fallback for a new library needs the artist list
    val needsArtists = remember(starterSongs, localPlaylists) {
        starterSongs?.isEmpty() == true && localPlaylists.orEmpty().none { it.songCount > 0 && it.id != "liked" }
    }
    val libraryArtists = if (needsArtists) viewModel.libraryArtists.collectAsStateWithLifecycle().value else emptyList()
    val starterItems = if (!usesHero) emptyList() else remember(context, localPlaylists, libraryArtists, starterSongs) {
        val imported = localPlaylists.orEmpty().asSequence()
            .filter { it.songCount > 0 && it.id != "liked" }
            .take(5)
            .map {
                com.mochyy.mochymusic.ui.component.StarterItem(
                    kind = com.mochyy.mochymusic.ui.component.StarterItem.Kind.Playlist,
                    id = it.id,
                    title = it.playlist.name,
                    detail = context.resources.getQuantityString(R.plurals.n_song, it.songCount, it.songCount),
                    thumbnailUrl = it.thumbnails.firstOrNull() ?: it.playlist.thumbnailUrl,
                )
            }.toList()
        val songs = starterSongs
        imported.ifEmpty {
            when {
                // still being asked for; the hero holds its bones meanwhile
                songs == null -> emptyList()
                songs.isNotEmpty() -> songs.map {
                    com.mochyy.mochymusic.ui.component.StarterSongItem(it.song, it.artistName, it.artistThumbnail)
                }
                else -> libraryArtists.map {
                    com.mochyy.mochymusic.ui.component.StarterItem(
                        kind = com.mochyy.mochymusic.ui.component.StarterItem.Kind.Artist,
                        id = it.id,
                        title = it.artist.name,
                        detail = "",
                        thumbnailUrl = it.artist.thumbnailUrl,
                    )
                }
            }
        }
    }
    val homePage by viewModel.homePage.collectAsStateWithLifecycle()
    val userRecommendedSongs by viewModel.userRecommendedSongs.collectAsStateWithLifecycle()
    val promotedHomeSectionIndex by viewModel.promotedHomeSectionIndex.collectAsStateWithLifecycle()
    val dailyDiscover by viewModel.dailyDiscover.collectAsStateWithLifecycle()
    val similarRecommendations by viewModel.similarRecommendations.collectAsStateWithLifecycle()
    val communityPlaylists by viewModel.communityPlaylists.collectAsStateWithLifecycle()
    val recentlyPlayed by viewModel.recentlyPlayed.collectAsStateWithLifecycle()
    val mostPlayedSongsForHome by viewModel.mostPlayedSongsForHome.collectAsStateWithLifecycle()
    val recentHistorySongs by viewModel.recentHistorySongs.collectAsStateWithLifecycle()
    val artistListItems by viewModel.artistListItems.collectAsStateWithLifecycle()
    val allTimeHits by viewModel.allTimeHits.collectAsStateWithLifecycle()
    val liveRow by viewModel.liveRow.collectAsStateWithLifecycle()
    val musicVideoRow by viewModel.musicVideoRow.collectAsStateWithLifecycle()
    val feedVideoKinds by viewModel.feedVideoKinds.collectAsStateWithLifecycle()
    val feedVideoRows by viewModel.feedVideoRows.collectAsStateWithLifecycle()
    val homeCategories by viewModel.homeCategories.collectAsStateWithLifecycle()
    val activeHomeServiceName by viewModel.activeHomeServiceName.collectAsStateWithLifecycle()
    val quickHomeSource by viewModel.quickHomeSource.collectAsStateWithLifecycle()
    val quickSourceFeed by viewModel.quickSourceFeed.collectAsStateWithLifecycle()
    val quickSourceLoading by viewModel.quickSourceLoading.collectAsStateWithLifecycle()
    val quickSourceNeedsSignIn by viewModel.quickSourceNeedsSignIn.collectAsStateWithLifecycle()
    val quickSourceAccountSignedIn by viewModel.quickSourceAccountSignedIn.collectAsStateWithLifecycle()

    val speedDialItems by viewModel.speedDialItems.collectAsStateWithLifecycle()
    val pinnedItems by viewModel.pinnedItems.collectAsStateWithLifecycle()
    // keep last played song as a state holder so starting a new track only updates the hero slot
    val lastPlayedSongState = viewModel.lastPlayedSong.collectAsStateWithLifecycle()

    val isLoading: Boolean by viewModel.isLoading.collectAsStateWithLifecycle()
    val isLoadingMore by viewModel.isLoadingMore.collectAsStateWithLifecycle()
    val catalogAvailable by com.mochyy.mochymusic.backend.CatalogBackend.isAvailable.collectAsState()
    // keeplistening stays null until the first local load lands, and right after a launch home shows its bones through the intro and reveals its content after
    val launchHold = rememberLaunchHold()
    ReportLaunchHomeComposed()
    val isFirstLoad = isLoading || keepListening == null || launchHold
    val revealSeen = rememberRevealSeenState()

    val startListeningGridState = rememberTrackGridState()
    val quickPicksLazyGridState = rememberTrackGridState()
    val historyGridState = rememberTrackGridState()
    val accountPlaylistsRowState = rememberCardRowState()
    val recommendedForYouGridState = rememberTrackGridState()
    val forgottenFavoritesLazyGridState = rememberTrackGridState()

    val accountName by viewModel.accountName.collectAsStateWithLifecycle()
    val accountImageUrl by viewModel.accountImageUrl.collectAsStateWithLifecycle()
    val profilePicUri by rememberPreference(ProfilePicUriKey, "")
    val homeSectionOrder by rememberPreference(HomeSectionOrderKey, "")
    val homeHiddenSections by rememberPreference(HomeHiddenSectionsKey, "")

    val localProfileImageUrl = profilePicUri
        .takeIf { it.isNotBlank() }
        ?.let { if (it.contains("://")) it else "file://$it" }
    val profileImageUrl = localProfileImageUrl ?: accountImageUrl
    val profileImageRequest = remember(context, profileImageUrl) {
        profileImageUrl?.let { imageUrl ->
            ImageRequest.Builder(context)
                .data(imageUrl)
                .size(128, 128)
                .diskCachePolicy(CachePolicy.ENABLED)
                .diskCacheKey(imageUrl)
                .build()
        }
    }


    val scope = rememberCoroutineScope()

    val lazylistState = rememberLazyListState()

    val carouselHeightDp = com.mochyy.mochymusic.ui.component.heroHeight()
    val collapseDistancePx = with(LocalDensity.current) {
        if (homeStyle == HomeStyle.MOCHYY) carouselHeightDp.toPx() else 140.dp.toPx()
    }

    val firstItemScrollOffsetState = remember(collapseDistancePx, showSourceSwitcher) {
        derivedStateOf {
            if (!showSourceSwitcher) {
                if (lazylistState.firstVisibleItemIndex == 0) {
                    lazylistState.firstVisibleItemScrollOffset.toFloat()
                } else {
                    collapseDistancePx
                }
            } else {
                // Track the actual Hero item rather than item 0 (quick_source_switcher) so scrolling past
                // the ~120dp source chips never snaps heroScrollProgress to 1f and blanks out the Hero.
                val visible = lazylistState.layoutInfo.visibleItemsInfo
                val heroInfo = visible.firstOrNull { item ->
                    item.contentType == "hero" || item.contentType == "hero_compact"
                }
                when {
                    heroInfo != null -> (-heroInfo.offset).coerceAtLeast(0).toFloat()
                    lazylistState.firstVisibleItemIndex == 0 -> 0f
                    else -> collapseDistancePx
                }
            }
        }
    }
    val heroScrollProgressState = remember(collapseDistancePx, firstItemScrollOffsetState) {
        derivedStateOf {
            (firstItemScrollOffsetState.value / collapseDistancePx).coerceIn(0f, 1f)
        }
    }

    // key derived providers on scroll progress state so rotation or home style changes never capture stale delegates
    val heroScrollProgressProvider = remember(heroScrollProgressState) { { heroScrollProgressState.value } }
    val topGlowVisibility = remember(heroScrollProgressState) { { 1f - heroScrollProgressState.value } }
    val disableBlurState = rememberPreference(com.mochyy.mochymusic.constants.DisableBlurKey, defaultValue = false)
    val obscuredState = com.mochyy.mochymusic.LocalAppContentObscured.current
    val heroGlassActive = remember(obscuredState, heroScrollProgressState) {
        derivedStateOf {
            heroScrollProgressState.value > 0f &&
                !obscuredState.value &&
                !com.mochyy.mochymusic.ui.theme.LookTheme.noBlur &&
                !disableBlurState.value
        }
    }

    // home's own entry, the one a tap on its tab flags, following the current entry recomposed all of home on every navigation in the heavy first frame of a page opening
    val backStackEntry = androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner.current
        as? androidx.navigation.NavBackStackEntry
    val scrollToTop = remember(backStackEntry) {
        backStackEntry?.savedStateHandle?.getStateFlow("scrollToTop", false)
    }?.collectAsState()

    LaunchedEffect(scrollToTop?.value) {
        if (scrollToTop?.value == true) {
            lazylistState.animateScrollToItem(0)
            backStackEntry?.savedStateHandle?.set("scrollToTop", false)
        }
    }

    LaunchedEffect(Unit) {
        // keyed on the page token as well as the scroll position, a short feed never scrolls so when a fresh token replaced the stale one nothing asked for the next page and home stopped affter a section or two
        snapshotFlow {
            val layoutInfo = lazylistState.layoutInfo
            val lastVisibleIndex = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            homePage?.continuation?.takeIf { lastVisibleIndex >= layoutInfo.totalItemsCount - 3 }
        }
            .distinctUntilChanged()
            .collect { continuation ->
                if (continuation != null) viewModel.loadMoreYouTubeItems(continuation)
            }
    }

    NetworkReload(
        onReload = viewModel::refresh
    )

    // no pull to refresh, home refreshes itself from what you play, the view model follows the player for skips and decides whether a refresh is due when the player is closed or home comes back
    LaunchedEffect(playerConnection) { viewModel.attachPlayer(playerConnection) }
    LaunchedEffect(playerBottomSheetState) {
        val sheet = playerBottomSheetState ?: return@LaunchedEffect
        snapshotFlow { sheet.isExpanded }
            .distinctUntilChanged()
            .drop(1)
            .collect { expanded -> if (!expanded) viewModel.onListeningBreak() }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onListeningBreak() }

    val playSong: (Song) -> Unit = { song ->
        if (song.id == mediaMetadataState.value?.id) {
            playerConnection.togglePlayPause()
        } else {
            playerConnection.playQueue(YouTubeQueue.radio(song.toMediaMetadata()))
        }
    }
    val showSongMenu: (Song) -> Unit = { song ->
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        menuState.show {
            SongMenu(originalSong = song, navController = navController, onDismiss = menuState::dismiss)
        }
    }
    val openLocalPlaylist: (String) -> Unit = { id ->
        if (id == "liked") navController.navigate("auto_playlist/liked") else navController.navigate("local_playlist/$id")
    }

    // every square card on Home that comes from the library
    val localItemCard: @Composable (LocalItem) -> Unit = { localItem ->
        val (onClick, onLongClick) = when (localItem) {
            is Song -> Pair<() -> Unit, () -> Unit>({ playSong(localItem) }, { showSongMenu(localItem) })
            is Album -> Pair<() -> Unit, () -> Unit>(
                { navController.navigate("album/${localItem.id}") },
                {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    menuState.show {
                        AlbumMenu(originalAlbum = localItem, navController = navController, onDismiss = menuState::dismiss)
                    }
                }
            )
            is Artist -> Pair<() -> Unit, () -> Unit>(
                { navController.navigate("artist/${localItem.id}") },
                {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    menuState.show {
                        ArtistMenu(originalArtist = localItem, coroutineScope = scope, onDismiss = menuState::dismiss)
                    }
                }
            )
            is Playlist -> Pair<() -> Unit, () -> Unit>(
                { openLocalPlaylist(localItem.id) },
                {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (localItem.id != "liked") {
                        menuState.show {
                            PlaylistMenu(playlist = localItem, coroutineScope = scope, onDismiss = menuState::dismiss, navController = navController)
                        }
                    }
                }
            )
        }
        val playlist = localItem as? Playlist
        HomeCoverCard(
            title = localItem.title,
            subtitle = when (localItem) {
                is Song -> localItem.artists.joinToString(", ") { it.name }
                is Album -> localItem.artists.joinToString(", ") { it.name }
                is Playlist -> pluralStringResource(R.plurals.n_song, localItem.songCount, localItem.songCount)
                is Artist -> null
            },
            // a library playlist's own thumbnailUrl is always null; its covers live in thumbnails
            thumbnailUrl = playlist?.thumbnails?.firstOrNull() ?: localItem.thumbnailUrl,
            circular = localItem is Artist,
            isActive = when (localItem) {
                is Song -> localItem.id == mediaMetadataState.value?.id
                is Album -> localItem.id == mediaMetadataState.value?.album?.id
                else -> false
            },
            isPlaying = isPlayingNow,
            sharedElementKey = when (localItem) {
                is Album -> "album-${localItem.id}"
                is Playlist -> "playlist-${localItem.id}"
                else -> null
            },
            cover = when {
                playlist == null -> null
                playlist.id == "liked" -> { size ->
                    LikedSongsThumbnail(size = size, shape = ExactCornerShape(HomeCardCornerRadius))
                }
                else -> { size ->
                    PlaylistThumbnail(
                        thumbnails = playlist.thumbnails,
                        size = size,
                        shape = ExactCornerShape(HomeCardCornerRadius),
                        placeHolder = {
                            Icon(
                                painter = painterResource(R.drawable.queue_music),
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.6f),
                                modifier = Modifier.size(size / 3)
                            )
                        },
                    )
                }
            },
            modifier = Modifier.combinedClickable(
                interactionSource = null,
                indication = HomeCardHighlight,
                onClick = onClick,
                onLongClick = onLongClick,
            ),
        )
    }

    // the same card for anything that came from youtube, shown over whatever sheet is up so a speed dial tile's menu goes back to the speed dial
    val showYtItemMenu: (CatalogItem) -> Unit = { item ->
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        menuState.show {
            when (item) {
                is SongItem -> YouTubeSongMenu(
                    song = item,
                    navController = navController,
                    onDismiss = menuState::dismiss
                )
                is AlbumItem -> YouTubeAlbumMenu(
                    albumItem = item,
                    navController = navController,
                    onDismiss = menuState::dismiss
                )
                is ArtistItem -> YouTubeArtistMenu(
                    artist = item,
                    onDismiss = menuState::dismiss
                )
                is PlaylistItem -> YouTubePlaylistMenu(
                    playlist = item,
                    coroutineScope = scope,
                    onDismiss = menuState::dismiss,
                    onImportedPlaylist = { playlistId ->
                        navController.navigate("local_playlist/$playlistId")
                    }
                )
            }
        }
    }

    // the year's story leads the hero from the 1st of december to the 6th of january, and opens from it
    val rewrapCard = if (usesHero) com.mochyy.mochymusic.ui.component.rememberRewrapHero() else null
    val serviceRewrapCard = if (quickHomeSource != HomeViewModel.QuickHomeSource.YOUTUBE && quickSourceFeed != null) {
        rememberServiceRewrapHero(quickHomeSource.id, quickHomeSource.label, quickSourceFeed)
    } else {
        null
    }
    val serviceAllFeedSongs = remember(quickSourceFeed) {
        val feed = quickSourceFeed ?: return@remember emptyList<SongItem>()
        buildList {
            addAll(feed.allTimeHits)
            addAll(feed.dailyDiscover.mapNotNull { it.recommendation as? SongItem })
            feed.homePage.sections.forEach { addAll(it.items.filterIsInstance<SongItem>()) }
            feed.categories.forEach { addAll(it.items.filterIsInstance<SongItem>()) }
            feed.artistGroups.forEach { addAll(it.items.filterIsInstance<SongItem>()) }
        }.distinctBy { it.id }
    }
    val serviceRankedGridSongs = remember(quickSourceFeed, serviceAllFeedSongs) {
        val base = quickSourceFeed?.allTimeHits.orEmpty()
        (if (base.size >= 6) base else serviceAllFeedSongs).take(18)
    }
    val serviceHeroStarters = remember(quickSourceFeed, serviceAllFeedSongs) {
        val svcLabel = quickSourceFeed?.serviceName.orEmpty()
        serviceAllFeedSongs.take(6).map { song ->
            ListeningPickItem(song.toMediaMetadata(), reason = svcLabel)
        }
    }
    val serviceGachaPool = remember(serviceAllFeedSongs) {
        serviceAllFeedSongs.take(30).map { it.toMediaMetadata() }
    }
    val serviceDiscoverItems = remember(quickSourceFeed) {
        quickSourceFeed?.dailyDiscover.orEmpty().map { it.recommendation }.distinctBy { it.id }
    }
    val serviceDiscoverSongs = remember(serviceDiscoverItems) {
        serviceDiscoverItems.filterIsInstance<SongItem>()
    }
    val servicePersonalizedCategories = remember(quickSourceFeed) {
        quickSourceFeed?.categories.orEmpty().filter {
            it.kind == HomeCategory.Kind.BecauseYouLike || it.kind == HomeCategory.Kind.MoreLikeArtist
        }
    }
    val serviceOtherCategories = remember(quickSourceFeed) {
        quickSourceFeed?.categories.orEmpty().filterNot {
            it.kind == HomeCategory.Kind.BecauseYouLike || it.kind == HomeCategory.Kind.MoreLikeArtist
        }
    }
    val serviceValidArtistGroups = remember(quickSourceFeed) {
        quickSourceFeed?.artistGroups.orEmpty().filter { it.items.isNotEmpty() }
    }
    val serviceRankedGridState = rememberTrackGridState()
    val serviceDiscoverGridState = rememberTrackGridState()
    LaunchedEffect(quickHomeSource) {
        lazylistState.scrollToItem(0)
    }

    // the speed dial's covers for the hero card, and the sheet it summons
    val speedDialCovers = if (!usesHero) emptyList() else remember(speedDialItems) {
        speedDialItems.mapNotNull { it.thumbnail?.takeIf(String::isNotEmpty) }.distinct().take(16)
    }
    val guestName = stringResource(R.string.ui_account_guest)
    val speedDialOwner = accountName.takeUnless { it.isBlank() || it == guestName }
    val openSpeedDial: () -> Unit = {
        menuState.show(fullBleed = true) {
            SpeedDialSheet(
                items = viewModel.speedDialItems,
                pinnedItems = viewModel.pinnedItems,
                ownerName = speedDialOwner,
                avatarUrl = profileImageUrl,
                onOpen = { item ->
                    menuState.dismissAll()
                    openLibraryItem(item, navController, playerConnection)
                },
                onMenu = showYtItemMenu,
                onDismiss = menuState::dismissAll,
            )
        }
    }

    val ytItemCard: @Composable (CatalogItem) -> Unit = { item ->
        val localPlaylistAuthor = stringResource(R.string.ui_local_playlist)
        val activeMeta = mediaMetadataState.value
        HomeCoverCard(
            title = item.title,
            subtitle = when (item) {
                is SongItem -> item.artists.joinToString(", ") { it.name }
                is AlbumItem -> joinByBullet(item.artists?.joinToString(", ") { it.name }, item.year?.toString())
                is ArtistItem -> null
                is PlaylistItem -> joinByBullet(item.author?.name, item.songCountText)
            },
            thumbnailUrl = item.thumbnail,
            circular = item is ArtistItem,
            isActive = item.id == activeMeta?.album?.id || item.id == activeMeta?.id,
            isPlaying = isPlayingNow,
            sharedElementKey = when (item) {
                is AlbumItem -> "album-${item.id}"
                is PlaylistItem -> "playlist-${item.id}"
                else -> null
            },
            modifier = Modifier.combinedClickable(
                interactionSource = null,
                indication = HomeCardHighlight,
                onClick = {
                    when (item) {
                        is SongItem -> playerConnection.playQueue(
                            YouTubeQueue.forSong(item.endpoint, item.toMediaMetadata())
                        )
                        is AlbumItem -> navController.navigate("album/${item.id}")
                        is ArtistItem -> navController.navigate("artist/${item.id}")
                        is PlaylistItem -> when {
                            item.id == "liked" -> navController.navigate("auto_playlist/liked")
                            // a pinned library playlist keeps its local id but has no author
                            item.author?.name == localPlaylistAuthor || item.id.startsWith("LP") -> navController.navigate("local_playlist/${item.id}")
                            else -> navController.navigate("online_playlist/${item.id}")
                        }
                    }
                },
                onLongClick = { showYtItemMenu(item) }
            ),
        )
    }

    // the wide banner for every video row, a video plays as a video and the player shows it unless that's switched off in general settings
    val videoCard: @Composable (HomeVideo, Dp) -> Unit = { video, width ->
        HomeVideoCard(
            title = video.title,
            subtitle = video.subtitle,
            videoId = video.item.id,
            fallbackThumbnailUrl = video.item.thumbnail,
            width = width,
            isActive = video.item.id == mediaMetadataState.value?.id,
            isPlaying = isPlayingNow,
            modifier = Modifier.combinedClickable(
                interactionSource = null,
                indication = HomeCardHighlight,
                onClick = {
                    if (video.item.id == mediaMetadataState.value?.id) {
                        playerConnection.togglePlayPause()
                    } else {
                        playerConnection.playQueue(
                            YouTubeQueue.forSong(video.item.endpoint, video.item.toMediaMetadata())
                        )
                    }
                },
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    menuState.show {
                        YouTubeSongMenu(
                            song = video.item,
                            navController = navController,
                            onDismiss = menuState::dismiss
                        )
                    }
                },
            ),
        )
    }

    // each row's card is written once up here and passed straight in, a fresh lambda at the call site makes evry composed card recompose whenever the feed list updates
    val communityCard: @Composable (CommunityPlaylistItem) -> Unit = { item ->
        CommunityPlaylistCard(
            item = item,
            onClick = { navController.navigate("online_playlist/${item.playlist.id}") }
        )
    }

    val artistGroupCard: @Composable (ArtistGroup) -> Unit = { group ->
        ArtistListCard(
            group = group,
            onClick = {
                group.artistId?.let { id ->
                    com.mochyy.mochymusic.utils.ArtistPageCache.putPicks(id, group)
                    if (id.startsWith("svc:")) {
                        navController.navigate("artist/$id")
                    } else {
                        navController.navigate("artist/$id/similar")
                    }
                }
            },
            onItemClick = { item ->
                when (item) {
                    is SongItem -> playerConnection.playQueue(
                        YouTubeQueue.forSong(item.endpoint, item.toMediaMetadata())
                    )
                    is AlbumItem -> navController.navigate("album/${item.id}")
                    is PlaylistItem -> navController.navigate("online_playlist/${item.id}")
                    else -> {}
                }
            }
        )
    }

    val hitsCard: @Composable (CatalogItem) -> Unit = { item ->
        AllTimeHitsCard(
            item = item,
            modifier = Modifier
                .width(160.dp)
                .combinedClickable(
                    onClick = {
                        when (item) {
                            is SongItem -> playerConnection.playQueue(
                                YouTubeQueue.forSong(item.endpoint, item.toMediaMetadata())
                            )
                            is AlbumItem -> navController.navigate("album/${item.id}")
                            is ArtistItem -> navController.navigate("artist/${item.id}")
                            is PlaylistItem -> navController.navigate("online_playlist/${item.id}")
                        }
                    },
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                )
        )
    }

    // the song rows of the paged grids: Most Played numbers them, History and Don't Forget don't
    val rankedTrackRow: @Composable (Int, Song) -> Unit = { index, song ->
        HomeTrackRow(
            thumbnailUrl = song.song.thumbnailUrl,
            songId = song.id,
            title = song.song.title,
            subtitle = song.artists.joinToString(", ") { it.name },
            isActive = song.id == mediaMetadataState.value?.id,
            isPlaying = isPlayingNow,
            rank = index + 1,
            onClick = { playSong(song) },
            onLongClick = { showSongMenu(song) },
            onMoreClick = { showSongMenu(song) },
        )
    }

    val trackRow: @Composable (Int, Song) -> Unit = { _, song ->
        HomeTrackRow(
            thumbnailUrl = song.song.thumbnailUrl,
            songId = song.id,
            title = song.song.title,
            subtitle = song.artists.joinToString(", ") { it.name },
            isActive = song.id == mediaMetadataState.value?.id,
            isPlaying = isPlayingNow,
            onClick = { playSong(song) },
            onLongClick = { showSongMenu(song) },
            onMoreClick = { showSongMenu(song) },
        )
    }

    val serviceRankedTrackRow: @Composable (Int, SongItem) -> Unit = { index, song ->
        HomeTrackRow(
            thumbnailUrl = song.thumbnail,
            songId = song.id,
            title = song.title,
            subtitle = song.artists.joinToString(", ") { it.name },
            isActive = song.id == mediaMetadataState.value?.id,
            isPlaying = isPlayingNow,
            rank = index + 1,
            onClick = {
                if (song.id == mediaMetadataState.value?.id) {
                    playerConnection.togglePlayPause()
                } else {
                    playerConnection.playQueue(YouTubeQueue.forSong(song.endpoint, song.toMediaMetadata()))
                }
            },
            onLongClick = { showYtItemMenu(song) },
            onMoreClick = { showYtItemMenu(song) },
        )
    }

    val serviceTrackRow: @Composable (Int, SongItem) -> Unit = { _, song ->
        HomeTrackRow(
            thumbnailUrl = song.thumbnail,
            songId = song.id,
            title = song.title,
            subtitle = song.artists.joinToString(", ") { it.name },
            isActive = song.id == mediaMetadataState.value?.id,
            isPlaying = isPlayingNow,
            onClick = {
                if (song.id == mediaMetadataState.value?.id) {
                    playerConnection.togglePlayPause()
                } else {
                    playerConnection.playQueue(YouTubeQueue.forSong(song.endpoint, song.toMediaMetadata()))
                }
            },
            onLongClick = { showYtItemMenu(song) },
            onMoreClick = { showYtItemMenu(song) },
        )
    }

    val homeSections by remember {
        derivedStateOf {
            val list = mutableListOf<HomeSection>()

            // the recommendation rows are dealt out between home's own rows the way apple music and spotify mix because you like shelves in with your history
            val categories = homeCategories.orEmpty()
            var nextCategory = 0
            fun addCategories(count: Int = 1) = repeat(count) {
                categories.getOrNull(nextCategory)?.let {
                    list.add(HomeSection.Category(it.id))
                    nextCategory++
                }
            }

            if (recentlyPlayed?.isNotEmpty() == true) list.add(HomeSection.RecentlyPlayed)
            if (pinnedItems.isNotEmpty()) list.add(HomeSection.Pinned)
            if (userRecommendedSongs.isNotEmpty()) list.add(HomeSection.RecommendedForYou)
            if (mostPlayedSongsForHome?.isNotEmpty() == true) list.add(HomeSection.MostPlayed)
            addCategories()
            if (communityPlaylists?.isNotEmpty() == true) list.add(HomeSection.FromTheCommunity)
            if (recentHistorySongs?.isNotEmpty() == true) list.add(HomeSection.History)
            addCategories()
            // the two video banners sit apart, so the big frames break the feed up instead of piling up
            if (liveRow?.isNotEmpty() == true) list.add(HomeSection.LiveShows)
            addCategories()
            if (artistListItems?.isNotEmpty() == true) list.add(HomeSection.ArtistList)
            addCategories()
            if (accountPlaylists?.isNotEmpty() == true || localPlaylists?.isNotEmpty() == true) list.add(HomeSection.AccountPlaylists)
            addCategories()
            if (forgottenFavorites?.isNotEmpty() == true) list.add(HomeSection.DontForgetTheseSongs)
            addCategories()
            if (musicVideoRow?.isNotEmpty() == true) list.add(HomeSection.MusicVideos)
            addCategories(categories.size)

            // youtube's live and video shelves sit in the rows above, and its speed dial behind the hero when there is one
            var insertedHits = false
            val showHits = allTimeHits?.isNotEmpty() == true
            homePage?.sections.orEmpty().forEachIndexed { index, section ->
                val kind = feedVideoKinds[index]
                if (index == promotedHomeSectionIndex || kind == FeedVideoKind.Live || kind == FeedVideoKind.MusicVideos ||
                    (section.isSpeedDial && homeStyle == HomeStyle.MOCHYY) || section.items.isEmpty()
                ) return@forEachIndexed
                list.add(HomeSection.HomePageSection(index, section.title))
                if (showHits && !insertedHits) {
                    list.add(HomeSection.AllTimeHits)
                    insertedHits = true
                }
            }
            if (showHits && !insertedHits) list.add(HomeSection.AllTimeHits)

            applyHomeLayout(list, homeSectionOrder, homeHiddenSections)
        }
    }

    // keep the restored row position on a tab switch, reset only when new picks arrive
    LaunchedEffect(quickPicksLazyGridState) {
        snapshotFlow { mostPlayedSongsForHome }.drop(1).collect { quickPicksLazyGridState.scrollToItem(0) }
    }
    LaunchedEffect(forgottenFavoritesLazyGridState) {
        snapshotFlow { forgottenFavorites }.drop(1).collect { forgottenFavoritesLazyGridState.scrollToItem(0) }
    }

    val baseTypography = MaterialTheme.typography
    val homeTypography = remember(baseTypography) {
        val tightenSp = 0.6f
        fun tighten(style: androidx.compose.ui.text.TextStyle) =
            style.copy(letterSpacing = (style.letterSpacing.value - tightenSp).sp)
        baseTypography.copy(
            titleLarge = tighten(baseTypography.titleLarge),
            titleMedium = tighten(baseTypography.titleMedium),
            titleSmall = tighten(baseTypography.titleSmall),
            bodyLarge = tighten(baseTypography.bodyLarge),
            bodyMedium = tighten(baseTypography.bodyMedium),
            bodySmall = tighten(baseTypography.bodySmall),
            labelLarge = tighten(baseTypography.labelLarge),
            labelMedium = tighten(baseTypography.labelMedium),
            labelSmall = tighten(baseTypography.labelSmall),
        )
    }

    val windowWidthDp = with(LocalDensity.current) { androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.width.toDp() }
    MaterialTheme(
        colorScheme = MaterialTheme.colorScheme,
        shapes = MaterialTheme.shapes,
        typography = homeTypography,
    ) {
    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopStart
        ) {
            val maxWidth = windowWidthDp
            // a song column is 304 of 401 in the Figma, so the next one peeks in from the edge
            val trackColumnWidth = if (maxWidth * 0.475f >= 320.dp) maxWidth * 0.475f else maxWidth * 0.76f
            // a video banner is 314 of 402, so the next one peeks in the same way
            val videoCardWidth = minOf(maxWidth * 0.78f, 340.dp)
            val videoRowCard: @Composable (HomeVideo) -> Unit = { video -> videoCard(video, videoCardWidth) }
            val hopInColumns = if (maxWidth >= 600.dp) 3 else 2

            val hopInCard: @Composable (LocalItem, Modifier) -> Unit = { localItem, cardModifier ->
                val (onClick, onLongClick) = when (localItem) {
                    is Song -> Pair<() -> Unit, () -> Unit>({ playSong(localItem) }, { showSongMenu(localItem) })
                    is Album -> Pair<() -> Unit, () -> Unit>(
                        { navController.navigate("album/${localItem.id}") },
                        {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            menuState.show {
                                AlbumMenu(originalAlbum = localItem, navController = navController, onDismiss = menuState::dismiss)
                            }
                        }
                    )
                    is Artist -> Pair<() -> Unit, () -> Unit>(
                        { navController.navigate("artist/${localItem.id}") },
                        {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            menuState.show {
                                ArtistMenu(originalArtist = localItem, coroutineScope = scope, onDismiss = menuState::dismiss)
                            }
                        }
                    )
                    is Playlist -> Pair<() -> Unit, () -> Unit>(
                        { openLocalPlaylist(localItem.id) },
                        {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            if (localItem.id != "liked") {
                                menuState.show {
                                    PlaylistMenu(playlist = localItem, coroutineScope = scope, onDismiss = menuState::dismiss, navController = navController)
                                }
                            }
                        }
                    )
                }
                val playlist = localItem as? Playlist
                HomeHopInCard(
                    title = localItem.title,
                    subtitle = when (localItem) {
                        is Song -> localItem.artists.joinToString(", ") { it.name }
                        is Album -> localItem.artists.joinToString(", ") { it.name }
                        is Playlist -> pluralStringResource(R.plurals.n_song, localItem.songCount, localItem.songCount)
                        is Artist -> null
                    },
                    thumbnailUrl = playlist?.thumbnails?.firstOrNull() ?: localItem.thumbnailUrl,
                    isActive = when (localItem) {
                        is Song -> localItem.id == mediaMetadataState.value?.id
                        is Album -> localItem.id == mediaMetadataState.value?.album?.id
                        else -> false
                    },
                    isPlaying = isPlayingNow,
                    onClick = onClick,
                    onLongClick = onLongClick,
                    sharedElementKey = when (localItem) {
                        is Album -> "album-${localItem.id}"
                        is Playlist -> "playlist-${localItem.id}"
                        else -> null
                    },
                    cover = when {
                        playlist == null -> null
                        playlist.id == "liked" -> { size, shape ->
                            LikedSongsThumbnail(size = size, shape = shape)
                        }
                        else -> { size, shape ->
                            PlaylistThumbnail(
                                thumbnails = playlist.thumbnails,
                                size = size,
                                shape = shape,
                                placeHolder = {
                                    Icon(
                                        painter = painterResource(R.drawable.queue_music),
                                        contentDescription = null,
                                        tint = Color.White.copy(alpha = 0.6f),
                                        modifier = Modifier.size(size / 3)
                                    )
                                },
                            )
                        }
                    },
                    modifier = cardModifier,
                )
            }

            val homeGlassState = remember { GlassState() }
            val edge = rememberOverscrollEffect()
            val pulledDown = remember(edge) { { edge.pulledDown() } }

            Box(
                modifier = Modifier
                    .fillMaxSize()
            ) {
                val backgroundColor = Color.Black
                CompositionLocalProvider(
                    com.mochyy.mochymusic.ui.component.LocalGridItemPadding provides 0.dp
                ) {
                    LazyColumn(
                        modifier = Modifier.glassRoot(
                            homeGlassState,
                            isActive = { heroGlassActive.value }
                        ),
                        state = lazylistState,
                        contentPadding = PaddingValues(
                            bottom = LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding()
                        ),
                        overscrollEffect = edge,
                    ) {
                if (showSourceSwitcher) {
                    item(key = "quick_source_switcher", contentType = "sourceSwitcher") {
                        QuickSourceSwitcherRow(
                            selected = quickHomeSource,
                            onSelect = { source -> viewModel.selectQuickHomeSource(source) },
                            useSourceAccent = homeSourceAccent,
                            onRefresh = if (quickHomeSource != HomeViewModel.QuickHomeSource.YOUTUBE) {
                                { viewModel.selectQuickHomeSource(quickHomeSource, forceRefresh = true) }
                            } else {
                                null
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                // Dissolve source chips smoothly in draw phase before they reach the Mochy logo & status clock
                                .graphicsLayer {
                                    val fadeDist = 42.dp.toPx().coerceAtLeast(1f)
                                    val chipAlpha = if (lazylistState.firstVisibleItemIndex == 0) {
                                        (1f - lazylistState.firstVisibleItemScrollOffset / fadeDist).coerceIn(0f, 1f)
                                    } else {
                                        0f
                                    }
                                    alpha = chipAlpha
                                    translationY = -(1f - chipAlpha) * 8.dp.toPx()
                                }
                                .padding(
                                    top = WindowInsets.stableSystemBars.asPaddingValues().calculateTopPadding() +
                                        if (com.mochyy.mochymusic.ui.utils.LocalMultiWindowMetrics.current.let { it.inMultiWindow && it.isCompactHeight }) 56.dp else 72.dp,
                                    bottom = if (com.mochyy.mochymusic.ui.utils.LocalMultiWindowMetrics.current.let { it.inMultiWindow && it.isCompactHeight }) 6.dp else 10.dp,
                                    start = HomeContentInset,
                                    end = HomeContentInset,
                                ),
                        )
                    }
                }

                if (quickHomeSource != HomeViewModel.QuickHomeSource.YOUTUBE) {
                    if (quickSourceNeedsSignIn) {
                        item(key = "quick_source_signin", contentType = "sourceSignIn") {
                            QuickSourceSignInCard(
                                serviceName = quickHomeSource.label,
                                onSignIn = {
                                    navController.navigate(
                                        com.mochyy.mochymusic.ui.screens.settings.modules.moduleRoute(quickHomeSource.id),
                                    )
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = HomeContentInset, vertical = 12.dp),
                            )
                        }
                    } else if (quickSourceLoading && quickSourceFeed == null) {
                        item(key = "quick_source_loading", contentType = "sourceLoading") {
                            BonesHost {
                                if (homeStyle == HomeStyle.MOCHYY) {
                                    Column {
                                        HeroCarouselBones()
                                        HomeSectionBones()
                                    }
                                } else {
                                    HomeCompactTopBones(isHopIn = homeStyle == HomeStyle.HOP_IN)
                                }
                            }
                        }
                    } else {
                        if (quickHomeSource == HomeViewModel.QuickHomeSource.SOUNDCLOUD && !quickSourceAccountSignedIn) {
                            item(key = "quick_source_optional_signin", contentType = "sourceOptionalSignIn") {
                                QuickSourceOptionalSignInBanner(
                                    serviceName = quickHomeSource.label,
                                    onSignIn = {
                                        navController.navigate(
                                            com.mochyy.mochymusic.ui.screens.settings.modules.moduleRoute(quickHomeSource.id),
                                        )
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = HomeContentInset, vertical = 6.dp),
                                )
                            }
                        }
                        val feed = quickSourceFeed
                        val discoverItems = serviceDiscoverItems
                        val discoverSongs = serviceDiscoverSongs
                        val sections = feed?.homePage?.sections.orEmpty()
                        val categories = feed?.categories.orEmpty()
                        val personalizedCategories = servicePersonalizedCategories
                        val otherCategories = serviceOtherCategories
                        val allFeedSongs = serviceAllFeedSongs
                        val rankedGridSongs = serviceRankedGridSongs

                        if (feed == null || (sections.isEmpty() && categories.isEmpty() && discoverItems.isEmpty())) {
                            item(key = "quick_source_empty", contentType = "sourceEmpty") {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = HomeContentInset, vertical = 48.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.home_source_empty, quickHomeSource.label),
                                        color = Color.White.copy(alpha = 0.72f),
                                        fontSize = 15.sp,
                                    )
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(Color.White.copy(alpha = 0.14f))
                                            .clickable { viewModel.selectQuickHomeSource(quickHomeSource, forceRefresh = true) }
                                            .padding(horizontal = 20.dp, vertical = 10.dp),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.home_source_retry),
                                            color = Color.White,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 14.sp,
                                        )
                                    }
                                }
                            }
                        } else {
                            // 1. Main-Home Hero / Compact Top tailored to Spotify or SoundCloud (including dedicated Service Rewrap hero!)
                            when (homeStyle) {
                                HomeStyle.MOCHYY -> {
                                    item(key = "qs_hero_${quickHomeSource.id}", contentType = "hero") {
                                        val serviceLastPlayed = (mediaMetadataState.value ?: lastPlayedSongState.value)
                                            ?.takeIf { it.id.startsWith("svc:${quickHomeSource.id}:") }
                                        HeroCarousel(
                                            keepListening = null,
                                            lastPlayedSong = serviceLastPlayed,
                                            dailyDiscover = feed.dailyDiscover,
                                            playerConnection = playerConnection,
                                            navController = navController,
                                            heroScrollProgressProvider = heroScrollProgressProvider,
                                            isLoading = false,
                                            hold = false,
                                            gachaPool = serviceGachaPool,
                                            starterItems = serviceHeroStarters,
                                            rewrap = serviceRewrapCard,
                                            onOpenRewrap = {
                                                serviceRewrapCard?.let { card ->
                                                    menuState.showServiceRewarpStory(card.bundle)
                                                }
                                            },
                                            onShareRewrap = { card ->
                                                menuState.showRewrapCard(card.bundle)
                                            },
                                        )
                                    }
                                }
                                HomeStyle.LISTEN_NOW -> {
                                    item(key = "qs_hero_listen_${quickHomeSource.id}", contentType = "hero_compact") {
                                        val glowUrls = remember(allFeedSongs) { allFeedSongs.mapNotNull { it.thumbnail.takeIf(String::isNotBlank) }.take(2) }
                                        HomeCompactTop(glowUrls, topGlowVisibility) {
                                            if (allFeedSongs.isNotEmpty()) {
                                                HomeSectionTitle(title = stringResource(R.string.home_start_listening), label = feed.serviceName)
                                                HomeTrackGrid(
                                                    items = allFeedSongs.take(18),
                                                    state = serviceDiscoverGridState,
                                                    rowSpacing = 6.dp,
                                                    columnWidth = trackColumnWidth,
                                                    key = { _, song -> "qs_ln_${quickHomeSource.id}_${song.id}" },
                                                    content = serviceTrackRow,
                                                )
                                            }
                                        }
                                    }
                                }
                                HomeStyle.HOP_IN -> {
                                    item(key = "qs_hero_hop_${quickHomeSource.id}", contentType = "hero_compact") {
                                        val hopSongs = remember(allFeedSongs) { allFeedSongs.take(6) }
                                        val glowUrls = remember(hopSongs) { hopSongs.mapNotNull { it.thumbnail.takeIf(String::isNotBlank) }.take(2) }
                                        HomeCompactTop(glowUrls, topGlowVisibility) {
                                            if (hopSongs.isNotEmpty()) {
                                                HomeSectionTitle(title = stringResource(R.string.home_hop_in), label = feed.serviceName)
                                                val rows = remember(hopSongs, hopInColumns) {
                                                    hopSongs.take(hopInColumns * 2).chunked(hopInColumns)
                                                }
                                                Column(
                                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = HomeContentInset),
                                                ) {
                                                    rows.forEach { rowItems ->
                                                        Row(
                                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                            modifier = Modifier.fillMaxWidth(),
                                                        ) {
                                                            rowItems.forEach { song ->
                                                                HomeHopInCard(
                                                                    title = song.title,
                                                                    subtitle = song.artists.joinToString(", ") { it.name },
                                                                    thumbnailUrl = song.thumbnail,
                                                                    isActive = song.id == mediaMetadataState.value?.id,
                                                                    isPlaying = isPlayingNow,
                                                                    onClick = {
                                                                        playerConnection.playQueue(
                                                                            YouTubeQueue.forSong(song.endpoint, song.toMediaMetadata())
                                                                        )
                                                                    },
                                                                    onLongClick = { showYtItemMenu(song) },
                                                                    modifier = Modifier.weight(1f),
                                                                )
                                                            }
                                                            repeat(hopInColumns - rowItems.size) {
                                                                Spacer(Modifier.weight(1f))
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // 2. Dedicated Spotify Rewrap / SoundCloud Rewrap banner (always 1 tap away)
                            if (showRewrapBanner) {
                                serviceRewrapCard?.let { svcRewrap ->
                                    item(key = "qs_rewrap_banner_${quickHomeSource.id}", contentType = "rewrapBanner") {
                                        RewrapPillBanner(
                                            card = svcRewrap,
                                            onClick = { menuState.showServiceRewarpStory(svcRewrap.bundle) },
                                            modifier = Modifier.padding(horizontal = HomeContentInset, vertical = 10.dp),
                                        )
                                    }
                                }
                            }

                            // 3. Ranked 3-row snap Track Grid (identical to Main Home Most Played)
                            if (rankedGridSongs.isNotEmpty()) {
                                item(key = "qs_ranked_title_${quickHomeSource.id}", contentType = "title") {
                                    HomeSectionTitle(
                                        title = stringResource(R.string.home_most_played),
                                        label = feed.serviceName,
                                    )
                                }
                                item(key = "qs_ranked_grid_${quickHomeSource.id}", contentType = "trackGrid") {
                                    HomeTrackGrid(
                                        items = rankedGridSongs,
                                        state = serviceRankedGridState,
                                        rowSpacing = 6.dp,
                                        columnWidth = trackColumnWidth,
                                        key = { idx, song -> "qs_rk_${quickHomeSource.id}_${idx}_${song.id}" },
                                        content = serviceRankedTrackRow,
                                    )
                                }
                            }

                            // 4. First personalized category row with circular/rounded header badge
                            personalizedCategories.firstOrNull()?.takeIf { it.items.isNotEmpty() }?.let { category ->
                                val artistHeaderId = if (category.kind == HomeCategory.Kind.MoreLikeArtist) {
                                    val raw = category.id.substringAfter("_artist_", "").takeIf { it.isNotBlank() }
                                    com.mochyy.mochymusic.viewmodels.ServiceArtistProvider.encodeArtistId(feed.serviceId, raw, category.title)
                                } else null
                                item(key = "qs_pcat_title_${quickHomeSource.id}_0", contentType = "title") {
                                    HomeSectionTitle(
                                        title = category.title,
                                        label = category.label ?: feed.serviceName,
                                        thumbnail = category.thumbnailUrl?.let { thumb ->
                                            {
                                                AsyncImage(
                                                    model = thumb.resize(90, 90),
                                                    contentDescription = null,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier
                                                        .lookCover()
                                                        .size(30.dp)
                                                        .clip(
                                                            if (category.kind == HomeCategory.Kind.MoreLikeArtist) CircleShape
                                                            else RoundedCornerShape(ThumbnailCornerRadius)
                                                        ),
                                                )
                                            }
                                        },
                                        onClick = artistHeaderId?.let { id -> { navController.navigate("artist/$id") } },
                                    )
                                }
                                item(key = "qs_pcat_row_${quickHomeSource.id}_0", contentType = "cardRow") {
                                    HomeCardRow(
                                        rowKey = "qspc_${quickHomeSource.id}_0",
                                        items = category.items,
                                        revealSeen = revealSeen,
                                        key = { it.id },
                                        content = ytItemCard,
                                    )
                                }
                            }

                            // 5. Artist Spotlight Carousel (identical to Main Home ArtistListCard row)
                            val validArtistGroups = serviceValidArtistGroups
                            if (validArtistGroups.isNotEmpty()) {
                                item(key = "qs_artist_list_title_${quickHomeSource.id}", contentType = "title") {
                                    HomeSectionTitle(
                                        title = stringResource(R.string.artist_list),
                                        label = feed.serviceName,
                                    )
                                }
                                item(key = "qs_artist_list_row_${quickHomeSource.id}", contentType = "cardRow") {
                                    HomeCardRow(
                                        rowKey = "qs_artists_${quickHomeSource.id}",
                                        items = validArtistGroups,
                                        revealSeen = revealSeen,
                                        key = { "${it.artistId}_${it.artistName}" },
                                        content = artistGroupCard,
                                    )
                                }
                            }

                            // 6. For You 3-row snap Track Grid (identical to Main Home History/Quick Picks)
                            if (discoverSongs.size >= 3) {
                                item(key = "qs_discover_title_${quickHomeSource.id}", contentType = "title") {
                                    HomeSectionTitle(
                                        title = stringResource(R.string.home_source_for_you),
                                        label = feed.serviceName,
                                    )
                                }
                                item(key = "qs_discover_grid_${quickHomeSource.id}", contentType = "trackGrid") {
                                    HomeTrackGrid(
                                        items = discoverSongs.take(18),
                                        state = serviceDiscoverGridState,
                                        rowSpacing = 6.dp,
                                        columnWidth = trackColumnWidth,
                                        key = { idx, song -> "qs_dg_${quickHomeSource.id}_${idx}_${song.id}" },
                                        content = serviceTrackRow,
                                    )
                                }
                            } else if (discoverItems.isNotEmpty()) {
                                item(key = "qs_discover_title_${quickHomeSource.id}", contentType = "title") {
                                    HomeSectionTitle(
                                        title = stringResource(R.string.home_source_for_you),
                                        label = feed.serviceName,
                                    )
                                }
                                item(key = "qs_discover_row_${quickHomeSource.id}", contentType = "cardRow") {
                                    HomeCardRow(
                                        rowKey = "qsd_${quickHomeSource.id}",
                                        items = discoverItems,
                                        revealSeen = revealSeen,
                                        key = { it.id },
                                        content = ytItemCard,
                                    )
                                }
                            }

                            // 7. Remaining personalized categories
                            personalizedCategories.drop(1).forEachIndexed { rawIdx, category ->
                                val idx = rawIdx + 1
                                if (category.items.isNotEmpty()) {
                                    val artistHeaderId = if (category.kind == HomeCategory.Kind.MoreLikeArtist) {
                                        val raw = category.id.substringAfter("_artist_", "").takeIf { it.isNotBlank() }
                                        com.mochyy.mochymusic.viewmodels.ServiceArtistProvider.encodeArtistId(feed.serviceId, raw, category.title)
                                    } else null
                                    item(key = "qs_pcat_title_${quickHomeSource.id}_$idx", contentType = "title") {
                                        HomeSectionTitle(
                                            title = category.title,
                                            label = category.label ?: feed.serviceName,
                                            thumbnail = category.thumbnailUrl?.let { thumb ->
                                                {
                                                    AsyncImage(
                                                        model = thumb.resize(90, 90),
                                                        contentDescription = null,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier
                                                            .lookCover()
                                                            .size(30.dp)
                                                            .clip(
                                                                if (category.kind == HomeCategory.Kind.MoreLikeArtist) CircleShape
                                                                else RoundedCornerShape(ThumbnailCornerRadius)
                                                            ),
                                                    )
                                                }
                                            },
                                            onClick = artistHeaderId?.let { id -> { navController.navigate("artist/$id") } },
                                        )
                                    }
                                    item(key = "qs_pcat_row_${quickHomeSource.id}_$idx", contentType = "cardRow") {
                                        HomeCardRow(
                                            rowKey = "qspc_${quickHomeSource.id}_$idx",
                                            items = category.items,
                                            revealSeen = revealSeen,
                                            key = { it.id },
                                            content = ytItemCard,
                                        )
                                    }
                                }
                            }

                            // 8. Service Home sections interleaved with AllTimeHitsCard row
                            var insertedServiceHits = false
                            sections.forEachIndexed { idx, section ->
                                if (section.items.isNotEmpty()) {
                                    item(key = "qs_sec_title_${quickHomeSource.id}_$idx", contentType = "title") {
                                        HomeSectionTitle(title = section.title, label = feed.serviceName)
                                    }
                                    item(key = "qs_sec_row_${quickHomeSource.id}_$idx", contentType = "cardRow") {
                                        HomeCardRow(
                                            rowKey = "qs_${quickHomeSource.id}_$idx",
                                            items = section.items,
                                            revealSeen = revealSeen,
                                            key = { it.id },
                                            content = ytItemCard,
                                        )
                                    }
                                    if (!insertedServiceHits && feed.allTimeHits.isNotEmpty()) {
                                        insertedServiceHits = true
                                        item(key = "qs_hits_title_${quickHomeSource.id}", contentType = "title") {
                                            HomeSectionTitle(
                                                title = stringResource(R.string.all_time_hits),
                                                label = feed.serviceName,
                                            )
                                        }
                                        item(key = "qs_hits_row_${quickHomeSource.id}", contentType = "cardRow") {
                                            HomeCardRow(
                                                rowKey = "qsh_${quickHomeSource.id}",
                                                items = feed.allTimeHits,
                                                revealSeen = revealSeen,
                                                key = { it.id },
                                                content = hitsCard,
                                            )
                                        }
                                    }
                                }
                            }
                            if (!insertedServiceHits && feed.allTimeHits.isNotEmpty()) {
                                item(key = "qs_hits_title_${quickHomeSource.id}", contentType = "title") {
                                    HomeSectionTitle(
                                        title = stringResource(R.string.all_time_hits),
                                        label = feed.serviceName,
                                    )
                                }
                                item(key = "qs_hits_row_${quickHomeSource.id}", contentType = "cardRow") {
                                    HomeCardRow(
                                        rowKey = "qsh_${quickHomeSource.id}",
                                        items = feed.allTimeHits,
                                        revealSeen = revealSeen,
                                        key = { it.id },
                                        content = hitsCard,
                                    )
                                }
                            }

                            // 9. Remaining playlist & album shelves
                            otherCategories.forEachIndexed { idx, category ->
                                if (category.items.isNotEmpty()) {
                                    item(key = "qs_cat_title_${quickHomeSource.id}_$idx", contentType = "title") {
                                        HomeSectionTitle(
                                            title = category.title,
                                            label = category.label ?: feed.serviceName,
                                            thumbnail = category.thumbnailUrl?.let { thumb ->
                                                {
                                                    AsyncImage(
                                                        model = thumb.resize(90, 90),
                                                        contentDescription = null,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier
                                                            .lookCover()
                                                            .size(30.dp)
                                                            .clip(RoundedCornerShape(ThumbnailCornerRadius)),
                                                    )
                                                }
                                            },
                                        )
                                    }
                                    item(key = "qs_cat_row_${quickHomeSource.id}_$idx", contentType = "cardRow") {
                                        HomeCardRow(
                                            rowKey = "qsc_${quickHomeSource.id}_$idx",
                                            items = category.items,
                                            revealSeen = revealSeen,
                                            key = { it.id },
                                            content = ytItemCard,
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                when (homeStyle) {
                    HomeStyle.MOCHYY -> {
                        item(key = "hero", contentType = "hero") {
                            val gachaPool by viewModel.gachaPool.collectAsStateWithLifecycle()
                            HeroCarousel(
                                keepListening = keepListening,
                                lastPlayedSong = mediaMetadataState.value ?: lastPlayedSongState.value,
                                dailyDiscover = dailyDiscover,
                                playerConnection = playerConnection,
                                navController = navController,
                                heroScrollProgressProvider = heroScrollProgressProvider,
                                pulled = pulledDown,
                                isLoading = isFirstLoad || starterSongs == null,
                                hold = launchHold,
                                gachaPool = gachaPool,
                                starterItems = starterItems,
                                playlistPicks = playlistPicks,
                                similarRecommendations = similarRecommendations,
                                onRepeat = mostPlayedSongsForHome,
                                forgottenFavorites = forgottenFavorites,
                                speedDialCovers = speedDialCovers,
                                onSummonSpeedDial = openSpeedDial,
                                rewrap = rewrapCard,
                                onOpenRewrap = remember(menuState) { { menuState.showRewarpStory() } },
                                onShareRewrap = remember(menuState) { { card -> menuState.showRewrapCard(card.bundle) } },
                                modifier = Modifier.launchRise(order = 1),
                            )
                        }
                    }
                    HomeStyle.LISTEN_NOW -> {
                        item(key = "hero_listen_now", contentType = "hero_compact") {
                            // no glow under the launch bones; it fades in with the songs
                            val startListeningSongs = remember(keepListening, recentHistorySongs, mostPlayedSongsForHome, forgottenFavorites) {
                                buildList<Song> {
                                    keepListening?.filterIsInstance<Song>()?.forEach { add(it) }
                                    recentHistorySongs?.forEach { add(it) }
                                    mostPlayedSongsForHome?.forEach { add(it) }
                                    forgottenFavorites?.forEach { add(it) }
                                }
                                    .distinctBy { it.id }
                                    .take(18)
                            }
                            val glowCoverUrls = remember(startListeningSongs, launchHold) {
                                if (launchHold) emptyList() else startListeningSongs.mapNotNull { it.thumbnailUrl }.take(2)
                            }
                            HomeCompactTop(glowCoverUrls, topGlowVisibility) {
                                if (launchHold || (isFirstLoad && startListeningSongs.isEmpty())) {
                                    BonesHost {
                                        HomeCompactTopBones(isHopIn = false)
                                    }
                                } else if (startListeningSongs.isNotEmpty()) {
                                    HomeSectionTitle(title = stringResource(R.string.home_start_listening))
                                    HomeTrackGrid(
                                        items = startListeningSongs,
                                        state = startListeningGridState,
                                        rowSpacing = 6.dp,
                                        columnWidth = trackColumnWidth,
                                        key = { _, song -> "listen_now_${song.id}" },
                                        content = trackRow,
                                    )
                                }
                            }
                        }
                    }
                    HomeStyle.HOP_IN -> {
                        item(key = "hero_hop_in", contentType = "hero_compact") {
                            // a library playlist's own thumbnailUrl is always null; its covers live in thumbnails
                            val hopInLocalItems = remember(recentlyPlayed, keepListening, localPlaylists, mostPlayedSongsForHome) {
                                buildList<LocalItem> {
                                    recentlyPlayed?.forEach { add(it) }
                                    keepListening?.forEach { add(it) }
                                    localPlaylists?.filter { it.songCount > 0 }?.forEach { add(it) }
                                    mostPlayedSongsForHome?.forEach { add(it) }
                                }
                                    .distinctBy { "${it.javaClass.simpleName}_${it.id}" }
                                    .take(6)
                            }
                            val glowCoverUrls = remember(hopInLocalItems, launchHold) {
                                if (launchHold) emptyList()
                                else hopInLocalItems.mapNotNull { (it as? Playlist)?.thumbnails?.firstOrNull() ?: it.thumbnailUrl }.take(2)
                            }
                            HomeCompactTop(glowCoverUrls, topGlowVisibility) {
                                if (launchHold || (isFirstLoad && hopInLocalItems.isEmpty())) {
                                    BonesHost {
                                        HomeCompactTopBones(isHopIn = true)
                                    }
                                } else if (hopInLocalItems.isNotEmpty()) {
                                    HomeSectionTitle(title = stringResource(R.string.home_hop_in))
                                    val rows = remember(hopInLocalItems, hopInColumns) {
                                        hopInLocalItems.take(hopInColumns * 2).chunked(hopInColumns)
                                    }
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = HomeContentInset),
                                    ) {
                                        rows.forEach { rowItems ->
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                modifier = Modifier.fillMaxWidth(),
                                            ) {
                                                rowItems.forEach { item ->
                                                    hopInCard(item, Modifier.weight(1f))
                                                }
                                                repeat(hopInColumns - rowItems.size) {
                                                    Spacer(Modifier.weight(1f))
                                                }
                                            }
                                        }
                                    }
                                }
                                Spacer(Modifier.height(34.dp))
                            }
                        }
                    }
                }

                if (!launchHold && !catalogAvailable && activeHomeServiceName == null) {
                    item(key = "byos_offline_banner", contentType = "byos_banner") {
                        ByosOfflineBanner(
                            onOpenModules = {
                                navController.navigate(com.mochyy.mochymusic.ui.screens.settings.modules.ModulesRoute)
                            },
                            modifier = Modifier.padding(horizontal = HomeContentInset, vertical = 14.dp),
                        )
                    }
                }

                // nothing but bones while the launch intro plays; the rows reveal once it lands
                if (!launchHold) homeSections.forEach { section ->
                    when (section) {
                        HomeSection.Pinned -> {
                            pinnedItems.takeIf { it.isNotEmpty() }?.let { items ->
                                homeItem("pinned_title", revealSeen, "title") {
                                    HomeSectionTitle(title = stringResource(R.string.library_pinned))
                                }
                                homeItem("pinned_list", revealSeen, "cardRow") {
                                    HomeCardRow("pinned", items, revealSeen, key = { it.id }, content = ytItemCard)
                                }
                            }
                        }
                        HomeSection.RecentlyPlayed -> {
                            recentlyPlayed?.takeIf { it.isNotEmpty() }?.let { items ->
                                homeItem("recently_played_title", revealSeen, "title") {
                                    HomeSectionTitle(
                                        title = stringResource(R.string.recently_played),
                                        onClick = { navController.navigate("section_detail/recently_played") }
                                    )
                                }
                                homeItem("recently_played_list", revealSeen, "cardRow") {
                                    HomeCardRow("recently_played", items, revealSeen, key = { it.id }, content = localItemCard)
                                }
                            }
                        }
                        HomeSection.MostPlayed -> {
                            mostPlayedSongsForHome?.takeIf { it.isNotEmpty() }?.let { mostPlayed ->
                                homeItem("most_played_title", revealSeen, "title") {
                                    HomeSectionTitle(
                                        title = stringResource(R.string.home_most_played),
                                        onClick = { navController.navigate("section_detail/most_played") },
                                    )
                                }
                                homeItem("most_played_list", revealSeen, "trackGrid") {
                                    HomeTrackGrid(
                                        items = mostPlayed,
                                        state = quickPicksLazyGridState,
                                        rowSpacing = 6.dp,
                                        columnWidth = trackColumnWidth,
                                        key = { _, song -> song.id },
                                        content = rankedTrackRow,
                                    )
                                }
                            }
                        }
                        HomeSection.History -> {
                            recentHistorySongs?.takeIf { it.isNotEmpty() }?.let { history ->
                                homeItem("history_title", revealSeen, "title") {
                                    HomeSectionTitle(
                                        title = stringResource(R.string.home_history),
                                        onClick = { navController.navigate("history") }
                                    )
                                }
                                homeItem("history_list", revealSeen, "trackGrid") {
                                    HomeTrackGrid(
                                        items = history,
                                        state = historyGridState,
                                        rowSpacing = 6.dp,
                                        columnWidth = trackColumnWidth,
                                        key = { index, song -> "history_${index}_${song.id}" },
                                        content = trackRow,
                                    )
                                }
                            }
                        }
                        HomeSection.FromTheCommunity -> {
                            communityPlaylists?.takeIf { it.isNotEmpty() }?.let { playlists ->
                                homeItem("community_playlists_title", revealSeen, "title") {
                                    HomeSectionTitle(
                                        title = stringResource(R.string.from_the_community),
                                        onClick = { navController.navigate("section_detail/from_the_community") }
                                    )
                                }
                                homeItem("community_playlists_content", revealSeen, "cardRow") {
                                    HomeCardRow("community_playlists", playlists, revealSeen, key = { it.playlist.id }, content = communityCard)
                                }
                            }
                        }
                        HomeSection.ArtistList -> {
                            artistListItems?.takeIf { it.isNotEmpty() }?.let { items ->
                                homeItem("artist_list_title", revealSeen, "title") {
                                    // just a title: each box below is its own artist's page
                                    HomeSectionTitle(title = stringResource(R.string.artist_list))
                                }
                                homeItem("artist_list_content", revealSeen, "cardRow") {
                                    HomeCardRow("artist_list", items, revealSeen, key = { "${it.artistId}_${it.artistName}" }, content = artistGroupCard)
                                }
                            }
                        }
                        HomeSection.AllTimeHits -> {
                            allTimeHits?.takeIf { it.isNotEmpty() }?.let { hits ->
                                homeItem("all_time_hits_title", revealSeen, "title") {
                                    HomeSectionTitle(
                                        title = stringResource(R.string.all_time_hits),
                                        onClick = { navController.navigate("section_detail/all_time_hits") }
                                    )
                                }
                                homeItem("all_time_hits_list", revealSeen, "cardRow") {
                                    HomeCardRow("all_time_hits", hits, revealSeen, key = { it.id }, content = hitsCard)
                                }
                            }
                        }
                        HomeSection.LiveShows, HomeSection.MusicVideos -> {
                            val isLive = section == HomeSection.LiveShows
                            (if (isLive) liveRow else musicVideoRow)?.takeIf { it.isNotEmpty() }?.let { videos ->
                                homeItem("${section.id}_title", revealSeen, "title") {
                                    HomeSectionTitle(
                                        title = stringResource(if (isLive) R.string.live_shows else R.string.music_videos_for_you),
                                        onClick = { navController.navigate("section_detail/${section.id}") }
                                    )
                                }
                                homeItem("${section.id}_list", revealSeen, "cardRow") {
                                    HomeCardRow(section.id, videos, revealSeen, key = { it.item.id }, content = videoRowCard)
                                }
                            }
                        }
                        is HomeSection.Category -> {
                            homeCategories?.firstOrNull { it.id == section.categoryId }?.let { category ->
                                homeItem("${section.id}_title", revealSeen, "title") {
                                    val title = when (category.kind) {
                                        HomeCategory.Kind.NewFromArtists -> stringResource(R.string.home_new_from_your_artists)
                                        else -> category.title
                                    }
                                    HomeSectionTitle(
                                        label = category.label ?: when (category.kind) {
                                            HomeCategory.Kind.BecauseYouLike -> stringResource(R.string.home_because_you_like)
                                            HomeCategory.Kind.MoreLikeArtist -> stringResource(R.string.home_more_like)
                                            HomeCategory.Kind.YourGenre -> stringResource(R.string.home_because_you_listen_to)
                                            HomeCategory.Kind.NewGenre -> stringResource(R.string.home_try_something_new)
                                            HomeCategory.Kind.NewFromArtists -> null
                                            HomeCategory.Kind.ServiceShelf -> stringResource(R.string.home_service_for_you)
                                        },
                                        title = title,
                                        thumbnail = category.thumbnailUrl?.let { thumbnailUrl ->
                                            {
                                                AsyncImage(
                                                    model = thumbnailUrl.resize(90, 90),
                                                    contentDescription = null,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.lookCover()
                                                        .size(30.dp)
                                                        .clip(
                                                            if (category.kind == HomeCategory.Kind.MoreLikeArtist) {
                                                                CircleShape
                                                            } else {
                                                                ExactCornerShape(ThumbnailCornerRadius)
                                                            }
                                                        )
                                                )
                                            }
                                        },
                                        onClick = category.endpoint?.let { endpoint ->
                                            {
                                                if (category.kind == HomeCategory.Kind.MoreLikeArtist) {
                                                    navController.navigate("artist/${endpoint.browseId}")
                                                } else {
                                                    navController.navigate("genre/${endpoint.browseId}?params=${endpoint.params}")
                                                }
                                            }
                                        },
                                    )
                                }
                                homeItem("${section.id}_list", revealSeen, "cardRow") {
                                    HomeCardRow(section.id, category.items, revealSeen, key = { it.id }, content = ytItemCard)
                                }
                            }
                        }
                        HomeSection.AccountPlaylists -> {
                            if (!localPlaylists.isNullOrEmpty() || !accountPlaylists.isNullOrEmpty()) {
                                homeItem("account_playlists_title", revealSeen, "title") {
                                    Box {
                                        HomeSectionTitle(
                                            label = stringResource(R.string.home_your_playlists),
                                            title = accountName,
                                            thumbnail = {
                                                if (profileImageUrl != null) {
                                                    AsyncImage(
                                                        model = profileImageRequest,
                                                        placeholder = painterResource(id = R.drawable.person),
                                                        error = painterResource(id = R.drawable.person),
                                                        contentDescription = null,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.lookCover()
                                                            .size(30.dp)
                                                            .clip(CircleShape)
                                                    )
                                                } else {
                                                    Icon(
                                                        painter = painterResource(id = R.drawable.person),
                                                        contentDescription = null,
                                                        tint = Color.White.copy(alpha = 0.69f),
                                                        modifier = Modifier.size(30.dp)
                                                    )
                                                }
                                            },
                                        )

                                    }
                                }

                                homeItem("account_playlists_list", revealSeen, "cardRow") {
                                    LazyRow(
                                        state = accountPlaylistsRowState,
                                        contentPadding = PaddingValues(horizontal = HomeContentInset),
                                        horizontalArrangement = Arrangement.spacedBy(HomeCardSpacing)
                                    ) {
                                        localPlaylists?.let { items ->
                                            items(
                                                items = items,
                                                key = { "local_${it.id}" },
                                                contentType = { "localPlaylist" },
                                            ) { item ->
                                                localItemCard(item)
                                            }
                                        }
                                        accountPlaylists?.let { items ->
                                            items(
                                                items = items,
                                                key = { "yt_${it.id}" },
                                                contentType = { "ytPlaylist" },
                                            ) { item ->
                                                ytItemCard(item)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        HomeSection.DontForgetTheseSongs -> {
                            forgottenFavorites?.takeIf { it.isNotEmpty() }?.let { forgottenFavorites ->
                                homeItem("forgotten_favorites_title", revealSeen, "title") {
                                    HomeSectionTitle(
                                        title = stringResource(R.string.dont_forget_these_songs),
                                        onClick = { navController.navigate("section_detail/forgotten_favorites") },
                                    )
                                }
                                homeItem("forgotten_favorites_list", revealSeen, "trackGrid") {
                                    HomeTrackGrid(
                                        items = forgottenFavorites,
                                        state = forgottenFavoritesLazyGridState,
                                        rowSpacing = 6.dp,
                                        columnWidth = trackColumnWidth,
                                        key = { _, song -> song.id },
                                        content = trackRow,
                                    )
                                }
                            }
                        }
                        HomeSection.RecommendedForYou -> {
                            val recs = userRecommendedSongs
                            if (recs.isNotEmpty()) {
                                val owner = speedDialOwner
                                homeItem("recommended_for_you_title", revealSeen, "title") {
                                    HomeSectionTitle(
                                        title = if (owner != null) {
                                            stringResource(R.string.home_recommended_for_user, owner)
                                        } else {
                                            stringResource(R.string.home_recommended_for_you)
                                        },
                                        label = stringResource(R.string.home_recommended_eyebrow),
                                    )
                                }
                                homeItem("recommended_for_you_list", revealSeen, "trackGrid") {
                                    HomeTrackGrid(
                                        items = recs,
                                        state = recommendedForYouGridState,
                                        rowSpacing = 6.dp,
                                        columnWidth = trackColumnWidth,
                                        key = { _, song -> song.id },
                                    ) { _, song ->
                                        HomeTrackRow(
                                            thumbnailUrl = song.thumbnail,
                                            songId = song.id,
                                            title = song.title,
                                            subtitle = song.artists.joinToString(", ") { it.name },
                                            isActive = song.id == mediaMetadataState.value?.id,
                                            isPlaying = isPlayingNow,
                                            onClick = {
                                                playerConnection.playQueue(
                                                    YouTubeQueue.forSong(song.endpoint, song.toMediaMetadata())
                                                )
                                            },
                                            onLongClick = { showYtItemMenu(song) },
                                            onMoreClick = { showYtItemMenu(song) },
                                        )
                                    }
                                }
                            }
                        }
                        is HomeSection.HomePageSection -> {
                            val sectionData = homePage?.sections?.getOrNull(section.index)
                            sectionData?.let {
                                homeItem("home_section_title_${section.id}", revealSeen, "title") {
                                    HomeSectionTitle(
                                        title = sectionData.title,
                                        label = sectionData.label,
                                        thumbnail = sectionData.thumbnail?.let { thumbnailUrl ->
                                            {
                                                val shape = if (sectionData.endpoint?.isArtistEndpoint == true) {
                                                    CircleShape
                                                } else {
                                                    ExactCornerShape(ThumbnailCornerRadius)
                                                }
                                                val iconRequest = remember(context, thumbnailUrl) {
                                                    val resized = thumbnailUrl.resize(96, 96)
                                                    ImageRequest.Builder(context).data(resized).memoryCacheKey("$resized@96").size(96).build()
                                                }
                                                AsyncImage(
                                                    model = iconRequest,
                                                    contentDescription = null,
                                                    modifier = Modifier.lookCover()
                                                        .size(30.dp)
                                                        .clip(shape)
                                                )
                                            }
                                        },
                                        onClick = sectionData.endpoint?.let { endpoint ->
                                            {
                                                val browseId = endpoint.browseId?.takeIf { it.isNotBlank() }
                                                if (browseId != null) {
                                                    when {
                                                        browseId == "FEmusic_moods_and_genres" ->
                                                            navController.navigate("mood_and_genres")
                                                        endpoint.params != null ->
                                                            navController.navigate(
                                                                "youtube_browse/${android.net.Uri.encode(browseId)}?params=${android.net.Uri.encode(endpoint.params)}"
                                                            )
                                                        else ->
                                                            navController.navigate("browse/${android.net.Uri.encode(browseId)}")
                                                    }
                                                }
                                            }
                                        },
                                    )
                                }

                                homeItem("home_section_list_${section.id}", revealSeen, "cardRow") {
                                    val videos = feedVideoRows[section.index]
                                    if (videos != null) {
                                        HomeCardRow(
                                            "home_section_${section.id}",
                                            videos,
                                            revealSeen,
                                            key = { it.item.id },
                                            content = videoRowCard,
                                        )
                                    } else {
                                        HomeCardRow("home_section_${section.id}", sectionData.items, revealSeen, key = { it.id }, content = ytItemCard)
                                    }
                                }
                            }
                        }
                    }

                    item(key = "section_spacer_${section.id}", contentType = "spacer") {
                        Spacer(modifier = Modifier.height(34.dp))
                    }
                }

                // only while something is really on its way, a page token alone used to leave these bones up forever when the next page couldn't load
                if (launchHold || (isFirstLoad && speedDialItems.isEmpty() && keepListening.isNullOrEmpty()) || isLoadingMore) {
                    item(key = "loading_bones", contentType = "bones") {
                        BonesHost(
                            modifier = Modifier
                                .animateItem(
                                    fadeInSpec = tween(220),
                                    placementSpec = null,
                                    fadeOutSpec = tween(220),
                                )
                                .launchRise(order = 2)
                        ) {
                            repeat(2) {
                                HomeSectionBones()
                                Spacer(modifier = Modifier.height(34.dp))
                            }
                        }
                    }
                }

                item(key = "bottom_spacer", contentType = "spacer") {
                    Spacer(modifier = Modifier.height(30.dp))
                }
                } // end else (YOUTUBE quickHomeSource)
            }
            }

            if (!com.mochyy.mochymusic.ui.theme.LookTheme.hideTopBar) {
            Box(
                modifier = Modifier.fillMaxWidth()
            ) {

                com.mochyy.mochymusic.ui.utils.OwnScope {
                val showHeroOverlay by remember(heroScrollProgressProvider) { derivedStateOf { heroScrollProgressProvider() > 0.01f } }
                if (showHeroOverlay) {
                    BarGlass(
                        state = homeGlassState,
                        progress = heroScrollProgressProvider,
                        maxBlurRadius = 50f,
                        page = backgroundColor,
                        modifier = Modifier.matchParentSize(),
                    )

                    val progressiveBar = com.mochyy.mochymusic.ui.component.rememberProgressiveBlur()
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .drawWithCache {
                                // every stop is black, so the fade is built once and only its alpha follows the scroll
                                val fade = if (progressiveBar) {
                                    Brush.verticalGradient(
                                        0f to Color.Black.copy(alpha = 0.96f),
                                        0.45f to Color.Black.copy(alpha = 0.78f),
                                        0.78f to Color.Black.copy(alpha = 0.36f),
                                        1f to Color.Transparent
                                    )
                                } else {
                                    androidx.compose.ui.graphics.SolidColor(Color.Black.copy(alpha = com.mochyy.mochymusic.ui.component.FlatBarScrimAlpha))
                                }
                                onDrawBehind {
                                    drawRect(brush = fade, alpha = heroScrollProgressProvider().coerceIn(0f, 1f))
                                }
                            }
                    )
                }
                }

                com.mochyy.mochymusic.ui.utils.OwnScope {
                val compactTopBar = com.mochyy.mochymusic.ui.utils.LocalMultiWindowMetrics.current.let { it.inMultiWindow && it.isCompactHeight }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            top = WindowInsets.stableSystemBars.asPaddingValues().calculateTopPadding() + if (compactTopBar) 8.dp else 14.dp,
                            bottom = if (compactTopBar) 10.dp else 16.dp,
                            start = HomeContentInset,
                            end = if (compactTopBar) 18.dp else 30.dp
                        ),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val isScrolled by remember(heroScrollProgressState) { derivedStateOf { heroScrollProgressState.value > 0.5f } }
                    val topBarProgressState = animateFloatAsState(
                        targetValue = if (isScrolled) 1f else 0f,
                        animationSpec = com.mochyy.mochymusic.ui.utils.MochyMotion.Header,
                        label = "topBarProgress"
                    )

                    // the brand mark over the hero, swapped for a bold home once the hero scrolls away, and it's where the launch intro lands the splash mark
                    val homeHaptics = com.mochyy.mochymusic.ui.component.LocalMochyHaptics.current
                    Box(contentAlignment = Alignment.CenterStart) {
                        Box(
                            modifier = Modifier
                                .graphicsLayer {
                                    val p = topBarProgressState.value
                                    val a = 1f - p
                                    alpha = a
                                    val scale = 1f - p * 0.25f
                                    scaleX = scale
                                    scaleY = scale
                                    transformOrigin = TransformOrigin(0f, 0.5f)
                                    // drop the blur once hidden and step by 3 px so the fade reuses ~5 tiny targets
                                    val blurPx = ((p * 15f) / 3f).toInt() * 3f
                                    renderEffect = if (a > 0.001f && blurPx > 0.5f) BlurEffectCache.element(blurPx) else null
                                }
                                .clickable(
                                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                    indication = null,
                                    onClick = { com.mochyy.mochymusic.ui.holiday.HolidayEngine.onLogoTapped(homeHaptics) },
                                ),
                        ) {
                            HolidayLogoBackCharm(visible = { topBarProgressState.value < 0.98f })
                            Icon(
                                painter = painterResource(R.drawable.ic_mochy_mark),
                                contentDescription = stringResource(R.string.app_name),
                                tint = com.mochyy.mochymusic.ui.theme.LookTheme.ink ?: Color.White,
                                modifier = Modifier
                                    .launchMarkTarget()
                                    .size(HomeMarkWidth, HomeMarkHeight),
                            )
                            HolidayLogoFrontCharm(visible = { topBarProgressState.value < 0.98f })
                        }

                        Text(
                            text = stringResource(R.string.home),
                            style = TextStyle(
                                fontFamily = InterFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 32.sp,
                                letterSpacing = (-0.06).em,
                            ),
                            color = com.mochyy.mochymusic.ui.theme.LookTheme.ink ?: Color.White,
                            maxLines = 1,
                            modifier = Modifier.graphicsLayer {
                                val p = topBarProgressState.value
                                alpha = p
                                // drop the blur while at alpha 0 and step by 3 px so the title fade reuses ~5 tiny targets
                                val blurPx = (((1f - p) * 15f) / 3f).toInt() * 3f
                                renderEffect = if (p > 0.001f && blurPx > 0.5f) BlurEffectCache.element(blurPx) else null
                            }
                        )
                    }

                    val (profileAnchorMod, openProfilePopup) = rememberProfilePopupAnchor(
                        anchorId = "home",
                        navController = navController,
                        popupSheets = menuState,
                        showEditHome = true,
                    )
                    Box(
                        modifier = Modifier
                            .launchRise(order = 0, distance = HomeTopBarRise)
                            .graphicsLayer {
                                val scale = 1f - (topBarProgressState.value * 0.1f)
                                scaleX = scale
                                scaleY = scale
                                transformOrigin = TransformOrigin(1f, 0.5f)
                            }
                            .height(44.dp)
                            .clip(RoundedCornerShape(50))
                            .clickable(onClick = openProfilePopup),
                        contentAlignment = Alignment.CenterEnd
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(vertical = 4.dp)
                        ) {
                            val avatarBoundsModifier = profileAnchorMod
                            if (profileImageUrl != null) {
                                Box(
                                    modifier = avatarBoundsModifier
                                        .size(36.dp)
                                        .clip(CircleShape),
                                ) {
                                    AsyncImage(
                                        model = profileImageRequest,
                                        placeholder = painterResource(R.drawable.person),
                                        error = painterResource(R.drawable.person),
                                        contentDescription = stringResource(R.string.profile_label),
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop
                                    )
                                    com.mochyy.mochymusic.ui.holiday.HolidayPillSnowCap(
                                        compact = true,
                                        seed = 9,
                                    )
                                }
                            } else {
                                Box(
                                    modifier = avatarBoundsModifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.person),
                                        contentDescription = stringResource(R.string.profile_label),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    com.mochyy.mochymusic.ui.holiday.HolidayPillSnowCap(
                                        compact = true,
                                        seed = 9,
                                    )
                                }
                            }
                        }
                    }
                }
                }
            }
            }
        }


        }
    }
    }
}

@Composable
private fun QuickSourceSwitcherRow(
    selected: HomeViewModel.QuickHomeSource,
    onSelect: (HomeViewModel.QuickHomeSource) -> Unit,
    useSourceAccent: Boolean = true,
    onRefresh: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier,
    ) {
        HomeViewModel.QuickHomeSource.entries.forEach { source ->
            val active = source == selected
            val accentBg = when {
                !active -> Color.White.copy(alpha = 0.08f)
                useSourceAccent && source == HomeViewModel.QuickHomeSource.SPOTIFY -> Color(0xFF1DB954).copy(alpha = 0.28f)
                useSourceAccent && source == HomeViewModel.QuickHomeSource.SOUNDCLOUD -> Color(0xFFFF5500).copy(alpha = 0.28f)
                else -> Color.White.copy(alpha = 0.22f)
            }
            val accentBorder = when {
                !active -> Color.White.copy(alpha = 0.20f)
                useSourceAccent && source == HomeViewModel.QuickHomeSource.SPOTIFY -> Color(0xFF1DB954).copy(alpha = 0.85f)
                useSourceAccent && source == HomeViewModel.QuickHomeSource.SOUNDCLOUD -> Color(0xFFFF7A33).copy(alpha = 0.85f)
                else -> Color.White.copy(alpha = 0.65f)
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(accentBg)
                    .border(
                        width = if (active) 1.dp else 0.6.dp,
                        color = accentBorder,
                        shape = RoundedCornerShape(50),
                    )
                    .clickable { onSelect(source) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = source.label,
                    color = if (active) Color.White else Color.White.copy(alpha = 0.72f),
                    fontFamily = InterFontFamily,
                    fontSize = 12.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                )
                com.mochyy.mochymusic.ui.holiday.HolidayPillSnowCap(
                    compact = true,
                    seed = source.ordinal + 1,
                    modifier = Modifier.matchParentSize(),
                )
            }
        }
        if (onRefresh != null) {
            Spacer(Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.10f))
                    .border(0.6.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                    .clickable(onClick = onRefresh),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.refresh),
                    contentDescription = stringResource(R.string.home_source_retry),
                    tint = Color.White.copy(alpha = 0.86f),
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun QuickSourceOptionalSignInBanner(
    serviceName: String,
    onSignIn: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = 0.08f))
            .border(0.6.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(18.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = stringResource(R.string.home_source_personalize_title, serviceName),
                color = Color.White,
                fontFamily = InterFontFamily,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = stringResource(R.string.home_source_personalize_body, serviceName),
                color = Color.White.copy(alpha = 0.68f),
                fontFamily = InterFontFamily,
                fontSize = 12.sp,
                lineHeight = 16.sp,
            )
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(Color.White)
                .clickable(onClick = onSignIn)
                .padding(horizontal = 14.dp, vertical = 7.dp),
        ) {
            Text(
                text = stringResource(R.string.home_source_signin_button),
                color = Color.Black,
                fontFamily = InterFontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun QuickSourceSignInCard(
    serviceName: String,
    onSignIn: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .background(Color.White.copy(alpha = 0.09f))
            .border(0.8.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(24.dp))
            .padding(20.dp),
    ) {
        Text(
            text = stringResource(R.string.home_source_signin_title, serviceName),
            color = Color.White,
            fontFamily = InterFontFamily,
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = stringResource(R.string.home_source_signin_body, serviceName),
            color = Color.White.copy(alpha = 0.72f),
            fontFamily = InterFontFamily,
            fontSize = 13.sp,
            lineHeight = 18.sp,
        )
        Spacer(Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(Color.White)
                .clickable(onClick = onSignIn)
                .padding(horizontal = 20.dp, vertical = 10.dp),
        ) {
            Text(
                text = stringResource(R.string.home_source_signin_button),
                color = Color.Black,
                fontFamily = InterFontFamily,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}
