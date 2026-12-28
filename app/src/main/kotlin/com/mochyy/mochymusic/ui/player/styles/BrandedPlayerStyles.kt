// BrandedPlayerStyles.kt
// Authentic, fluidly animated full-screen Player Styles for Player Studio ("Kiểu giao diện"):
// Apple Music, Spotify, YouTube Music, SoundCloud, and TIDAL HiFi.

package com.mochyy.mochymusic.ui.player.styles

import android.content.Context
import android.media.AudioManager
import android.provider.Settings
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.Player
import coil3.compose.AsyncImage
import com.mochyy.mochymusic.LocalArtworkColor
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.modules.skin.SheetKind
import com.mochyy.mochymusic.playback.PlayerConnection
import com.mochyy.mochymusic.ui.component.HapticCue
import com.mochyy.mochymusic.ui.component.LocalMochyHaptics
import com.mochyy.mochymusic.ui.component.damageBoundary
import com.mochyy.mochymusic.ui.player.CarouselPictures
import com.mochyy.mochymusic.ui.player.flagship.AmbientBackdrop
import com.mochyy.mochymusic.ui.player.flagship.FollowPicture
import com.mochyy.mochymusic.ui.player.flagship.rememberAmbientColors
import com.mochyy.mochymusic.ui.player.models.TrackInfo
import com.mochyy.mochymusic.ui.player.models.TransportState
import com.mochyy.mochymusic.ui.player.streamBadgeText
import com.mochyy.mochymusic.ui.utils.resize
import com.mochyy.mochymusic.utils.makeTimeString
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

// --------------------------------------------------------------------------------------------
// Shared Motion & State Primitives for All Branded Player Styles
// --------------------------------------------------------------------------------------------

private val EmptyTrackInfoFlow = kotlinx.coroutines.flow.MutableStateFlow(TrackInfo())
private val EmptyTransportStateFlow = kotlinx.coroutines.flow.MutableStateFlow(TransportState())

@Composable
private fun rememberBrandedState(): Pair<TrackInfo, TransportState> {
    val connection = LocalPlayerConnection.current
    val track by (connection?.uiState?.trackInfo ?: EmptyTrackInfoFlow).collectAsState()
    val transport by (connection?.uiState?.transportState ?: EmptyTransportStateFlow).collectAsState()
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

private fun isReducedMotion(context: Context): Boolean = runCatching {
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
}.getOrDefault(false)

/**
 * Battery-safe animation clock in seconds (throttled ~30fps, read strictly in draw/graphicsLayer
 * so it triggers 0 recompositions; auto-pauses when paused, collapsed into MiniPlayer, covered by
 * Lyrics/Queue, in preview, backgrounded, or reduced motion).
 */
@Composable
private fun rememberLiveMotionPhase(active: Boolean): State<Float> {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val showing = rememberStyleShowing()
    val timeSec = remember { mutableFloatStateOf(0f) }

    LaunchedEffect(active, lifecycleOwner, showing) {
        if (!active || isReducedMotion(context)) return@LaunchedEffect
        snapshotFlow {
            showing() &&
                lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        }.collectLatest { running ->
            if (!running) return@collectLatest
            var lastNs = -1L
            var lastEmitNs = 0L
            val stepNs = 32_000_000L
            while (isActive) {
                withFrameNanos { now ->
                    if (lastNs >= 0L && now - lastEmitNs >= stepNs) {
                        val dt = ((now - lastNs) / 1_000_000_000f).coerceIn(0f, 0.05f)
                        timeSec.floatValue = (timeSec.floatValue + dt) % 100f
                        lastEmitNs = now
                    }
                    if (lastNs < 0L) lastEmitNs = now
                    lastNs = now
                }
            }
        }
    }
    return timeSec
}

/**
 * Tactile spring-animated icon button with press-down squash, subtle halo flash,
 * and smooth tint transitions (e.g. Shuffle / Repeat activation).
 */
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
    val haptics = LocalMochyHaptics.current
    val currentOnClick by rememberUpdatedState(onClick)
    var pressed by remember { mutableStateOf(false) }

    val bounce = com.mochyy.mochymusic.ui.utils.AppMotion.effectiveBounceIntensity
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) com.mochyy.mochymusic.ui.utils.AppMotion.effectivePressScale(0.82f, bounce) else 1f,
        animationSpec = spring(
            dampingRatio = bounce.pressReleaseDamping.coerceIn(0.42f, 1f),
            stiffness = bounce.pressReleaseStiffness,
        ),
        label = "brandedBtnScale",
    )
    val pressFlash by animateFloatAsState(
        targetValue = if (pressed) 0.22f else 0f,
        animationSpec = tween(durationMillis = 150),
        label = "brandedBtnFlash",
    )
    val smoothTint by animateColorAsState(
        targetValue = tint,
        animationSpec = tween(durationMillis = 220),
        label = "brandedBtnTint",
    )
    val enabledAlpha by animateFloatAsState(
        targetValue = if (enabled) 1f else 0.34f,
        animationSpec = tween(durationMillis = 200),
        label = "brandedBtnAlpha",
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(touchSize)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
                alpha = enabledAlpha
            }
            .clip(CircleShape)
            .background(background)
            .drawBehind {
                if (pressFlash > 0.005f) {
                    drawCircle(color = Color.White.copy(alpha = pressFlash))
                }
            }
            .pointerInput(enabled, interactive) {
                if (!enabled) return@pointerInput
                whileStyleInteractive(interactive) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        pressed = true
                        val up = waitForUpOrCancellation()
                        pressed = false
                        if (up != null) {
                            haptics.play(HapticCue.TAP)
                            currentOnClick()
                        }
                    }
                }
            },
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = smoothTint,
            modifier = Modifier.size(size),
        )
    }
}

