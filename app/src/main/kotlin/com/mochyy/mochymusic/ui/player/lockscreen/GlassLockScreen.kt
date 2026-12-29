// GlassLockScreen.kt
// Pearmochy-inspired frosted liquid glass lock screen rendered strictly in Mochy's monochrome OLED design language:
// full-bleed ambient artwork with seamless progressive top/bottom blur melt, centered lock glyph + bold clock/date,
// floating frosted glass media card (title, artist, like, interactive scrubber + timestamps, transport row),
// and circular frosted quick-action pills (flashlight & unlock).

package com.mochyy.mochymusic.ui.player.lockscreen

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.ui.component.BlurDirection
import com.mochyy.mochymusic.ui.component.ChromeSurface
import com.mochyy.mochymusic.ui.component.GlassPillBackground
import com.mochyy.mochymusic.ui.component.GlassState
import com.mochyy.mochymusic.ui.component.LiquidSurface
import com.mochyy.mochymusic.ui.component.LocalBlurQuality
import com.mochyy.mochymusic.ui.component.glassRoot
import com.mochyy.mochymusic.ui.component.liquidPress
import com.mochyy.mochymusic.ui.component.rememberGlassBlurAvailable
import com.mochyy.mochymusic.ui.component.rememberLiquidTouch
import com.mochyy.mochymusic.ui.component.rememberSurfaceGlass
import com.mochyy.mochymusic.ui.component.touchLight
import com.mochyy.mochymusic.modules.skin.ActiveSkin
import com.mochyy.mochymusic.ui.motion.spring
import com.mochyy.mochymusic.ui.motion.tween
import com.mochyy.mochymusic.ui.player.flagship.BlurredCoverPicture
import com.mochyy.mochymusic.ui.player.models.TrackInfo
import com.mochyy.mochymusic.ui.player.studio.inert
import com.mochyy.mochymusic.ui.player.styles.LivePosition
import com.mochyy.mochymusic.ui.player.styles.rememberDurationMs
import com.mochyy.mochymusic.ui.player.styles.rememberLivePosition
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.ui.utils.resize
import com.mochyy.mochymusic.ui.utils.stableStatusBars
import kotlin.math.roundToInt

private val GlassCardCorner = 30.dp

