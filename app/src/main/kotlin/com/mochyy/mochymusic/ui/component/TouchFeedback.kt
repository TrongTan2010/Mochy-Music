// TouchFeedback.kt

package com.mochyy.mochymusic.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring as exactSpring
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mochyy.mochymusic.constants.BounceIntensity
import com.mochyy.mochymusic.ui.motion.spring
import com.mochyy.mochymusic.ui.motion.tween
import com.mochyy.mochymusic.ui.theme.LookShapes
import com.mochyy.mochymusic.ui.theme.LookTheme
import com.mochyy.mochymusic.ui.theme.flickerOf
import com.mochyy.mochymusic.ui.theme.rounded
import com.mochyy.mochymusic.ui.utils.AppMotion
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** the pressed row from the Figma: #1E1E1E on the black pages, and the same lift on any darker colour */
val HighlightColor = Color.White.copy(alpha = 0.12f)

// a soft rounded box that fades in behind whatever is pressed in place of material's square ripple, darwn under the content so nothing gets clipped and it can spill past the bounds or sit inside them so a card or row gets some room around it
@Immutable
class RoundedHighlight(
    private val cornerRadius: Dp,
    private val spillX: Dp = 0.dp,
    private val spillY: Dp = 0.dp,
    private val color: Color = HighlightColor,
    private val bounce: Boolean = true,
) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode =
        RoundedHighlightNode(interactionSource, cornerRadius, spillX, spillY, color, bounce)

    override fun equals(other: Any?): Boolean =
        other is RoundedHighlight &&
            other.cornerRadius == cornerRadius &&
            other.spillX == spillX &&
            other.spillY == spillY &&
            other.color == color &&
            other.bounce == bounce

    override fun hashCode(): Int {
        var result = cornerRadius.hashCode()
        result = 31 * result + spillX.hashCode()
        result = 31 * result + spillY.hashCode()
        result = 31 * result + color.hashCode()
        result = 31 * result + bounce.hashCode()
        return result
    }
}

private class RoundedHighlightNode(
    private val interactionSource: InteractionSource,
    private val cornerRadius: Dp,
    private val spillX: Dp,
    private val spillY: Dp,
    private val color: Color,
    private val bounce: Boolean,
) : Modifier.Node(), DrawModifierNode {
    private val strength = Animatable(0f)
    private val bounceScale = Animatable(1f)
    private var lastWidthDp = 0f
    private var lastHeightDp = 0f
    private var strengthJob: Job? = null
    private var bounceJob: Job? = null

    override fun onAttach() {
        coroutineScope.launch {
            val presses = ArrayList<PressInteraction.Press>()
            var focused = false
            var pendingTargetScale = 1f
            interactionSource.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> {
                        presses.add(interaction)
                        PopupSource.pressing(requireLayoutCoordinates())
                        if (bounce) {
                            val intensity = AppMotion.effectiveBounceIntensity
                            pendingTargetScale = AppMotion.adaptivePressScale(lastWidthDp, lastHeightDp, intensity)
                            if (intensity != BounceIntensity.OFF && pendingTargetScale < 1f) {
                                bounceJob?.cancel()
                                bounceJob = launch {
                                    bounceScale.animateTo(
                                        pendingTargetScale,
                                        exactSpring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 1500f),
                                    )
                                }
                            }
                        }
                    }
                    is PressInteraction.Release, is PressInteraction.Cancel -> {
                        val press = when (interaction) {
                            is PressInteraction.Release -> interaction.press
                            is PressInteraction.Cancel -> interaction.press
                            else -> null
                        }
                        if (press != null) presses.remove(press)
                        if (presses.isEmpty()) {
                            val intensity = AppMotion.effectiveBounceIntensity
                            if (intensity != BounceIntensity.OFF && pendingTargetScale < 1f) {
                                val dipTarget = pendingTargetScale
                                bounceJob?.cancel()
                                bounceJob = launch {
                                    // quick taps inside lists report press+release together, so dip briefly before springing back
                                    if (bounceScale.value > dipTarget + (1f - dipTarget) * 0.45f) {
                                        bounceScale.animateTo(dipTarget, tween(55))
                                    }
                                    bounceScale.animateTo(
                                        1f,
                                        exactSpring(
                                            dampingRatio = intensity.pressReleaseDamping,
                                            stiffness = intensity.pressReleaseStiffness,
                                        ),
                                    )
                                }
                            } else if (bounceScale.value != 1f) {
                                bounceJob?.cancel()
                                bounceJob = launch { bounceScale.snapTo(1f) }
                            }
                            pendingTargetScale = 1f
                        }
                    }
                    // the tv remote resting on it keeps the box lit, so people can see where they are
                    is FocusInteraction.Focus -> focused = true
                    is FocusInteraction.Unfocus -> focused = false
                    else -> return@collect
                }
                if (presses.isNotEmpty() || focused) {
                    strengthJob?.cancel()
                    strengthJob = launch { strength.animateTo(1f, tween(90)) }
                } else {
                    strengthJob?.cancel()
                    strengthJob = launch {
                        // a quick tap lets go before the box has shown at all, so flash it first
                        if (strength.value < 1f) strength.animateTo(1f, tween(70))
                        strength.animateTo(0f, tween(340))
                    }
                }
            }
        }
    }

    private fun DrawScope.drawHighlight(s: Float) {
        if (s <= 0f) return
        val dx = spillX.toPx()
        val dy = spillY.toPx()
        val flash = if (LookTheme.flickerPress) LookTheme.press else null
        if (flash != null) {
            // a look theme's tap: a square flash in its own colour that catches and drops like an old screen on the way in and out
            drawRect(
                color = flash.copy(alpha = FlickerFlashAlpha * flickerOf(s)),
                topLeft = Offset(-dx, -dy),
                size = Size(size.width + dx * 2f, size.height + dy * 2f),
            )
        } else {
            drawRoundRect(
                color = color.copy(alpha = color.alpha * s),
                topLeft = Offset(-dx, -dy),
                size = Size(size.width + dx * 2f, size.height + dy * 2f),
                cornerRadius = CornerRadius(cornerRadius.rounded().toPx().coerceAtMost(LookShapes.pill(size.height + dy * 2f))),
            )
        }
    }

    override fun ContentDrawScope.draw() {
        lastWidthDp = size.width / density
        lastHeightDp = size.height / density
        val sc = bounceScale.value
        val s = strength.value
        if (sc != 1f) {
            scale(scaleX = sc, scaleY = sc) {
                drawHighlight(s)
                this@draw.drawContent()
            }
        } else {
            drawHighlight(s)
            drawContent()
        }
    }
}

