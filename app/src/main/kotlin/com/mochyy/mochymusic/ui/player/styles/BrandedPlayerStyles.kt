// BrandedPlayerStyles.kt
// Authentic full-screen Player Styles for Player Studio ("Kiểu giao diện"):
// Apple Music, Spotify, YouTube Music, SoundCloud, and TIDAL HiFi.

package com.mochyy.mochymusic.ui.player.styles

import android.content.Context
import android.media.AudioManager
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import coil3.compose.AsyncImage
import com.mochyy.mochymusic.LocalArtworkColor
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.modules.skin.SheetKind
import com.mochyy.mochymusic.playback.PlayerConnection
import com.mochyy.mochymusic.ui.player.CarouselPictures
import com.mochyy.mochymusic.ui.player.flagship.AmbientBackdrop
import com.mochyy.mochymusic.ui.player.flagship.FollowPicture
import com.mochyy.mochymusic.ui.player.flagship.rememberAmbientColors
import com.mochyy.mochymusic.ui.player.models.TrackInfo
import com.mochyy.mochymusic.ui.player.models.TransportState
import com.mochyy.mochymusic.ui.player.streamBadgeText
import com.mochyy.mochymusic.ui.utils.resize
import com.mochyy.mochymusic.utils.makeTimeString
import kotlin.math.abs
import kotlin.math.sin

@Composable
private fun rememberBrandedState(): Pair<TrackInfo, TransportState> {
    val connection = LocalPlayerConnection.current
    val track by (connection?.uiState?.trackInfo ?: remember { kotlinx.coroutines.flow.MutableStateFlow(TrackInfo()) }).collectAsState()
    val transport by (connection?.uiState?.transportState ?: remember { kotlinx.coroutines.flow.MutableStateFlow(TransportState()) }).collectAsState()
    return track to transport
}

@Composable
private fun rememberStreamTag(mediaId: String): String? {
    val connection = LocalPlayerConnection.current ?: return null
    val facts by remember(mediaId) { connection.streamFacts(mediaId) }.collectAsState(initial = null)
    return remember(facts) { streamBadgeText(facts, showSampleRate = true) }
}

private fun togglePlayOrRestart(connection: PlayerConnection?, transport: TransportState) {
    connection ?: return
    if (transport.playbackState == Player.STATE_ENDED) {
        connection.player.seekTo(0, 0)
        connection.player.playWhenReady = true
    } else {
        connection.togglePlayPause()
    }
}

@Composable
private fun BrandedIconButton(
    @DrawableRes icon: Int,
    tint: Color,
    size: Dp = 24.dp,
    touchSize: Dp = 42.dp,
    enabled: Boolean = true,
    background: Color = Color.Transparent,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactive = LocalStyleInteractive.current
    val currentOnClick by rememberUpdatedState(onClick)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(touchSize)
            .clip(CircleShape)
            .background(background)
            .graphicsLayer { alpha = if (enabled) 1f else 0.36f }
            .pointerInput(enabled, interactive) {
                if (!enabled) return@pointerInput
                whileStyleInteractive(interactive) {
                    detectTapGestures(onTap = { currentOnClick() })
                }
            },
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size),
        )
    }
}

