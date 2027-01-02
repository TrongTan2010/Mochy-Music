// ColorOS 17 Live Capsule scroll-collapsed row for the built-in phone navigation bar

package com.mochyy.mochymusic.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import com.mochyy.mochymusic.ui.holiday.holidayDockSwipeBrush
import com.mochyy.mochymusic.ui.holiday.holidayTetRimFlora
import com.mochyy.mochymusic.ui.holiday.rememberHolidayDockBrushState
import com.mochyy.mochymusic.ui.overlay.overlayEdge
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.compose.rememberAsyncImagePainter
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.constants.AppUiLook
import com.mochyy.mochymusic.constants.MiniCapsuleGlassLevel
import com.mochyy.mochymusic.constants.MiniCapsuleSize
import com.mochyy.mochymusic.constants.MiniCollapsedMode
import com.mochyy.mochymusic.constants.MiniPlayerShowLikeKey
import com.mochyy.mochymusic.constants.MiniPlayerShowNextKey
import com.mochyy.mochymusic.constants.MiniPlayerStyle
import com.mochyy.mochymusic.models.MediaMetadata
import com.mochyy.mochymusic.ui.theme.LocalAppUiLook
import com.mochyy.mochymusic.ui.theme.accentColor
import com.mochyy.mochymusic.utils.rememberPreference
import com.mochyy.mochymusic.ui.player.PlaybackClock
import com.mochyy.mochymusic.ui.screens.Screens
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.ui.utils.resize
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

private val EmptyLiveMetaFlow = MutableStateFlow<MediaMetadata?>(null)
private val EmptyLiveBoolFlow = MutableStateFlow(false)
private val EmptyLiveSongFlow = MutableStateFlow<com.mochyy.mochymusic.db.entities.Song?>(null)

private fun liveCapsuleSpring(): androidx.compose.animation.core.SpringSpec<Float> {
    val b = com.mochyy.mochymusic.ui.utils.AppMotion.effectiveBounceIntensity
    return when (b) {
        com.mochyy.mochymusic.constants.BounceIntensity.OFF -> spring(dampingRatio = 1f, stiffness = 500f)
        com.mochyy.mochymusic.constants.BounceIntensity.LIGHT -> spring(dampingRatio = 0.72f, stiffness = 340f)
        com.mochyy.mochymusic.constants.BounceIntensity.MEDIUM -> spring(dampingRatio = 0.54f, stiffness = 270f)
        com.mochyy.mochymusic.constants.BounceIntensity.STRONG -> spring(dampingRatio = 0.40f, stiffness = 220f)
    }
}

private fun smoothstep01(value: Float): Float {
    val c = value.coerceIn(0f, 1f)
    return c * c * (3f - 2f * c)
}

