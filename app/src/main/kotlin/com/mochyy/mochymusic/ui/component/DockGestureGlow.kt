// DockGestureGlow.kt
// Threshold-triggered luminous glow for the floating navigation dock and ColorOS 17 Live Capsule.
// Pure GPU drawing inside drawWithContent: zero recompositions and zero layout passes on drag or scroll frames.

package com.mochyy.mochymusic.ui.component

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.mochyy.mochymusic.constants.AppUiLook
import com.mochyy.mochymusic.ui.theme.LookShapes
import com.mochyy.mochymusic.ui.theme.LookTheme
import com.mochyy.mochymusic.ui.theme.accentColor
import kotlin.math.abs

internal const val DockDragEdgeGlowStart = 0.06f
internal const val DockDragEdgeGlowFull = 0.45f
internal const val DockDragEdgeCrossed = 0.18f

internal const val DockScrollGlowStart = 0.45f
internal const val DockScrollGlowCrossed = 0.95f

internal const val DockOverscrollGlowStart = 0.28f
internal const val DockOverscrollGlowFull = 0.72f
internal const val DockOverscrollGlowCrossed = 0.65f

internal const val CapsuleDragGlowStart = 0.35f

internal data class DockThresholdGlowState(
    /** 0f..1f overall glow intensity (0 = invisible, ramps past activation threshold, peaks at/beyond trigger threshold). */
    val intensity: Float = 0f,
    /** 0f..1f normalized horizontal focus along the dock (0 = left edge, 0.5 = center, 1 = right edge). */
    val focusX: Float = 0.5f,
    /** 0f..1f normalized vertical focus along the dock (0 = top edge, 0.5 = center, 1 = bottom edge). */
    val focusY: Float = 0.5f,
    /** true once the active gesture has crossed its trigger threshold. */
    val crossed: Boolean = false,
)

private fun glowSmoothstep(value: Float): Float {
    val c = value.coerceIn(0f, 1f)
    return c * c * (3f - 2f * c)
}

/**
 * Computes glow state when dragging across tabs on the full dock bar or pushing past its left/right edges.
 */
internal fun computeDockDragThresholdGlow(
    rawTabPos: Float,
    tabCount: Int,
    dragGlow: Float,
    thresholdPulse: Float,
): DockThresholdGlowState {
    if (tabCount <= 0) return DockThresholdGlowState()
    val activeDrag = dragGlow.coerceIn(0f, 1f)
    val pulse = thresholdPulse.coerceIn(0f, 1f)
    if (activeDrag <= 0.001f && pulse <= 0.001f) return DockThresholdGlowState()

    val maxIdx = (tabCount - 1).toFloat()
    if (activeDrag > 0.001f && rawTabPos < -DockDragEdgeGlowStart) {
        val over = -rawTabPos
        val t = glowSmoothstep((over - DockDragEdgeGlowStart) / (DockDragEdgeGlowFull - DockDragEdgeGlowStart))
        val intensity = ((0.38f + 0.62f * t) * activeDrag + 0.28f * pulse).coerceIn(0f, 1f)
        return DockThresholdGlowState(
            intensity = intensity,
            focusX = 0.02f,
            focusY = 0.5f,
            crossed = over >= DockDragEdgeCrossed || pulse > 0.25f,
        )
    }
    if (activeDrag > 0.001f && rawTabPos > maxIdx + DockDragEdgeGlowStart) {
        val over = rawTabPos - maxIdx
        val t = glowSmoothstep((over - DockDragEdgeGlowStart) / (DockDragEdgeGlowFull - DockDragEdgeGlowStart))
        val intensity = ((0.38f + 0.62f * t) * activeDrag + 0.28f * pulse).coerceIn(0f, 1f)
        return DockThresholdGlowState(
            intensity = intensity,
            focusX = 0.98f,
            focusY = 0.5f,
            crossed = over >= DockDragEdgeCrossed || pulse > 0.25f,
        )
    }

    val clamped = rawTabPos.coerceIn(0f, maxIdx)
    val focusX = ((clamped + 0.5f) / tabCount.toFloat()).coerceIn(0.08f, 0.92f)
    val intensity = (0.48f * activeDrag + 0.52f * pulse).coerceIn(0f, 1f)
    return DockThresholdGlowState(
        intensity = intensity,
        focusX = focusX,
        focusY = 0.5f,
        crossed = pulse > 0.25f,
    )
}

