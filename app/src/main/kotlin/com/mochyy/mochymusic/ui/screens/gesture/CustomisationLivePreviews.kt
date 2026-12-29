// CustomisationLivePreviews.kt

package com.mochyy.mochymusic.ui.screens.gesture

import android.graphics.Shader
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.ui.component.damageBoundary
import androidx.compose.ui.res.stringResource
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.mochyy.mochymusic.constants.LyricsHighBloomKey
import com.mochyy.mochymusic.constants.LyricsMotionStyle
import com.mochyy.mochymusic.lyrics.LyricsEntry
import com.mochyy.mochymusic.lyrics.WordTimestamp
import com.mochyy.mochymusic.ui.component.BlurDirection
import com.mochyy.mochymusic.ui.component.BlurEffectCache
import com.mochyy.mochymusic.ui.component.GlassChromeBlurRadius
import com.mochyy.mochymusic.ui.component.GlassChromeColor
import com.mochyy.mochymusic.ui.component.GlassPillBackground
import com.mochyy.mochymusic.ui.component.GlassState
import com.mochyy.mochymusic.ui.component.ProgressiveGlassBackground
import com.mochyy.mochymusic.ui.component.damageBoundary
import com.mochyy.mochymusic.ui.component.glassRoot
import com.mochyy.mochymusic.ui.player.LyricsAlignment
import com.mochyy.mochymusic.ui.player.LyricsGlowLine
import com.mochyy.mochymusic.ui.player.LyricsLineState
import com.mochyy.mochymusic.ui.screens.audiolab.rememberLabTime
import com.mochyy.mochymusic.ui.screens.audiolab.rememberOnScreen
import com.mochyy.mochymusic.ui.screens.audiolab.rememberPicturesHeld
import com.mochyy.mochymusic.ui.screens.audiolab.trackOnScreen
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.ui.utils.AppMotion
import com.mochyy.mochymusic.utils.rememberPreference
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlin.math.abs
import kotlin.math.roundToInt

private val PreviewDot = 26.dp
private val DotRoom = 64.dp

// the colours under the blur preview's bars, bright enough that the frost shows
internal val PreviewArt = Brush.linearGradient(listOf(Color(0xFFF28BA8), Color(0xFF8C9EF2), Color(0xFFF2A46B)))
internal val PreviewTile = Brush.linearGradient(listOf(Color(0xFF6BD9C4), Color(0xFFB98CF2)))