private fun lerpFloat(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction

internal data class ColorOs17SideArcStyle(
    val leftAlpha: Float,
    val rightAlpha: Float,
    val leftOffsetRatio: Float,
    val rightOffsetRatio: Float,
)

internal fun computeColorOs17SideArcStyle(dragX: Float, limitX: Float): ColorOs17SideArcStyle {
    val base = 0.46f
    val bright = 0.86f
    val dim = 0.22f
    if (limitX <= 0f || dragX == 0f) {
        return ColorOs17SideArcStyle(
            leftAlpha = base,
            rightAlpha = base,
            leftOffsetRatio = 0f,
            rightOffsetRatio = 0f,
        )
    }
    val t = (abs(dragX) / limitX).coerceIn(0f, 1f)
    return if (dragX > 0f) {
        ColorOs17SideArcStyle(
            leftAlpha = lerpFloat(base, dim, t),
            rightAlpha = lerpFloat(base, bright, t),
            leftOffsetRatio = 0f,
            rightOffsetRatio = t,
        )
    } else {
        ColorOs17SideArcStyle(
            leftAlpha = lerpFloat(base, bright, t),
            rightAlpha = lerpFloat(base, dim, t),
            leftOffsetRatio = t,
            rightOffsetRatio = 0f,
        )
    }
}

internal fun DrawScope.drawColorOs17SideArcs(
    pillLeft: Float,
    pillTop: Float,
    pillWidth: Float,
    pillHeight: Float,
    alphaMultiplier: Float,
    dragX: Float,
    dragLimitX: Float,
) {
    if (pillWidth <= 0f || pillHeight <= 0f || alphaMultiplier <= 0.005f) return
    val pillRadius = pillHeight / 2f
    val arcGapPx = 7.dp.toPx()
    val arcRadius = pillRadius + arcGapPx
    val strokePx = 2.6.dp.toPx()
    val underStrokePx = strokePx + 1.5.dp.toPx()
    val outwardShiftPx = 3.5.dp.toPx()
    val style = computeColorOs17SideArcStyle(dragX, dragLimitX)
    val cy = pillTop + pillRadius
    val arcSize = Size(arcRadius * 2f, arcRadius * 2f)

    val leftAlpha = (style.leftAlpha * alphaMultiplier).coerceIn(0f, 1f)
    if (leftAlpha > 0.005f) {
        val cxL = pillLeft + pillRadius - style.leftOffsetRatio * outwardShiftPx
        val topLeftL = Offset(cxL - arcRadius, cy - arcRadius)
        drawArc(
            color = Color.Black.copy(alpha = 0.22f * leftAlpha),
            startAngle = 156f,
            sweepAngle = 48f,
            useCenter = false,
            topLeft = topLeftL,
            size = arcSize,
            style = Stroke(width = underStrokePx, cap = StrokeCap.Round),
        )
        drawArc(
            color = Color.White.copy(alpha = leftAlpha),
            startAngle = 156f,
            sweepAngle = 48f,
            useCenter = false,
            topLeft = topLeftL,
            size = arcSize,
            style = Stroke(width = strokePx, cap = StrokeCap.Round),
        )
    }

    val rightAlpha = (style.rightAlpha * alphaMultiplier).coerceIn(0f, 1f)
    if (rightAlpha > 0.005f) {
        val cxR = pillLeft + pillWidth - pillRadius + style.rightOffsetRatio * outwardShiftPx
        val topLeftR = Offset(cxR - arcRadius, cy - arcRadius)
        drawArc(
            color = Color.Black.copy(alpha = 0.22f * rightAlpha),
            startAngle = -24f,
            sweepAngle = 48f,
            useCenter = false,
            topLeft = topLeftR,
            size = arcSize,
            style = Stroke(width = underStrokePx, cap = StrokeCap.Round),
        )
        drawArc(
            color = Color.White.copy(alpha = rightAlpha),
            startAngle = -24f,
            sweepAngle = 48f,
            useCenter = false,
            topLeft = topLeftR,
            size = arcSize,
            style = Stroke(width = strokePx, cap = StrokeCap.Round),
        )
    }
}

@Composable
internal fun ColorOs17CoverWaveBadge(
    isPlaying: Boolean,
    size: Dp,
    modifier: Modifier = Modifier,
    animate: Boolean = isPlaying,
) {
    // Paced ~20fps single frame clock paused automatically when window loses focus or stops
    val phase = remember { mutableFloatStateOf(0f) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val windowInfo = LocalWindowInfo.current
    LaunchedEffect(animate, lifecycleOwner, windowInfo) {
        if (!animate) return@LaunchedEffect
        snapshotFlow {
            windowInfo.isWindowFocused && lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        }.collectLatest { running ->
            if (!running) return@collectLatest
            var lastNs = -1L
            var lastEmitNs = 0L
            val stepNs = 44_000_000L
            while (isActive) {
                withFrameNanos { now ->
                    if (lastNs >= 0L && now - lastEmitNs >= stepNs) {
                        val dt = ((now - lastNs) / 1_000_000_000f).coerceIn(0f, 0.08f)
                        phase.floatValue = (phase.floatValue + dt) % 628.3185f
                        lastEmitNs = now
                    }
                    if (lastNs < 0L) lastEmitNs = now
                    lastNs = now
                }
            }
        }
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(Color(0xFF121214))
            .padding(1.5.dp)
            .clip(CircleShape)
            .background(if (isPlaying) Color(0xFF1DB954) else Color(0xFF34363D)),
    ) {
        // loopPaint records into its own bounded RenderNode so 22fps EQ animation NEVER invalidates the root window
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .loopPaint {
                    val barW = this.size.width * 0.14f
                    val gap = this.size.width * 0.11f
                    val maxH = this.size.height * 0.56f
                    val totalW = barW * 3f + gap * 2f
                    val startX = (this.size.width - totalW) / 2f
                    val cy = this.size.height / 2f
                    val cr = CornerRadius(barW / 2f, barW / 2f)
                    val color = Color.White.copy(alpha = if (isPlaying) 0.96f else 0.78f)
                    return@loopPaint {
                        val h1: Float
                        val h2: Float
                        val h3: Float
                        if (animate) {
                            val t = phase.floatValue
                            h1 = maxH * (0.36f + 0.56f * (0.5f + 0.5f * sin(t * 6.8f)))
                            h2 = maxH * (0.54f + 0.46f * (0.5f + 0.5f * sin(t * 8.2f + 1.4f)))
                            h3 = maxH * (0.30f + 0.54f * (0.5f + 0.5f * sin(t * 6.0f + 2.7f)))
                        } else {
                            h1 = maxH * 0.42f
                            h2 = maxH * 0.66f
                            h3 = maxH * 0.48f
                        }
                        drawRoundRect(
                            color = color,
                            topLeft = Offset(startX, cy - h1 / 2f),
                            size = Size(barW, h1),
                            cornerRadius = cr,
                        )
                        drawRoundRect(
                            color = color,
                            topLeft = Offset(startX + barW + gap, cy - h2 / 2f),
                            size = Size(barW, h2),
                            cornerRadius = cr,
                        )
                        drawRoundRect(
                            color = color,
                            topLeft = Offset(startX + (barW + gap) * 2f, cy - h3 / 2f),
                            size = Size(barW, h3),
                            cornerRadius = cr,
                        )
                    }
                },
        )
    }
}

internal data class ColorOs17RowDimensions(
    val capsuleWidth: Float,
    val capsuleHeight: Float,
    val capsuleSideInset: Float,
    val orbSize: Float,
    val orbOuterMargin: Float,
    val orbToCapsuleGap: Float,
)

internal fun computeColorOs17RowDimensions(
    screenWidth: Float,
    capsuleHeight: Float = 52f,
    orbSize: Float = 52f,
): ColorOs17RowDimensions {
    val safeWidth = screenWidth.coerceAtLeast(0f)
    val targetWidth = (safeWidth * 0.49f)
        .coerceIn(178f, 210f)
        .coerceAtMost((safeWidth - 48f).coerceAtLeast(0f))
    val sideInset = ((safeWidth - targetWidth) / 2f).coerceAtLeast(24f)
    val spareAroundOrb = (sideInset - orbSize).coerceAtLeast(0f)
    val orbOuterMargin = (spareAroundOrb * 0.46f)
        .coerceIn(0f, 28f)
        .let { raw ->
            if (spareAroundOrb >= 26f) raw.coerceAtLeast(14f)
            else (spareAroundOrb - 12f).coerceAtLeast(0f)
        }
    val orbToCapsuleGap = (sideInset - orbOuterMargin - orbSize).coerceAtLeast(0f)
    return ColorOs17RowDimensions(
        capsuleWidth = (safeWidth - sideInset * 2f).coerceAtLeast(0f),
        capsuleHeight = capsuleHeight,
        capsuleSideInset = sideInset,
        orbSize = orbSize,
        orbOuterMargin = orbOuterMargin,
        orbToCapsuleGap = orbToCapsuleGap,
    )
}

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
    val leftOrbLeft: Float = 0f,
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
    orbInset: Float = 0f,
): ColorOs17CollapsedLayout {
    val safeRowWidth = rowWidth.coerceAtLeast(0f)
    val safeOrb = orbSize.coerceAtLeast(0f)
    val safeGap = gap.coerceAtLeast(0f)
    val safeOrbInset = orbInset.coerceAtLeast(0f)
    val e = smoothstep01(fold)
    val middle = ((rowHeight - safeOrb) / 2f).coerceAtLeast(0f)
    val bud = smoothstep01((fold.coerceIn(0f, 1f) - 0.08f) / 0.72f)

    val rightOrbWidth = if (hasRightOrb) safeOrb * bud else 0f
    val rightOrbScale = if (hasRightOrb) 0.68f + 0.32f * bud else 0f
    val rightOrbAlpha = if (hasRightOrb) bud else 0f
    val rightEdgeAfterOrb = if (hasRightOrb) {
        (safeRowWidth - safeOrbInset - safeOrb - safeGap).coerceAtLeast(safeOrbInset + safeOrb + safeGap)
    } else {
        (safeRowWidth - safeOrbInset).coerceAtLeast(safeOrbInset + safeOrb + safeGap)
    }

    val capLeft = lerpFloat(miniFromLeft, safeOrbInset + safeOrb + safeGap, e)
    val capRight = lerpFloat(safeRowWidth - miniFromRight, rightEdgeAfterOrb, e)
    val capTop = lerpFloat(miniFromTop, middle, e)
    val capHeight = lerpFloat(miniFromHeight, safeOrb, e).coerceAtLeast(1f)
    val capWidth = (capRight - capLeft).coerceAtLeast(0f)
    val finalWidth = (rightEdgeAfterOrb - safeOrbInset - safeOrb - safeGap).coerceAtLeast(0f)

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
        rightOrbLeft = safeRowWidth - safeOrbInset - rightOrbWidth,
        capsuleFinalWidth = finalWidth,
        leftOrbLeft = safeOrbInset,
    )
}

internal class ColorOs17MiniOrigin(
    val left: Float,
    val right: Float,
    val top: Float,
    val height: Float,
)

/**
 * Computes the continuous horizontal offset that glides the active tab from its normal full-width
 * slot (offset = 0 at fold = 0) into the exact center of the shrinking orb (at fold = 1), without
 * ever teleporting tabs on the first collapse frame or slicing neighboring tabs mid-scroll.
 */