@Composable
private fun BrandedScrubber(
    position: LivePosition,
    durationMs: Long,
    preview: Boolean,
    trackHeight: Dp,
    activeColor: Color,
    inactiveColor: Color,
    thumbRadius: Dp,
    showNegativeRemaining: Boolean = false,
    centerBadge: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val connection = LocalPlayerConnection.current
    val interactive = LocalStyleInteractive.current
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    val playedSec = rememberPlayedSeconds(position)
    val safeDur = durationMs.coerceAtLeast(1L)
    val displayPosMs = if (dragging) (dragFraction * safeDur).toLong() else (playedSec * 1000L).coerceIn(0L, safeDur)
    val rightText = if (showNegativeRemaining) {
        "-${makeTimeString((safeDur - displayPosMs).coerceAtLeast(0L))}"
    } else {
        makeTimeString(safeDur)
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
                .then(
                    if (preview || connection == null) Modifier else Modifier.pointerInput(connection, safeDur, interactive) {
                        whileStyleInteractive(interactive) {
                            detectTapGestures { offset ->
                                val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                connection.seekTo((frac * safeDur).toLong())
                            }
                        }
                    },
                )
                .then(
                    if (preview || connection == null) Modifier else Modifier.pointerInput(connection, safeDur, interactive) {
                        whileStyleInteractive(interactive) {
                            detectHorizontalDragGestures(
                                onDragStart = { offset ->
                                    dragging = true
                                    dragFraction = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                },
                                onHorizontalDrag = { change, _ ->
                                    change.consume()
                                    dragFraction = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                },
                                onDragEnd = {
                                    connection.seekTo((dragFraction * safeDur).toLong())
                                    dragging = false
                                },
                                onDragCancel = { dragging = false },
                            )
                        }
                    },
                )
                .drawBehind {
                    val frac = if (dragging) dragFraction else (position.positionMs().toFloat() / safeDur.toFloat()).coerceIn(0f, 1f)
                    val h = (if (dragging) trackHeight + 2.dp else trackHeight).toPx()
                    val cy = size.height / 2f
                    val cr = CornerRadius(h / 2f, h / 2f)
                    drawRoundRect(
                        color = inactiveColor,
                        topLeft = Offset(0f, cy - h / 2f),
                        size = Size(size.width, h),
                        cornerRadius = cr,
                    )
                    val fillW = (size.width * frac).coerceIn(0f, size.width)
                    if (fillW > 0.5f) {
                        drawRoundRect(
                            color = activeColor,
                            topLeft = Offset(0f, cy - h / 2f),
                            size = Size(fillW, h),
                            cornerRadius = cr,
                        )
                    }
                    if (thumbRadius > 0.dp) {
                        val r = (if (dragging) thumbRadius + 2.dp else thumbRadius).toPx()
                        drawCircle(
                            color = activeColor,
                            radius = r,
                            center = Offset(fillW.coerceIn(r, (size.width - r).coerceAtLeast(r)), cy),
                        )
                    }
                },
        )
        Spacer(Modifier.height(2.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = makeTimeString(displayPosMs),
                color = Color.White.copy(alpha = 0.62f),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
            )
            if (centerBadge != null) centerBadge()
            Text(
                text = rightText,
                color = Color.White.copy(alpha = 0.62f),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

// ============================================================================================
// 1. APPLE MUSIC PLAYER STYLE
// ============================================================================================

@Composable
internal fun AppleMusicPlayerStyle(actions: StyleActions, modifier: Modifier, preview: Boolean) {
    val connection = LocalPlayerConnection.current
    val tones = rememberStyleTones()
    val (track, transport) = rememberBrandedState()
    val position = rememberLivePosition(animated = !preview, preview = preview)
    val duration = rememberDurationMs()
    val carousel = rememberStyleCarousel(preview)
    val streamTag = rememberStreamTag(track.mediaId)
    val ambient = rememberAmbientColors()
    FollowPicture(ambient, track.thumbnailUrl, animateWhenVisible = { !preview })

    val coverScale by animateFloatAsState(
        targetValue = if (transport.isPlaying || preview) 1f else 0.86f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "appleCoverScale",
    )

    StyleFrame(
        preview = preview,
        modifier = modifier,
        tones = tones,
        background = {
            AmbientBackdrop(colors = ambient, time = { 0f }, modifier = Modifier.fillMaxSize())
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithCache {
                        val wash = Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.14f),
                            0.55f to Color.Black.copy(alpha = 0.28f),
                            1f to Color.Black.copy(alpha = 0.48f),
                        )
                        onDrawBehind { drawRect(wash) }
                    },
            )
        },
    ) { landscape, _, _ ->
        val insets = styleInsets(landscape)
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = insets.start + 26.dp,
                    end = insets.end + 26.dp,
                    top = insets.top + 10.dp,
                    bottom = insets.bottom + 14.dp,
                ),
        ) {
            // Iconic iOS grabber pill
            Box(
                modifier = Modifier
                    .width(38.dp)
                    .height(5.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.36f))
                    .clickable(enabled = !preview) { actions.onClose() },
            )
            Spacer(Modifier.weight(0.55f))

            // Elevated rounded-square Apple Music cover art (springs smaller when paused)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 360.dp)
                    .aspectRatio(1f)
                    .graphicsLayer {
                        scaleX = coverScale
                        scaleY = coverScale
                    }
                    .shadow(22.dp, RoundedCornerShape(14.dp), ambientColor = Color.Black, spotColor = Color.Black)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.08f)),
            ) {
                CarouselPictures(
                    carousel = carousel,
                    fallbackUrl = track.thumbnailUrl?.resize(800, 800),
                    modifier = Modifier.fillMaxSize(),
                ) { url, picMod ->
                    if (url != null) {
                        AsyncImage(
                            model = url.resize(800, 800),
                            contentDescription = track.title,
                            contentScale = ContentScale.Crop,
                            modifier = picMod.fillMaxSize(),
                        )
                    }
                }
            }

            Spacer(Modifier.weight(0.65f))

            // Title + Artist + Favorite Star + More (...)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title.ifBlank { "Now Playing" },
                        color = Color.White,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = track.artist,
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(10.dp))
                BrandedIconButton(
                    icon = if (track.liked) R.drawable.ic_np_star_filled else R.drawable.ic_np_star,
                    tint = if (track.liked) Color(0xFFFA2D48) else Color.White.copy(alpha = 0.90f),
                    size = 18.dp,
                    touchSize = 34.dp,
                    background = Color.White.copy(alpha = 0.16f),
                    onClick = {
                        com.mochyy.mochymusic.ui.holiday.HolidayEngine.onHeartTapped()
                        connection?.toggleLike()
                    },
                )
                Spacer(Modifier.width(10.dp))
                BrandedIconButton(
                    icon = R.drawable.more_horiz,
                    tint = Color.White.copy(alpha = 0.92f),
                    size = 18.dp,
                    touchSize = 34.dp,
                    background = Color.White.copy(alpha = 0.16f),
                    onClick = actions.onOtherMenu,
                )
            }

            Spacer(Modifier.height(16.dp))

            // Apple Music thick glass pill scrubber + centered Lossless/codec pill
            BrandedScrubber(
                position = position,
                durationMs = duration,
                preview = preview,
                trackHeight = 6.5.dp,
                activeColor = Color.White.copy(alpha = 0.88f),
                inactiveColor = Color.White.copy(alpha = 0.24f),
                thumbRadius = 0.dp,
                showNegativeRemaining = true,
                centerBadge = streamTag?.let { tag ->
                    {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color.White.copy(alpha = 0.15f))
                                .clickable(enabled = !preview) { actions.onOpenSheet?.invoke(SheetKind.StreamInfo) }
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = tag,
                                color = Color.White.copy(alpha = 0.86f),
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                },
            )

            Spacer(Modifier.height(22.dp))

            // Iconic minimalist 3-button Apple Music transport
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
                modifier = Modifier.fillMaxWidth(),
            ) {
                BrandedIconButton(
                    icon = R.drawable.apple_skip_previous,
                    tint = Color.White,
                    size = 36.dp,
                    touchSize = 56.dp,
                    enabled = transport.canSkipPrevious,
                    onClick = { connection?.seekToPrevious() },
                )
                BrandedIconButton(
                    icon = if (transport.isPlaying) R.drawable.pause_applemusic else R.drawable.play_applemusic,
                    tint = Color.White,
                    size = 44.dp,
                    touchSize = 68.dp,
                    onClick = { togglePlayOrRestart(connection, transport) },
                )
                BrandedIconButton(
                    icon = R.drawable.apple_skip_next,
                    tint = Color.White,
                    size = 36.dp,
                    touchSize = 56.dp,
                    enabled = transport.canSkipNext,
                    onClick = { connection?.seekToNext() },
                )
            }

            Spacer(Modifier.height(20.dp))

            // Apple Music translucent horizontal volume bar
            AppleVolumeBar(preview = preview)

            Spacer(Modifier.height(14.dp))

            // Bottom 3-icon Apple Music bar: Lyrics · AirPlay/Output · Queue
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
                modifier = Modifier.fillMaxWidth(),
            ) {
                BrandedIconButton(
                    icon = R.drawable.lyrics,
                    tint = Color.White.copy(alpha = 0.78f),
                    size = 21.dp,
                    touchSize = 44.dp,
                    onClick = { actions.onLyrics?.invoke() },
                )
                BrandedIconButton(
                    icon = R.drawable.cast,
                    tint = Color.White.copy(alpha = 0.78f),
                    size = 21.dp,
                    touchSize = 44.dp,
                    onClick = { actions.onOpenSheet?.invoke(SheetKind.Output) ?: actions.onOtherMenu() },
                )
                BrandedIconButton(
                    icon = R.drawable.apple_queue,
                    tint = Color.White.copy(alpha = 0.78f),
                    size = 21.dp,
                    touchSize = 44.dp,
                    onClick = { actions.onQueue?.invoke() },
                )
            }
        }
    }
}