// a little screen under a real top bar and nav pill, blurred by the same glass the app uses, so every blur setting shows here as it is
@Composable
internal fun BlurPreview() {
    val glass = remember { GlassState() }
    val onScreen = rememberOnScreen()
    val held = rememberPicturesHeld(onScreen)
    Box(Modifier.fillMaxSize().trackOnScreen(onScreen).damageBoundary()) {
        // only the page sits in the glass root, the bars are its siblings so they never capture themselves
        Box(Modifier.fillMaxSize().glassRoot(glass, isActive = { !held.value })) { BlurPreviewPage() }
        ProgressiveGlassBackground(
            state = glass,
            maxBlurRadius = { 24f },
            foundationColor = FrameFill,
            tint = Color.Black.copy(alpha = 0.12f),
            direction = BlurDirection.BottomToTop,
            steps = 3,
            obscured = { held.value },
            modifier = Modifier.fillMaxWidth().height(40.dp),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(start = 9.dp, end = 9.dp, top = 13.dp),
        ) {
            Box(Modifier.size(13.dp).background(Ink.copy(alpha = 0.7f), CircleShape))
            Spacer(Modifier.weight(1f))
            Bar(16.dp, 4.dp, Ink.copy(alpha = 0.7f))
        }
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 26.dp)
                .size(width = 80.dp, height = 20.dp),
        ) {
            GlassPillBackground(
                state = glass,
                blurRadius = { GlassChromeBlurRadius },
                tint = GlassChromeColor.copy(alpha = 0.45f),
                shape = RoundedCornerShape(50),
                obscured = { held.value },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun BlurPreviewPage() {
    Canvas(Modifier.fillMaxSize()) {
        drawRect(FrameFill)
        val side = 9.dp.toPx()
        drawRoundRect(
            brush = PreviewArt,
            topLeft = Offset(side, 6.dp.toPx()),
            size = androidx.compose.ui.geometry.Size(size.width - side * 2, 64.dp.toPx()),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(8.dp.toPx()),
        )
        var y = 78.dp.toPx()
        repeat(4) { row ->
            if (row == 3) {
                drawRoundRect(
                    brush = PreviewTile,
                    topLeft = Offset(side, y),
                    size = androidx.compose.ui.geometry.Size(14.dp.toPx(), 14.dp.toPx()),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()),
                )
            } else {
                drawRoundRect(
                    color = Bone,
                    topLeft = Offset(side, y),
                    size = androidx.compose.ui.geometry.Size(14.dp.toPx(), 14.dp.toPx()),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()),
                )
            }
            drawRoundRect(
                color = Ink.copy(alpha = 0.6f),
                topLeft = Offset(side + 19.dp.toPx(), y + 2.dp.toPx()),
                size = androidx.compose.ui.geometry.Size(38.dp.toPx(), 4.dp.toPx()),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()),
            )
            drawRoundRect(
                color = BoneDim,
                topLeft = Offset(side + 19.dp.toPx(), y + 8.dp.toPx()),
                size = androidx.compose.ui.geometry.Size(24.dp.toPx(), 3.dp.toPx()),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.5f.dp.toPx()),
            )
            y += 20.dp.toPx()
        }
    }
}

// a dot that comes into focus and drifts back out, blurred on the way like a lyric line or a cover zooming away
@Composable
internal fun ElementBlurPreview() {
    val onScreen = rememberOnScreen()
    val held = rememberPicturesHeld(onScreen)
    val focus = remember { Animatable(0f) }
    LaunchedEffect(held) {
        while (true) {
            snapshotFlow { held.value }.first { !it }
            focus.animateTo(1f, tween(700, easing = FastOutSlowInEasing))
            delay(900)
            focus.animateTo(0f, tween(700, easing = FastOutSlowInEasing))
            delay(500)
        }
    }
    Box(Modifier.fillMaxSize().trackOnScreen(onScreen).damageBoundary(), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .offset(y = (-14).dp)
                .size(DotRoom)
                .graphicsLayer {
                    val f = focus.value
                    val zoom = 0.62f + 0.38f * f
                    scaleX = zoom
                    scaleY = zoom
                    alpha = 0.35f + 0.65f * f
                    // reads the element blur switch while drawing, so flipping it shows straight away
                    renderEffect = BlurEffectCache.element((1f - f) * 10.dp.toPx(), Shader.TileMode.CLAMP)
                }
                .drawBehind { drawCircle(Color.White, radius = PreviewDot.toPx() / 2f) },
        )
    }
}

// a dot hopping from side to side at the app's animation speed, with animations off it just jumps
@Composable
internal fun AnimationPreview() {
    val onScreen = rememberOnScreen()
    val held = rememberPicturesHeld(onScreen)
    val travel = remember { Animatable(0f) }
    LaunchedEffect(held) {
        var target = 1f
        while (true) {
            snapshotFlow { held.value }.first { !it }
            travel.animateTo(target, spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessLow))
            delay(650)
            target = 1f - target
        }
    }
    Box(Modifier.fillMaxSize().trackOnScreen(onScreen).damageBoundary()) {
        Box(
            Modifier
                .align(Alignment.Center)
                .offset(y = (-14).dp)
                .padding(horizontal = 16.dp)
                .fillMaxWidth()
                .height(2.dp)
                .background(BoneDim, CircleShape),
        )
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .offset {
                    // from 10dp in on the left to 10dp in on the right of the frame
                    val span = (PreviewWidth - 20.dp - PreviewDot).toPx()
                    IntOffset((10.dp.toPx() + travel.value * span).roundToInt(), (-14).dp.roundToPx())
                }
                .size(PreviewDot)
                .background(Color.White, CircleShape),
        )
    }
}