internal fun computeBuiltInTabShiftPx(
    fold: Float,
    currentWidth: Float,
    fullWidth: Float,
    litIndex: Int,
    tabCount: Int,
    rowPaddingPx: Float,
): Int {
    if (fold <= 0f || fullWidth <= 0f || currentWidth >= fullWidth || tabCount <= 0 || litIndex !in 0 until tabCount) {
        return 0
    }
    val e = smoothstep01(fold)
    val slot = (fullWidth - rowPaddingPx * 2f) / tabCount
    val litMiddle = rowPaddingPx + (litIndex + 0.5f) * slot
    val frac = (litMiddle / fullWidth).coerceIn(0f, 1f)
    val desiredCenter = lerpFloat(frac * currentWidth, currentWidth * 0.5f, e)
    return (desiredCenter - litMiddle).roundToInt()
}

/** Keeps the built-in 4 tabs laid out at full bar width while the pill smoothly narrows around the active tab. */
internal fun Modifier.keepBuiltInTabsCentered(
    fold: () -> Float,
    fullWidth: IntArray,
    litIndex: Int,
    tabCount: Int,
    rowPaddingPx: Float,
): Modifier = layout { measurable, constraints ->
    val full = fullWidth[0]
    val f = fold()
    if (f <= 0f || full <= constraints.maxWidth || tabCount <= 0 || litIndex < 0) {
        val placeable = measurable.measure(constraints)
        return@layout layout(placeable.width, placeable.height) { placeable.place(0, 0) }
    }
    val placeable = measurable.measure(Constraints.fixed(full, constraints.maxHeight))
    val offsetX = computeBuiltInTabShiftPx(
        fold = f,
        currentWidth = constraints.maxWidth.toFloat(),
        fullWidth = full.toFloat(),
        litIndex = litIndex,
        tabCount = tabCount,
        rowPaddingPx = rowPaddingPx,
    )
    layout(constraints.maxWidth, constraints.maxHeight) {
        placeable.place(offsetX, 0)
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
    miniStyle: MiniPlayerStyle = MiniPlayerStyle.COLOROS_CAPSULE,
    capsuleSize: MiniCapsuleSize = MiniCapsuleSize.MEDIUM,
    showSideArcs: Boolean = true,
    glassLevel: MiniCapsuleGlassLevel = MiniCapsuleGlassLevel.BALANCED,
    barSidePadding: Dp = 12.dp,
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
    val scrollCollapse = LocalChromeScrollCollapse.current
    val bounceKick: () -> Float = remember(scrollCollapse) { { scrollCollapse?.bounceKick?.value ?: 0f } }
    val moduleGlass = rememberChromeModuleGlass()
    val capsuleFinalWidth = remember { IntArray(1) }
    val capsuleRect = remember { FloatArray(4) }
    val dragRubberX = remember { Animatable(0f) }
    val dragRubberY = remember { Animatable(0f) }
    val mw = com.mochyy.mochymusic.ui.utils.LocalMultiWindowMetrics.current
    val threePieceGapDp = mw.capsuleOrbGapDp.dp
    val collapsedMode = miniStyle.collapsedMode
    val hasLeftOrb = (collapsedMode == MiniCollapsedMode.THREE_PIECE_ORBS || collapsedMode == MiniCollapsedMode.TWO_PIECE_WIDE) && activeScreen != null
    val hasRightOrb = collapsedMode == MiniCollapsedMode.THREE_PIECE_ORBS && rightOrbScreen != null

    Layout(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind {
                val arcAlpha = smoothstep01((fold() - 0.45f) / 0.55f)
                if (showSideArcs && miniStyle.usesColorOsArcs && media != null && capsuleRect[2] > 0f && arcAlpha > 0.005f) {
                    drawColorOs17SideArcs(
                        pillLeft = capsuleRect[0] + dragRubberX.value,
                        pillTop = capsuleRect[1] + dragRubberY.value,
                        pillWidth = capsuleRect[2],
                        pillHeight = capsuleRect[3],
                        alphaMultiplier = arcAlpha,
                        dragX = dragRubberX.value,
                        dragLimitX = 22.dp.toPx(),
                    )
                }
            },
        content = {
            // Slot 0: active tab trigger (only for 3-piece ColorOS and 2-piece Apple Music / Vinyl / Progress layouts)
            Box(
                modifier = Modifier.graphicsLayer {
                    val visible = hasLeftOrb && fold() >= 0.999f
                    alpha = if (visible) 1f else 0f
                    if (visible) {
                        val k = bounceKick()
                        if (abs(k) > 0.001f) {
                            val pop = 1f + k * 0.08f
                            scaleX = pop
                            scaleY = pop
                            translationY = k * 5.dp.toPx()
                        }
                    }
                },
            ) {
                if (hasLeftOrb && activeScreen != null) {
                    ColorOs17GlassOrb(
                        screen = activeScreen,
                        size = orbSize,
                        miniStyle = miniStyle,
                        glassLevel = glassLevel,
                        glassState = glassState,
                        accentWash = accentWash,
                        pureBlack = pureBlack,
                        // Skip offscreen blur/AGSL while this orb is still hidden at alpha=0f during fold < 1
                        obscured = { obscured() || fold() < 0.999f },
                        drawShadow = moduleGlass?.shadow != false,
                        drawOutline = moduleGlass?.outline != false,
                        onTap = onExpand,
                        onDoubleTap = null,
                    )
                }
            }

            // Slot 1: collapsed mini player bar/capsule adapting to each platform's real collapsed geometry
            Box(
                modifier = Modifier.graphicsLayer {
                    val k = bounceKick() * fold().coerceIn(0f, 1f)
                    if (abs(k) > 0.001f) {
                        translationY = k * 7.dp.toPx()
                        scaleX = 1f + k * 0.055f
                        scaleY = 1f - k * 0.042f
                    }
                },
            ) {
                val current = media
                if (current != null) {
                    ColorOs17LiveCapsule(
                        media = current,
                        isPlaying = playing,
                        miniStyle = miniStyle,
                        capsuleSize = capsuleSize,
                        glassLevel = glassLevel,
                        capsuleFinalWidth = capsuleFinalWidth,
                        dragRubberX = dragRubberX,
                        dragRubberY = dragRubberY,
                        glassState = glassState,
                        accentWash = accentWash,
                        pureBlack = pureBlack,
                        obscured = { obscured() || fold() <= 0.005f },
                        drawShadow = moduleGlass?.shadow != false && collapsedMode != MiniCollapsedMode.EDGE_TO_EDGE_BAR,
                        drawOutline = moduleGlass?.outline != false,
                        onExpand = onExpand,
                    )
                }
            }

            // Slot 2: optional right Search orb (only for 3-piece ColorOS 17)
            Box(
                modifier = Modifier.graphicsLayer {
                    val bud = smoothstep01((fold().coerceIn(0f, 1f) - 0.08f) / 0.72f)
                    alpha = if (hasRightOrb) bud else 0f
                    val k = bounceKick() * bud
                    val scale = if (hasRightOrb) (0.68f + 0.32f * bud) * (1f + k * 0.09f) else 0f
                    scaleX = scale
                    scaleY = scale
                    if (abs(k) > 0.001f) translationY = k * 5.dp.toPx()
                },
            ) {
                if (hasRightOrb && rightOrbScreen != null) {
                    ColorOs17GlassOrb(
                        screen = rightOrbScreen,
                        size = orbSize,
                        miniStyle = miniStyle,
                        glassLevel = glassLevel,
                        glassState = glassState,
                        accentWash = accentWash,
                        pureBlack = pureBlack,
                        // Skip offscreen blur/AGSL while this right orb is faded out during fold <= 0.08
                        obscured = { obscured() || fold() <= 0.08f },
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
        val rowW = constraints.maxWidth.toFloat()
        val rowH = rowHeight.toPx()
        val orbPxF = orbSize.toPx()
        val foldVal = fold().coerceIn(0f, 1f)
        val e = smoothstep01(foldVal)
        val middle = ((rowH - orbPxF) / 2f).coerceAtLeast(0f)

        val layoutMetrics = when (collapsedMode) {
            MiniCollapsedMode.THREE_PIECE_ORBS -> computeColorOs17CollapsedLayout(
                fold = foldVal,
                rowWidth = rowW,
                rowHeight = rowH,
                orbSize = orbPxF,
                gap = threePieceGapDp.toPx(),
                miniFromLeft = miniOrigin.left,
                miniFromRight = miniOrigin.right,
                miniFromTop = miniOrigin.top,
                miniFromHeight = miniOrigin.height,
                hasRightOrb = hasRightOrb,
                orbInset = 2.dp.toPx(),
            )
            MiniCollapsedMode.TWO_PIECE_WIDE -> {
                // Apple Music iOS 26 / Vinyl / Progress: compact left tab trigger + wide spacious mini bar (~82%)
                val inset = 2.dp.toPx()
                val gapPx = 10.dp.toPx()
                val targetLeft = inset + orbPxF + gapPx
                val targetRight = (rowW - inset).coerceAtLeast(targetLeft + 1f)
                val capLeft = lerpFloat(miniOrigin.left, targetLeft, e)
                val capRight = lerpFloat(rowW - miniOrigin.right, targetRight, e)
                val capTop = lerpFloat(miniOrigin.top, middle, e)
                val capHeight = lerpFloat(miniOrigin.height, orbPxF, e).coerceAtLeast(1f)
                ColorOs17CollapsedLayout(
                    leftOrbSize = orbPxF,
                    leftOrbTop = middle,
                    capsuleLeft = capLeft,
                    capsuleTop = capTop,
                    capsuleWidth = (capRight - capLeft).coerceAtLeast(0f),
                    capsuleHeight = capHeight,
                    rightOrbWidth = 0f,
                    rightOrbScale = 0f,
                    rightOrbAlpha = 0f,
                    rightOrbLeft = rowW,
                    capsuleFinalWidth = (targetRight - targetLeft).coerceAtLeast(0f),
                    leftOrbLeft = inset,
                )
            }
            MiniCollapsedMode.FULL_WIDTH_BAR, MiniCollapsedMode.EDGE_TO_EDGE_BAR -> {
                // Spotify Full-Width / YouTube Music Edge-to-Edge: zero side orbs, 100% width bar
                val targetLeft = 0f
                val targetRight = rowW.coerceAtLeast(1f)
                val capLeft = lerpFloat(miniOrigin.left, targetLeft, e)
                val capRight = lerpFloat(rowW - miniOrigin.right, targetRight, e)
                val capTop = lerpFloat(miniOrigin.top, middle, e)
                val capHeight = lerpFloat(miniOrigin.height, orbPxF, e).coerceAtLeast(1f)
                ColorOs17CollapsedLayout(
                    leftOrbSize = 0f,
                    leftOrbTop = middle,
                    capsuleLeft = capLeft,
                    capsuleTop = capTop,
                    capsuleWidth = (capRight - capLeft).coerceAtLeast(0f),
                    capsuleHeight = capHeight,
                    rightOrbWidth = 0f,
                    rightOrbScale = 0f,
                    rightOrbAlpha = 0f,
                    rightOrbLeft = rowW,
                    capsuleFinalWidth = targetRight,
                    leftOrbLeft = 0f,
                )
            }
            MiniCollapsedMode.CENTERED_ISLAND -> {
                // Dynamic Island (68% centered) / Minimal OLED (80% centered): zero side orbs, sleek centered floating pill
                val widthShare = if (miniStyle == MiniPlayerStyle.DYNAMIC_ISLAND) 0.68f else 0.80f
                val targetW = (rowW * widthShare).coerceIn(196.dp.toPx().coerceAtMost(rowW), rowW)
                val targetLeft = ((rowW - targetW) / 2f).coerceAtLeast(0f)
                val targetRight = targetLeft + targetW
                val capLeft = lerpFloat(miniOrigin.left, targetLeft, e)
                val capRight = lerpFloat(rowW - miniOrigin.right, targetRight, e)
                val capTop = lerpFloat(miniOrigin.top, middle, e)
                val capHeight = lerpFloat(miniOrigin.height, orbPxF, e).coerceAtLeast(1f)
                ColorOs17CollapsedLayout(
                    leftOrbSize = 0f,
                    leftOrbTop = middle,
                    capsuleLeft = capLeft,
                    capsuleTop = capTop,
                    capsuleWidth = (capRight - capLeft).coerceAtLeast(0f),
                    capsuleHeight = capHeight,
                    rightOrbWidth = 0f,
                    rightOrbScale = 0f,
                    rightOrbAlpha = 0f,
                    rightOrbLeft = rowW,
                    capsuleFinalWidth = targetW,
                    leftOrbLeft = 0f,
                )
            }
        }
        capsuleFinalWidth[0] = layoutMetrics.capsuleFinalWidth.roundToInt().coerceAtLeast(0)
        if (media != null && layoutMetrics.capsuleWidth > 0f) {
            capsuleRect[0] = layoutMetrics.capsuleLeft
            capsuleRect[1] = layoutMetrics.capsuleTop
            capsuleRect[2] = layoutMetrics.capsuleWidth
            capsuleRect[3] = layoutMetrics.capsuleHeight
        } else {
            capsuleRect[2] = 0f
        }

        val orbPx = layoutMetrics.leftOrbSize.roundToInt().coerceAtLeast(0)
        val leftOrb = if (hasLeftOrb && orbPx >= 1) {
            measurables[0].measure(Constraints.fixed(orbPx, orbPx))
        } else null

        val capW = layoutMetrics.capsuleWidth.roundToInt().coerceAtLeast(0)
        val capH = layoutMetrics.capsuleHeight.roundToInt().coerceAtLeast(1)
        val capsule = if (media != null && capW > 0) {
            measurables[1].measure(Constraints.fixed(capW, capH))
        } else null

        val rightW = layoutMetrics.rightOrbWidth.roundToInt().coerceAtLeast(0)
        val rightOrb = if (hasRightOrb && rightW >= 1 && orbPx >= 1) {
            measurables[2].measure(Constraints.fixed(rightW, orbPx))
        } else null

        val slotH = rowHeight.roundToPx().coerceAtLeast(orbSize.roundToPx())
        layout(constraints.maxWidth, slotH) {
            leftOrb?.place(layoutMetrics.leftOrbLeft.roundToInt(), layoutMetrics.leftOrbTop.roundToInt())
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
    miniStyle: MiniPlayerStyle,
    capsuleSize: MiniCapsuleSize,
    glassLevel: MiniCapsuleGlassLevel,
    capsuleFinalWidth: IntArray,
    dragRubberX: Animatable<Float, AnimationVector1D>,
    dragRubberY: Animatable<Float, AnimationVector1D>,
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

    val uiLook = LocalAppUiLook.current
    val lookAccent = if (uiLook == AppUiLook.MOCHY) null else uiLook.accentColor()
    val capsuleGlowState = remember { mutableStateOf(DockThresholdGlowState()) }
    val liveGlowIntensity = remember { mutableFloatStateOf(0f) }
    val releaseGlowDecay = remember { Animatable(0f) }
    val isRectangularBar = miniStyle == MiniPlayerStyle.APPLE_MUSIC ||
        miniStyle == MiniPlayerStyle.SPOTIFY_BAR ||
        miniStyle == MiniPlayerStyle.YOUTUBE_MUSIC_BAR
    val capsuleShape = remember(miniStyle) {
        if (miniStyle.collapsedCornerDp >= 50f) RoundedCornerShape(50)
        else RoundedCornerShape(miniStyle.collapsedCornerDp.dp)
    }
    val coverShape = remember(miniStyle) {
        when (miniStyle) {
            MiniPlayerStyle.APPLE_MUSIC -> RoundedCornerShape(8.dp)
            MiniPlayerStyle.SPOTIFY_BAR -> RoundedCornerShape(6.dp)
            MiniPlayerStyle.YOUTUBE_MUSIC_BAR -> RoundedCornerShape(4.dp)
            else -> CircleShape
        }
    }

    val capsuleLamp = rememberFingerLamp()
    val capsuleBrushState = rememberHolidayDockBrushState()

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
            .carriesLamp(capsuleLamp) {
                miniStyle != MiniPlayerStyle.MINIMAL_OLED &&
                    miniStyle != MiniPlayerStyle.DYNAMIC_ISLAND &&
                    miniStyle != MiniPlayerStyle.YOUTUBE_MUSIC_BAR
            }
            .then(if (drawShadow) Modifier.dropShadow(capsuleShape, ChromeShadow) else Modifier)
            .overlayEdge(capsuleShape, deepest = 6.5.dp, isTabBar = true)
            .holidayTetRimFlora(
                brushState = capsuleBrushState,
                cornerDp = if (miniStyle.collapsedCornerDp >= 50f) capsuleSize.orbDp.dp / 2 else miniStyle.collapsedCornerDp.dp,
                obscured = obscured,
                seed = 17,
            )
            .clip(capsuleShape)
            .drawWithContent {
                drawContent()
                val cr = if (miniStyle.collapsedCornerDp >= 50f) size.height / 2f else miniStyle.collapsedCornerDp.dp.toPx()
                if (drawOutline && !isRectangularBar) drawChromeOutline(Offset.Zero, size, cornerRadius = cr)
                val activeGlow = maxOf(liveGlowIntensity.floatValue, releaseGlowDecay.value)
                if (activeGlow > 0.004f && com.mochyy.mochymusic.ui.utils.AppMotion.enabled) {
                    drawDockThresholdGlow(
                        state = capsuleGlowState.value.copy(intensity = activeGlow),
                        glowColor = resolveDockGlowColor(uiLook, accentWash),
                        cornerRadius = cr,
                    )
                }
            }
            .holidayDockSwipeBrush(capsuleBrushState)
            .pointerInput(Unit) {
                val limitXPx = 22.dp.toPx()
                val limitYPx = 18.dp.toPx()
                val skipThresholdPx = 48.dp.toPx()
                val openThresholdPx = 28.dp.toPx()
                val expandThresholdPx = 36.dp.toPx()
                var totalDx = 0f
                var totalDy = 0f
                var axis = 0 // 0 = undecided, 1 = horizontal, 2 = vertical
                var thresholdTicked = false
                detectDragGestures(
                    onDragStart = {
                        totalDx = 0f
                        totalDy = 0f
                        axis = 0
                        thresholdTicked = false
                        liveGlowIntensity.floatValue = 0f
                        scope.launch { releaseGlowDecay.snapTo(0f) }
                    },
                    onDragCancel = {
                        totalDx = 0f
                        totalDy = 0f
                        axis = 0
                        thresholdTicked = false
                        val startGlow = liveGlowIntensity.floatValue
                        liveGlowIntensity.floatValue = 0f
                        if (startGlow > 0.01f) {
                            scope.launch {
                                releaseGlowDecay.snapTo(startGlow)
                                releaseGlowDecay.animateTo(0f, tween(240))
                            }
                        }
                        val spec = liveCapsuleSpring()
                        scope.launch { dragRubberX.animateTo(0f, spec) }
                        scope.launch { dragRubberY.animateTo(0f, spec) }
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
                        thresholdTicked = false
                        val startGlow = liveGlowIntensity.floatValue
                        liveGlowIntensity.floatValue = 0f
                        if (startGlow > 0.01f) {
                            scope.launch {
                                releaseGlowDecay.snapTo(startGlow)
                                releaseGlowDecay.animateTo(0f, tween(260))
                            }
                        }
                        val spec = liveCapsuleSpring()
                        scope.launch { dragRubberX.animateTo(0f, spec) }
                        scope.launch { dragRubberY.animateTo(0f, spec) }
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
                        val nextGlow = computeCapsuleDragThresholdGlow(
                            axis = axis,
                            totalDx = totalDx,
                            totalDy = totalDy,
                            skipThresholdPx = skipThresholdPx,
                            openThresholdPx = openThresholdPx,
                            expandThresholdPx = expandThresholdPx,
                        )
                        if (nextGlow.crossed && !thresholdTicked) {
                            thresholdTicked = true
                            currentHaptics?.play(HapticCue.TICK)
                        } else if (!nextGlow.crossed) {
                            thresholdTicked = false
                        }
                        capsuleGlowState.value = nextGlow
                        liveGlowIntensity.floatValue = nextGlow.intensity
                    },
                )
            }
            .clickable {
                currentHaptics?.play(HapticCue.TAP)
                currentOnExpand()
                currentSheetState?.expandSoft()
            },
    ) {
        when (miniStyle) {
            MiniPlayerStyle.MINIMAL_OLED, MiniPlayerStyle.DYNAMIC_ISLAND -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(if (miniStyle == MiniPlayerStyle.DYNAMIC_ISLAND) Color.Black else Color(0xFF060608))
                        .border(1.dp, Color.White.copy(alpha = if (miniStyle == MiniPlayerStyle.DYNAMIC_ISLAND) 0.14f else 0.20f), capsuleShape),
                )
            }
            MiniPlayerStyle.YOUTUBE_MUSIC_BAR -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF212121))
                        .border(0.7.dp, Color.White.copy(alpha = 0.10f), capsuleShape),
                )
            }
            else -> {
                FrostedChromeGlass(
                    state = glassState,
                    pureBlack = pureBlack,
                    accentWash = accentWash,
                    surface = ChromeSurface.MiniPlayer,
                    modifier = Modifier.fillMaxSize(),
                    fallbackBlur = true,
                    obscured = obscured,
                )
                if (capsuleLamp != null) {
                    Spacer(Modifier.fillMaxSize().litBy(capsuleLamp))
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawWithCache {
                            val cr = if (miniStyle.collapsedCornerDp >= 50f) size.height / 2f else miniStyle.collapsedCornerDp.dp.toPx()
                            val appleFill = Brush.verticalGradient(
                                0f to Color(0xFF2D2D32).copy(alpha = 0.72f),
                                1f to Color(0xFF1A1A1E).copy(alpha = 0.84f),
                            )
                            val appleStroke = Brush.verticalGradient(
                                0f to Color.White.copy(alpha = 0.28f),
                                1f to Color.White.copy(alpha = 0.08f),
                            )
                            val appleStrokePx = 0.9.dp.toPx()
                            val spotifyStrokePx = 0.8.dp.toPx()
                            val vinylStrokePx = 1.dp.toPx()
                            onDrawBehind {
                                when (miniStyle) {
                                    MiniPlayerStyle.APPLE_MUSIC -> {
                                        drawRect(brush = appleFill)
                                        drawRoundRect(
                                            brush = appleStroke,
                                            topLeft = Offset(appleStrokePx / 2f, appleStrokePx / 2f),
                                            size = Size(size.width - appleStrokePx, size.height - appleStrokePx),
                                            cornerRadius = CornerRadius(cr, cr),
                                            style = Stroke(appleStrokePx),
                                        )
                                    }
                                    MiniPlayerStyle.SPOTIFY_BAR -> {
                                        val wash = accentWash?.invoke() ?: Color(0xFF1DB954)
                                        val deep = androidx.compose.ui.graphics.lerp(wash, Color(0xFF141414), 0.56f)
                                        drawRect(deep.copy(alpha = 0.94f))
                                        drawRoundRect(
                                            color = Color.White.copy(alpha = 0.14f),
                                            topLeft = Offset(spotifyStrokePx / 2f, spotifyStrokePx / 2f),
                                            size = Size(size.width - spotifyStrokePx, size.height - spotifyStrokePx),
                                            cornerRadius = CornerRadius(cr, cr),
                                            style = Stroke(spotifyStrokePx),
                                        )
                                    }
                                    MiniPlayerStyle.VINYL_SPIN -> {
                                        drawRect(Color(0xFF16120E).copy(alpha = 0.54f))
                                        drawRoundRect(
                                            color = Color(0xFFE6C27A).copy(alpha = 0.40f),
                                            topLeft = Offset(vinylStrokePx / 2f, vinylStrokePx / 2f),
                                            size = Size(size.width - vinylStrokePx, size.height - vinylStrokePx),
                                            cornerRadius = CornerRadius(cr, cr),
                                            style = Stroke(vinylStrokePx),
                                        )
                                    }
                                    else -> {
                                        drawRect(Color.White.copy(alpha = glassLevel.overlayAlpha))
                                    }
                                }
                            }
                        },
                )
            }
        }

        val isObscured by remember(obscured) { derivedStateOf { obscured() } }

        if (miniStyle != MiniPlayerStyle.APPLE_MUSIC) {
            LiveCapsuleProgressBar(
                trackMediaId = media.id,
                isPlaying = isPlaying,
                obscured = obscured,
                miniStyle = miniStyle,
                accentWash = accentWash,
                fallbackAccent = lookAccent,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxSize(),
            )
        }

        val vinylAngleState = remember { mutableFloatStateOf(0f) }
        val vinylSpinning = miniStyle == MiniPlayerStyle.VINYL_SPIN && isPlaying && !isObscured
        val capsuleLifecycle = LocalLifecycleOwner.current
        val capsuleWindowInfo = LocalWindowInfo.current
        LaunchedEffect(vinylSpinning, capsuleLifecycle, capsuleWindowInfo) {
            if (!vinylSpinning) return@LaunchedEffect
            snapshotFlow {
                capsuleWindowInfo.isWindowFocused && capsuleLifecycle.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
            }.collectLatest { running ->
                if (!running) return@collectLatest
                var lastNs = -1L
                var lastEmitNs = 0L
                val stepNs = 33_000_000L // clean 30fps vinyl spin (3:1 divisor of 90Hz)
                while (isActive) {
                    withFrameNanos { now ->
                        if (lastNs >= 0L && now - lastEmitNs >= stepNs) {
                            val dt = ((now - lastNs) / 1_000_000_000f).coerceIn(0f, 0.08f)
                            vinylAngleState.floatValue = (vinylAngleState.floatValue + dt * (360f / 8.5f)) % 360f
                            lastEmitNs = now
                        }
                        if (lastNs < 0L) lastEmitNs = now
                        lastNs = now
                    }
                }
            }
        }
        val vinylSpinState: State<Float>? = if (miniStyle == MiniPlayerStyle.VINYL_SPIN) vinylAngleState else null

        val mwCapsule = com.mochyy.mochymusic.ui.utils.LocalMultiWindowMetrics.current
        val effectiveCoverDp = if (mwCapsule.inMultiWindow) minOf(capsuleSize.coverDp, mwCapsule.compactOrbMaxDp - 10f).coerceAtLeast(28f) else capsuleSize.coverDp
        val effectivePlayBtnDp = if (mwCapsule.inMultiWindow) minOf(capsuleSize.playBtnDp, mwCapsule.compactOrbMaxDp - 10f).coerceAtLeast(28f) else capsuleSize.playBtnDp

        Row(
            modifier = Modifier
                .atLeastMinWidth(capsuleFinalWidth)
                .fillMaxSize()
                .padding(horizontal = if (isRectangularBar || mwCapsule.isCompactWidth) 7.dp else 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (isRectangularBar || mwCapsule.isCompactWidth) 7.dp else 10.dp),
        ) {
            Box(
                modifier = Modifier.size(effectiveCoverDp.dp),
            ) {
                AsyncImage(
                    model = media.thumbnailUrl?.resize(256, 256),
                    contentDescription = media.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            if (miniStyle == MiniPlayerStyle.VINYL_SPIN) rotationZ = vinylSpinState?.value ?: 0f
                        }
                        .clip(coverShape)
                        .background(Color.White.copy(alpha = 0.08f))
                        .border(
                            width = if (miniStyle == MiniPlayerStyle.VINYL_SPIN) 1.2.dp else 0.7.dp,
                            color = if (miniStyle == MiniPlayerStyle.VINYL_SPIN) Color(0xFFE6C27A).copy(alpha = 0.65f)
                            else Color.White.copy(alpha = if (isRectangularBar) 0.14f else glassLevel.borderAlpha),
                            shape = coverShape,
                        ),
                )
                if (miniStyle == MiniPlayerStyle.VINYL_SPIN) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size((capsuleSize.coverDp * 0.24f).dp)
                            .clip(CircleShape)
                            .background(Color(0xFF141210))
                            .border(0.8.dp, Color(0xFFE6C27A).copy(alpha = 0.75f), CircleShape),
                    )
                } else if (miniStyle.usesColorOsArcs) {
                    ColorOs17CoverWaveBadge(
                        isPlaying = isPlaying,
                        animate = isPlaying && !isObscured,
                        size = (capsuleSize.coverDp * 0.37f).dp,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .offset(x = 2.dp, y = 2.dp),
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = media.title,
                    color = Color.White,
                    fontSize = capsuleSize.titleSp.sp,
                    lineHeight = (capsuleSize.titleSp + 3f).sp,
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
                        color = Color.White.copy(alpha = 0.76f),
                        fontSize = capsuleSize.subtitleSp.sp,
                        lineHeight = (capsuleSize.subtitleSp + 3f).sp,
                        fontWeight = FontWeight.Normal,
                        style = TextStyle(shadow = ChromeTextLegibilityShadow),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (miniStyle == MiniPlayerStyle.DYNAMIC_ISLAND) {
                ColorOs17CoverWaveBadge(
                    isPlaying = isPlaying,
                    animate = isPlaying && !isObscured,
                    size = 20.dp,
                )
            }

            val (showMiniLike) = rememberPreference(MiniPlayerShowLikeKey, defaultValue = true)
            val (showMiniNext) = rememberPreference(MiniPlayerShowNextKey, defaultValue = true)
            val isWideBar = isRectangularBar || miniStyle.collapsedMode == MiniCollapsedMode.TWO_PIECE_WIDE

            if (isWideBar) {
                // Apple Music / Spotify / YouTube Music / Wide Vinyl & Progress inline controls
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    if (miniStyle == MiniPlayerStyle.SPOTIFY_BAR && showMiniLike) {
                        val liked by (connection?.currentSong ?: EmptyLiveSongFlow).collectAsState()
                        val isLiked = liked?.song?.liked == true
                        val likeInteraction = remember { MutableInteractionSource() }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(34.dp)
                                .pressBounce(likeInteraction, pressedScale = 0.86f)
                                .clip(CircleShape)
                                .clickable(interactionSource = likeInteraction, indication = RemoteFocus) {
                                    currentHaptics?.play(if (isLiked) HapticCue.UNLIKE else HapticCue.LIKE)
                                    currentConnection?.toggleLike()
                                },
                        ) {
                            Icon(
                                painter = painterResource(if (isLiked) R.drawable.ic_untitled_heart else R.drawable.ic_untitled_heart_unfill),
                                contentDescription = null,
                                tint = if (isLiked) Color(0xFF1DB954) else Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                    val playInteraction = remember { MutableInteractionSource() }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(34.dp)
                            .pressBounce(playInteraction, pressedScale = 0.86f)
                            .clip(CircleShape)
                            .clickable(interactionSource = playInteraction, indication = RemoteFocus) {
                                currentHaptics?.play(HapticCue.TAP)
                                currentConnection?.togglePlayPause()
                            },
                    ) {
                        Icon(
                            painter = painterResource(if (isPlaying) R.drawable.pause else R.drawable.play),
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    if (showMiniNext) {
                        val nextInteraction = remember { MutableInteractionSource() }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(32.dp)
                                .pressBounce(nextInteraction, pressedScale = 0.86f)
                                .clip(CircleShape)
                                .clickable(interactionSource = nextInteraction, indication = RemoteFocus) {
                                    currentHaptics?.play(HapticCue.CONFIRM)
                                    currentConnection?.seekToNext()
                                },
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.skip_next),
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.90f),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            } else {
                val playInteraction = remember { MutableInteractionSource() }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(effectivePlayBtnDp.dp)
                        .pressBounce(playInteraction, pressedScale = 0.88f)
                        .clip(CircleShape)
                        .drawWithCache {
                            val fillBrush = Brush.verticalGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = if (isPlaying) 0.28f else 0.20f),
                                    Color.White.copy(alpha = 0.13f),
                                ),
                            )
                            val glowColor = when (miniStyle) {
                                MiniPlayerStyle.VINYL_SPIN -> Color(0xFFE6C27A)
                                else -> lookAccent ?: Color(0xFF1DB954)
                            }
                            val glowBrush = Brush.radialGradient(
                                colors = listOf(
                                    glowColor.copy(alpha = 0.28f),
                                    Color.Transparent,
                                ),
                                center = Offset(size.width / 2f, size.height / 2f),
                                radius = size.minDimension * 0.72f,
                            )
                            onDrawBehind {
                                if (miniStyle == MiniPlayerStyle.MINIMAL_OLED || miniStyle == MiniPlayerStyle.DYNAMIC_ISLAND) {
                                    drawRect(Color.White.copy(alpha = if (isPlaying) 0.14f else 0.08f))
                                } else {
                                    drawRect(brush = fillBrush)
                                    if (isPlaying) {
                                        drawCircle(brush = glowBrush)
                                    }
                                }
                            }
                        }
                        .border(
                            width = 0.9.dp,
                            color = when (miniStyle) {
                                MiniPlayerStyle.VINYL_SPIN -> Color(0xFFE6C27A).copy(alpha = 0.45f)
                                MiniPlayerStyle.MINIMAL_OLED, MiniPlayerStyle.DYNAMIC_ISLAND -> Color.White.copy(alpha = 0.20f)
                                else -> Color.White.copy(alpha = (glassLevel.borderAlpha + 0.06f).coerceAtMost(0.50f))
                            },
                            shape = CircleShape,
                        )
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
                        modifier = Modifier.size((effectivePlayBtnDp * 0.47f).dp),
                    )
                }
            }
        }

        com.mochyy.mochymusic.ui.holiday.HolidayDockOverlay(
            brushState = capsuleBrushState,
            obscured = obscured,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun LiveCapsuleProgressBar(
    trackMediaId: String,
    isPlaying: Boolean,
    obscured: () -> Boolean,
    miniStyle: MiniPlayerStyle = MiniPlayerStyle.COLOROS_CAPSULE,
    accentWash: (() -> Color)? = null,
    fallbackAccent: Color? = null,
    modifier: Modifier = Modifier,
) {
    val playerConnection = LocalPlayerConnection.current
    val clock = remember(playerConnection) { PlaybackClock(playerConnection) }
    val fractionState = remember { mutableFloatStateOf(0f) }
    val currentAccentWash by rememberUpdatedState(accentWash)

    LaunchedEffect(clock, playerConnection, trackMediaId, isPlaying, obscured) {
        if (playerConnection == null) {
            fractionState.floatValue = 0f
            return@LaunchedEffect
        }
        while (isActive) {
            if (obscured()) {
                snapshotFlow { !obscured() }.first { it }
                continue
            }
            val dur = playerConnection.effectiveDurationMs
            val next = if (dur > 0L) (clock().toFloat() / dur.toFloat()).coerceIn(0f, 1f) else 0f
            if (abs(next - fractionState.floatValue) >= 0.001f || next == 0f) {
                fractionState.floatValue = next
            }
            if (!playerConnection.isEffectivelyPlayingNow && clock.awaitIfPaused()) {
                continue
            }
            delay(250L)
        }
    }

    // loopPaint keeps 4Hz playback progress ticks inside this bounded RenderNode without dirtying the root window
    Spacer(
        modifier = modifier
            .loopPaint {
                val baseAccent = fallbackAccent ?: Color(0xFF8AB4F8)
                val progressFillBrush = Brush.horizontalGradient(
                    0f to baseAccent.copy(alpha = 0.16f),
                    0.85f to baseAccent.copy(alpha = 0.30f),
                    1f to Color.White.copy(alpha = 0.30f),
                    startX = 0f,
                    endX = size.width.coerceAtLeast(1f),
                )
                val strokePx = when (miniStyle) {
                    MiniPlayerStyle.YOUTUBE_MUSIC_BAR -> 2.dp.toPx()
                    MiniPlayerStyle.MINIMAL_OLED, MiniPlayerStyle.DYNAMIC_ISLAND -> 1.5.dp.toPx()
                    else -> 1.8.dp.toPx()
                }
                val insetPx = when (miniStyle) {
                    MiniPlayerStyle.YOUTUBE_MUSIC_BAR -> 0f
                    MiniPlayerStyle.SPOTIFY_BAR -> 6.dp.toPx()
                    else -> 28.dp.toPx()
                }
                val cap = if (miniStyle == MiniPlayerStyle.YOUTUBE_MUSIC_BAR) StrokeCap.Butt else StrokeCap.Round
                return@loopPaint {
                    val frac = fractionState.floatValue.coerceIn(0f, 1f)
                    if (miniStyle == MiniPlayerStyle.PROGRESS_FILL) {
                        if (frac > 0.002f) {
                            val fillW = (size.width * frac).coerceAtLeast(1f)
                            clipRect(left = 0f, top = 0f, right = fillW, bottom = size.height) {
                                drawRect(brush = progressFillBrush)
                            }
                        }
                    } else {
                        val y = size.height - strokePx / 2f
                        val trackW = (size.width - insetPx * 2f).coerceAtLeast(0f)
                        if (trackW > 0f) {
                            val start = Offset(insetPx, y)
                            drawLine(
                                color = Color.White.copy(alpha = 0.16f),
                                start = start,
                                end = Offset(insetPx + trackW, y),
                                strokeWidth = strokePx,
                                cap = cap,
                            )
                            if (frac > 0.002f) {
                                val fillTint = when (miniStyle) {
                                    MiniPlayerStyle.YOUTUBE_MUSIC_BAR -> Color(0xFFFF0033)
                                    MiniPlayerStyle.SPOTIFY_BAR -> Color.White
                                    MiniPlayerStyle.VINYL_SPIN -> Color(0xFFE6C27A)
                                    else -> currentAccentWash?.invoke()?.takeIf { it.alpha > 0.02f } ?: fallbackAccent ?: Color.White
                                }
                                drawLine(
                                    color = fillTint.copy(alpha = 0.92f),
                                    start = start,
                                    end = Offset(insetPx + trackW * frac, y),
                                    strokeWidth = strokePx,
                                    cap = cap,
                                )
                            }
                        }
                    }
                }
            },
    )
}

@Composable
private fun ColorOs17GlassOrb(
    screen: Screens,
    size: Dp,
    miniStyle: MiniPlayerStyle = MiniPlayerStyle.COLOROS_CAPSULE,
    glassLevel: MiniCapsuleGlassLevel = MiniCapsuleGlassLevel.BALANCED,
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
    val uiLook = LocalAppUiLook.current
    val orbTint = if (uiLook == AppUiLook.MOCHY) Color.White else uiLook.accentColor()
    // Screens.Home/Search/Library use R.raw.* SVGs decoded by Coil SvgDecoder; painterResource crashes on raw SVGs
    val iconPainter = rememberAsyncImagePainter(model = screen.iconIdActive)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .press3D(maxTilt = 4.5f, pressedScale = 0.88f)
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
        val orbShape = remember(miniStyle) {
            when (miniStyle) {
                MiniPlayerStyle.APPLE_MUSIC -> RoundedCornerShape(14.dp)
                MiniPlayerStyle.SPOTIFY_BAR -> RoundedCornerShape(10.dp)
                MiniPlayerStyle.YOUTUBE_MUSIC_BAR -> RoundedCornerShape(8.dp)
                else -> CircleShape
            }
        }
        if (miniStyle == MiniPlayerStyle.MINIMAL_OLED || miniStyle == MiniPlayerStyle.DYNAMIC_ISLAND) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(orbShape)
                    .background(if (miniStyle == MiniPlayerStyle.DYNAMIC_ISLAND) Color.Black else Color(0xFF060608))
                    .border(0.9.dp, Color.White.copy(alpha = 0.20f), orbShape),
            )
        } else if (miniStyle == MiniPlayerStyle.YOUTUBE_MUSIC_BAR) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(orbShape)
                    .background(Color(0xFF212121))
                    .border(0.7.dp, Color.White.copy(alpha = 0.12f), orbShape),
            )
        } else {
            // On LOW blur tier (mid-range GPUs), avoid running 2 extra full-screen glassRoot replays + AGSL shaders
            // on these tiny 50dp side orbs while scrolling; keep a sleek optical specular obsidian orb instead
            val useLiveOrbBlur = LocalBlurQuality.current != com.mochyy.mochymusic.constants.BlurQuality.LOW
            if (useLiveOrbBlur) {
                FrostedChromeGlass(
                    state = glassState,
                    pureBlack = pureBlack,
                    accentWash = accentWash,
                    modifier = Modifier.fillMaxSize().clip(orbShape),
                    fallbackBlur = true,
                    obscured = obscured,
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(orbShape)
                        .drawWithCache {
                            val base = if (pureBlack) Color(0xE008080A) else Color(0xDE16161A)
                            val sheen = Brush.verticalGradient(
                                0f to Color.White.copy(alpha = 0.22f),
                                0.45f to Color.White.copy(alpha = 0.04f),
                                1f to Color.White.copy(alpha = 0.08f),
                            )
                            onDrawBehind {
                                drawRect(base)
                                val wash = accentWash?.invoke()
                                if (wash != null && wash.alpha > 0.01f) {
                                    drawRect(wash.copy(alpha = wash.alpha * 0.45f))
                                }
                                drawRect(brush = sheen)
                            }
                        },
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(orbShape)
                    .background(
                        when (miniStyle) {
                            MiniPlayerStyle.APPLE_MUSIC -> Color(0xFF232327).copy(alpha = 0.72f)
                            MiniPlayerStyle.SPOTIFY_BAR -> Color(0xFF1D1D1D).copy(alpha = 0.85f)
                            else -> Color.White.copy(alpha = glassLevel.orbOverlayAlpha)
                        },
                    )
                    .border(
                        width = 0.85.dp,
                        color = if (miniStyle == MiniPlayerStyle.VINYL_SPIN) Color(0xFFE6C27A).copy(alpha = 0.36f)
                        else Color.White.copy(alpha = glassLevel.borderAlpha),
                        shape = orbShape,
                    ),
            )
            com.mochyy.mochymusic.ui.holiday.HolidayPillSnowCap(
                compact = true,
                seed = 7,
                modifier = Modifier.fillMaxSize().clip(orbShape),
            )
        }
        Icon(
            painter = iconPainter,
            contentDescription = stringResource(screen.titleId),
            tint = orbTint,
            modifier = Modifier.size(23.dp),
        )
    }
}
