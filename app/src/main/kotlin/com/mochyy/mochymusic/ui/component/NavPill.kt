// the lit tab's pill: one shape that stretches from tab to tab, lifts while a finger is on the bar and follows it across, drawn by mochy or by a look's glass

package com.mochyy.mochymusic.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring as exactSpring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.mochyy.mochymusic.constants.BounceIntensity
import com.mochyy.mochymusic.ui.motion.MotionGroup
import com.mochyy.mochymusic.ui.motion.curved
import com.mochyy.mochymusic.ui.motion.spring
import com.mochyy.mochymusic.ui.motion.tween
import com.mochyy.mochymusic.ui.theme.LookShapes
import com.mochyy.mochymusic.ui.theme.LookTheme
import com.mochyy.mochymusic.ui.utils.AppMotion
import com.mochyy.mochymusic.ui.utils.smoothFrames
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt

// the pill sits this far in from the bar's top, bottom and both ends
private val NavHighlightInset = 5.dp

// room between a pill and where its neighbour's would be
private val NavHighlightGap = 4.dp

// half the gap is the row's padding and half is inside each slot, so the pill sits as far from the ends as from the top and bottom
internal val NavRowPadding = NavHighlightInset - NavHighlightGap / 2

// elastic ColorOS 17 sliding indicator: the front edge springs ahead so the pill stretches organically toward the target tab, scaled dynamically by BounceIntensity
private fun navHighlightLead(): androidx.compose.animation.core.SpringSpec<Float> {
    val b = AppMotion.effectiveBounceIntensity
    return when (b) {
        BounceIntensity.OFF -> exactSpring(dampingRatio = 1f, stiffness = 540f)
        BounceIntensity.LIGHT -> exactSpring(dampingRatio = 0.76f, stiffness = 460f)
        BounceIntensity.MEDIUM -> exactSpring(dampingRatio = 0.56f, stiffness = 400f)
        BounceIntensity.STRONG -> exactSpring(dampingRatio = 0.44f, stiffness = 350f)
    }
}

private fun navHighlightTrail(): androidx.compose.animation.core.SpringSpec<Float> {
    val b = AppMotion.effectiveBounceIntensity
    return when (b) {
        BounceIntensity.OFF -> exactSpring(dampingRatio = 1f, stiffness = 420f)
        BounceIntensity.LIGHT -> exactSpring(dampingRatio = 0.78f, stiffness = 240f)
        BounceIntensity.MEDIUM -> exactSpring(dampingRatio = 0.58f, stiffness = 190f)
        BounceIntensity.STRONG -> exactSpring(dampingRatio = 0.46f, stiffness = 165f)
    }
}

private val NavDragFollowSpring = exactSpring<Float>(dampingRatio = 0.75f, stiffness = 620f)

// rising under a finger overshoots gently; settling back uses the active bounce spring
private fun pillRise(): androidx.compose.animation.core.SpringSpec<Float> {
    val b = AppMotion.effectiveBounceIntensity
    return exactSpring(
        dampingRatio = b.pressReleaseDamping.coerceIn(0.44f, 1f),
        stiffness = if (b == BounceIntensity.OFF) 520f else 360f,
    )
}

private fun pillSettle(): androidx.compose.animation.core.SpringSpec<Float> {
    val b = AppMotion.effectiveBounceIntensity
    return exactSpring(
        dampingRatio = b.pressReleaseDamping.coerceIn(0.42f, 1f),
        stiffness = if (b == BounceIntensity.OFF) 460f else b.overscrollStiffness * 0.85f,
    )
}

internal fun rubberBandTabPosition(rawPos: Float, tabCount: Int, maxOvershoot: Float = 0.24f): Float {
    if (tabCount <= 1) return 0f
    val maxIdx = (tabCount - 1).toFloat()
    return when {
        rawPos < 0f -> {
            val over = -rawPos
            -maxOvershoot * (1f - exp((-over / maxOvershoot).toDouble()).toFloat())
        }
        rawPos > maxIdx -> {
            val over = rawPos - maxIdx
            maxIdx + maxOvershoot * (1f - exp((-over / maxOvershoot).toDouble()).toFloat())
        }
        else -> rawPos
    }
}