/**
 * Default spring-bounce press indication provided via [androidx.compose.foundation.LocalIndication]
 * when bounce feedback is enabled. Combines size-adaptive tactile spring squish with a soft press highlight,
 * zero recompositions, and zero allocations during animation frames.
 */
object SpringPressIndication : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode =
        SpringPressIndicationNode(interactionSource)

    override fun equals(other: Any?): Boolean = other === this

    override fun hashCode(): Int = javaClass.hashCode()
}

private class SpringPressIndicationNode(
    private val interactionSource: InteractionSource,
) : Modifier.Node(), DrawModifierNode {
    private val highlightAlpha = Animatable(0f)
    private val bounceScale = Animatable(1f)
    private var lastWidthDp = 0f
    private var lastHeightDp = 0f
    private var highlightJob: Job? = null
    private var bounceJob: Job? = null

    override fun onAttach() {
        coroutineScope.launch {
            val presses = ArrayList<PressInteraction.Press>()
            var focused = false
            var pendingTargetScale = 1f
            interactionSource.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> {
                        presses.add(interaction)
                        PopupSource.pressing(requireLayoutCoordinates())
                        val intensity = AppMotion.effectiveBounceIntensity
                        pendingTargetScale = AppMotion.adaptivePressScale(lastWidthDp, lastHeightDp, intensity)
                        if (intensity != BounceIntensity.OFF && pendingTargetScale < 1f) {
                            bounceJob?.cancel()
                            bounceJob = launch {
                                bounceScale.animateTo(
                                    pendingTargetScale,
                                    exactSpring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 1500f),
                                )
                            }
                        }
                    }
                    is PressInteraction.Release, is PressInteraction.Cancel -> {
                        val press = when (interaction) {
                            is PressInteraction.Release -> interaction.press
                            is PressInteraction.Cancel -> interaction.press
                            else -> null
                        }
                        if (press != null) presses.remove(press)
                        if (presses.isEmpty()) {
                            val intensity = AppMotion.effectiveBounceIntensity
                            if (intensity != BounceIntensity.OFF && pendingTargetScale < 1f) {
                                val dipTarget = pendingTargetScale
                                bounceJob?.cancel()
                                bounceJob = launch {
                                    if (bounceScale.value > dipTarget + (1f - dipTarget) * 0.45f) {
                                        bounceScale.animateTo(dipTarget, tween(55))
                                    }
                                    bounceScale.animateTo(
                                        1f,
                                        exactSpring(
                                            dampingRatio = intensity.pressReleaseDamping,
                                            stiffness = intensity.pressReleaseStiffness,
                                        ),
                                    )
                                }
                            } else if (bounceScale.value != 1f) {
                                bounceJob?.cancel()
                                bounceJob = launch { bounceScale.snapTo(1f) }
                            }
                            pendingTargetScale = 1f
                        }
                    }
                    is FocusInteraction.Focus -> focused = true
                    is FocusInteraction.Unfocus -> focused = false
                    else -> return@collect
                }
                if (presses.isNotEmpty() || focused) {
                    highlightJob?.cancel()
                    highlightJob = launch { highlightAlpha.animateTo(1f, tween(80)) }
                } else {
                    highlightJob?.cancel()
                    highlightJob = launch {
                        if (highlightAlpha.value < 1f) highlightAlpha.animateTo(1f, tween(60))
                        highlightAlpha.animateTo(0f, tween(280))
                    }
                }
            }
        }
    }

    private fun DrawScope.drawOverlay(hl: Float) {
        if (hl <= 0.005f) return
        val radius = minOf(14.dp.toPx(), size.minDimension / 2f)
        drawRoundRect(
            color = Color.White.copy(alpha = 0.11f * hl),
            cornerRadius = CornerRadius(radius, radius),
        )
    }

    override fun ContentDrawScope.draw() {
        lastWidthDp = size.width / density
        lastHeightDp = size.height / density
        val sc = bounceScale.value
        val hl = highlightAlpha.value
        if (sc != 1f) {
            scale(scaleX = sc, scaleY = sc) {
                this@draw.drawContent()
                drawOverlay(hl)
            }
        } else {
            drawContent()
            drawOverlay(hl)
        }
    }
}

