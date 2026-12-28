// SpringOverscroll.kt
// App-wide iOS / ColorOS 17 elastic spring overscroll effect powered by LocalOverscrollFactory.
// Pure GPU RenderNode translation inside LayoutModifierNode.placeWithLayer:
// 0 recompositions, 0 re-measures, and 0 allocations on scroll and bounce frames.

package com.mochyy.mochymusic.ui.component

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.OverscrollEffect
import androidx.compose.foundation.OverscrollFactory
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Velocity
import com.mochyy.mochymusic.constants.BounceIntensity
import com.mochyy.mochymusic.ui.utils.AppMotion
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign
import kotlin.math.sqrt

internal const val OverscrollRubberCoeff = 0.55f
private const val MinFlingImpulseVelocityPx = 120f
private const val PullZeroEpsilon = 0.05f
private const val OffsetActiveEpsilon = 0.5f

/**
 * Classic iOS / ColorOS hyperbolic rubber-band curve:
 * linear slope [coeff] near 0, smoothly asymptotic to ±[maxOffset].
 */
internal fun iOsRubberBand(
    rawDrag: Float,
    maxOffset: Float,
    coeff: Float = OverscrollRubberCoeff,
): Float {
    if (maxOffset <= 0f || coeff <= 0f || rawDrag == 0f) return 0f
    val absRaw = abs(rawDrag)
    val mag = (coeff * absRaw * maxOffset) / (maxOffset + coeff * absRaw)
    return sign(rawDrag) * mag
}

/**
 * Exact inverse of [iOsRubberBand], used when catching a mid-bounce spring with a finger
 * so drag sensitivity resumes smoothly from the live pixel offset with zero jump.
 */
internal fun inverseIOsRubberBand(
    visualOffset: Float,
    maxOffset: Float,
    coeff: Float = OverscrollRubberCoeff,
): Float {
    if (maxOffset <= 0f || coeff <= 0f || visualOffset == 0f) return 0f
    // clamp strictly below maxOffset so the denominator never reaches 0
    val clampedAbs = abs(visualOffset).coerceAtMost(maxOffset * 0.96f)
    val rawMag = (clampedAbs * maxOffset) / (coeff * (maxOffset - clampedAbs))
    return sign(visualOffset) * rawMag
}

/**
 * Releases existing overscroll pull when [delta] pushes back toward 0.
 * Returns `(consumedDeltaForReturn, updatedRawPull)`.
 */
internal fun consumeOverscrollReturn(
    rawPull: Float,
    delta: Float,
): Pair<Float, Float> {
    if (abs(rawPull) < PullZeroEpsilon) return 0f to 0f
    // same sign (or zero delta) means pulling further out, not releasing
    if (delta == 0f || (rawPull > 0f && delta > 0f) || (rawPull < 0f && delta < 0f)) {
        return 0f to rawPull
    }
    val next = rawPull + delta
    return if ((rawPull > 0f && next <= 0f) || (rawPull < 0f && next >= 0f)) {
        // crossed zero: consume only what was needed to clear tension; remainder scrolls content
        -rawPull to 0f
    } else {
        // still overscrolled on the same side: consume full delta against rawPull
        delta to next
    }
}

/**
 * Maps residual boundary-impact fling velocity into a smooth, bounded spring impulse velocity
 * so fast flicks bounce cleanly without ever flying off-screen.
 */
internal fun computeFlingImpulseVelocity(
    remainingVelocity: Float,
    maxOffsetPx: Float,
    intensity: BounceIntensity,
): Float {
    if (intensity == BounceIntensity.OFF || maxOffsetPx <= 0f) return 0f
    if (abs(remainingVelocity) < MinFlingImpulseVelocityPx) return 0f
    val rawImpulse = remainingVelocity * intensity.flingImpulseScale
    val omega = sqrt(intensity.overscrollStiffness)
    val maxFlingPeakPx = maxOffsetPx * 0.72f
    val maxVelocity = maxFlingPeakPx * omega * 2.15f
    return iOsRubberBand(rawImpulse, maxVelocity, coeff = 0.85f)
}