private val NavHighlightLead by curved(MotionGroup.TABS) { MotionGroup.TABS.spring<Float>(dampingRatio = 0.93f, stiffness = 560f) }
private val NavHighlightTrail by curved(MotionGroup.TABS) { MotionGroup.TABS.spring<Float>(dampingRatio = 0.95f, stiffness = 270f) }
private val PillRise by curved(MotionGroup.TABS) { MotionGroup.TABS.spring<Float>(dampingRatio = 0.74f, stiffness = 420f) }
private val PillSettle by curved(MotionGroup.TABS) { MotionGroup.TABS.spring<Float>(dampingRatio = 0.88f, stiffness = 260f) }

// after a plain tap the tab's own click picks the page; if nothing changes by then, the pill goes back to the lit tab
private const val TapSettleMs = 450L

/** what a look's glass hears about the pill, in the bar's own pixels, read while drawing */
class ChromePill(
    val rect: Rect,
    val shown: Float,
    val lift: Float,
    val tabs: Int = 0,
    /** the middle of the first tab, and how far the next one is from it */
    val firstTab: Float = 0f,
    val tabStep: Float = 0f,
)

/** where the pill is, in tabs: its back and front edges, how shown it is, and how lifted by a finger */
@Stable
internal class NavPillState(initial: Int) {
    val start = Animatable(initial.coerceAtLeast(0).toFloat())
    val end = Animatable(initial.coerceAtLeast(0).toFloat())
    val shown = Animatable(if (initial >= 0) 1f else 0f)
    val lift = Animatable(0f)
    /** unclamped tab position during drag so edge overshoot (< 0 or > tabCount - 1) can drive dock edge glow */
    var dragRawPos by mutableFloatStateOf(initial.coerceAtLeast(0).toFloat())
    /** 0f..1f smooth glow ramp while dragging across the dock */
    val dragGlow = Animatable(0f)
    /** 0f..1f luminous pulse triggered when a drag crosses a tab threshold or edge boundary */
    val thresholdPulse = Animatable(0f)

    suspend fun pulseThreshold() {
        thresholdPulse.snapTo(1f)
        thresholdPulse.animateTo(0f, MotionGroup.TABS.tween(320))
    }

    /** the pill in the tab row's own pixels, null while hidden */
    fun rect(rowSize: Size, tabCount: Int, density: Density): Rect? {
        if (tabCount == 0 || shown.value <= 0f) return null
        val slot = rowSize.width / tabCount
        val halfGap = with(density) { NavHighlightGap.toPx() } / 2f
        val inset = with(density) { NavHighlightInset.toPx() }
        return Rect(start.value * slot + halfGap, inset, (end.value + 1f) * slot - halfGap, rowSize.height - inset)
    }

    /** the pill as a bar's glass sees it, for a row sitting [rowPadding] in from both of the bar's ends */
    fun forGlass(barSize: Size, rowPadding: Float, tabCount: Int, density: Density): ChromePill? {
        val rect = rect(Size(barSize.width - rowPadding * 2f, barSize.height), tabCount, density) ?: return null
        val step = (barSize.width - rowPadding * 2f) / tabCount
        return ChromePill(rect.translate(rowPadding, 0f), shown.value, lift.value, tabCount, rowPadding + step / 2f, step)
    }

    /** how much the lifted lens sits over tab [index], 0 to 1, for a tab that lights up under it; read while drawing */
    fun hoverOver(index: Int): Float {
        val middle = (start.value + end.value) / 2f
        return (1f - kotlin.math.abs(middle - index)).coerceIn(0f, 1f) * lift.value
    }