@Composable
fun GlassLockScreen(
    modifier: Modifier = Modifier,
    preview: Boolean = false,
    onUnlock: () -> Unit = {},
) {
    val live = !preview
    val context = LocalContext.current
    val connection = LocalPlayerConnection.current
    val track = connection?.uiState?.trackInfo?.collectAsState()?.value ?: TrackInfo()
    val transport = connection?.uiState?.transportState?.collectAsState()?.value
    val isPlaying = transport?.isPlaying ?: false
    val playbackState = transport?.playbackState ?: 0
    val canSkipPrevious = transport?.canSkipPrevious ?: true
    val canSkipNext = transport?.canSkipNext ?: true

    val position = rememberLivePosition(preview = preview)
    val duration = rememberDurationMs()
    val time = rememberLockScreenTime(live)

    val glassState = remember { GlassState() }
    val blurAvailable = live && rememberGlassBlurAvailable()
    val lookGlass = if (blurAvailable) rememberSurfaceGlass(ChromeSurface.Popup) else null
    val smooth = Build.VERSION.SDK_INT >= 33 && LocalBlurQuality.current.growsBlur
    val preApi31 = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && Build.VERSION.SDK_INT < Build.VERSION_CODES.S
    val density = LocalDensity.current
    val statusTop = WindowInsets.stableStatusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    // flashlight state for the bottom-left frosted pill (gracefully disabled when device has no flash or in preview)
    var torchOn by remember { mutableStateOf(false) }
    val torchCameraId = remember(context, live) {
        if (!live) null else findBackTorchCameraId(context)
    }
    DisposableEffect(torchCameraId) {
        onDispose {
            if (torchOn && torchCameraId != null) {
                setTorchSafely(context, torchCameraId, false)
            }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0A0A0C))
            .then(if (preview) Modifier.inert() else Modifier),
    ) {
        val w = maxWidth
        val h = maxHeight
        val coverSize = minOf(w, h * 0.56f)
        val coverTop = (h * 0.11f).coerceAtLeast(statusTop + 44.dp)
        val coverBottom = coverTop + coverSize
        val overlap = coverSize * 0.24f
        val artworkUrl = track.thumbnailUrl

        // ambient backdrop captured by glassState so the floating glass card & pills refract the actual album art behind them
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (blurAvailable) Modifier.glassRoot(glassState) else Modifier),
        ) {
            if (artworkUrl != null) {
                BlurredCoverPicture(
                    url = artworkUrl,
                    modifier = Modifier.fillMaxSize(),
                )
                BlurredCoverPicture(
                    url = artworkUrl,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(coverTop + overlap)
                        .align(Alignment.TopCenter)
                        .glassSoftBottomFade()
                        .graphicsLayer { scaleY = -1f },
                )
                BlurredCoverPicture(
                    url = artworkUrl,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height((h - coverBottom + overlap).coerceAtLeast(1.dp))
                        .offset(y = coverBottom - overlap)
                        .glassSoftTopFade()
                        .graphicsLayer { scaleY = -1f },
                )
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(artworkUrl.resize(900, 900))
                        .build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(coverSize)
                        .align(Alignment.TopCenter)
                        .offset(y = coverTop)
                        .glassCoverVerticalFade(),
                )
            }
        }

        // progressive blur bands melting the artwork smoothly behind the clock and below the card
        if (blurAvailable && artworkUrl != null) {
            val topBlurHeight = coverTop + coverSize * 0.28f
            val bottomBlurTop = (coverBottom - coverSize * 0.30f).coerceAtLeast(0.dp)
            val bottomBlurHeight = (h - bottomBlurTop + 16.dp).coerceAtLeast(1.dp)
            val topRadiusPx = with(density) { 34.dp.toPx() }
            val bottomRadiusPx = with(density) { 44.dp.toPx() }

            GlassPillBackground(
                state = glassState,
                blurRadius = { topRadiusPx },
                tileMode = android.graphics.Shader.TileMode.CLAMP,
                mask = if (smooth) GlassTopProgressiveMask else GlassTopFlatMask,
                progressive = if (smooth || preApi31) BlurDirection.BottomToTop else null,
                progressiveRamp = 0.50f,
                fallbackMaskMode = 2,
                fallbackMaskParam = 0.08f,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(topBlurHeight)
                    .align(Alignment.TopCenter),
            )
            GlassPillBackground(
                state = glassState,
                blurRadius = { bottomRadiusPx },
                tileMode = android.graphics.Shader.TileMode.CLAMP,
                mask = if (smooth) GlassBottomProgressiveMask else GlassBottomFlatMask,
                progressive = if (smooth || preApi31) BlurDirection.TopToBottom else null,
                progressiveRamp = 0.28f,
                fallbackMaskMode = 1,
                fallbackMaskParam = 0.08f,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(bottomBlurHeight)
                    .offset { IntOffset(0, bottomBlurTop.toPx().roundToInt()) },
            )
        }

        // clean contrast scrims for legibility over bright album art
        Spacer(
            modifier = Modifier
                .fillMaxWidth()
                .height(coverTop + 44.dp)
                .align(Alignment.TopCenter)
                .drawWithCache {
                    val topScrim = Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.42f),
                        0.62f to Color.Black.copy(alpha = 0.16f),
                        1f to Color.Transparent,
                    )
                    onDrawBehind { drawRect(topScrim) }
                },
        )
        Spacer(
            modifier = Modifier
                .fillMaxWidth()
                .height((h * 0.48f).coerceAtLeast(180.dp))
                .align(Alignment.BottomCenter)
                .drawWithCache {
                    val bottomScrim = Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.38f to Color.Black.copy(alpha = 0.26f),
                        1f to Color.Black.copy(alpha = 0.58f),
                    )
                    onDrawBehind { drawRect(bottomScrim) }
                },
        )

        // centered top lock icon + bold Pearmochy-proportioned clock & date
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = statusTop + 14.dp),
        ) {
            val shadow = remember {
                Shadow(color = Color.Black.copy(alpha = 0.35f), offset = Offset(0f, 1.5f), blurRadius = 8f)
            }
            Icon(
                painter = painterResource(R.drawable.lock),
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.90f),
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.height(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = time.time,
                    style = TextStyle(
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 22.sp,
                        letterSpacing = (-0.025).em,
                        color = Color.White,
                        shadow = shadow,
                    ),
                )
                Text(
                    text = time.day,
                    style = TextStyle(
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 20.sp,
                        letterSpacing = (-0.02).em,
                        color = Color.White.copy(alpha = 0.80f),
                        shadow = shadow,
                    ),
                )
            }
        }

        // floating frosted liquid-glass media card + circular quick action pills anchored at the bottom
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = navBottom + 24.dp),
        ) {
            val cardCornerPx = with(density) { GlassCardCorner.toPx() }
            val cardBlurPx = with(density) { 24.dp.toPx() }
            val cardShape = RoundedCornerShape(GlassCardCorner)
            val cardUsesOpticalGlass = blurAvailable && lookGlass != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(cardShape)
                    .then(
                        if (cardUsesOpticalGlass) Modifier else Modifier
                            .background(Color(0x46141416))
                            .border(
                                width = 0.8.dp,
                                brush = Brush.linearGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = 0.34f),
                                        Color.White.copy(alpha = 0.12f),
                                        Color.White.copy(alpha = 0.22f),
                                    ),
                                ),
                                shape = cardShape,
                            ),
                    ),
            ) {
                if (blurAvailable) {
                    if (cardUsesOpticalGlass && lookGlass != null) {
                        LiquidSurface(
                            state = glassState,
                            glass = lookGlass,
                            surface = ChromeSurface.Popup,
                            corner = { cardCornerPx },
                            blurDp = lookGlass.blurDp.coerceIn(6f, 24f),
                            modifier = Modifier.matchParentSize(),
                        )
                    } else {
                        GlassPillBackground(
                            state = glassState,
                            blurRadius = { cardBlurPx },
                            tint = Color(0x4A141416),
                            bleed = true,
                            modifier = Modifier.matchParentSize(),
                        )
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                ) {
                    // top row: centered title + artist with subtle like pill on the right
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Spacer(Modifier.width(34.dp))
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = track.title.ifBlank { "Mochy" },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                                style = TextStyle(
                                    fontFamily = InterFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    letterSpacing = (-0.02).em,
                                    color = Color.White,
                                ),
                            )
                            if (track.artist.isNotBlank()) {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = track.artist,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                    style = TextStyle(
                                        fontFamily = InterFontFamily,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 13.sp,
                                        letterSpacing = (-0.01).em,
                                        color = Color.White.copy(alpha = 0.68f),
                                    ),
                                )
                            }
                        }
                        Spacer(Modifier.width(4.dp))
                        GlassLockLikePill(
                            liked = track.liked,
                            enabled = live,
                            onClick = { connection?.toggleLike() },
                        )
                    }

                    Spacer(Modifier.height(12.dp))

                    // interactive frosted scrubber + timestamps
                    GlassLockScrubber(
                        position = position,
                        duration = duration,
                        interactive = live,
                        onSeek = { ms -> connection?.seekTo(ms) },
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Spacer(Modifier.height(10.dp))

                    // centered Mochy animated transport row
                    LockScreenTransportRow(
                        isPlaying = isPlaying,
                        playbackState = playbackState,
                        canSkipPrevious = canSkipPrevious,
                        canSkipNext = canSkipNext,
                        interactive = live,
                        skipWidth = 25.dp,
                        playHeight = 20.dp,
                        spacing = 30.dp,
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            // circular frosted quick-action pills: Flashlight (left) & Unlock (right)
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
            ) {
                GlassActionCircle(
                    active = torchOn,
                    enabled = live && torchCameraId != null,
                    glassState = glassState,
                    blurAvailable = blurAvailable,
                    onClick = {
                        val id = torchCameraId ?: return@GlassActionCircle
                        val next = !torchOn
                        if (setTorchSafely(context, id, next)) {
                            torchOn = next
                        }
                    },
                ) { tint ->
                    FlashlightGlyph(tint = tint, modifier = Modifier.size(18.dp))
                }

                GlassActionCircle(
                    active = false,
                    enabled = live,
                    glassState = glassState,
                    blurAvailable = blurAvailable,
                    onClick = onUnlock,
                ) { tint ->
                    Icon(
                        painter = painterResource(R.drawable.lock_open),
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun GlassLockLikePill(
    liked: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.84f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 700f),
        label = "glassLockLike",
    )
    val bg by animateColorAsState(
        targetValue = if (liked) Color.White else Color.White.copy(alpha = 0.14f),
        animationSpec = tween(180),
        label = "glassLockLikeBg",
    )
    val tint by animateColorAsState(
        targetValue = if (liked) Color(0xFF141416) else Color.White.copy(alpha = 0.85f),
        animationSpec = tween(180),
        label = "glassLockLikeTint",
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(30.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(CircleShape)
            .background(bg)
            .then(
                if (enabled) Modifier.clickable(interactionSource = interaction, indication = null, onClick = onClick)
                else Modifier,
            ),
    ) {
        Icon(
            painter = painterResource(if (liked) R.drawable.ic_untitled_heart else R.drawable.ic_untitled_heart_unfill),
            contentDescription = stringResource(R.string.ps_action_like),
            tint = tint,
            modifier = Modifier.size(15.dp),
        )
    }
}

@Composable
private fun GlassLockScrubber(
    position: LivePosition,
    duration: Long,
    interactive: Boolean,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    val posMs = if (dragging) (dragFraction * duration.coerceAtLeast(0L)).toLong() else position.positionMs()
    val remainingMs = (duration - posMs).coerceAtLeast(0L)

    Column(modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(18.dp)
                .then(
                    if (!interactive) Modifier else Modifier
                        .pointerInput(duration) {
                            detectTapGestures { offset ->
                                if (size.width > 0 && duration > 0L) {
                                    onSeek(((offset.x / size.width).coerceIn(0f, 1f) * duration).toLong())
                                }
                            }
                        }
                        .pointerInput(duration) {
                            detectHorizontalDragGestures(
                                onDragStart = { offset ->
                                    dragging = true
                                    if (size.width > 0) dragFraction = (offset.x / size.width).coerceIn(0f, 1f)
                                },
                                onHorizontalDrag = { change, _ ->
                                    change.consume()
                                    if (size.width > 0) dragFraction = (change.position.x / size.width).coerceIn(0f, 1f)
                                },
                                onDragEnd = {
                                    dragging = false
                                    if (duration > 0L) onSeek((dragFraction * duration).toLong())
                                },
                                onDragCancel = { dragging = false },
                            )
                        },
                )
                .drawBehind {
                    val h = (if (dragging) 7.dp else 4.5.dp).toPx()
                    val top = (size.height - h) / 2f
                    val radius = CornerRadius(h / 2f)
                    val fraction = if (dragging) {
                        dragFraction
                    } else {
                        (position.positionMs().toFloat() / duration.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                    }
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.24f),
                        topLeft = Offset(0f, top),
                        size = Size(size.width, h),
                        cornerRadius = radius,
                    )
                    val fillW = (size.width * fraction).coerceAtLeast(0f)
                    if (fillW > 0f) {
                        drawRoundRect(
                            color = Color.White,
                            topLeft = Offset(0f, top),
                            size = Size(fillW, h),
                            cornerRadius = radius,
                        )
                    }
                },
        )
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = formatGlassLockTime(posMs),
                style = TextStyle(
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 10.5.sp,
                    color = Color.White.copy(alpha = 0.62f),
                ),
            )
            Text(
                text = "-${formatGlassLockTime(remainingMs)}",
                style = TextStyle(
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 10.5.sp,
                    color = Color.White.copy(alpha = 0.62f),
                ),
            )
        }
    }
}