/**
 * Play/Pause primary control with tactile spring squash, smooth Play<->Pause scale+fade morph,
 * and optional breathing accent halo / concentric radar pulse while playing.
 */
@Composable
private fun BrandedPlayButton(
    isPlaying: Boolean,
    preview: Boolean,
    @DrawableRes playIcon: Int,
    @DrawableRes pauseIcon: Int,
    iconTint: Color,
    iconSize: Dp,
    buttonSize: Dp,
    containerColor: Color,
    borderColor: Color = Color.Transparent,
    borderWidth: Dp = 0.dp,
    pulseRingColor: Color = Color.Transparent,
    motionPhase: State<Float>? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactive = LocalStyleInteractive.current
    val haptics = LocalMochyHaptics.current
    val currentOnClick by rememberUpdatedState(onClick)
    var pressed by remember { mutableStateOf(false) }

    val bounce = com.mochyy.mochymusic.ui.utils.AppMotion.effectiveBounceIntensity
    val pressScale by animateFloatAsState(
        targetValue = when {
            pressed -> com.mochyy.mochymusic.ui.utils.AppMotion.effectivePressScale(0.87f, bounce)
            isPlaying -> 1.03f
            else -> 0.98f
        },
        animationSpec = spring(
            dampingRatio = bounce.pressReleaseDamping.coerceIn(0.42f, 1f),
            stiffness = bounce.pressReleaseStiffness,
        ),
        label = "brandedPlayScale",
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(buttonSize + 14.dp)
            .damageBoundary()
            .drawBehind {
                if (pulseRingColor != Color.Transparent && isPlaying && !preview && motionPhase != null) {
                    val t = motionPhase.value
                    val cycle = (t * 0.55f) % 1f
                    val baseR = buttonSize.toPx() * 0.5f
                    val expandedR = baseR + 12.dp.toPx() * cycle
                    val ringAlpha = ((1f - cycle) * 0.55f).coerceIn(0f, 0.55f)
                    drawCircle(
                        color = pulseRingColor.copy(alpha = ringAlpha),
                        radius = expandedR,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx()),
                    )
                    // Soft inner glow breath
                    val glowAlpha = 0.14f + 0.10f * sin(t * 2.4f)
                    drawCircle(
                        color = pulseRingColor.copy(alpha = glowAlpha),
                        radius = baseR + 3.dp.toPx(),
                    )
                }
            },
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(buttonSize)
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                }
                .clip(CircleShape)
                .background(containerColor)
                .then(
                    if (borderWidth > 0.dp && borderColor != Color.Transparent) {
                        Modifier.border(borderWidth, borderColor, CircleShape)
                    } else Modifier,
                )
                .then(
                    if (preview) Modifier else Modifier.pointerInput(interactive) {
                        whileStyleInteractive(interactive) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                pressed = true
                                val up = waitForUpOrCancellation()
                                pressed = false
                                if (up != null) {
                                    haptics.play(HapticCue.CONFIRM)
                                    currentOnClick()
                                }
                            }
                        }
                    },
                ),
        ) {
            AnimatedContent(
                targetState = isPlaying,
                transitionSpec = {
                    (fadeIn(tween(170)) + scaleIn(initialScale = 0.65f, animationSpec = spring(0.65f, Spring.StiffnessMedium))) togetherWith
                        (fadeOut(tween(130)) + scaleOut(targetScale = 0.65f, animationSpec = tween(130)))
                },
                label = "brandedPlayMorph",
            ) { playing ->
                Icon(
                    painter = painterResource(if (playing) pauseIcon else playIcon),
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(iconSize),
                )
            }
        }
    }
}

/**
 * Heart / Star favorite button with celebratory spring pop + expanding burst ring when liked.
 */