// miniature card stack that demonstrates live elastic overscroll rebound and spring press squish at the chosen intensity
@Composable
internal fun BouncePreview(intensity: com.mochyy.mochymusic.constants.BounceIntensity) {
    val onScreen = rememberOnScreen()
    val held = rememberPicturesHeld(onScreen)
    val pullY = remember { Animatable(0f) }
    val tapScale = remember { Animatable(1f) }

    LaunchedEffect(held, intensity) {
        if (intensity == com.mochyy.mochymusic.constants.BounceIntensity.OFF || !AppMotion.enabled) {
            pullY.snapTo(0f)
            tapScale.snapTo(1f)
            return@LaunchedEffect
        }
        val pullDp = (intensity.overscrollMaxDp * 0.19f).coerceIn(8f, 26f)
        val pressedScale = AppMotion.effectivePressScale(0.88f, intensity)
        val bounceSpec = spring<Float>(
            dampingRatio = intensity.overscrollDamping,
            stiffness = intensity.overscrollStiffness,
        )
        val pressReleaseSpec = spring<Float>(
            dampingRatio = intensity.pressReleaseDamping,
            stiffness = intensity.pressReleaseStiffness,
        )
        while (true) {
            snapshotFlow { held.value }.first { !it }
            // 1. Elastic overscroll pull down then spring rebound
            pullY.animateTo(pullDp, tween(340, easing = FastOutSlowInEasing))
            pullY.animateTo(0f, bounceSpec)
            delay(420)
            // 2. Tactile press squish then spring bounce on the top card
            tapScale.animateTo(pressedScale, tween(110, easing = FastOutSlowInEasing))
            tapScale.animateTo(1f, pressReleaseSpec)
            delay(680)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .trackOnScreen(onScreen)
            .damageBoundary(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(7.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .offset(y = (-8).dp)
                .graphicsLayer {
                    translationY = pullY.value.dp.toPx()
                },
        ) {
            repeat(3) { idx ->
                val isFirst = idx == 0
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(22.dp)
                        .graphicsLayer {
                            if (isFirst) {
                                val s = tapScale.value
                                scaleX = s
                                scaleY = s
                            }
                        }
                        .background(
                            color = if (isFirst) Color.White.copy(alpha = 0.18f) else Bone,
                            shape = RoundedCornerShape(7.dp),
                        )
                        .padding(horizontal = 6.dp),
                ) {
                    Box(
                        Modifier
                            .size(12.dp)
                            .background(
                                color = if (isFirst) Color.White.copy(alpha = 0.9f) else BoneDim,
                                shape = RoundedCornerShape(4.dp),
                            ),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.5.dp)) {
                        Box(
                            Modifier
                                .size(width = if (isFirst) 38.dp else 30.dp, height = 3.5.dp)
                                .background(Ink.copy(alpha = if (isFirst) 0.9f else 0.55f), CircleShape),
                        )
                        Box(
                            Modifier
                                .size(width = 22.dp, height = 2.5.dp)
                                .background(BoneDim, CircleShape),
                        )
                    }
                }
            }
        }
    }
}

private const val LyricsLoopMs = 7_400L
private val LyricsPreviewWidth = 300.dp
private const val LyricsPreviewScale = 0.42f

// the words from the design, timed word by word so every style has something to sing
private val PreviewLyrics: List<Pair<LyricsEntry, LyricsAlignment>> = listOf(
    previewLine(0L, 1_600L, "if i am a stone") to LyricsAlignment.START,
    previewLine(1_700L, 3_700L, "would you still love me?") to LyricsAlignment.START,
    previewLine(3_900L, 6_400L, "of course, what do you mean my love") to LyricsAlignment.END,
)