@Composable
private fun GlassActionCircle(
    active: Boolean,
    enabled: Boolean,
    glassState: GlassState,
    blurAvailable: Boolean,
    onClick: () -> Unit,
    icon: @Composable (tint: Color) -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.88f else 1f,
        animationSpec = spring(dampingRatio = 0.56f, stiffness = 620f),
        label = "glassActionCircle",
    )
    val bg by animateColorAsState(
        targetValue = if (active) Color.White else Color(0x4A1A1A1E),
        animationSpec = tween(180),
        label = "glassActionBg",
    )
    val tint by animateColorAsState(
        targetValue = if (active) Color(0xFF101012) else Color.White.copy(alpha = if (enabled) 0.92f else 0.45f),
        animationSpec = tween(180),
        label = "glassActionTint",
    )
    val density = LocalDensity.current
    val blurPx = with(density) { 18.dp.toPx() }
    val buttonGlass = if (blurAvailable && !active) rememberSurfaceGlass(ChromeSurface.Button) else null
    val touch = if (buttonGlass != null && enabled) rememberLiquidTouch() else null
    val usesOptical = buttonGlass != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(46.dp)
            .then(
                if (touch != null) Modifier.liquidPress(touch)
                else Modifier.graphicsLayer { scaleX = scale; scaleY = scale },
            )
            .clip(CircleShape)
            .then(
                if (usesOptical) Modifier else Modifier
                    .background(bg)
                    .border(0.75.dp, Color.White.copy(alpha = if (active) 0.85f else 0.24f), CircleShape),
            )
            .then(
                if (enabled) Modifier.clickable(interactionSource = interaction, indication = null, onClick = onClick)
                else Modifier,
            ),
    ) {
        if (usesOptical && buttonGlass != null) {
            LiquidSurface(
                state = glassState,
                glass = buttonGlass,
                surface = ChromeSurface.Button,
                touch = touch,
                modifier = Modifier.matchParentSize(),
            )
            if (touch != null) {
                Spacer(Modifier.matchParentSize().touchLight(touch, ActiveSkin.press?.light ?: 0.42f))
            }
        } else if (blurAvailable && !active) {
            GlassPillBackground(
                state = glassState,
                blurRadius = { blurPx },
                tint = Color(0x361A1A1E),
                bleed = true,
                modifier = Modifier.matchParentSize(),
            )
        }
        icon(tint)
    }
}