@Composable
private fun AppleVolumeBar(preview: Boolean) {
    val context = LocalContext.current
    val interactive = LocalStyleInteractive.current
    val audioManager = remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }
    val maxVol = remember(audioManager) { (audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15).coerceAtLeast(1) }
    var fraction by remember(audioManager) {
        mutableFloatStateOf(
            if (preview || audioManager == null) 0.65f
            else (audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVol).coerceIn(0f, 1f),
        )
    }

    fun applyVolume(next: Float) {
        val clamped = next.coerceIn(0f, 1f)
        fraction = clamped
        val target = (clamped * maxVol).toInt().coerceIn(0, maxVol)
        runCatching { audioManager?.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0) }
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Icon(
            painter = painterResource(R.drawable.volume_down),
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.56f),
            modifier = Modifier.size(16.dp),
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(22.dp)
                .then(
                    if (preview) Modifier else Modifier.pointerInput(interactive) {
                        whileStyleInteractive(interactive) {
                            detectTapGestures { offset -> applyVolume(offset.x / size.width.coerceAtLeast(1)) }
                        }
                    },
                )
                .then(
                    if (preview) Modifier else Modifier.pointerInput(interactive) {
                        whileStyleInteractive(interactive) {
                            detectHorizontalDragGestures { change, _ ->
                                change.consume()
                                applyVolume(change.position.x / size.width.coerceAtLeast(1))
                            }
                        }
                    },
                )
                .drawBehind {
                    val h = 5.5.dp.toPx()
                    val cy = size.height / 2f
                    val cr = CornerRadius(h / 2f, h / 2f)
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.22f),
                        topLeft = Offset(0f, cy - h / 2f),
                        size = Size(size.width, h),
                        cornerRadius = cr,
                    )
                    val w = size.width * fraction
                    if (w > 0.5f) {
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.85f),
                            topLeft = Offset(0f, cy - h / 2f),
                            size = Size(w, h),
                            cornerRadius = cr,
                        )
                    }
                },
        )
        Icon(
            painter = painterResource(R.drawable.volume_up),
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.56f),
            modifier = Modifier.size(16.dp),
        )
    }
}

// ============================================================================================
// 2. SPOTIFY PLAYER STYLE
// ============================================================================================