private fun previewLine(start: Long, end: Long, text: String): LyricsEntry {
    val words = text.split(' ')
    val each = (end - start) / words.size
    var at = start
    val timed = words.mapIndexed { i, word ->
        val from = at
        at += each
        // a space after every word but the last, so the timed pieces add up to the line's own text
        WordTimestamp(if (i < words.lastIndex) "$word " else word, from / 1000.0, at / 1000.0)
    }
    return LyricsEntry(time = start, text = text, words = timed)
}

// the real lyric line drawn small, singing on a loop in [style], with element blur and the shader as they're set
@Composable
internal fun LyricsStylePreview(style: LyricsMotionStyle) {
    val onScreen = rememberOnScreen()
    val held = rememberPicturesHeld(onScreen)
    val seconds = rememberLabTime(held)
    val position = remember { { (seconds.value * 1000f).toLong() % LyricsLoopMs } }
    val current by remember {
        derivedStateOf { PreviewLyrics.indexOfLast { it.first.time <= position() }.coerceAtLeast(0) }
    }
    val (highBloom) = rememberPreference(LyricsHighBloomKey, defaultValue = true)
    // with translation on, the first line shows one under it, so the card shows how a translated line sits
    val (translate) = rememberPreference(com.mochyy.mochymusic.constants.TranslateLyricsKey, defaultValue = false)
    val sampleTranslation = stringResource(R.string.customise_lyrics_preview_translation)
    val heights = remember { mutableStateListOf(0, 0, 0) }
    val scroll = animateFloatAsState(
        targetValue = heights.take(current).sum().toFloat(),
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow),
        label = "lyricsPreviewScroll",
    )

    Box(Modifier.fillMaxSize().trackOnScreen(onScreen).damageBoundary()) {
        Box(
            Modifier
                .wrapContentSize(Alignment.TopStart, unbounded = true)
                .requiredWidth(LyricsPreviewWidth)
                .graphicsLayer {
                    scaleX = LyricsPreviewScale
                    scaleY = LyricsPreviewScale
                    transformOrigin = TransformOrigin(0f, 0f)
                    translationY = 16.dp.toPx() - scroll.value * LyricsPreviewScale
                },
        ) {
            CompositionLocalProvider(LocalContentColor provides Color.White) {
                Column(verticalArrangement = Arrangement.Top) {
                    PreviewLyrics.forEachIndexed { index, (entry, alignment) ->
                        val distance = index - current
                        val state = when {
                            distance == 0 -> LyricsLineState.ACTIVE
                            distance == 1 -> LyricsLineState.UPCOMING
                            distance < 0 -> LyricsLineState.PAST
                            else -> LyricsLineState.DEFAULT
                        }
                        LyricsGlowLine(
                            entry = entry,
                            state = state,
                            blurStage = if (AppMotion.elementBlur) abs(distance).coerceAtMost(2) else 0,
                            positionProvider = position,
                            onClick = {},
                            waveEnabled = style.shaded,
                            highBloom = highBloom,
                            alignment = alignment,
                            motionStyle = style,
                            translation = if (translate && index == 0) sampleTranslation else null,
                            modifier = Modifier.onSizeChanged { heights[index] = it.height },
                        )
                    }
                }
            }
        }
        // the lines are tappable on the lyrics page, here a tap should pick the card instead
        Box(
            Modifier
                .matchParentSize()
                .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } },
        )
    }
}