@Composable
private fun FlashlightGlyph(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = 1.6.dp.toPx()
        // torch head
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.24f, h * 0.14f),
            size = Size(w * 0.52f, h * 0.22f),
            cornerRadius = CornerRadius(2.dp.toPx()),
            style = Stroke(stroke),
        )
        // torch body
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.34f, h * 0.36f),
            size = Size(w * 0.32f, h * 0.52f),
            cornerRadius = CornerRadius(2.dp.toPx()),
            style = Stroke(stroke),
        )
        // power dot
        drawLine(
            color = tint,
            start = Offset(w * 0.5f, h * 0.52f),
            end = Offset(w * 0.5f, h * 0.64f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
    }
}

private fun formatGlassLockTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "$min:${sec.toString().padStart(2, '0')}"
}

private fun findBackTorchCameraId(context: Context): String? = runCatching {
    val mgr = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return null
    mgr.cameraIdList.firstOrNull { id ->
        val chars = mgr.getCameraCharacteristics(id)
        val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        val facing = chars.get(CameraCharacteristics.LENS_FACING)
        hasFlash && facing == CameraCharacteristics.LENS_FACING_BACK
    }
}.getOrNull()

private fun setTorchSafely(context: Context, cameraId: String, on: Boolean): Boolean = runCatching {
    val mgr = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return false
    mgr.setTorchMode(cameraId, on)
    true
}.getOrDefault(false)