    // the new tab's page is built on the frame the pill is moving, so its springs run on capped frames and glide through that instead of jumping
    suspend fun moveTo(target: Float) = smoothFrames {
        val movingRight = target > (start.value + end.value) / 2f
        val lead = navHighlightLead()
        val trail = navHighlightTrail()
        launch { start.animateTo(target, if (movingRight) trail else lead) }
        end.animateTo(target, if (movingRight) lead else trail)
    }

    // stretches the leading edge slightly ahead of the finger during drag for an elastic liquid feel
    suspend fun dragFollow(pos: Float, deltaTabs: Float) = smoothFrames {
        val stretch = (deltaTabs * 0.45f).coerceIn(-0.22f, 0.22f)
        val targetStart = pos + minOf(0f, stretch)
        val targetEnd = pos + maxOf(0f, stretch)
        launch { start.animateTo(targetStart, NavDragFollowSpring) }
        end.animateTo(targetEnd, NavDragFollowSpring)
    }
}

/** the pill for a bar, following [selectedIndex]: it fades out when no tab is lit and back in where it belongs */
@Composable
internal fun rememberNavPill(selectedIndex: Int): NavPillState {
    val pill = remember { NavPillState(selectedIndex) }
    LaunchedEffect(selectedIndex) {
        if (selectedIndex < 0) {
            smoothFrames { pill.shown.animateTo(0f, MotionGroup.TABS.tween(200)) }
            return@LaunchedEffect
        }
        val target = selectedIndex.toFloat()
        // back from no lit tab, it fades in where it belongs rather than sliding over from the old one
        if (pill.shown.value == 0f) {
            pill.start.snapTo(target)
            pill.end.snapTo(target)
        }
        launch { smoothFrames { pill.shown.animateTo(1f, MotionGroup.TABS.tween(200)) } }
        pill.moveTo(target)
    }
    return pill
}

/** mochy's own pill behind the lit tab, left out while [drawn] says the look's glass draws it; only read while drawing, so it never recomposes the bar */
internal fun Modifier.navHighlight(pill: NavPillState, tabCount: Int, drawn: () -> Boolean = { true }): Modifier = drawBehind {
    if (!drawn()) return@drawBehind
    val rect = pill.rect(size, tabCount, this) ?: return@drawBehind
    val lift = pill.lift.value
    // lifted, it swells a little past its slot and brightens, as if it rose off the bar
    val grow = lift * 3.dp.toPx()
    val corner = LookShapes.pill(rect.height + grow * 2f)
    val line = LookTheme.line
    val width = LookTheme.outline.toPx()
    if (line != null && width > 0f) {
        // a theme that draws things as lines gets the lit tab as a box round it, kept inside so the bar's clip can't shave it
        drawRoundRect(
            color = line,
            topLeft = Offset(rect.left - grow + width / 2f, rect.top - grow + width / 2f),
            size = Size(rect.width + grow * 2f - width, rect.height + grow * 2f - width),
            cornerRadius = CornerRadius(corner),
            style = Stroke(width),
            alpha = pill.shown.value,
        )
        return@drawBehind
    }
    val shown = pill.shown.value.coerceIn(0f, 1f)
    if (shown <= 0.001f) return@drawBehind
    val pillTopLeft = Offset(rect.left - grow, rect.top - grow)
    val pillSize = Size(rect.width + grow * 2f, rect.height + grow * 2f)
    drawRoundRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = (0.16f + 0.08f * lift) * shown),
                Color.White.copy(alpha = (0.10f + 0.06f * lift) * shown),
            ),
            startY = pillTopLeft.y,
            endY = pillTopLeft.y + pillSize.height,
        ),
        topLeft = pillTopLeft,
        size = pillSize,
        cornerRadius = CornerRadius(corner),
    )
    val strokePx = 1.dp.toPx()
    val half = strokePx / 2f
    drawRoundRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = (0.22f + 0.14f * lift) * shown),
                Color.White.copy(alpha = (0.06f + 0.06f * lift) * shown),
            ),
            startY = pillTopLeft.y,
            endY = pillTopLeft.y + pillSize.height,
        ),
        topLeft = Offset(pillTopLeft.x + half, pillTopLeft.y + half),
        size = Size(pillSize.width - strokePx, pillSize.height - strokePx),
        cornerRadius = CornerRadius((corner - half).coerceAtLeast(0f)),
        style = Stroke(strokePx),
    )
}