// a tiny open player with the phone's clock and icons along its top, sliding away when the top bar is off
@Composable
internal fun StatusBarPreview(shown: Boolean) {
    val visible = animateFloatAsState(if (shown) 1f else 0f, tween(260), label = "statusBarPreview")
    Column(Modifier.fillMaxSize()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
                .padding(horizontal = 10.dp)
                .graphicsLayer {
                    val v = visible.value
                    alpha = v
                    translationY = -(1f - v) * 8.dp.toPx()
                },
        ) {
            Bar(18.dp, 5.dp)
            Spacer(Modifier.weight(1f))
            repeat(3) {
                Box(Modifier.padding(start = 2.5.dp).size(4.dp).background(Ink, CircleShape))
            }
        }
        Box(
            Modifier
                .padding(horizontal = 10.dp)
                .fillMaxWidth()
                .height(72.dp)
                .background(ArtFill, RoundedCornerShape(8.dp)),
        )
        Spacer(Modifier.height(10.dp))
        TitleBars(Modifier.padding(start = 10.dp))
    }
}

// a tiny open player with the phone's recents, home and back buttons along its foot, sinking away when the bottom bar is off
@Composable
internal fun NavBarPreview(shown: Boolean) {
    val visible = animateFloatAsState(if (shown) 1f else 0f, tween(260), label = "navBarPreview")
    Spacer(
        Modifier
            .fillMaxSize()
            .drawWithCache {
                val stripHeight = 21.dp.toPx()
                val lip = 2.dp.toPx()
                val strip = Brush.verticalGradient(listOf(Color(0xFF707072), Color(0xFF505052)), startY = 0f, endY = stripHeight)
                val centerY = stripHeight / 2f
                val spacing = 38.dp.toPx()
                val recentsX = size.width / 2f - spacing
                val backX = size.width / 2f + spacing
                val lineHalf = 5.5.dp.toPx()
                val lineGap = 1.9.dp.toPx()
                val lineWidth = 1.dp.toPx()
                val back = Path().apply {
                    moveTo(backX - 4.5.dp.toPx(), centerY)
                    lineTo(backX + 4.5.dp.toPx(), centerY - 5.dp.toPx())
                    lineTo(backX + 4.5.dp.toPx(), centerY + 5.dp.toPx())
                    close()
                }
                val roundedTip = Stroke(width = 1.5.dp.toPx(), join = StrokeJoin.Round)
                onDrawBehind {
                    drawRect(NavPreviewScreen)
                    // read here, so the slide only redraws
                    val shownBy = visible.value
                    if (shownBy == 0f) return@onDrawBehind
                    translate(top = size.height - stripHeight - lip + (1f - shownBy) * 8.dp.toPx()) {
                        drawRect(strip, size = Size(size.width, stripHeight), alpha = shownBy)
                        drawRect(NavPreviewLip, topLeft = Offset(0f, stripHeight), size = Size(size.width, lip), alpha = shownBy)
                        drawLine(Color.White, Offset(recentsX - lineHalf, centerY - lineGap), Offset(recentsX + lineHalf, centerY - lineGap), strokeWidth = lineWidth, alpha = shownBy)
                        drawLine(Color.White, Offset(recentsX - lineHalf, centerY + lineGap), Offset(recentsX + lineHalf, centerY + lineGap), strokeWidth = lineWidth, alpha = shownBy)
                        drawCircle(NavPreviewIcon, radius = 5.dp.toPx(), center = Offset(size.width / 2f, centerY), alpha = shownBy)
                        drawPath(back, NavPreviewIcon, alpha = shownBy)
                        drawPath(back, NavPreviewIcon, alpha = shownBy, style = roundedTip)
                    }
                }
            },
    )
}

// the player's screen in the bottom bar preview, shaded under where the phone's top edge would be
private val NavPreviewScreen = Brush.verticalGradient(0f to FrameFill, 0.13f to Color(0xFF545456))
private val NavPreviewLip = Color(0xFF414143)
private val NavPreviewIcon = Color(0xFFD9D9D9)

