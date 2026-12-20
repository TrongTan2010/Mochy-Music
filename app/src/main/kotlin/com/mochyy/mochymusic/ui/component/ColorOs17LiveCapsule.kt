// ColorOS 17 Live Capsule scroll-collapsed row for the built-in phone navigation bar

package com.mochyy.mochymusic.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.compose.rememberAsyncImagePainter
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.models.MediaMetadata
import com.mochyy.mochymusic.ui.player.PlaybackClock
import com.mochyy.mochymusic.ui.screens.Screens
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.ui.utils.resize
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private val EmptyLiveMetaFlow = MutableStateFlow<MediaMetadata?>(null)
private val EmptyLiveBoolFlow = MutableStateFlow(false)

private val LiveCapsuleSpring = spring<Float>(
    dampingRatio = Spring.DampingRatioMediumBouncy,
    stiffness = Spring.StiffnessLow,
)

private fun smoothstep01(value: Float): Float {
    val c = value.coerceIn(0f, 1f)
    return c * c * (3f - 2f * c)
}

private fun lerpFloat(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction

internal data class ColorOs17CollapsedLayout(
    val leftOrbSize: Float,
    val leftOrbTop: Float,
    val capsuleLeft: Float,
    val capsuleTop: Float,
    val capsuleWidth: Float,
    val capsuleHeight: Float,
    val rightOrbWidth: Float,
    val rightOrbScale: Float,
    val rightOrbAlpha: Float,
    val rightOrbLeft: Float,
    val capsuleFinalWidth: Float,
)

/**
 * Pure geometry calculator for the ColorOS 17 single-row Live Capsule merge.
 * Coordinates are relative to the navigation slot box (excluding outer horizontal padding).
 */
internal fun computeColorOs17CollapsedLayout(
    fold: Float,
    rowWidth: Float,
    rowHeight: Float,
    orbSize: Float,
    gap: Float,
    miniFromLeft: Float,
    miniFromRight: Float,
    miniFromTop: Float,
    miniFromHeight: Float,
    hasRightOrb: Boolean,
): ColorOs17CollapsedLayout {
    val safeRowWidth = rowWidth.coerceAtLeast(0f)
    val safeOrb = orbSize.coerceAtLeast(0f)
    val safeGap = gap.coerceAtLeast(0f)
    val e = smoothstep01(fold)
    val middle = ((rowHeight - safeOrb) / 2f).coerceAtLeast(0f)
    val bud = smoothstep01((fold.coerceIn(0f, 1f) - 0.08f) / 0.72f)

    val rightOrbWidth = if (hasRightOrb) safeOrb * bud else 0f
    val rightOrbScale = if (hasRightOrb) 0.68f + 0.32f * bud else 0f
    val rightOrbAlpha = if (hasRightOrb) bud else 0f
    val rightEdgeAfterOrb = if (hasRightOrb) {
        (safeRowWidth - safeOrb - safeGap).coerceAtLeast(safeOrb + safeGap)
    } else {
        safeRowWidth
    }

    val capLeft = lerpFloat(miniFromLeft, safeOrb + safeGap, e)
    val capRight = lerpFloat(safeRowWidth - miniFromRight, rightEdgeAfterOrb, e)
    val capTop = lerpFloat(miniFromTop, middle, e)
    val capHeight = lerpFloat(miniFromHeight, safeOrb, e).coerceAtLeast(1f)
    val capWidth = (capRight - capLeft).coerceAtLeast(0f)
    val finalWidth = (rightEdgeAfterOrb - safeOrb - safeGap).coerceAtLeast(0f)

    return ColorOs17CollapsedLayout(
        leftOrbSize = safeOrb,
        leftOrbTop = middle,
        capsuleLeft = capLeft,
        capsuleTop = capTop,
        capsuleWidth = capWidth,
        capsuleHeight = capHeight,
        rightOrbWidth = rightOrbWidth,
        rightOrbScale = rightOrbScale,
        rightOrbAlpha = rightOrbAlpha,
        rightOrbLeft = safeRowWidth - rightOrbWidth,
        capsuleFinalWidth = finalWidth,
    )
}

internal class ColorOs17MiniOrigin(
    val left: Float,
    val right: Float,
    val top: Float,
    val height: Float,
)

/** Keeps the built-in 4 tabs laid out at full bar width while the pill narrows around the active tab. */
internal fun Modifier.keepBuiltInTabsCentered(
    fold: () -> Float,
    fullWidth: IntArray,
    litIndex: Int,
    tabCount: Int,
    rowPaddingPx: Float,
): Modifier = layout { measurable, constraints ->
    val full = fullWidth[0]
    if (fold() <= 0f || full <= constraints.maxWidth || tabCount <= 0 || litIndex < 0) {
        val placeable = measurable.measure(constraints)
        return@layout layout(placeable.width, placeable.height) { placeable.place(0, 0) }
    }
    val placeable = measurable.measure(Constraints.fixed(full, constraints.maxHeight))
    val slot = (full - rowPaddingPx * 2f) / tabCount
    val litMiddle = rowPaddingPx + (litIndex + 0.5f) * slot
    layout(constraints.maxWidth, constraints.maxHeight) {
        placeable.place((constraints.maxWidth / 2f - litMiddle).roundToInt(), 0)
    }
}

private fun Modifier.atLeastMinWidth(widthHolder: IntArray): Modifier = layout { measurable, constraints ->
    val wanted = widthHolder[0]
    if (wanted <= constraints.maxWidth || !constraints.hasBoundedHeight) {
        val placeable = measurable.measure(constraints)
        return@layout layout(placeable.width, placeable.height) { placeable.place(0, 0) }
    }
    val placeable = measurable.measure(Constraints.fixed(wanted, constraints.maxHeight))
    layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(0, 0) }
}