@Composable
private fun BrandedLikeButton(
    liked: Boolean,
    @DrawableRes likedIcon: Int,
    @DrawableRes unlikedIcon: Int,
    likedTint: Color,
    unlikedTint: Color,
    size: Dp = 22.dp,
    touchSize: Dp = 40.dp,
    background: Color = Color.Transparent,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val popScale = remember { Animatable(1f) }
    val ringProgress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(liked) {
        if (liked) {
            launch {
                popScale.snapTo(0.72f)
                popScale.animateTo(1.30f, animationSpec = spring(dampingRatio = 0.42f, stiffness = Spring.StiffnessMedium))
                popScale.animateTo(1f, animationSpec = spring(dampingRatio = 0.60f, stiffness = Spring.StiffnessMediumLow))
            }
            launch {
                ringProgress.snapTo(0f)
                ringProgress.animateTo(1f, animationSpec = tween(420, easing = FastOutSlowInEasing))
            }
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.drawBehind {
            val rp = ringProgress.value
            if (rp > 0.01f && rp < 0.99f) {
                val r = (touchSize.toPx() * 0.25f) + (touchSize.toPx() * 0.42f * rp)
                drawCircle(
                    color = likedTint.copy(alpha = (1f - rp) * 0.65f),
                    radius = r,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = (2.2f * (1f - rp) + 0.6f).dp.toPx()),
                )
            }
        },
    ) {
        BrandedIconButton(
            icon = if (liked) likedIcon else unlikedIcon,
            tint = if (liked) likedTint else unlikedTint,
            size = size,
            touchSize = touchSize,
            background = background,
            onClick = {
                scope.launch {
                    popScale.animateTo(0.84f, tween(70))
                    popScale.animateTo(1f, spring(0.55f, Spring.StiffnessMedium))
                }
                onClick()
            },
            modifier = Modifier.graphicsLayer {
                scaleX = popScale.value
                scaleY = popScale.value
            },
        )
    }
}

/**
 * Animated track title & artist block that glides smoothly whenever the song changes.
 */