// live optical preview of iOS 26 liquid glass refraction, prism rim glint, blur diffusion and sliding lens pill
@Composable
internal fun LiquidGlassPreview(enabled: Boolean, refraction: Float, blur: Float) {
    val onScreen = rememberOnScreen()
    val held = rememberPicturesHeld(onScreen)
    val time = rememberLabTime(held)
    val ref = if (enabled) refraction.coerceIn(0f, 1f) else 0f
    val fr = if (enabled) blur.coerceIn(0f, 1f) else 0.85f
    Box(Modifier.fillMaxSize().trackOnScreen(onScreen).background(FrameFill)) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val phase: Float = (time.value * 0.55f) % 1f
            val slide: Float = kotlin.math.sin(phase * (kotlin.math.PI * 2.0).toFloat()) * 0.5f + 0.5f
            val cardW = w * 0.36f
            val cardH = cardW * 1.05f
            val pad = w * 0.10f
            // vibrant cover tiles behind the glass so optical blur & refraction difference reads at a glance
            drawRoundRect(
                brush = PreviewArt,
                topLeft = Offset(pad, h * 0.12f),
                size = Size(cardW, cardH),
                cornerRadius = CornerRadius(7.dp.toPx()),
                alpha = 0.72f,
            )
            drawRoundRect(
                brush = PreviewTile,
                topLeft = Offset(pad + cardW + 6.dp.toPx(), h * 0.12f),
                size = Size(cardW, cardH),
                cornerRadius = CornerRadius(7.dp.toPx()),
                alpha = 0.72f,
            )
            drawRoundRect(
                brush = PreviewArt,
                topLeft = Offset(pad, h * 0.12f + cardH + 6.dp.toPx()),
                size = Size(w - pad * 2f, h * 0.34f),
                cornerRadius = CornerRadius(8.dp.toPx()),
                alpha = 0.55f,
            )
            // floating circular optical glass button with dual-angle Fresnel rim
            val btnR = 11.dp.toPx()
            val btnC = Offset(w - pad - btnR, h * 0.22f)
            drawCircle(
                color = Color(0xFF141416).copy(alpha = 0.32f + 0.44f * fr),
                radius = btnR,
                center = btnC,
            )
            drawCircle(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.28f + 0.54f * ref),
                        Color.White.copy(alpha = 0.08f + 0.12f * ref),
                        Color.White.copy(alpha = 0.22f + 0.36f * ref),
                    ),
                    start = Offset(btnC.x - btnR, btnC.y - btnR),
                    end = Offset(btnC.x + btnR, btnC.y + btnR),
                ),
                radius = btnR - 0.6.dp.toPx(),
                center = btnC,
                style = Stroke(1.15.dp.toPx()),
            )
            // bottom floating glass capsule + optical refracted tab lens pill
            val pillH = 23.dp.toPx()
            val pillTop = h - pillH - 10.dp.toPx()
            val pillLeft = 7.dp.toPx()
            val pillW = w - pillLeft * 2f
            drawRoundRect(
                color = Color(0xFF141416).copy(alpha = 0.28f + 0.58f * fr),
                topLeft = Offset(pillLeft, pillTop),
                size = Size(pillW, pillH),
                cornerRadius = CornerRadius(pillH / 2f),
            )
            // subtle chromatic bevel sheen scaled by refraction
            if (enabled && ref > 0.12f) {
                drawRoundRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color(0xFF9CD4FF).copy(alpha = 0.26f * ref),
                            Color.White.copy(alpha = 0.12f * ref),
                            Color(0xFFFFB5D6).copy(alpha = 0.22f * ref),
                        ),
                        start = Offset(pillLeft, pillTop),
                        end = Offset(pillLeft + pillW, pillTop + pillH),
                    ),
                    topLeft = Offset(pillLeft + 1.2.dp.toPx(), pillTop + 1.2.dp.toPx()),
                    size = Size(pillW - 2.4.dp.toPx(), pillH - 2.4.dp.toPx()),
                    cornerRadius = CornerRadius(pillH / 2f),
                    style = Stroke(1.4.dp.toPx()),
                )
            }
            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.24f + 0.58f * ref),
                        Color.White.copy(alpha = 0.08f + 0.12f * ref),
                        Color.White.copy(alpha = 0.20f + 0.36f * ref),
                    ),
                    start = Offset(pillLeft, pillTop),
                    end = Offset(pillLeft + pillW, pillTop + pillH),
                ),
                topLeft = Offset(pillLeft + 0.6.dp.toPx(), pillTop + 0.6.dp.toPx()),
                size = Size(pillW - 1.2.dp.toPx(), pillH - 1.2.dp.toPx()),
                cornerRadius = CornerRadius(pillH / 2f),
                style = Stroke(1.1.dp.toPx()),
            )
            val lensW = pillW * (0.40f + 0.05f * ref)
            val lensH = pillH - 5.dp.toPx()
            val lensX = pillLeft + 2.5.dp.toPx() + (pillW - lensW - 5.dp.toPx()) * slide
            val lensY = pillTop + 2.5.dp.toPx()
            drawRoundRect(
                color = Color.White.copy(alpha = 0.15f + 0.14f * ref),
                topLeft = Offset(lensX, lensY),
                size = Size(lensW, lensH),
                cornerRadius = CornerRadius(lensH / 2f),
            )
            if (enabled) {
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.32f + 0.52f * ref),
                    topLeft = Offset(lensX + 0.5.dp.toPx(), lensY + 0.5.dp.toPx()),
                    size = Size(lensW - 1.dp.toPx(), lensH - 1.dp.toPx()),
                    cornerRadius = CornerRadius(lensH / 2f),
                    style = Stroke(0.95.dp.toPx()),
                )
            }
        }
    }
}