/**
 * Computes glow state when scrolling down toward the dock collapse threshold or pulling into vertical overscroll.
 */
internal fun computeDockScrollThresholdGlow(
    squeeze: Float,
    overscrollY: Float,
    maxOverscrollPx: Float,
): DockThresholdGlowState {
    val clampedSqueeze = squeeze.coerceIn(0f, 1f)
    val scrollState = if (clampedSqueeze > DockScrollGlowStart) {
        val t = glowSmoothstep((clampedSqueeze - DockScrollGlowStart) / (1f - DockScrollGlowStart))
        DockThresholdGlowState(
            intensity = t * 0.88f,
            focusX = 0.5f,
            focusY = 0.06f,
            crossed = clampedSqueeze >= DockScrollGlowCrossed,
        )
    } else {
        DockThresholdGlowState()
    }

    val norm = if (maxOverscrollPx > 0f) (abs(overscrollY) / maxOverscrollPx).coerceIn(0f, 1.2f) else 0f
    val overscrollState = if (norm > DockOverscrollGlowStart) {
        val t = glowSmoothstep((norm - DockOverscrollGlowStart) / (DockOverscrollGlowFull - DockOverscrollGlowStart))
        DockThresholdGlowState(
            intensity = t * 0.92f,
            focusX = 0.5f,
            focusY = if (overscrollY > 0f) 0.04f else 0.96f,
            crossed = norm >= DockOverscrollGlowCrossed,
        )
    } else {
        DockThresholdGlowState()
    }

    return mergeDockGlows(scrollState, overscrollState)
}

/**
 * Computes directional threshold glow when dragging the collapsed ColorOS 17 Live Capsule
 * horizontally (next/prev track) or vertically (open player / expand dock).
 */
internal fun computeCapsuleDragThresholdGlow(
    axis: Int,
    totalDx: Float,
    totalDy: Float,
    skipThresholdPx: Float,
    openThresholdPx: Float,
    expandThresholdPx: Float,
): DockThresholdGlowState {
    fun ramp(ratio: Float): Float = when {
        ratio <= CapsuleDragGlowStart -> 0f
        ratio >= 1f -> 1f
        else -> 0.68f * glowSmoothstep((ratio - CapsuleDragGlowStart) / (1f - CapsuleDragGlowStart))
    }

    return when (axis) {
        1 -> {
            if (skipThresholdPx <= 0f || abs(totalDx) <= 0.1f) return DockThresholdGlowState()
            val ratio = abs(totalDx) / skipThresholdPx
            val intensity = ramp(ratio)
            if (intensity <= 0f) return DockThresholdGlowState()
            DockThresholdGlowState(
                intensity = intensity,
                focusX = if (totalDx < 0f) 0.03f else 0.97f,
                focusY = 0.5f,
                crossed = ratio >= 1f,
            )
        }
        2 -> {
            if (abs(totalDy) <= 0.1f) return DockThresholdGlowState()
            val threshold = if (totalDy < 0f) openThresholdPx else expandThresholdPx
            if (threshold <= 0f) return DockThresholdGlowState()
            val ratio = abs(totalDy) / threshold
            val intensity = ramp(ratio)
            if (intensity <= 0f) return DockThresholdGlowState()
            DockThresholdGlowState(
                intensity = intensity,
                focusX = 0.5f,
                focusY = if (totalDy < 0f) 0.04f else 0.96f,
                crossed = ratio >= 1f,
            )
        }
        else -> DockThresholdGlowState()
    }
}

internal fun mergeDockGlows(
    first: DockThresholdGlowState,
    second: DockThresholdGlowState,
): DockThresholdGlowState = if (second.intensity > first.intensity) second else first

internal fun resolveDockGlowColor(
    uiLook: AppUiLook,
    accentWash: (() -> Color)?,
): Color {
    if (uiLook != AppUiLook.MOCHY) {
        return lerp(uiLook.accentColor(), Color.White, 0.35f)
    }
    val wash = accentWash?.invoke()
    return if (wash != null && wash.alpha > 0.05f) {
        lerp(wash.copy(alpha = 1f), Color.White, 0.55f)
    } else {
        Color(0xFFF2F6FF)
    }
}

/**
 * Draws a localized radial aura + luminous rim highlight along the dock's rounded edge,
 * anchored at [state.focusX]/[state.focusY] and intensifying crisply once [state.crossed] is true.
 */