@Composable
internal fun SpotifyPlayerStyle(actions: StyleActions, modifier: Modifier, preview: Boolean) {
    val connection = LocalPlayerConnection.current
    val tones = rememberStyleTones()
    val seed = LocalArtworkColor.current
    val (track, transport) = rememberBrandedState()
    val position = rememberLivePosition(animated = !preview, preview = preview)
    val duration = rememberDurationMs()
    val carousel = rememberStyleCarousel(preview)
    val spotifyGreen = Color(0xFF1DB954)

    StyleFrame(
        preview = preview,
        modifier = modifier,
        tones = tones,
        background = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithCache {
                        val topTone = lerp(seed, Color(0xFF1E2220), 0.35f)
                        val midTone = lerp(seed, Color(0xFF121212), 0.72f)
                        val grad = Brush.verticalGradient(
                            0f to topTone,
                            0.55f to midTone,
                            1f to Color(0xFF121212),
                        )
                        onDrawBehind { drawRect(grad) }
                    },
            )
        },
    ) { landscape, _, _ ->
        val insets = styleInsets(landscape)
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = insets.start + 22.dp,
                    end = insets.end + 22.dp,
                    top = insets.top + 8.dp,
                    bottom = insets.bottom + 12.dp,
                ),
        ) {
            // Spotify Top Bar: Down chevron · PLAYING FROM / Album · More (...)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                BrandedIconButton(
                    icon = R.drawable.expand_more,
                    tint = Color.White,
                    size = 26.dp,
                    touchSize = 40.dp,
                    onClick = actions.onClose,
                )
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = "PLAYING FROM",
                        color = Color.White.copy(alpha = 0.65f),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 1.sp,
                    )
                    Text(
                        text = track.album.ifBlank { track.artist.ifBlank { "Spotify" } },
                        color = Color.White,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BrandedIconButton(
                    icon = R.drawable.more_vert,
                    tint = Color.White,
                    size = 22.dp,
                    touchSize = 40.dp,
                    onClick = actions.onOtherMenu,
                )
            }

            Spacer(Modifier.weight(0.55f))

            // Generous rounded-square Spotify cover art
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 360.dp)
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.White.copy(alpha = 0.08f)),
            ) {
                CarouselPictures(
                    carousel = carousel,
                    fallbackUrl = track.thumbnailUrl?.resize(800, 800),
                    modifier = Modifier.fillMaxSize(),
                ) { url, picMod ->
                    if (url != null) {
                        AsyncImage(
                            model = url.resize(800, 800),
                            contentDescription = track.title,
                            contentScale = ContentScale.Crop,
                            modifier = picMod.fillMaxSize(),
                        )
                    }
                }
            }

            Spacer(Modifier.weight(0.60f))

            // Title + Artist + Spotify Green Heart
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title.ifBlank { "Now Playing" },
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = track.artist,
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(12.dp))
                BrandedIconButton(
                    icon = if (track.liked) R.drawable.ic_untitled_heart else R.drawable.ic_untitled_heart_unfill,
                    tint = if (track.liked) spotifyGreen else Color.White.copy(alpha = 0.85f),
                    size = 24.dp,
                    touchSize = 42.dp,
                    onClick = {
                        com.mochyy.mochymusic.ui.holiday.HolidayEngine.onHeartTapped()
                        connection?.toggleLike()
                    },
                )
            }

            Spacer(Modifier.height(14.dp))

            // Spotify thin white scrubber with crisp dot
            BrandedScrubber(
                position = position,
                durationMs = duration,
                preview = preview,
                trackHeight = 3.5.dp,
                activeColor = Color.White,
                inactiveColor = Color.White.copy(alpha = 0.22f),
                thumbRadius = 6.dp,
            )

            Spacer(Modifier.height(14.dp))

            // Spotify 5-button Transport Row: Shuffle · Prev · Giant White Circle Play · Next · Repeat
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                BrandedIconButton(
                    icon = R.drawable.shuffle,
                    tint = if (transport.shuffleModeEnabled) spotifyGreen else Color.White.copy(alpha = 0.82f),
                    size = 22.dp,
                    touchSize = 42.dp,
                    onClick = { connection?.toggleShuffle() },
                )
                BrandedIconButton(
                    icon = R.drawable.skip_previous,
                    tint = Color.White,
                    size = 34.dp,
                    touchSize = 48.dp,
                    enabled = transport.canSkipPrevious,
                    onClick = { connection?.seekToPrevious() },
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .clickable(enabled = !preview) { togglePlayOrRestart(connection, transport) },
                ) {
                    Icon(
                        painter = painterResource(if (transport.isPlaying) R.drawable.pause else R.drawable.play),
                        contentDescription = null,
                        tint = Color(0xFF121212),
                        modifier = Modifier.size(30.dp),
                    )
                }
                BrandedIconButton(
                    icon = R.drawable.skip_next,
                    tint = Color.White,
                    size = 34.dp,
                    touchSize = 48.dp,
                    enabled = transport.canSkipNext,
                    onClick = { connection?.seekToNext() },
                )
                val repeatIcon = if (transport.repeatMode == Player.REPEAT_MODE_ONE) R.drawable.repeat_one else R.drawable.repeat
                BrandedIconButton(
                    icon = repeatIcon,
                    tint = if (transport.repeatMode != Player.REPEAT_MODE_OFF) spotifyGreen else Color.White.copy(alpha = 0.82f),
                    size = 22.dp,
                    touchSize = 42.dp,
                    onClick = { connection?.toggleRepeat() },
                )
            }

            Spacer(Modifier.height(14.dp))

            // Bottom Devices + Share + Queue + Spotify Lyrics Card Peek
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                BrandedIconButton(
                    icon = R.drawable.cast,
                    tint = spotifyGreen,
                    size = 20.dp,
                    touchSize = 38.dp,
                    onClick = { actions.onOpenSheet?.invoke(SheetKind.Output) ?: actions.onOtherMenu() },
                )
                Spacer(Modifier.weight(1f))
                BrandedIconButton(
                    icon = R.drawable.share,
                    tint = Color.White.copy(alpha = 0.82f),
                    size = 20.dp,
                    touchSize = 38.dp,
                    onClick = { actions.onOpenSheet?.invoke(SheetKind.Share) ?: actions.onOtherMenu() },
                )
                Spacer(Modifier.width(8.dp))
                BrandedIconButton(
                    icon = R.drawable.queue_music,
                    tint = Color.White.copy(alpha = 0.82f),
                    size = 21.dp,
                    touchSize = 38.dp,
                    onClick = { actions.onQueue?.invoke() },
                )
            }

            Spacer(Modifier.height(10.dp))

            // Spotify signature colored Lyrics card peek
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(lerp(seed, Color(0xFF1DB954), 0.25f).copy(alpha = 0.36f))
                    .border(0.7.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(14.dp))
                    .clickable(enabled = !preview) { actions.onLyrics?.invoke() }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Text(
                    text = "Lyrics",
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                )
                Icon(
                    painter = painterResource(R.drawable.lyrics),
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.88f),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

// ============================================================================================
// 3. YOUTUBE MUSIC PLAYER STYLE
// ============================================================================================