/**
 * Maps finger release velocity while already pulled past the boundary into a gentle spring settle velocity.
 */
internal fun computeReleaseVelocity(
    releaseVelocity: Float,
    currentOffsetPx: Float,
    maxOffsetPx: Float,
    intensity: BounceIntensity,
): Float {
    if (intensity == BounceIntensity.OFF || maxOffsetPx <= 0f || abs(releaseVelocity) < 40f) return 0f
    val movingBack = (currentOffsetPx > 0f && releaseVelocity < 0f) || (currentOffsetPx < 0f && releaseVelocity > 0f)
    val factor = if (movingBack) 0.32f else 0.10f
    val omega = sqrt(intensity.overscrollStiffness)
    val maxVel = maxOffsetPx * omega * (if (movingBack) 1.5f else 0.65f)
    return iOsRubberBand(releaseVelocity * factor, maxVel, coeff = 0.85f)
}

internal data class ChromeBounceTransform(
    val translationY: Float = 0f,
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
)

/**
 * Pure GPU transform for floating bottom chrome (Dock + Mini Player) riding along with
 * vertical page overscroll so the floating bars feel suspended on liquid springs.
 */
internal fun computeChromeOverscrollTransform(
    overscrollY: Float,
    maxOffsetPx: Float,
    followFactor: Float,
    intensity: BounceIntensity,
): ChromeBounceTransform {
    if (intensity == BounceIntensity.OFF || maxOffsetPx <= 0f || abs(overscrollY) < 0.1f) {
        return ChromeBounceTransform()
    }
    val norm = (overscrollY / maxOffsetPx).coerceIn(-1.2f, 1.2f)
    val mag = abs(norm)
    val stretch = (0.024f * intensity.pressDepthMultiplier).coerceIn(0f, 0.042f)
    return ChromeBounceTransform(
        translationY = overscrollY * followFactor,
        scaleX = 1f - mag * stretch * 0.78f,
        scaleY = 1f + mag * stretch,
    )
}

/**
 * Lock-free bridge exposing the active vertical overscroll offset to the floating Dock and
 * Mini Player graphics layers (zero recompositions, owner-tagged so detaching off-screen lists
 * never cancel an active screen's bounce).
 */
internal object ChromeOverscrollBridge {
    private var activeOwner: Any? = null
    var verticalOffsetPx by mutableFloatStateOf(0f)
        private set
    var maxOffsetPx by mutableFloatStateOf(1f)
        private set

    fun updateVertical(owner: Any, offsetY: Float, maxPx: Float) {
        if (abs(offsetY) > 0.05f) {
            activeOwner = owner
            maxOffsetPx = maxPx.coerceAtLeast(1f)
            verticalOffsetPx = offsetY
        } else if (activeOwner === owner) {
            verticalOffsetPx = 0f
            activeOwner = null
        }
    }

    fun clearIfOwner(owner: Any) {
        if (activeOwner === owner) {
            verticalOffsetPx = 0f
            activeOwner = null
        }
    }
}

/**
 * Provided via [androidx.compose.foundation.LocalOverscrollFactory] inside `MochyTheme` so every
 * `LazyColumn`, `LazyRow`, `LazyVerticalGrid`, `HorizontalPager`, `verticalScroll` and `horizontalScroll`
 * in the app automatically gets iOS / ColorOS elastic spring bounce.
 */
data class SpringOverscrollFactory(
    val intensity: BounceIntensity,
    val density: Float,
) : OverscrollFactory {
    override fun createOverscrollEffect(): OverscrollEffect =
        SpringOverscrollEffect(intensity = intensity, density = density)
}