@Composable
internal fun ColorOs17CollapsedLiveRow(
    fold: () -> Float,
    rowHeight: Dp,
    orbSize: Dp,
    gap: Dp,
    miniOrigin: ColorOs17MiniOrigin,
    activeScreen: Screens?,
    rightOrbScreen: Screens?,
    glassState: GlassState,
    accentWash: (() -> Color)?,
    pureBlack: Boolean,
    obscured: () -> Boolean,
    onExpand: () -> Unit,
    onRightOrbTap: (Screens) -> Unit,
    onSearchDoubleTap: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val connection = LocalPlayerConnection.current
    val media by (connection?.mediaMetadata ?: EmptyLiveMetaFlow).collectAsState()
    val playing by (connection?.isPlaying ?: EmptyLiveBoolFlow).collectAsState()
    val moduleGlass = rememberChromeModuleGlass()
    val capsuleFinalWidth = remember { IntArray(1) }
    val hasRightOrb = rightOrbScreen != null

    Layout(
        modifier = modifier.fillMaxWidth(),
        content = {
            // Slot 0: active tab orb (takes over once the narrowing dock finishes its fold)
            Box(
                modifier = Modifier.graphicsLayer {
                    alpha = if (fold() >= 0.999f) 1f else 0f
                },
            ) {
                if (activeScreen != null) {
                    ColorOs17GlassOrb(
                        screen = activeScreen,
                        size = orbSize,
                        glassState = glassState,
                        accentWash = accentWash,
                        pureBlack = pureBlack,
                        obscured = obscured,
                        drawShadow = moduleGlass?.shadow != false,
                        drawOutline = moduleGlass?.outline != false,
                        onTap = onExpand,
                        onDoubleTap = null,
                    )
                }
            }

            // Slot 1: gliding Live Capsule mini player
            Box {
                val current = media
                if (current != null) {
                    ColorOs17LiveCapsule(
                        media = current,
                        isPlaying = playing,
                        capsuleFinalWidth = capsuleFinalWidth,
                        glassState = glassState,
                        accentWash = accentWash,
                        pureBlack = pureBlack,
                        obscured = obscured,
                        drawShadow = moduleGlass?.shadow != false,
                        drawOutline = moduleGlass?.outline != false,
                        onExpand = onExpand,
                    )
                }
            }

            // Slot 2: optional right Search orb budding off the right edge
            Box(
                modifier = Modifier.graphicsLayer {
                    val bud = smoothstep01((fold().coerceIn(0f, 1f) - 0.08f) / 0.72f)
                    alpha = if (hasRightOrb) bud else 0f
                    val scale = if (hasRightOrb) 0.68f + 0.32f * bud else 0f
                    scaleX = scale
                    scaleY = scale
                },
            ) {
                if (rightOrbScreen != null) {
                    ColorOs17GlassOrb(
                        screen = rightOrbScreen,
                        size = orbSize,
                        glassState = glassState,
                        accentWash = accentWash,
                        pureBlack = pureBlack,
                        obscured = obscured,
                        drawShadow = moduleGlass?.shadow != false,
                        drawOutline = moduleGlass?.outline != false,
                        onTap = {
                            onExpand()
                            onRightOrbTap(rightOrbScreen)
                        },
                        onDoubleTap = onSearchDoubleTap?.takeIf { rightOrbScreen == Screens.Search }?.let { doubleTap ->
                            {
                                onExpand()
                                doubleTap()
                            }
                        },
                    )
                }
            }
        },
    ) { measurables, constraints ->
        val layoutMetrics = computeColorOs17CollapsedLayout(
            fold = fold(),
            rowWidth = constraints.maxWidth.toFloat(),
            rowHeight = rowHeight.toPx(),
            orbSize = orbSize.toPx(),
            gap = gap.toPx(),
            miniFromLeft = miniOrigin.left,
            miniFromRight = miniOrigin.right,
            miniFromTop = miniOrigin.top,
            miniFromHeight = miniOrigin.height,
            hasRightOrb = hasRightOrb,
        )
        capsuleFinalWidth[0] = layoutMetrics.capsuleFinalWidth.roundToInt().coerceAtLeast(0)

        val orbPx = layoutMetrics.leftOrbSize.roundToInt().coerceAtLeast(1)
        val leftOrb = measurables[0].measure(Constraints.fixed(orbPx, orbPx))

        val capW = layoutMetrics.capsuleWidth.roundToInt().coerceAtLeast(0)
        val capH = layoutMetrics.capsuleHeight.roundToInt().coerceAtLeast(1)
        val capsule = if (media != null && capW > 0) {
            measurables[1].measure(Constraints.fixed(capW, capH))
        } else null

        val rightW = layoutMetrics.rightOrbWidth.roundToInt().coerceAtLeast(0)
        val rightOrb = if (hasRightOrb && rightW >= 1) {
            measurables[2].measure(Constraints.fixed(rightW, orbPx))
        } else null

        val slotH = rowHeight.roundToPx().coerceAtLeast(orbPx)
        layout(constraints.maxWidth, slotH) {
            leftOrb.place(0, layoutMetrics.leftOrbTop.roundToInt())
            capsule?.place(
                layoutMetrics.capsuleLeft.roundToInt(),
                layoutMetrics.capsuleTop.roundToInt(),
            )
            rightOrb?.place(
                layoutMetrics.rightOrbLeft.roundToInt(),
                layoutMetrics.leftOrbTop.roundToInt(),
            )
        }
    }
}