@Composable
internal fun YouTubeMusicPlayerStyle(actions: StyleActions, modifier: Modifier, preview: Boolean) {
    val connection = LocalPlayerConnection.current
    val tones = rememberStyleTones()
    val seed = LocalArtworkColor.current
    val (track, transport) = rememberBrandedState()
    val position = rememberLivePosition(animated = !preview, preview = preview)
    val duration = rememberDurationMs()
    val carousel = rememberStyleCarousel(preview)

    StyleFrame(
        preview = preview,
        modifier = modifier,
        tones = tones,
        background = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithCache {
                        val grad = Brush.verticalGradient(
                            0f to lerp(seed, Color(0xFF1A1A1A), 0.62f),
                            0.65f to Color(0xFF0A0A0A),
                            1f to Color(0xFF030303),
                        )
                        onDrawBehind { drawRect(grad) }
                    },
            )
        },
    ) { landscape, _, _ ->
        val insets = styleInsets(landscape)
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = insets.start + 20.dp,
                    end = insets.end + 20.dp,
                    top = insets.top + 8.dp,
                    bottom = insets.bottom + 12.dp,
                ),
        ) {
            // YouTube Music Top Bar: Down · Song | Video Pill · Cast & More
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                BrandedIconButton(
                    icon = R.drawable.expand_more,
                    tint = Color.White,
                    size = 26.dp,
                    touchSize = 40.dp,
                    onClick = actions.onClose,
                )
                Spacer(Modifier.weight(1f))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.12f))
                        .padding(3.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.22f))
                            .padding(horizontal = 14.dp, vertical = 5.dp),
                    ) {
                        Text("Song", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable(enabled = !preview) { actions.onFullVideo?.invoke() }
                            .padding(horizontal = 14.dp, vertical = 5.dp),
                    ) {
                        Text("Video", color = Color.White.copy(alpha = 0.68f), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                }
                Spacer(Modifier.weight(1f))
                BrandedIconButton(
                    icon = R.drawable.more_vert,
                    tint = Color.White,
                    size = 22.dp,
                    touchSize = 40.dp,
                    onClick = actions.onOtherMenu,
                )
            }

            Spacer(Modifier.weight(0.50f))

            // Cover Art
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 350.dp)
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = 0.08f)),
            ) {
                CarouselPictures(
                    carousel = carousel,
                    fallbackUrl = track.thumbnailUrl?.resize(800, 800),
                    modifier = Modifier.fillMaxSize(),
                ) { url, picMod ->
                    if (url != null) {
                        AsyncImage(
                            model = url.resize(800, 800),
                            contentDescription = track.title,
                            contentScale = ContentScale.Crop,
                            modifier = picMod.fillMaxSize(),
                        )
                    }
                }
            }

            Spacer(Modifier.weight(0.55f))

            // Title & Artist
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = track.title.ifBlank { "Now Playing" },
                    color = Color.White,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = track.artist,
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.height(14.dp))

            // YouTube Music Action Pills row: Like · Save · Share · Lyrics
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                YtActionPill(
                    icon = if (track.liked) R.drawable.ic_untitled_heart else R.drawable.ic_untitled_heart_unfill,
                    label = if (track.liked) "Liked" else "Like",
                    tint = if (track.liked) Color(0xFFFF0033) else Color.White,
                    onClick = {
                        com.mochyy.mochymusic.ui.holiday.HolidayEngine.onHeartTapped()
                        connection?.toggleLike()
                    },
                    modifier = Modifier.weight(1f),
                )
                YtActionPill(
                    icon = R.drawable.playlist_add,
                    label = "Save",
                    tint = Color.White,
                    onClick = { actions.onOpenSheet?.invoke(SheetKind.AddToPlaylist) ?: actions.onOtherMenu() },
                    modifier = Modifier.weight(1f),
                )
                YtActionPill(
                    icon = R.drawable.share,
                    label = "Share",
                    tint = Color.White,
                    onClick = { actions.onOpenSheet?.invoke(SheetKind.Share) ?: actions.onOtherMenu() },
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(Modifier.height(14.dp))

            // Scrubber
            BrandedScrubber(
                position = position,
                durationMs = duration,
                preview = preview,
                trackHeight = 3.dp,
                activeColor = Color.White,
                inactiveColor = Color.White.copy(alpha = 0.24f),
                thumbRadius = 6.dp,
            )

            Spacer(Modifier.height(12.dp))

            // 5-icon Transport Row
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                BrandedIconButton(
                    icon = R.drawable.shuffle,
                    tint = if (transport.shuffleModeEnabled) Color.White else Color.White.copy(alpha = 0.52f),
                    size = 21.dp,
                    touchSize = 42.dp,
                    onClick = { connection?.toggleShuffle() },
                )
                BrandedIconButton(
                    icon = R.drawable.skip_previous,
                    tint = Color.White,
                    size = 32.dp,
                    touchSize = 48.dp,
                    enabled = transport.canSkipPrevious,
                    onClick = { connection?.seekToPrevious() },
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(66.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .clickable(enabled = !preview) { togglePlayOrRestart(connection, transport) },
                ) {
                    Icon(
                        painter = painterResource(if (transport.isPlaying) R.drawable.pause else R.drawable.play),
                        contentDescription = null,
                        tint = Color.Black,
                        modifier = Modifier.size(30.dp),
                    )
                }
                BrandedIconButton(
                    icon = R.drawable.skip_next,
                    tint = Color.White,
                    size = 32.dp,
                    touchSize = 48.dp,
                    enabled = transport.canSkipNext,
                    onClick = { connection?.seekToNext() },
                )
                val repeatIcon = if (transport.repeatMode == Player.REPEAT_MODE_ONE) R.drawable.repeat_one else R.drawable.repeat
                BrandedIconButton(
                    icon = repeatIcon,
                    tint = if (transport.repeatMode != Player.REPEAT_MODE_OFF) Color.White else Color.White.copy(alpha = 0.52f),
                    size = 21.dp,
                    touchSize = 42.dp,
                    onClick = { connection?.toggleRepeat() },
                )
            }

            Spacer(Modifier.height(16.dp))

            // YouTube Music iconic 3-tab footer: UP NEXT · LYRICS · RELATED
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
            ) {
                Text(
                    text = "UP NEXT",
                    color = Color.White.copy(alpha = 0.78f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.6.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = !preview) { actions.onQueue?.invoke() }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                )
                Text(
                    text = "LYRICS",
                    color = Color.White.copy(alpha = 0.78f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.6.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = !preview) { actions.onLyrics?.invoke() }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                )
                Text(
                    text = "MORE",
                    color = Color.White.copy(alpha = 0.78f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.6.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = !preview) { actions.onOtherMenu() }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun YtActionPill(
    @DrawableRes icon: Int,
    label: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier
            .height(34.dp)
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.12f))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

// ============================================================================================
// 4. SOUNDCLOUD FULL-BLEED WAVEFORM PLAYER STYLE
// ============================================================================================

@Composable
internal fun SoundCloudPlayerStyle(actions: StyleActions, modifier: Modifier, preview: Boolean) {
    val connection = LocalPlayerConnection.current
    val tones = rememberStyleTones()
    val (track, transport) = rememberBrandedState()
    val position = rememberLivePosition(animated = !preview, preview = preview)
    val duration = rememberDurationMs()
    val carousel = rememberStyleCarousel(preview)
    val scOrange = Color(0xFFFF5500)
    val waveBars = remember(track.mediaId) {
        val seed = track.mediaId.hashCode()
        FloatArray(44) { i ->
            val v = abs(sin((i + 1) * 0.43f + (seed % 17) * 0.27f) * 0.65f + sin(i * 1.15f + (seed % 7)) * 0.35f)
            v.coerceIn(0.18f, 1.0f)
        }
    }

    StyleFrame(
        preview = preview,
        modifier = modifier,
        tones = tones,
        background = {
            // Iconic SoundCloud full-bleed artwork background
            CarouselPictures(
                carousel = carousel,
                fallbackUrl = track.thumbnailUrl?.resize(900, 900),
                modifier = Modifier.fillMaxSize(),
            ) { url, picMod ->
                if (url != null) {
                    AsyncImage(
                        model = url.resize(900, 900),
                        contentDescription = track.title,
                        contentScale = ContentScale.Crop,
                        modifier = picMod.fillMaxSize(),
                    )
                } else {
                    Box(Modifier.fillMaxSize().background(Color(0xFF151210)))
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithCache {
                        val scrim = Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.56f),
                            0.35f to Color.Black.copy(alpha = 0.18f),
                            0.68f to Color.Black.copy(alpha = 0.45f),
                            1f to Color.Black.copy(alpha = 0.90f),
                        )
                        onDrawBehind { drawRect(scrim) }
                    },
            )
        },
    ) { landscape, _, _ ->
        val insets = styleInsets(landscape)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = insets.start + 18.dp,
                    end = insets.end + 18.dp,
                    top = insets.top + 14.dp,
                    bottom = insets.bottom + 14.dp,
                ),
        ) {
            // SoundCloud iconic black-boxed editorial Title & Artist stickers at top-left
            Row(
                verticalAlignment = Alignment.Top,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    if (track.artist.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color.Black.copy(alpha = 0.78f))
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        ) {
                            Text(
                                text = track.artist,
                                color = scOrange,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color.Black.copy(alpha = 0.82f))
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = track.title.ifBlank { "Now Playing" },
                            color = Color.White,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                BrandedIconButton(
                    icon = R.drawable.expand_more,
                    tint = Color.White,
                    size = 24.dp,
                    touchSize = 38.dp,
                    background = Color.Black.copy(alpha = 0.62f),
                    onClick = actions.onClose,
                )
            }

            Spacer(Modifier.weight(1f))

            // Center floating transport over artwork
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(26.dp, Alignment.CenterHorizontally),
                modifier = Modifier.fillMaxWidth(),
            ) {
                BrandedIconButton(
                    icon = R.drawable.skip_previous,
                    tint = Color.White,
                    size = 30.dp,
                    touchSize = 48.dp,
                    background = Color.Black.copy(alpha = 0.52f),
                    enabled = transport.canSkipPrevious,
                    onClick = { connection?.seekToPrevious() },
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(68.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.68f))
                        .border(2.dp, scOrange, CircleShape)
                        .clickable(enabled = !preview) { togglePlayOrRestart(connection, transport) },
                ) {
                    Icon(
                        painter = painterResource(if (transport.isPlaying) R.drawable.pause else R.drawable.play),
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(32.dp),
                    )
                }
                BrandedIconButton(
                    icon = R.drawable.skip_next,
                    tint = Color.White,
                    size = 30.dp,
                    touchSize = 48.dp,
                    background = Color.Black.copy(alpha = 0.52f),
                    enabled = transport.canSkipNext,
                    onClick = { connection?.seekToNext() },
                )
            }

            Spacer(Modifier.weight(0.85f))

            // SoundCloud interactive 44-bar Orange Waveform Scrubber
            SoundCloudWaveformScrubber(
                bars = waveBars,
                position = position,
                durationMs = duration,
                accent = scOrange,
                preview = preview,
            )

            Spacer(Modifier.height(14.dp))

            // Bottom dark glass SoundCloud action bar
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.Black.copy(alpha = 0.62f))
                    .border(0.7.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(16.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                BrandedIconButton(
                    icon = if (track.liked) R.drawable.ic_untitled_heart else R.drawable.ic_untitled_heart_unfill,
                    tint = if (track.liked) scOrange else Color.White.copy(alpha = 0.86f),
                    size = 21.dp,
                    touchSize = 40.dp,
                    onClick = {
                        com.mochyy.mochymusic.ui.holiday.HolidayEngine.onHeartTapped()
                        connection?.toggleLike()
                    },
                )
                BrandedIconButton(
                    icon = R.drawable.shuffle,
                    tint = if (transport.shuffleModeEnabled) scOrange else Color.White.copy(alpha = 0.72f),
                    size = 20.dp,
                    touchSize = 40.dp,
                    onClick = { connection?.toggleShuffle() },
                )
                val repeatIcon = if (transport.repeatMode == Player.REPEAT_MODE_ONE) R.drawable.repeat_one else R.drawable.repeat
                BrandedIconButton(
                    icon = repeatIcon,
                    tint = if (transport.repeatMode != Player.REPEAT_MODE_OFF) scOrange else Color.White.copy(alpha = 0.72f),
                    size = 20.dp,
                    touchSize = 40.dp,
                    onClick = { connection?.toggleRepeat() },
                )
                BrandedIconButton(
                    icon = R.drawable.lyrics,
                    tint = Color.White.copy(alpha = 0.86f),
                    size = 20.dp,
                    touchSize = 40.dp,
                    onClick = { actions.onLyrics?.invoke() },
                )
                BrandedIconButton(
                    icon = R.drawable.queue_music,
                    tint = Color.White.copy(alpha = 0.86f),
                    size = 21.dp,
                    touchSize = 40.dp,
                    onClick = { actions.onQueue?.invoke() },
                )
                BrandedIconButton(
                    icon = R.drawable.more_horiz,
                    tint = Color.White.copy(alpha = 0.86f),
                    size = 21.dp,
                    touchSize = 40.dp,
                    onClick = actions.onOtherMenu,
                )
            }
        }
    }
}