internal fun DrawScope.drawDockThresholdGlow(
    state: DockThresholdGlowState,
    glowColor: Color,
    cornerRadius: Float,
) {
    val intensity = state.intensity.coerceIn(0f, 1f)
    if (intensity <= 0.004f || size.width <= 0f || size.height <= 0f) return

    val center = Offset(
        x = size.width * state.focusX.coerceIn(0f, 1f),
        y = size.height * state.focusY.coerceIn(0f, 1f),
    )
    val resolvedCorner = if (LookShapes.square) 0f else cornerRadius.coerceAtLeast(0f)

    if (LookTheme.pureOutline || LookTheme.noBlur) {
        val strokePx = (if (state.crossed) 2.2.dp else 1.5.dp).toPx()
        val half = strokePx / 2f
        val rimRadius = maxOf(size.height * 1.4f, size.width * 0.48f).coerceAtLeast(1f)
        drawRoundRect(
            brush = Brush.radialGradient(
                0f to glowColor.copy(alpha = 0.85f * intensity),
                0.55f to glowColor.copy(alpha = 0.35f * intensity),
                1f to Color.Transparent,
                center = center,
                radius = rimRadius,
            ),
            topLeft = Offset(half, half),
            size = Size((size.width - strokePx).coerceAtLeast(0f), (size.height - strokePx).coerceAtLeast(0f)),
            cornerRadius = CornerRadius((resolvedCorner - half).coerceAtLeast(0f)),
            style = Stroke(strokePx),
        )
        return
    }

    // 1. Soft inner radial ambient bloom anchored at the active gesture edge/position
    val bloomRadius = (maxOf(size.height * 1.25f, size.width * 0.34f) * (0.85f + 0.30f * intensity)).coerceAtLeast(1f)
    val coreAlpha = (0.24f + if (state.crossed) 0.14f else 0f) * intensity
    val midAlpha = (0.12f + if (state.crossed) 0.08f else 0f) * intensity
    drawRoundRect(
        brush = Brush.radialGradient(
            0f to Color.White.copy(alpha = coreAlpha * 0.85f),
            0.28f to glowColor.copy(alpha = coreAlpha),
            0.65f to glowColor.copy(alpha = midAlpha),
            1f to Color.Transparent,
            center = center,
            radius = bloomRadius,
        ),
        topLeft = Offset.Zero,
        size = size,
        cornerRadius = CornerRadius(resolvedCorner),
    )

    // 2. Directional luminous outer rim concentrated around the threshold contact point
    val outerStrokePx = (if (state.crossed) 2.4.dp else 1.8.dp).toPx()
    val outerHalf = outerStrokePx / 2f
    val rimRadius = (maxOf(size.height * 1.55f, size.width * 0.46f) * (0.90f + 0.25f * intensity)).coerceAtLeast(1f)
    val rimAlpha = (0.72f + if (state.crossed) 0.22f else 0f) * intensity
    drawRoundRect(
        brush = Brush.radialGradient(
            0f to glowColor.copy(alpha = rimAlpha),
            0.48f to glowColor.copy(alpha = 0.32f * intensity),
            1f to Color.Transparent,
            center = center,
            radius = rimRadius,
        ),
        topLeft = Offset(outerHalf, outerHalf),
        size = Size((size.width - outerStrokePx).coerceAtLeast(0f), (size.height - outerStrokePx).coerceAtLeast(0f)),
        cornerRadius = CornerRadius((resolvedCorner - outerHalf).coerceAtLeast(0f)),
        style = Stroke(outerStrokePx),
    )

    // 3. Crystalline white specular core along the rim for instant tactile threshold confirmation
    val coreStrokePx = 1.dp.toPx()
    val coreHalf = coreStrokePx / 2f
    val specAlpha = (if (state.crossed) 0.78f else 0.42f) * intensity
    val specRadius = maxOf(size.height * 1.05f, size.width * 0.28f).coerceAtLeast(1f)
    drawRoundRect(
        brush = Brush.radialGradient(
            0f to Color.White.copy(alpha = specAlpha),
            0.55f to Color.White.copy(alpha = specAlpha * 0.25f),
            1f to Color.Transparent,
            center = center,
            radius = specRadius,
        ),
        topLeft = Offset(coreHalf, coreHalf),
        size = Size((size.width - coreStrokePx).coerceAtLeast(0f), (size.height - coreStrokePx).coerceAtLeast(0f)),
        cornerRadius = CornerRadius((resolvedCorner - coreHalf).coerceAtLeast(0f)),
        style = Stroke(coreStrokePx),
    )
}