@Composable
private fun BrandedTrackTitle(
    mediaId: String,
    title: String,
    artist: String,
    titleSize: TextUnit,
    artistSize: TextUnit,
    artistColor: Color,
    artistWeight: FontWeight = FontWeight.Medium,
    spacing: Dp = 2.dp,
    modifier: Modifier = Modifier,
) {
    AnimatedContent(
        targetState = Triple(mediaId, title.ifBlank { "Now Playing" }, artist),
        transitionSpec = {
            (fadeIn(tween(260)) + slideInVertically(tween(280, easing = FastOutSlowInEasing)) { it / 4 }) togetherWith
                (fadeOut(tween(180)) + slideOutVertically(tween(200)) { -it / 5 })
        },
        label = "brandedTrackTitle",
        modifier = modifier,
    ) { (_, t, a) ->
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = t,
                color = Color.White,
                fontSize = titleSize,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(spacing))
            Text(
                text = a,
                color = artistColor,
                fontSize = artistSize,
                fontWeight = artistWeight,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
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
    val haptics = LocalMochyHaptics.current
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

    // Silky spring expansion when finger grabs the scrubber
    val dragBoost by animateFloatAsState(
        targetValue = if (dragging) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMedium),
        label = "scrubberDragBoost",
    )

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
                .damageBoundary()
                .then(
                    if (preview || connection == null) Modifier else Modifier.pointerInput(connection, safeDur, interactive) {
                        whileStyleInteractive(interactive) {
                            detectTapGestures { offset ->
                                haptics.play(HapticCue.TICK)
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
                                    haptics.play(HapticCue.TICK)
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
                    val h = (trackHeight + (3.2f * dragBoost).dp).toPx()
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
                        val r = (thumbRadius + (2.8f * dragBoost).dp).toPx()
                        val cx = fillW.coerceIn(r, (size.width - r).coerceAtLeast(r))
                        if (dragBoost > 0.02f) {
                            drawCircle(
                                color = activeColor.copy(alpha = 0.24f * dragBoost),
                                radius = r + 5.dp.toPx() * dragBoost,
                                center = Offset(cx, cy),
                            )
                        }
                        drawCircle(
                            color = activeColor,
                            radius = r,
                            center = Offset(cx, cy),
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
                color = Color.White.copy(alpha = 0.62f + 0.26f * dragBoost),
                fontSize = 11.5.sp,
                fontWeight = if (dragging) FontWeight.Bold else FontWeight.Medium,
            )
            if (centerBadge != null) centerBadge()
            Text(
                text = rightText,
                color = Color.White.copy(alpha = 0.62f + 0.26f * dragBoost),
                fontSize = 11.5.sp,
                fontWeight = if (dragging) FontWeight.Bold else FontWeight.Medium,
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
    val showing = rememberStyleShowing()
    FollowPicture(ambient, track.thumbnailUrl, animateWhenVisible = { !preview && showing() })
    val motionPhase = rememberLiveMotionPhase(active = !preview && transport.isPlaying)

    val coverScale by animateFloatAsState(
        targetValue = if (transport.isPlaying || preview) 1f else 0.85f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMediumLow),
        label = "appleCoverScale",
    )
    val coverElevation by animateDpAsState(
        targetValue = if (transport.isPlaying || preview) 26.dp else 10.dp,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow),
        label = "appleCoverElevation",
    )

    StyleFrame(
        preview = preview,
        modifier = modifier,
        tones = tones,
        background = {
            // Iconic live swirling Apple Music fluid color mesh backdrop (pauses automatically when collapsed/covered)
            AmbientBackdrop(colors = ambient, time = { motionPhase.value }, modifier = Modifier.fillMaxSize())
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithCache {
                        val wash = Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.14f),
                            0.55f to Color.Black.copy(alpha = 0.28f),
                            1f to Color.Black.copy(alpha = 0.50f),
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
                    .background(Color.White.copy(alpha = 0.38f))
                    .clickable(enabled = !preview) { actions.onClose() },
            )
            Spacer(Modifier.weight(0.55f))

            // Elevated rounded-square Apple Music cover art (springs smaller & flatter when paused)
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
                    .shadow(coverElevation, RoundedCornerShape(14.dp), ambientColor = Color.Black, spotColor = Color.Black)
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

            // Animated Title + Artist + Favorite Star Pop + More (...)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                BrandedTrackTitle(
                    mediaId = track.mediaId,
                    title = track.title,
                    artist = track.artist,
                    titleSize = 21.sp,
                    artistSize = 17.sp,
                    artistColor = Color.White.copy(alpha = 0.72f),
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(10.dp))
                BrandedLikeButton(
                    liked = track.liked,
                    likedIcon = R.drawable.ic_np_star_filled,
                    unlikedIcon = R.drawable.ic_np_star,
                    likedTint = Color(0xFFFA2D48),
                    unlikedTint = Color.White.copy(alpha = 0.90f),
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

            // Apple Music thick glass pill scrubber (springs thicker on drag) + centered Lossless pill
            BrandedScrubber(
                position = position,
                durationMs = duration,
                preview = preview,
                trackHeight = 6.5.dp,
                activeColor = Color.White.copy(alpha = 0.90f),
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

            Spacer(Modifier.height(20.dp))

            // Iconic minimalist 3-button Apple Music transport with spring press & morph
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
                BrandedPlayButton(
                    isPlaying = transport.isPlaying,
                    preview = preview,
                    playIcon = R.drawable.play_applemusic,
                    pauseIcon = R.drawable.pause_applemusic,
                    iconTint = Color.White,
                    iconSize = 44.dp,
                    buttonSize = 64.dp,
                    containerColor = Color.Transparent,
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

            Spacer(Modifier.height(16.dp))

            // Apple Music translucent horizontal volume bar (springs thicker & lifts speaker icons on drag)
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
    var dragging by remember { mutableStateOf(false) }
    var fraction by remember(audioManager) {
        mutableFloatStateOf(
            if (preview || audioManager == null) 0.65f
            else (audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVol).coerceIn(0f, 1f),
        )
    }
    val expand by animateFloatAsState(
        targetValue = if (dragging) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium),
        label = "appleVolExpand",
    )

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
            tint = Color.White.copy(alpha = 0.56f + 0.30f * expand),
            modifier = Modifier
                .size(16.dp)
                .graphicsLayer {
                    val s = 1f + 0.14f * expand * (1f - fraction)
                    scaleX = s
                    scaleY = s
                },
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(24.dp)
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
                            detectHorizontalDragGestures(
                                onDragStart = { offset ->
                                    dragging = true
                                    applyVolume(offset.x / size.width.coerceAtLeast(1))
                                },
                                onHorizontalDrag = { change, _ ->
                                    change.consume()
                                    applyVolume(change.position.x / size.width.coerceAtLeast(1))
                                },
                                onDragEnd = { dragging = false },
                                onDragCancel = { dragging = false },
                            )
                        }
                    },
                )
                .drawBehind {
                    val h = (5.5f + 5.0f * expand).dp.toPx()
                    val cy = size.height / 2f
                    val cr = CornerRadius(h / 2f, h / 2f)
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.22f + 0.08f * expand),
                        topLeft = Offset(0f, cy - h / 2f),
                        size = Size(size.width, h),
                        cornerRadius = cr,
                    )
                    val w = size.width * fraction
                    if (w > 0.5f) {
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.85f + 0.15f * expand),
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
            tint = Color.White.copy(alpha = 0.56f + 0.30f * expand),
            modifier = Modifier
                .size(16.dp)
                .graphicsLayer {
                    val s = 1f + 0.14f * expand * fraction
                    scaleX = s
                    scaleY = s
                },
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

    val animatedSeed by animateColorAsState(
        targetValue = seed,
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "spotifySeed",
    )
    val coverScale by animateFloatAsState(
        targetValue = if (transport.isPlaying || preview) 1f else 0.92f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "spotifyCoverScale",
    )
    val motionPhase = rememberLiveMotionPhase(active = !preview && transport.isPlaying)

    StyleFrame(
        preview = preview,
        modifier = modifier,
        tones = tones,
        background = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithCache {
                        val baseGradient = Brush.verticalGradient(
                            0f to lerp(animatedSeed, Color(0xFF1E2220), 0.30f),
                            0.55f to lerp(animatedSeed, Color(0xFF121212), 0.72f),
                            1f to Color(0xFF121212),
                        )
                        val spotRadius = size.maxDimension * 0.62f
                        val spotBrush = Brush.radialGradient(
                            0f to animatedSeed,
                            1f to Color.Transparent,
                            center = Offset.Zero,
                            radius = spotRadius,
                        )
                        onDrawBehind {
                            val t = motionPhase.value
                            val breath = 0.5f + 0.5f * sin(t * 0.85f)
                            drawRect(baseGradient)
                            // Subtle breathing top radial spotlight (0 allocations per frame)
                            translate(
                                left = size.width * (0.5f + 0.10f * cos(t * 0.45f)),
                                top = size.height * 0.24f,
                            ) {
                                drawCircle(
                                    brush = spotBrush,
                                    radius = spotRadius,
                                    center = Offset.Zero,
                                    alpha = 0.16f + 0.08f * breath,
                                )
                            }
                        }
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
            // Spotify Top Bar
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

            // Elevated rounded-square Spotify cover art with subtle play/pause spring
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 360.dp)
                    .aspectRatio(1f)
                    .graphicsLayer {
                        scaleX = coverScale
                        scaleY = coverScale
                    }
                    .shadow(18.dp, RoundedCornerShape(10.dp), ambientColor = Color.Black, spotColor = Color.Black)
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

            // Animated Title + Artist + Popping Spotify Green Heart
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                BrandedTrackTitle(
                    mediaId = track.mediaId,
                    title = track.title,
                    artist = track.artist,
                    titleSize = 22.sp,
                    artistSize = 15.sp,
                    artistColor = Color.White.copy(alpha = 0.72f),
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(12.dp))
                BrandedLikeButton(
                    liked = track.liked,
                    likedIcon = R.drawable.ic_untitled_heart,
                    unlikedIcon = R.drawable.ic_untitled_heart_unfill,
                    likedTint = spotifyGreen,
                    unlikedTint = Color.White.copy(alpha = 0.85f),
                    size = 24.dp,
                    touchSize = 42.dp,
                    onClick = {
                        com.mochyy.mochymusic.ui.holiday.HolidayEngine.onHeartTapped()
                        connection?.toggleLike()
                    },
                )
            }

            Spacer(Modifier.height(14.dp))

            // Spotify thin white scrubber with spring thumb & glow on drag
            BrandedScrubber(
                position = position,
                durationMs = duration,
                preview = preview,
                trackHeight = 3.5.dp,
                activeColor = Color.White,
                inactiveColor = Color.White.copy(alpha = 0.22f),
                thumbRadius = 6.dp,
            )

            Spacer(Modifier.height(10.dp))

            // Spotify 5-button Transport Row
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
                BrandedPlayButton(
                    isPlaying = transport.isPlaying,
                    preview = preview,
                    playIcon = R.drawable.play,
                    pauseIcon = R.drawable.pause,
                    iconTint = Color(0xFF121212),
                    iconSize = 30.dp,
                    buttonSize = 64.dp,
                    containerColor = Color.White,
                    pulseRingColor = spotifyGreen.copy(alpha = 0.45f),
                    motionPhase = motionPhase,
                    onClick = { togglePlayOrRestart(connection, transport) },
                )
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

            Spacer(Modifier.height(10.dp))

            // Bottom Devices + Share + Queue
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

            // Spotify signature colored Lyrics card peek with smooth color transition & spring press
            val lyricsInteractive = LocalStyleInteractive.current
            var lyricsPressed by remember { mutableStateOf(false) }
            val lyricsScale by animateFloatAsState(
                targetValue = if (lyricsPressed) 0.96f else 1f,
                animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium),
                label = "spotifyLyricsPress",
            )
            val lyricsBg by animateColorAsState(
                targetValue = lerp(animatedSeed, spotifyGreen, 0.25f).copy(alpha = 0.36f),
                animationSpec = tween(550),
                label = "spotifyLyricsBg",
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        scaleX = lyricsScale
                        scaleY = lyricsScale
                    }
                    .clip(RoundedCornerShape(14.dp))
                    .background(lyricsBg)
                    .border(0.7.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(14.dp))
                    .then(
                        if (preview) Modifier else Modifier.pointerInput(lyricsInteractive) {
                            whileStyleInteractive(lyricsInteractive) {
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false)
                                    lyricsPressed = true
                                    val up = waitForUpOrCancellation()
                                    lyricsPressed = false
                                    if (up != null) actions.onLyrics?.invoke()
                                }
                            }
                        },
                    )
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

    val animatedSeed by animateColorAsState(
        targetValue = seed,
        animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing),
        label = "ytSeed",
    )
    val coverScale by animateFloatAsState(
        targetValue = if (transport.isPlaying || preview) 1f else 0.92f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "ytCoverScale",
    )
    val motionPhase = rememberLiveMotionPhase(active = !preview && transport.isPlaying)

    StyleFrame(
        preview = preview,
        modifier = modifier,
        tones = tones,
        background = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithCache {
                        val baseGradient = Brush.verticalGradient(
                            0f to lerp(animatedSeed, Color(0xFF1A1A1A), 0.58f),
                            0.65f to Color(0xFF0A0A0A),
                            1f to Color(0xFF030303),
                        )
                        val topGlow = Brush.verticalGradient(
                            0f to animatedSeed,
                            0.55f to Color.Transparent,
                        )
                        onDrawBehind {
                            val glow = 0.5f + 0.5f * sin(motionPhase.value * 0.75f)
                            drawRect(baseGradient)
                            drawRect(topGlow, alpha = 0.07f * glow)
                        }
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
            // YouTube Music Top Bar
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

            // Cover Art with spring play/pause scale & shadow
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 350.dp)
                    .aspectRatio(1f)
                    .graphicsLayer {
                        scaleX = coverScale
                        scaleY = coverScale
                    }
                    .shadow(18.dp, RoundedCornerShape(12.dp), ambientColor = Color.Black, spotColor = Color.Black)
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

            // Animated Title & Artist
            BrandedTrackTitle(
                mediaId = track.mediaId,
                title = track.title,
                artist = track.artist,
                titleSize = 22.sp,
                artistSize = 15.sp,
                artistColor = Color.White.copy(alpha = 0.72f),
                artistWeight = FontWeight.Normal,
                spacing = 3.dp,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(14.dp))

            // YouTube Music Action Pills row with spring press & pop
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                YtActionPill(
                    icon = if (track.liked) R.drawable.ic_untitled_heart else R.drawable.ic_untitled_heart_unfill,
                    label = if (track.liked) "Liked" else "Like",
                    tint = if (track.liked) Color(0xFFFF0033) else Color.White,
                    popTrigger = track.liked,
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

            Spacer(Modifier.height(8.dp))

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
                BrandedPlayButton(
                    isPlaying = transport.isPlaying,
                    preview = preview,
                    playIcon = R.drawable.play,
                    pauseIcon = R.drawable.pause,
                    iconTint = Color.Black,
                    iconSize = 30.dp,
                    buttonSize = 66.dp,
                    containerColor = Color.White,
                    pulseRingColor = Color.White.copy(alpha = 0.35f),
                    motionPhase = motionPhase,
                    onClick = { togglePlayOrRestart(connection, transport) },
                )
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

            Spacer(Modifier.height(12.dp))

            // YouTube Music iconic 3-tab footer: UP NEXT · LYRICS · MORE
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
    popTrigger: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactive = LocalStyleInteractive.current
    val haptics = LocalMochyHaptics.current
    val currentOnClick by rememberUpdatedState(onClick)
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.91f else 1f,
        animationSpec = spring(dampingRatio = 0.58f, stiffness = Spring.StiffnessMedium),
        label = "ytPillScale",
    )
    val smoothTint by animateColorAsState(
        targetValue = tint,
        animationSpec = tween(220),
        label = "ytPillTint",
    )
    val iconPop = remember { Animatable(1f) }
    LaunchedEffect(popTrigger) {
        if (popTrigger) {
            iconPop.snapTo(0.75f)
            iconPop.animateTo(1.32f, spring(0.45f, Spring.StiffnessMedium))
            iconPop.animateTo(1f, spring(0.65f, Spring.StiffnessMediumLow))
        }
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier
            .height(34.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = if (pressed) 0.22f else 0.12f))
            .pointerInput(interactive) {
                whileStyleInteractive(interactive) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        pressed = true
                        val up = waitForUpOrCancellation()
                        pressed = false
                        if (up != null) {
                            haptics.play(HapticCue.TAP)
                            currentOnClick()
                        }
                    }
                }
            }
            .padding(horizontal = 10.dp),
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = smoothTint,
            modifier = Modifier
                .size(16.dp)
                .graphicsLayer {
                    scaleX = iconPop.value
                    scaleY = iconPop.value
                },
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
    val motionPhase = rememberLiveMotionPhase(active = !preview && transport.isPlaying)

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
            // Iconic SoundCloud full-bleed artwork with subtle Ken Burns slow breathing zoom while playing
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val t = motionPhase.value
                        val zoom = if (!preview && transport.isPlaying) 1.035f + 0.032f * sin(t * 0.42f) else 1.0f
                        scaleX = zoom
                        scaleY = zoom
                        translationX = if (!preview && transport.isPlaying) sin(t * 0.28f) * 6.dp.toPx() else 0f
                    },
            ) {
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
            // Animated SoundCloud black-boxed editorial Title & Artist stickers at top-left
            Row(
                verticalAlignment = Alignment.Top,
                modifier = Modifier.fillMaxWidth(),
            ) {
                AnimatedContent(
                    targetState = Triple(track.mediaId, track.artist, track.title.ifBlank { "Now Playing" }),
                    transitionSpec = {
                        (fadeIn(tween(260)) + slideInVertically(tween(280, easing = FastOutSlowInEasing)) { -it / 3 }) togetherWith
                            (fadeOut(tween(180)) + slideOutVertically(tween(180)) { it / 4 })
                    },
                    label = "scEditorialHeader",
                    modifier = Modifier.weight(1f),
                ) { (_, artist, title) ->
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        if (artist.isNotBlank()) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Color.Black.copy(alpha = 0.78f))
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                            ) {
                                Text(
                                    text = artist,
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
                                text = title,
                                color = Color.White,
                                fontSize = 19.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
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

            // Center floating transport with live concentric SoundCloud orange pulse ring
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(22.dp, Alignment.CenterHorizontally),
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
                BrandedPlayButton(
                    isPlaying = transport.isPlaying,
                    preview = preview,
                    playIcon = R.drawable.play,
                    pauseIcon = R.drawable.pause,
                    iconTint = Color.White,
                    iconSize = 32.dp,
                    buttonSize = 68.dp,
                    containerColor = Color.Black.copy(alpha = 0.70f),
                    borderColor = scOrange,
                    borderWidth = 2.dp,
                    pulseRingColor = scOrange,
                    motionPhase = motionPhase,
                    onClick = { togglePlayOrRestart(connection, transport) },
                )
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

            // SoundCloud LIVE animated 44-bar Orange Waveform Scrubber
            SoundCloudWaveformScrubber(
                bars = waveBars,
                position = position,
                durationMs = duration,
                accent = scOrange,
                isPlaying = transport.isPlaying,
                motionPhase = motionPhase,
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
                BrandedLikeButton(
                    liked = track.liked,
                    likedIcon = R.drawable.ic_untitled_heart,
                    unlikedIcon = R.drawable.ic_untitled_heart_unfill,
                    likedTint = scOrange,
                    unlikedTint = Color.White.copy(alpha = 0.86f),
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
    isPlaying: Boolean,
    motionPhase: State<Float>,
    preview: Boolean,
) {
    val connection = LocalPlayerConnection.current
    val interactive = LocalStyleInteractive.current
    val haptics = LocalMochyHaptics.current
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    val playedSec = rememberPlayedSeconds(position)
    val safeDur = durationMs.coerceAtLeast(1L)
    val displayPosMs = if (dragging) (dragFraction * safeDur).toLong() else (playedSec * 1000L).coerceIn(0L, safeDur)

    val dragExpand by animateFloatAsState(
        targetValue = if (dragging) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium),
        label = "scWaveDrag",
    )

    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        // SoundCloud black time pill (lifts subtly when scrubbing)
        Box(
            modifier = Modifier
                .graphicsLayer {
                    val s = 1f + 0.08f * dragExpand
                    scaleX = s
                    scaleY = s
                }
                .clip(RoundedCornerShape(4.dp))
                .background(Color.Black.copy(alpha = 0.82f))
                .padding(horizontal = 10.dp, vertical = 3.dp),
        ) {
            Text(
                text = "${makeTimeString(displayPosMs)}  |  ${makeTimeString(safeDur)}",
                color = if (dragging) accent else Color.White,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        Spacer(Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(70.dp)
                .damageBoundary()
                .then(
                    if (preview || connection == null) Modifier else Modifier.pointerInput(connection, safeDur, interactive) {
                        whileStyleInteractive(interactive) {
                            detectTapGestures { offset ->
                                haptics.play(HapticCue.TICK)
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
                                    haptics.play(HapticCue.TICK)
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
                    val t = motionPhase.value
                    val count = bars.size
                    val step = size.width / count
                    val barW = (step * 0.62f).coerceAtLeast(2f)
                    val baselineY = size.height * 0.68f
                    val upperMaxH = size.height * 0.64f
                    val lowerMaxH = size.height * 0.28f
                    val splitX = size.width * frac
                    val activeBarIdx = frac * count

                    for (i in 0 until count) {
                        val x = i * step + (step - barW) / 2f
                        val played = (x + barW * 0.5f) <= splitX
                        val distToHead = abs(i - activeBarIdx)
                        // Live groove ripple around the active playhead when playing
                        val liveBounce = if (isPlaying && !preview && distToHead < 6f) {
                            val proximity = (1f - distToHead / 6f)
                            1f + 0.26f * proximity * (0.5f + 0.5f * sin(t * 7.2f + i * 0.9f))
                        } else if (isPlaying && !preview) {
                            1f + 0.05f * sin(t * 3.4f + i * 0.65f)
                        } else 1f
                        // Finger-proximity magnification while dragging
                        val scrubBoost = if (dragExpand > 0.01f && distToHead < 4.5f) {
                            1f + 0.28f * dragExpand * (1f - distToHead / 4.5f)
                        } else 1f

                        val scale = (bars[i] * liveBounce * scrubBoost).coerceIn(0.14f, 1.05f)
                        val topH = upperMaxH * scale
                        val botH = lowerMaxH * scale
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
                    // Glowing vertical playhead line when scrubbing
                    if (dragExpand > 0.02f) {
                        drawLine(
                            color = Color.White.copy(alpha = 0.9f * dragExpand),
                            start = Offset(splitX, 2.dp.toPx()),
                            end = Offset(splitX, size.height - 2.dp.toPx()),
                            strokeWidth = 2.dp.toPx(),
                            cap = StrokeCap.Round,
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
    val badgeAccent by animateColorAsState(
        targetValue = if (isLossless) tidalGold else tidalCyan,
        animationSpec = tween(420),
        label = "tidalBadgeColor",
    )
    val animatedSeed by animateColorAsState(
        targetValue = seed,
        animationSpec = tween(650, easing = FastOutSlowInEasing),
        label = "tidalSeed",
    )
    val coverScale by animateFloatAsState(
        targetValue = if (transport.isPlaying || preview) 1f else 0.93f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "tidalCoverScale",
    )
    val motionPhase = rememberLiveMotionPhase(active = !preview && transport.isPlaying)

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
                        val auraRadius = size.maxDimension * 0.72f
                        val auraTint = lerp(animatedSeed, tidalCyan, 0.25f)
                        val auraBrush = Brush.radialGradient(
                            0f to auraTint,
                            0.68f to auraTint.copy(alpha = 0.06f),
                            1f to Color.Transparent,
                            center = Offset.Zero,
                            radius = auraRadius,
                        )
                        onDrawBehind {
                            val t = motionPhase.value
                            val breath = 0.5f + 0.5f * sin(t * 0.9f)
                            val cx = size.width * (0.5f + 0.08f * cos(t * 0.4f))
                            val cy = size.height * (0.26f + 0.03f * sin(t * 0.6f))
                            translate(left = cx, top = cy) {
                                drawCircle(
                                    brush = auraBrush,
                                    radius = auraRadius,
                                    center = Offset.Zero,
                                    alpha = 0.22f + 0.12f * breath,
                                )
                            }
                        }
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

            // Sharp-cornered studio editorial cover art with spring scale & hairline glow border
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 350.dp)
                    .aspectRatio(1f)
                    .graphicsLayer {
                        scaleX = coverScale
                        scaleY = coverScale
                    }
                    .shadow(20.dp, RoundedCornerShape(6.dp), ambientColor = Color.Black, spotColor = Color.Black)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xFF0E0E10))
                    .border(0.75.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(6.dp)),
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

            // Iconic TIDAL MAX / HIGH Hi-Res audio quality pill with metallic sweep shimmer while playing
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(badgeAccent.copy(alpha = 0.14f))
                    .drawWithCache {
                        val band = (size.width * 0.35f).coerceAtLeast(1f)
                        val shimmerBrush = Brush.horizontalGradient(
                            0f to Color.Transparent,
                            0.5f to badgeAccent.copy(alpha = 0.32f),
                            1f to Color.Transparent,
                            startX = -band,
                            endX = band,
                        )
                        onDrawWithContent {
                            drawContent()
                            if (transport.isPlaying && !preview) {
                                val sweep = ((motionPhase.value * 0.45f) % 1.8f) - 0.4f
                                if (sweep in -0.3f..1.3f) {
                                    translate(left = size.width * sweep, top = 0f) {
                                        drawRect(
                                            brush = shimmerBrush,
                                            topLeft = Offset(-band, 0f),
                                            size = Size(band * 2f, size.height),
                                        )
                                    }
                                }
                            }
                        }
                    }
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

            // Animated Title + Artist + Popping Cyan Heart
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                BrandedTrackTitle(
                    mediaId = track.mediaId,
                    title = track.title,
                    artist = track.artist,
                    titleSize = 21.sp,
                    artistSize = 15.sp,
                    artistColor = Color.White.copy(alpha = 0.66f),
                    artistWeight = FontWeight.Normal,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(10.dp))
                BrandedLikeButton(
                    liked = track.liked,
                    likedIcon = R.drawable.ic_untitled_heart,
                    unlikedIcon = R.drawable.ic_untitled_heart_unfill,
                    likedTint = tidalCyan,
                    unlikedTint = Color.White.copy(alpha = 0.82f),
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

            Spacer(Modifier.height(10.dp))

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
                BrandedPlayButton(
                    isPlaying = transport.isPlaying,
                    preview = preview,
                    playIcon = R.drawable.play,
                    pauseIcon = R.drawable.pause,
                    iconTint = Color.Black,
                    iconSize = 28.dp,
                    buttonSize = 60.dp,
                    containerColor = Color.White,
                    pulseRingColor = tidalCyan.copy(alpha = 0.45f),
                    motionPhase = motionPhase,
                    onClick = { togglePlayOrRestart(connection, transport) },
                )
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

            Spacer(Modifier.height(10.dp))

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