@Composable
private fun SoundCloudWaveformScrubber(
    bars: FloatArray,
    position: LivePosition,
    durationMs: Long,
    accent: Color,
    preview: Boolean,
) {
    val connection = LocalPlayerConnection.current
    val interactive = LocalStyleInteractive.current
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    val playedSec = rememberPlayedSeconds(position)
    val safeDur = durationMs.coerceAtLeast(1L)
    val displayPosMs = if (dragging) (dragFraction * safeDur).toLong() else (playedSec * 1000L).coerceIn(0L, safeDur)

    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        // SoundCloud black time pill
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .background(Color.Black.copy(alpha = 0.82f))
                .padding(horizontal = 10.dp, vertical = 3.dp),
        ) {
            Text(
                text = "${makeTimeString(displayPosMs)}  |  ${makeTimeString(safeDur)}",
                color = Color.White,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        Spacer(Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp)
                .then(
                    if (preview || connection == null) Modifier else Modifier.pointerInput(connection, safeDur, interactive) {
                        whileStyleInteractive(interactive) {
                            detectTapGestures { offset ->
                                val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                connection.seekTo((frac * safeDur).toLong())
                            }
                        }
                    },
                )
                .then(
                    if (preview || connection == null) Modifier else Modifier.pointerInput(connection, safeDur, interactive) {
                        whileStyleInteractive(interactive) {
                            detectHorizontalDragGestures(
                                onDragStart = { offset ->
                                    dragging = true
                                    dragFraction = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                },
                                onHorizontalDrag = { change, _ ->
                                    change.consume()
                                    dragFraction = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                },
                                onDragEnd = {
                                    connection.seekTo((dragFraction * safeDur).toLong())
                                    dragging = false
                                },
                                onDragCancel = { dragging = false },
                            )
                        }
                    },
                )
                .drawBehind {
                    val frac = if (dragging) dragFraction else (position.positionMs().toFloat() / safeDur.toFloat()).coerceIn(0f, 1f)
                    val count = bars.size
                    val step = size.width / count
                    val barW = (step * 0.62f).coerceAtLeast(2f)
                    val baselineY = size.height * 0.68f
                    val upperMaxH = size.height * 0.64f
                    val lowerMaxH = size.height * 0.28f
                    val splitX = size.width * frac
                    for (i in 0 until count) {
                        val x = i * step + (step - barW) / 2f
                        val played = (x + barW * 0.5f) <= splitX
                        val topH = upperMaxH * bars[i]
                        val botH = lowerMaxH * bars[i]
                        val upperColor = if (played) accent else Color.White.copy(alpha = 0.84f)
                        val lowerColor = if (played) accent.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.34f)
                        drawLine(
                            color = upperColor,
                            start = Offset(x + barW / 2f, baselineY - 1.dp.toPx()),
                            end = Offset(x + barW / 2f, baselineY - topH),
                            strokeWidth = barW,
                            cap = StrokeCap.Butt,
                        )
                        drawLine(
                            color = lowerColor,
                            start = Offset(x + barW / 2f, baselineY + 1.dp.toPx()),
                            end = Offset(x + barW / 2f, baselineY + botH),
                            strokeWidth = barW,
                            cap = StrokeCap.Butt,
                        )
                    }
                },
        )
    }
}