internal class SpringOverscrollEffect(
    private val intensity: BounceIntensity,
    density: Float,
) : OverscrollEffect {
    private val maxOffsetPx: Float = intensity.overscrollMaxDp * density

    internal var visualOffsetX by mutableFloatStateOf(0f)
    internal var visualOffsetY by mutableFloatStateOf(0f)

    private var rawPullX = 0f
    private var rawPullY = 0f
    private var springJob: Job? = null
    private var animating by mutableStateOf(false)

    private val overscrollNode = SpringOverscrollNode(this)

    override val isInProgress: Boolean
        get() = animating || abs(visualOffsetX) > OffsetActiveEpsilon || abs(visualOffsetY) > OffsetActiveEpsilon

    override val node: DelegatableNode
        get() = overscrollNode

    internal fun resetImmediately() {
        springJob?.cancel()
        springJob = null
        animating = false
        rawPullX = 0f
        rawPullY = 0f
        visualOffsetX = 0f
        visualOffsetY = 0f
        ChromeOverscrollBridge.clearIfOwner(this)
    }

    private fun setVisualY(value: Float) {
        visualOffsetY = value
        ChromeOverscrollBridge.updateVertical(this, value, maxOffsetPx)
    }

    override fun applyToScroll(
        delta: Offset,
        source: NestedScrollSource,
        performScroll: (Offset) -> Offset,
    ): Offset {
        if (maxOffsetPx <= 0f || !AppMotion.enabled) {
            return performScroll(delta)
        }
        // Only direct user drags create or release rubber-band tension; fling/programmatic SideEffect passes through
        if (source != NestedScrollSource.UserInput) {
            return performScroll(delta)
        }

        // Catching an in-flight spring rebound: cancel spring and reconstruct raw pull synchronously with zero jump
        if (springJob?.isActive == true) {
            springJob?.cancel()
            springJob = null
            animating = false
            rawPullX = inverseIOsRubberBand(visualOffsetX, maxOffsetPx)
            rawPullY = inverseIOsRubberBand(visualOffsetY, maxOffsetPx)
        }

        // 1. If already overscrolled and user drags back toward 0, unwind tension smoothly first
        val (consumedReturnX, afterReturnRawX) = consumeOverscrollReturn(rawPullX, delta.x)
        val (consumedReturnY, afterReturnRawY) = consumeOverscrollReturn(rawPullY, delta.y)
        rawPullX = afterReturnRawX
        rawPullY = afterReturnRawY
        val consumedForReturn = Offset(consumedReturnX, consumedReturnY)
        val remainingForScroll = delta - consumedForReturn

        // 2. Always invoke performScroll once (runs parent preScroll, self scroll, and parent postScroll like PullToRefresh/BottomSheet)
        val consumedByScroll = performScroll(remainingForScroll)
        val unconsumed = remainingForScroll - consumedByScroll

        // 3. Any remaining unconsumed user drag stretches the elastic boundary
        var consumedPullX = 0f
        var consumedPullY = 0f
        if (abs(unconsumed.x) > 0.01f) {
            rawPullX += unconsumed.x
            consumedPullX = unconsumed.x
        }
        if (abs(unconsumed.y) > 0.01f) {
            rawPullY += unconsumed.y
            consumedPullY = unconsumed.y
        }

        visualOffsetX = if (abs(rawPullX) < PullZeroEpsilon) 0f else iOsRubberBand(rawPullX, maxOffsetPx)
        setVisualY(if (abs(rawPullY) < PullZeroEpsilon) 0f else iOsRubberBand(rawPullY, maxOffsetPx))

        return consumedForReturn + consumedByScroll + Offset(consumedPullX, consumedPullY)
    }

    override suspend fun applyToFling(
        velocity: Velocity,
        performFling: suspend (Velocity) -> Velocity,
    ) {
        if (maxOffsetPx <= 0f || !AppMotion.enabled) {
            performFling(velocity)
            resetImmediately()
            return
        }

        val wasOverscrolledX = abs(rawPullX) > OffsetActiveEpsilon || abs(visualOffsetX) > OffsetActiveEpsilon
        val wasOverscrolledY = abs(rawPullY) > OffsetActiveEpsilon || abs(visualOffsetY) > OffsetActiveEpsilon

        if (wasOverscrolledX || wasOverscrolledY) {
            // Contract requires invoking performFling once; zero out overscrolled axes so content stays anchored
            val passThrough = Velocity(
                x = if (wasOverscrolledX) 0f else velocity.x,
                y = if (wasOverscrolledY) 0f else velocity.y,
            )
            val consumed = performFling(passThrough)
            val leftover = passThrough - consumed

            rawPullX = 0f
            rawPullY = 0f

            val startVx = if (wasOverscrolledX) {
                computeReleaseVelocity(velocity.x, visualOffsetX, maxOffsetPx, intensity)
            } else {
                computeFlingImpulseVelocity(leftover.x, maxOffsetPx, intensity)
            }
            val startVy = if (wasOverscrolledY) {
                computeReleaseVelocity(velocity.y, visualOffsetY, maxOffsetPx, intensity)
            } else {
                computeFlingImpulseVelocity(leftover.y, maxOffsetPx, intensity)
            }
            animateSpringSettle(startVx, startVy)
            return
        }

        val consumed = performFling(velocity)
        val remaining = velocity - consumed
        val impulseVx = computeFlingImpulseVelocity(remaining.x, maxOffsetPx, intensity)
        val impulseVy = computeFlingImpulseVelocity(remaining.y, maxOffsetPx, intensity)
        if (abs(impulseVx) > 1f || abs(impulseVy) > 1f || abs(visualOffsetX) > OffsetActiveEpsilon || abs(visualOffsetY) > OffsetActiveEpsilon) {
            animateSpringSettle(impulseVx, impulseVy)
        }
    }

    private suspend fun animateSpringSettle(initialVx: Float, initialVy: Float) {
        val settleSpec = spring<Float>(
            dampingRatio = intensity.overscrollDamping,
            stiffness = intensity.overscrollStiffness,
            visibilityThreshold = OffsetActiveEpsilon,
        )
        springJob?.cancel()
        coroutineScope {
            val job = launch {
                animating = true
                try {
                    val needX = abs(visualOffsetX) > OffsetActiveEpsilon || abs(initialVx) > 1f
                    val needY = abs(visualOffsetY) > OffsetActiveEpsilon || abs(initialVy) > 1f
                    if (needX && needY) {
                        val jx = launch {
                            runAxisSpring(visualOffsetX, initialVx, settleSpec) { visualOffsetX = it }
                            visualOffsetX = 0f
                        }
                        val jy = launch {
                            runAxisSpring(visualOffsetY, initialVy, settleSpec) { setVisualY(it) }
                            setVisualY(0f)
                        }
                        jx.join()
                        jy.join()
                    } else if (needY) {
                        runAxisSpring(visualOffsetY, initialVy, settleSpec) { setVisualY(it) }
                        setVisualY(0f)
                    } else if (needX) {
                        runAxisSpring(visualOffsetX, initialVx, settleSpec) { visualOffsetX = it }
                        visualOffsetX = 0f
                    }
                } finally {
                    animating = false
                }
            }
            springJob = job
            try {
                job.join()
            } finally {
                if (springJob === job) springJob = null
            }
        }
    }

    private suspend fun runAxisSpring(
        current: Float,
        initialVelocity: Float,
        spec: androidx.compose.animation.core.SpringSpec<Float>,
        onUpdate: (Float) -> Unit,
    ) {
        // sub-pixel seed when impacting from exact 0 guarantees TargetBasedAnimation always executes the full impulse curve
        val start = if (abs(current) < OffsetActiveEpsilon && abs(initialVelocity) > 1f) {
            sign(initialVelocity) * 0.51f
        } else {
            current
        }
        animate(
            initialValue = start,
            targetValue = 0f,
            initialVelocity = initialVelocity,
            animationSpec = spec,
        ) { value, _ ->
            onUpdate(value)
        }
    }
}

private class SpringOverscrollNode(
    private val effect: SpringOverscrollEffect,
) : Modifier.Node(), LayoutModifierNode {
    override fun onDetach() {
        effect.resetImmediately()
    }

    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints,
    ): MeasureResult {
        val placeable = measurable.measure(constraints)
        return layout(placeable.width, placeable.height) {
            placeable.placeWithLayer(0, 0) {
                translationX = effect.visualOffsetX
                translationY = effect.visualOffsetY
            }
        }
    }
}