// a finger on the bar lifts the pill under it; a sideways drag takes over from the tabs and picks the tab it ends on, a plain tap stays the tab's own
private fun Modifier.navPillGesture(
    pill: NavPillState,
    tabCount: Int,
    selectedIndex: () -> Int,
    haptics: MochyHaptics,
    onPick: (Int) -> Unit,
): Modifier =
    pointerInput(pill, tabCount, haptics) {
        if (tabCount == 0) return@pointerInput
        coroutineScope {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val slot = size.width.toFloat() / tabCount
                fun rawTabAt(x: Float) = x / slot - 0.5f
                pill.dragRawPos = rawTabAt(down.position.x)
                launch { smoothFrames { pill.lift.animateTo(1f, pillRise()) } }
                launch { pill.moveTo(rubberBandTabPosition(rawTabAt(down.position.x), tabCount)) }
                var dragging = false
                var edgeBumped = false
                var travel = 0f
                var x = down.position.x
                var lastX = x
                var hoveredTab = rawTabAt(x).roundToInt().coerceIn(0, tabCount - 1)
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) break
                    val dx = change.position.x - lastX
                    lastX = change.position.x
                    travel += change.positionChange().x
                    x = change.position.x
                    if (!dragging && abs(travel) > viewConfiguration.touchSlop) {
                        dragging = true
                        haptics.play(HapticCue.TICK)
                        launch { pill.dragGlow.animateTo(1f, MotionGroup.TABS.tween(140)) }
                    }
                    if (dragging) {
                        // taking the moves here cancels the tab's own press, so a drag never also taps the tab it started on
                        change.consume()
                        val rawPos = rawTabAt(x)
                        pill.dragRawPos = rawPos
                        val isEdgeOver = rawPos < -DockDragEdgeCrossed || rawPos > (tabCount - 1) + DockDragEdgeCrossed
                        if (isEdgeOver && !edgeBumped) {
                            edgeBumped = true
                            haptics.play(HapticCue.EDGE_BUMP)
                            launch { pill.pulseThreshold() }
                        } else if (!isEdgeOver) {
                            edgeBumped = false
                        }
                        val pos = rubberBandTabPosition(rawPos, tabCount)
                        val over = rawPos.roundToInt().coerceIn(0, tabCount - 1)
                        if (over != hoveredTab) {
                            hoveredTab = over
                            haptics.play(HapticCue.TICK)
                            launch { pill.pulseThreshold() }
                        }
                        launch { pill.dragFollow(pos, dx / slot) }
                    }
                }
                launch { smoothFrames { pill.lift.animateTo(0f, pillSettle()) } }
                launch { pill.dragGlow.animateTo(0f, MotionGroup.TABS.tween(260)) }
                val target = rawTabAt(x).roundToInt().coerceIn(0, tabCount - 1)
                launch { pill.moveTo(target.toFloat()) }
                if (dragging) {
                    haptics.play(HapticCue.TAP)
                    onPick(target)
                } else {
                    launch {
                        delay(TapSettleMs)
                        val lit = selectedIndex()
                        if (lit >= 0 && lit != target) pill.moveTo(lit.toFloat())
                    }
                }
            }
        }
    }

/** lifts the pill under a finger and lets it be dragged across the tabs, picking the one it's let go on with [onPick] */
@Composable
internal fun Modifier.navPillDrag(pill: NavPillState, tabCount: Int, selectedIndex: Int, onPick: (Int) -> Unit): Modifier {
    val lit by rememberUpdatedState(selectedIndex)
    val pick by rememberUpdatedState(onPick)
    val haptics = LocalMochyHaptics.current
    return navPillGesture(pill, tabCount, { lit }, haptics) { pick(it) }
}