// live monochrome preview showing a button morphing into a drop-of-glass popup menu (or classic bottom sheet when off)
@Composable
internal fun GlassPopupPreview(enabled: Boolean, grow: com.mochyy.mochymusic.modules.skin.PopupGrow) {
    val onScreen = rememberOnScreen()
    val held = rememberPicturesHeld(onScreen)
    val time = rememberLabTime(held)
    Box(Modifier.fillMaxSize().trackOnScreen(onScreen).background(FrameFill)) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            // smooth open-hold-close cycle
            val cycle: Float = (time.value * 0.45f) % 1f
            val openRaw = when {
                cycle < 0.25f -> cycle / 0.25f
                cycle < 0.68f -> 1f
                cycle < 0.88f -> 1f - (cycle - 0.68f) / 0.20f
                else -> 0f
            }
            val open = openRaw * openRaw * (3f - 2f * openRaw)

            // quiet background rows
            val pad = 9.dp.toPx()
            for (i in 0..2) {
                val y = 26.dp.toPx() + i * 24.dp.toPx()
                drawRoundRect(
                    color = Color(0xFF3E3E42),
                    topLeft = Offset(pad, y),
                    size = Size(16.dp.toPx(), 16.dp.toPx()),
                    cornerRadius = CornerRadius(4.dp.toPx()),
                )
                drawRoundRect(
                    color = Color(0xFF4A4A4F),
                    topLeft = Offset(pad + 21.dp.toPx(), y + 3.dp.toPx()),
                    size = Size(w * 0.42f, 4.dp.toPx()),
                    cornerRadius = CornerRadius(2.dp.toPx()),
                )
                drawRoundRect(
                    color = Color(0xFF3B3B40),
                    topLeft = Offset(pad + 21.dp.toPx(), y + 10.dp.toPx()),
                    size = Size(w * 0.28f, 3.dp.toPx()),
                    cornerRadius = CornerRadius(1.5.dp.toPx()),
                )
            }

            // source trigger pill at top-right
            val srcSize = 15.dp.toPx()
            val srcLeft = w - pad - srcSize
            val srcTop = 9.dp.toPx()
            drawCircle(
                color = Color.White.copy(alpha = 0.22f),
                radius = srcSize / 2f,
                center = Offset(srcLeft + srcSize / 2f, srcTop + srcSize / 2f),
            )

            if (!enabled) {
                // classic bottom sheet rising from bottom
                val sheetH = h * 0.56f
                val top = h - sheetH * open
                if (open > 0.01f) {
                    drawRoundRect(
                        color = Color(0xFF141416),
                        topLeft = Offset(0f, top),
                        size = Size(w, sheetH + 14.dp.toPx()),
                        cornerRadius = CornerRadius(12.dp.toPx()),
                    )
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.30f),
                        topLeft = Offset(w * 0.36f, top + 5.dp.toPx()),
                        size = Size(w * 0.28f, 2.5.dp.toPx()),
                        cornerRadius = CornerRadius(1.5.dp.toPx()),
                    )
                }
                return@Canvas
            }

            if (open <= 0.01f) return@Canvas
            val targetW = w * 0.72f
            val targetH = h * 0.56f
            val targetLeft = w - pad - targetW
            val targetTop = srcTop + 2.dp.toPx()

            val curLeft: Float
            val curTop: Float
            val curW: Float
            val curH: Float
            val panelAlpha: Float
            when (grow) {
                com.mochyy.mochymusic.modules.skin.PopupGrow.Source -> {
                    curW = srcSize + (targetW - srcSize) * open
                    curH = srcSize + (targetH - srcSize) * open
                    curLeft = srcLeft + (targetLeft - srcLeft) * open
                    curTop = srcTop + (targetTop - srcTop) * open
                    panelAlpha = (open * 1.4f).coerceIn(0f, 1f)
                }
                com.mochyy.mochymusic.modules.skin.PopupGrow.Scale -> {
                    val s = 0.72f + 0.28f * open
                    curW = targetW * s
                    curH = targetH * s
                    curLeft = targetLeft + (targetW - curW) * 0.5f
                    curTop = targetTop + (targetH - curH) * 0.5f
                    panelAlpha = open
                }
                com.mochyy.mochymusic.modules.skin.PopupGrow.Fade -> {
                    curW = targetW
                    curH = targetH
                    curLeft = targetLeft
                    curTop = targetTop
                    panelAlpha = open
                }
            }
            val cr = (11.dp.toPx()).coerceAtMost(minOf(curW, curH) / 2f)
            drawRoundRect(
                color = Color(0xFF1A1A1E).copy(alpha = 0.90f * panelAlpha),
                topLeft = Offset(curLeft, curTop),
                size = Size(curW, curH),
                cornerRadius = CornerRadius(cr),
            )
            drawRoundRect(
                color = Color.White.copy(alpha = 0.34f * panelAlpha),
                topLeft = Offset(curLeft + 0.6.dp.toPx(), curTop + 0.6.dp.toPx()),
                size = Size((curW - 1.2.dp.toPx()).coerceAtLeast(1f), (curH - 1.2.dp.toPx()).coerceAtLeast(1f)),
                cornerRadius = CornerRadius(cr),
                style = Stroke(1.dp.toPx()),
            )
            // menu rows fading into the glass panel
            val rowAlpha = ((open - 0.35f) / 0.65f).coerceIn(0f, 1f)
            if (rowAlpha > 0.01f) {
                for (r in 0..2) {
                    val ry = curTop + 10.dp.toPx() + r * 14.dp.toPx()
                    if (ry + 6.dp.toPx() < curTop + curH - 6.dp.toPx()) {
                        drawRoundRect(
                            color = Color.White.copy(alpha = (if (r == 0) 0.78f else 0.38f) * rowAlpha),
                            topLeft = Offset(curLeft + 9.dp.toPx(), ry),
                            size = Size((curW - 22.dp.toPx()).coerceAtLeast(4.dp.toPx()) * (if (r == 1) 0.72f else 0.9f), 4.dp.toPx()),
                            cornerRadius = CornerRadius(2.dp.toPx()),
                        )
                    }
                }
            }
        }
    }
}