// ============================================================================================
// 5. TIDAL HIFI STUDIO PLAYER STYLE
// ============================================================================================

@Composable
internal fun TidalHiFiPlayerStyle(actions: StyleActions, modifier: Modifier, preview: Boolean) {
    val connection = LocalPlayerConnection.current
    val tones = rememberStyleTones()
    val seed = LocalArtworkColor.current
    val (track, transport) = rememberBrandedState()
    val position = rememberLivePosition(animated = !preview, preview = preview)
    val duration = rememberDurationMs()
    val carousel = rememberStyleCarousel(preview)
    val streamTag = rememberStreamTag(track.mediaId)
    val tidalCyan = Color(0xFF00E5FF)
    val tidalGold = Color(0xFFD4AF37)
    val isLossless = streamTag != null && (
        streamTag.contains("FLAC", ignoreCase = true) ||
            streamTag.contains("ALAC", ignoreCase = true) ||
            streamTag.contains("24-bit", ignoreCase = true) ||
            streamTag.contains("PCM", ignoreCase = true)
        )
    val badgeAccent = if (isLossless) tidalGold else tidalCyan

    StyleFrame(
        preview = preview,
        modifier = modifier,
        tones = tones,
        background = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .drawWithCache {
                        val aura = Brush.radialGradient(
                            0f to lerp(seed, tidalCyan, 0.25f).copy(alpha = 0.24f),
                            0.68f to Color.Black.copy(alpha = 0.92f),
                            1f to Color.Black,
                            center = Offset(size.width * 0.5f, size.height * 0.26f),
                            radius = size.maxDimension * 0.72f,
                        )
                        onDrawBehind { drawRect(aura) }
                    },
            )
        },
    ) { landscape, _, _ ->
        val insets = styleInsets(landscape)
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = insets.start + 22.dp,
                    end = insets.end + 22.dp,
                    top = insets.top + 8.dp,
                    bottom = insets.bottom + 14.dp,
                ),
        ) {
            // TIDAL Top Bar
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                BrandedIconButton(
                    icon = R.drawable.expand_more,
                    tint = Color.White,
                    size = 24.dp,
                    touchSize = 40.dp,
                    onClick = actions.onClose,
                )
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = "PLAYING FROM",
                        color = Color.White.copy(alpha = 0.52f),
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.4.sp,
                    )
                    Text(
                        text = track.album.ifBlank { "TIDAL HiFi" },
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BrandedIconButton(
                    icon = R.drawable.more_horiz,
                    tint = Color.White,
                    size = 22.dp,
                    touchSize = 40.dp,
                    onClick = actions.onOtherMenu,
                )
            }

            Spacer(Modifier.weight(0.50f))

            // Sharp-cornered studio editorial cover art with hairline border
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 350.dp)
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xFF0E0E10))
                    .border(0.75.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(6.dp)),
            ) {
                CarouselPictures(
                    carousel = carousel,
                    fallbackUrl = track.thumbnailUrl?.resize(800, 800),
                    modifier = Modifier.fillMaxSize(),
                ) { url, picMod ->
                    if (url != null) {
                        AsyncImage(
                            model = url.resize(800, 800),
                            contentDescription = track.title,
                            contentScale = ContentScale.Crop,
                            modifier = picMod.fillMaxSize(),
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // Iconic TIDAL MAX / HIGH Hi-Res audio quality pill
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(badgeAccent.copy(alpha = 0.14f))
                    .border(0.9.dp, badgeAccent.copy(alpha = 0.72f), RoundedCornerShape(4.dp))
                    .clickable(enabled = !preview) { actions.onOpenSheet?.invoke(SheetKind.StreamInfo) }
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(
                    text = if (isLossless) "MAX" else "HIGH",
                    color = badgeAccent,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.sp,
                )
                if (!streamTag.isNullOrBlank()) {
                    Text(
                        text = "·  $streamTag",
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }

            Spacer(Modifier.weight(0.50f))

            // Title + Artist + Heart
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title.ifBlank { "Now Playing" },
                        color = Color.White,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = track.artist,
                        color = Color.White.copy(alpha = 0.66f),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(10.dp))
                BrandedIconButton(
                    icon = if (track.liked) R.drawable.ic_untitled_heart else R.drawable.ic_untitled_heart_unfill,
                    tint = if (track.liked) tidalCyan else Color.White.copy(alpha = 0.82f),
                    size = 22.dp,
                    touchSize = 40.dp,
                    onClick = {
                        com.mochyy.mochymusic.ui.holiday.HolidayEngine.onHeartTapped()
                        connection?.toggleLike()
                    },
                )
            }

            Spacer(Modifier.height(14.dp))

            // Precision hairline cyan scrubber
            BrandedScrubber(
                position = position,
                durationMs = duration,
                preview = preview,
                trackHeight = 2.5.dp,
                activeColor = tidalCyan,
                inactiveColor = Color.White.copy(alpha = 0.18f),
                thumbRadius = 5.dp,
            )

            Spacer(Modifier.height(14.dp))

            // Studio 5-button Transport
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                BrandedIconButton(
                    icon = R.drawable.shuffle,
                    tint = if (transport.shuffleModeEnabled) tidalCyan else Color.White.copy(alpha = 0.56f),
                    size = 20.dp,
                    touchSize = 40.dp,
                    onClick = { connection?.toggleShuffle() },
                )
                BrandedIconButton(
                    icon = R.drawable.skip_previous,
                    tint = Color.White,
                    size = 30.dp,
                    touchSize = 46.dp,
                    enabled = transport.canSkipPrevious,
                    onClick = { connection?.seekToPrevious() },
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(60.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .clickable(enabled = !preview) { togglePlayOrRestart(connection, transport) },
                ) {
                    Icon(
                        painter = painterResource(if (transport.isPlaying) R.drawable.pause else R.drawable.play),
                        contentDescription = null,
                        tint = Color.Black,
                        modifier = Modifier.size(28.dp),
                    )
                }
                BrandedIconButton(
                    icon = R.drawable.skip_next,
                    tint = Color.White,
                    size = 30.dp,
                    touchSize = 46.dp,
                    enabled = transport.canSkipNext,
                    onClick = { connection?.seekToNext() },
                )
                val repeatIcon = if (transport.repeatMode == Player.REPEAT_MODE_ONE) R.drawable.repeat_one else R.drawable.repeat
                BrandedIconButton(
                    icon = repeatIcon,
                    tint = if (transport.repeatMode != Player.REPEAT_MODE_OFF) tidalCyan else Color.White.copy(alpha = 0.56f),
                    size = 20.dp,
                    touchSize = 40.dp,
                    onClick = { connection?.toggleRepeat() },
                )
            }

            Spacer(Modifier.height(14.dp))

            // Studio bottom utility row: Lyrics · Equalizer · Output · Queue
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
                modifier = Modifier.fillMaxWidth(),
            ) {
                BrandedIconButton(
                    icon = R.drawable.lyrics,
                    tint = Color.White.copy(alpha = 0.72f),
                    size = 20.dp,
                    touchSize = 40.dp,
                    onClick = { actions.onLyrics?.invoke() },
                )
                BrandedIconButton(
                    icon = R.drawable.equalizer,
                    tint = Color.White.copy(alpha = 0.72f),
                    size = 20.dp,
                    touchSize = 40.dp,
                    onClick = { actions.onEqualizer?.invoke() ?: actions.onOtherMenu() },
                )
                BrandedIconButton(
                    icon = R.drawable.cast,
                    tint = Color.White.copy(alpha = 0.72f),
                    size = 20.dp,
                    touchSize = 40.dp,
                    onClick = { actions.onOpenSheet?.invoke(SheetKind.Output) ?: actions.onOtherMenu() },
                )
                BrandedIconButton(
                    icon = R.drawable.queue_music,
                    tint = Color.White.copy(alpha = 0.72f),
                    size = 20.dp,
                    touchSize = 40.dp,
                    onClick = { actions.onQueue?.invoke() },
                )
            }
        }
    }
}