@Composable
private fun ColorOs17LiveCapsule(
    media: MediaMetadata,
    isPlaying: Boolean,
    capsuleFinalWidth: IntArray,
    glassState: GlassState,
    accentWash: (() -> Color)?,
    pureBlack: Boolean,
    obscured: () -> Boolean,
    drawShadow: Boolean,
    drawOutline: Boolean,
    onExpand: () -> Unit,
) {
    val connection = LocalPlayerConnection.current
    val sheetState = LocalPlayerBottomSheetState.current
    val haptics = LocalMochyHaptics.current
    val scope = rememberCoroutineScope()

    val currentConnection by rememberUpdatedState(connection)
    val currentSheetState by rememberUpdatedState(sheetState)
    val currentHaptics by rememberUpdatedState(haptics)
    val currentOnExpand by rememberUpdatedState(onExpand)

    val dragRubberX = remember { Animatable(0f) }
    val dragRubberY = remember { Animatable(0f) }
    val capsuleShape = remember { RoundedCornerShape(50) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                val rx = dragRubberX.value
                val ry = dragRubberY.value
                translationX = rx
                translationY = ry
                if (abs(rx) > 0.1f || abs(ry) > 0.1f) {
                    val (sx, sy) = elasticStretchScales(
                        rubberX = rx,
                        rubberY = ry,
                        limitX = 22.dp.toPx(),
                        limitY = 18.dp.toPx(),
                    )
                    scaleX = sx
                    scaleY = sy
                }
            }
            .press3D(maxTilt = 3.5f, pressedScale = 0.95f)
            .then(if (drawShadow) Modifier.dropShadow(capsuleShape, ChromeShadow) else Modifier)
            .clip(capsuleShape)
            .drawWithContent {
                drawContent()
                if (drawOutline) drawChromeOutline(Offset.Zero, size, cornerRadius = size.height / 2f)
            }
            .pointerInput(Unit) {
                val limitXPx = 22.dp.toPx()
                val limitYPx = 18.dp.toPx()
                val skipThresholdPx = 48.dp.toPx()
                val openThresholdPx = 28.dp.toPx()
                val expandThresholdPx = 36.dp.toPx()
                var totalDx = 0f
                var totalDy = 0f
                var axis = 0 // 0 = undecided, 1 = horizontal, 2 = vertical
                detectDragGestures(
                    onDragStart = {
                        totalDx = 0f
                        totalDy = 0f
                        axis = 0
                    },
                    onDragCancel = {
                        totalDx = 0f
                        totalDy = 0f
                        axis = 0
                        scope.launch { dragRubberX.animateTo(0f, LiveCapsuleSpring) }
                        scope.launch { dragRubberY.animateTo(0f, LiveCapsuleSpring) }
                    },
                    onDragEnd = {
                        when (axis) {
                            1 -> {
                                if (totalDx < -skipThresholdPx) {
                                    currentHaptics?.play(HapticCue.CONFIRM)
                                    currentConnection?.seekToNext()
                                } else if (totalDx > skipThresholdPx) {
                                    currentHaptics?.play(HapticCue.CONFIRM)
                                    currentConnection?.seekToPrevious()
                                }
                            }
                            2 -> {
                                if (totalDy < -openThresholdPx) {
                                    currentHaptics?.play(HapticCue.TAP)
                                    currentOnExpand()
                                    currentSheetState?.expandSoft()
                                } else if (totalDy > expandThresholdPx) {
                                    currentHaptics?.play(HapticCue.TAP)
                                    currentOnExpand()
                                }
                            }
                        }
                        totalDx = 0f
                        totalDy = 0f
                        axis = 0
                        scope.launch { dragRubberX.animateTo(0f, LiveCapsuleSpring) }
                        scope.launch { dragRubberY.animateTo(0f, LiveCapsuleSpring) }
                    },
                    onDrag = { change, dragAmount ->
                        totalDx += dragAmount.x
                        totalDy += dragAmount.y
                        if (axis == 0 && (abs(totalDx) > 2f || abs(totalDy) > 2f)) {
                            axis = if (abs(totalDx) >= abs(totalDy)) 1 else 2
                        }
                        change.consume()
                        when (axis) {
                            1 -> scope.launch { dragRubberX.snapTo(rubberBandDisplacement(totalDx, limitXPx)) }
                            2 -> scope.launch { dragRubberY.snapTo(rubberBandDisplacement(totalDy, limitYPx)) }
                        }
                    },
                )
            }
            .clickable {
                currentHaptics?.play(HapticCue.TAP)
                currentOnExpand()
                currentSheetState?.expandSoft()
            },
    ) {
        FrostedChromeGlass(
            state = glassState,
            pureBlack = pureBlack,
            accentWash = accentWash,
            surface = ChromeSurface.MiniPlayer,
            modifier = Modifier.fillMaxSize(),
            fallbackBlur = true,
            obscured = obscured,
        )

        LiveCapsuleProgressBar(
            trackMediaId = media.id,
            isPlaying = isPlaying,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxSize(),
        )

        Row(
            modifier = Modifier
                .atLeastMinWidth(capsuleFinalWidth)
                .fillMaxSize()
                .padding(start = 8.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            AsyncImage(
                model = media.thumbnailUrl?.resize(256, 256),
                contentDescription = media.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.White.copy(alpha = 0.08f)),
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = media.title,
                    color = Color.White,
                    fontSize = 13.5.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    style = TextStyle(shadow = ChromeTextLegibilityShadow),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
                val subtitle = remember(media.artists, media.album) {
                    media.artists.joinToString(", ") { it.name }.ifBlank { media.album?.title.orEmpty() }
                }
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        color = Color.White.copy(alpha = 0.78f),
                        fontSize = 11.5.sp,
                        lineHeight = 14.sp,
                        fontWeight = FontWeight.Normal,
                        style = TextStyle(shadow = ChromeTextLegibilityShadow),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            val playInteraction = remember { MutableInteractionSource() }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(36.dp)
                    .pressBounce(playInteraction, pressedScale = 0.88f)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.16f))
                    .border(0.75.dp, Color.White.copy(alpha = 0.24f), CircleShape)
                    .clickable(
                        interactionSource = playInteraction,
                        indication = RemoteFocus,
                    ) {
                        currentHaptics?.play(HapticCue.TAP)
                        currentConnection?.togglePlayPause()
                    },
            ) {
                Icon(
                    painter = painterResource(if (isPlaying) R.drawable.pause else R.drawable.play),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun LiveCapsuleProgressBar(
    trackMediaId: String,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
) {
    val playerConnection = LocalPlayerConnection.current
    val clock = remember(playerConnection) { PlaybackClock(playerConnection) }
    val fractionState = remember { mutableFloatStateOf(0f) }

    LaunchedEffect(clock, playerConnection, trackMediaId, isPlaying) {
        if (playerConnection == null) {
            fractionState.floatValue = 0f
            return@LaunchedEffect
        }
        while (isActive) {
            val dur = playerConnection.effectiveDurationMs
            fractionState.floatValue = if (dur > 0L) (clock().toFloat() / dur.toFloat()).coerceIn(0f, 1f) else 0f
            if (!playerConnection.isEffectivelyPlayingNow && clock.awaitIfPaused()) {
                continue
            }
            withFrameNanos { }
        }
    }

    Spacer(
        modifier = modifier.drawBehind {
            val strokePx = 1.8.dp.toPx()
            val insetPx = 20.dp.toPx()
            val y = size.height - strokePx
            val trackW = (size.width - insetPx * 2f).coerceAtLeast(0f)
            if (trackW <= 0f) return@drawBehind
            val start = Offset(insetPx, y)
            drawLine(
                color = Color.White.copy(alpha = 0.16f),
                start = start,
                end = Offset(insetPx + trackW, y),
                strokeWidth = strokePx,
                cap = StrokeCap.Round,
            )
            val frac = fractionState.floatValue.coerceIn(0f, 1f)
            if (frac > 0.002f) {
                drawLine(
                    color = Color.White.copy(alpha = 0.92f),
                    start = start,
                    end = Offset(insetPx + trackW * frac, y),
                    strokeWidth = strokePx,
                    cap = StrokeCap.Round,
                )
            }
        },
    )
}

@Composable
private fun ColorOs17GlassOrb(
    screen: Screens,
    size: Dp,
    glassState: GlassState,
    accentWash: (() -> Color)?,
    pureBlack: Boolean,
    obscured: () -> Boolean,
    drawShadow: Boolean,
    drawOutline: Boolean,
    onTap: () -> Unit,
    onDoubleTap: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val viewConfiguration = LocalViewConfiguration.current
    val haptics = LocalMochyHaptics.current
    val interaction = remember { MutableInteractionSource() }
    val lastTap = remember { longArrayOf(0L) }
    val iconPainter = rememberAsyncImagePainter(model = screen.iconIdActive)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .press3D(maxTilt = 4f, pressedScale = 0.94f)
            .then(if (drawShadow) Modifier.dropShadow(CircleShape, ChromeShadow) else Modifier)
            .clip(CircleShape)
            .drawWithContent {
                drawContent()
                if (drawOutline) drawChromeOutline(Offset.Zero, this.size, cornerRadius = this.size.height / 2f)
            }
            .clickable(
                interactionSource = interaction,
                indication = RemoteFocus,
            ) {
                tabTapped(lastTap, viewConfiguration.doubleTapTimeoutMillis, onDoubleTap, haptics, onTap)
            },
    ) {
        FrostedChromeGlass(
            state = glassState,
            pureBlack = pureBlack,
            accentWash = accentWash,
            modifier = Modifier.fillMaxSize(),
            fallbackBlur = true,
            obscured = obscured,
        )
        Icon(
            painter = iconPainter,
            contentDescription = stringResource(screen.titleId),
            tint = Color.White,
            modifier = Modifier.size(21.dp),
        )
    }
}