private fun Modifier.glassCoverVerticalFade(): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithCache {
        val topEdge = 0.22f
        val bottomEdge = 0.26f
        val stops = buildList {
            for (i in 0..8) {
                val t = i / 8f
                val s = t * t * (3f - 2f * t)
                add((t * topEdge) to Color.Black.copy(alpha = s))
            }
            for (i in 0..8) {
                val t = i / 8f
                val s = t * t * (3f - 2f * t)
                add((1f - bottomEdge + t * bottomEdge) to Color.Black.copy(alpha = 1f - s))
            }
        }.toTypedArray()
        val mask = Brush.verticalGradient(*stops)
        onDrawWithContent {
            drawContent()
            drawRect(mask, blendMode = BlendMode.DstIn)
        }
    }

private fun Modifier.glassSoftBottomFade(): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithCache {
        val mask = Brush.verticalGradient(0f to Color.Black, 0.70f to Color.Black, 1f to Color.Transparent)
        onDrawWithContent {
            drawContent()
            drawRect(mask, blendMode = BlendMode.DstIn)
        }
    }

private fun Modifier.glassSoftTopFade(): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithCache {
        val mask = Brush.verticalGradient(0f to Color.Transparent, 0.22f to Color.Black, 1f to Color.Black)
        onDrawWithContent {
            drawContent()
            drawRect(mask, blendMode = BlendMode.DstIn)
        }
    }

private val GlassTopProgressiveMask = Brush.verticalGradient(0f to Color.Black, 0.94f to Color.Black, 1f to Color.Transparent)
private val GlassTopFlatMask = Brush.verticalGradient(
    0f to Color.Black,
    *Array(9) { i ->
        val t = i / 8f
        val s = t * t * (3f - 2f * t)
        (0.45f + t * 0.55f) to Color.Black.copy(alpha = 1f - s)
    },
)
private val GlassBottomProgressiveMask = Brush.verticalGradient(0f to Color.Transparent, 0.05f to Color.Black, 1f to Color.Black)
private val GlassBottomFlatMask = Brush.verticalGradient(
    *Array(9) { i ->
        val t = i / 8f
        val s = t * t * (3f - 2f * t)
        (t * 0.36f) to Color.Black.copy(alpha = s)
    },
    1f to Color.Black,
)