// strong enough to read as the screen lighting up under the finger, faint enough that the words stay readable
private const val FlickerFlashAlpha = 0.34f

/** the highlight every plain tap gets while a look's theme flickers them, mochy's own rows already flicker through [RoundedHighlight] */
val FlickerTap: IndicationNodeFactory = RoundedHighlight(cornerRadius = 0.dp)

/** a soft wash and a thin outline on whatever the tv remote rests on, fingers never focus so phones never see it */
object RemoteFocus : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = RemoteFocusNode(interactionSource)

    override fun equals(other: Any?): Boolean = other === this

    override fun hashCode(): Int = javaClass.hashCode()
}

private class RemoteFocusNode(private val interactionSource: InteractionSource) : Modifier.Node(), DrawModifierNode {
    private val strength = Animatable(0f)

    override fun onAttach() {
        coroutineScope.launch {
            interactionSource.interactions.collect { interaction ->
                val target = when (interaction) {
                    is FocusInteraction.Focus -> 1f
                    is FocusInteraction.Unfocus -> 0f
                    is PressInteraction.Press -> {
                        PopupSource.pressing(requireLayoutCoordinates())
                        return@collect
                    }
                    else -> return@collect
                }
                launch { strength.animateTo(target, tween(if (target > 0f) 120 else 200)) }
            }
        }
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        val s = strength.value
        if (s <= 0f) return
        // round enough to hug a circle icon, capped so a big card keeps roughly its own corners
        val corner = CornerRadius(minOf(size.minDimension / 2f, RemoteFocusCorner.toPx()))
        drawRoundRect(color = Color.White.copy(alpha = 0.16f * s), cornerRadius = corner)
        val stroke = RemoteFocusStroke.toPx()
        drawRoundRect(
            color = Color.White.copy(alpha = 0.85f * s),
            topLeft = Offset(stroke / 2f, stroke / 2f),
            size = Size(size.width - stroke, size.height - stroke),
            cornerRadius = corner,
            style = Stroke(stroke),
        )
    }
}

private val RemoteFocusCorner = 20.dp
private val RemoteFocusStroke = 2.dp

/** a backdrop that still catches taps but never takes the tv remote's focus, or it swallows the first press */
fun Modifier.backdropClick(onClick: () -> Unit = {}): Modifier =
    focusProperties { canFocus = false }.clickable(interactionSource = null, indication = null, onClick = onClick)

// squishes under the finger and springs back with a little overshoot, scaled dynamically by the user's BounceIntensity setting
@Composable
fun Modifier.pressBounce(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.88f,
): Modifier {
    val scale = remember { Animatable(1f) }
    LaunchedEffect(interactionSource, pressedScale) {
        var pressed = 0
        var activeJob: Job? = null
        interactionSource.interactions.collect { interaction ->
            when (interaction) {
                is PressInteraction.Press -> {
                    pressed++
                    val intensity = AppMotion.effectiveBounceIntensity
                    if (intensity != BounceIntensity.OFF) {
                        val target = AppMotion.effectivePressScale(pressedScale, intensity)
                        activeJob?.cancel()
                        activeJob = launch {
                            scale.animateTo(target, spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 1600f))
                        }
                    }
                }
                is PressInteraction.Release, is PressInteraction.Cancel -> {
                    pressed = (pressed - 1).coerceAtLeast(0)
                    if (pressed == 0) {
                        val intensity = AppMotion.effectiveBounceIntensity
                        if (intensity != BounceIntensity.OFF) {
                            val target = AppMotion.effectivePressScale(pressedScale, intensity)
                            activeJob?.cancel()
                            activeJob = launch {
                                if (scale.value > target + (1f - target) * 0.45f) {
                                    scale.animateTo(target, tween(60))
                                }
                                scale.animateTo(
                                    1f,
                                    spring(
                                        dampingRatio = intensity.pressReleaseDamping,
                                        stiffness = intensity.pressReleaseStiffness,
                                    ),
                                )
                            }
                        } else if (scale.value != 1f) {
                            activeJob?.cancel()
                            activeJob = launch { scale.snapTo(1f) }
                        }
                    }
                }
            }
        }
    }
    return graphicsLayer {
        val s = scale.value
        scaleX = s
        scaleY = s
    }
}
