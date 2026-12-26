// HolidayVectorParticles.kt — 60fps Jetpack Compose VectorDrawable + PathMeasure particle engine
// powered by monochrome #FFFFFF Android VectorDrawables tinted per holiday season.

package com.mochyy.mochymusic.ui.holiday

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint as AndroidPaint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RadialGradient as AndroidRadialGradient
import android.graphics.Shader
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.constants.BlurQuality
import com.mochyy.mochymusic.ui.component.DefaultBlurQuality
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Pure #FFFFFF tintable Android VectorDrawable resource IDs for each holiday season.
 */
internal fun Holiday.vectorDrawableResIds(): IntArray = when (this) {
    Holiday.CHRISTMAS -> intArrayOf(
        R.drawable.ic_holiday_xmas_snow_1,
        R.drawable.ic_holiday_xmas_snow_2,
        R.drawable.ic_holiday_xmas_snow_3,
        R.drawable.ic_holiday_xmas_snow_4,
    )
    Holiday.NEW_YEAR -> intArrayOf(
        R.drawable.ic_holiday_ny_firework_1,
        R.drawable.ic_holiday_ny_firework_2,
        R.drawable.ic_holiday_ny_firework_3,
        R.drawable.ic_holiday_ny_firework_4,
    )
    Holiday.TET -> intArrayOf(
        R.drawable.ic_holiday_tet_blossom_1,
        R.drawable.ic_holiday_tet_blossom_2,
        R.drawable.ic_holiday_tet_petal_1,
        R.drawable.ic_holiday_tet_petal_2,
    )
    Holiday.VALENTINE -> intArrayOf(
        R.drawable.ic_holiday_valentine_heart_1,
        R.drawable.ic_holiday_valentine_heart_2,
        R.drawable.ic_holiday_valentine_sparkle,
    )
    Holiday.MID_AUTUMN -> intArrayOf(
        R.drawable.ic_holiday_midautumn_lantern_1,
        R.drawable.ic_holiday_midautumn_lantern_2,
    )
    Holiday.HALLOWEEN -> intArrayOf(
        R.drawable.ic_holiday_halloween_bat,
        R.drawable.ic_holiday_halloween_pumpkin,
        R.drawable.ic_holiday_halloween_ghost,
        R.drawable.ic_holiday_halloween_witch_hat,
        R.drawable.ic_holiday_halloween_spider,
        R.drawable.ic_holiday_halloween_web,
    )
    Holiday.NONE -> IntArray(0)
}

/**
 * Pre-bakes a tinted (and optionally soft-glowed) Android VectorDrawable ONCE off-thread into
 * a compact 64x64 ImageBitmap so Compose Canvas blits with ZERO ColorFilter allocations,
 * ZERO GPU shader switches, and 1 draw call per particle.
 */
private fun rasterizeTintedSprite(
    context: Context,
    @DrawableRes resId: Int,
    tintArgb: Int,
    sizePx: Int,
    glowArgb: Int = 0,
): ImageBitmap? {
    val drawable = ContextCompat.getDrawable(context, resId)?.mutate() ?: return null
    val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bmp)
    val half = sizePx * 0.5f
    if (glowArgb != 0) {
        val glowPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            shader = AndroidRadialGradient(
                half, half, half,
                intArrayOf(glowArgb, (glowArgb and 0x00FFFFFF) or 0x22000000, 0x00000000),
                floatArrayOf(0f, 0.48f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawCircle(half, half, half, glowPaint)
    }
    val inset = if (glowArgb != 0) (sizePx * 0.16f).roundToInt() else (sizePx * 0.04f).roundToInt()
    drawable.colorFilter = PorterDuffColorFilter(tintArgb, PorterDuff.Mode.SRC_IN)
    drawable.setBounds(inset, inset, sizePx - inset, sizePx - inset)
    drawable.draw(canvas)
    return bmp.asImageBitmap()
}

private fun bakeHolidayBackdropBitmap(holiday: Holiday, isDark: Boolean): ImageBitmap? {
    if (holiday == Holiday.NONE) return null
    val w = 180
    val h = 360
    val palette = holiday.backdropPalette(isDark)
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = AndroidCanvas(bmp)
    val minDim = min(w, h).toFloat()

    fun drawRadialGlow(cx: Float, cy: Float, radius: Float, color: Color, alpha: Float) {
        val base = color.copy(alpha = alpha).toArgb()
        val mid = color.copy(alpha = alpha * 0.34f).toArgb()
        val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            shader = AndroidRadialGradient(
                cx, cy, radius,
                intArrayOf(base, mid, 0x00000000),
                floatArrayOf(0f, 0.56f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        c.drawCircle(cx, cy, radius, paint)
    }

    drawRadialGlow(w * 0.88f, h * 0.08f, minDim * 0.90f, palette.primaryGlow, palette.primaryAlpha)
    drawRadialGlow(w * 0.10f, h * 0.22f, minDim * 0.76f, palette.secondaryGlow, palette.secondaryAlpha)
    drawRadialGlow(w * 0.50f, h * 0.96f, minDim * 0.68f, palette.accentGlow, palette.accentAlpha)

    val rng = Random(holiday.ordinal * 7919 + 37)
    val spotPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG)
    for (idx in 0 until 10) {
        val topCorner = idx < 7
        val bx = if (topCorner) {
            if (idx % 2 == 0) w * (0.62f + rng.nextFloat() * 0.34f) else w * (0.04f + rng.nextFloat() * 0.32f)
        } else {
            w * (0.12f + rng.nextFloat() * 0.76f)
        }
        val by = if (topCorner) {
            h * (0.03f + rng.nextFloat() * 0.20f)
        } else {
            h * (0.82f + rng.nextFloat() * 0.15f)
        }
        val rad = 1.5f + rng.nextFloat() * 6.5f
        val col = when (idx % 3) {
            0 -> palette.primaryGlow
            1 -> palette.secondaryGlow
            else -> palette.motifStroke
        }
        spotPaint.color = col.copy(alpha = 0.045f + rng.nextFloat() * 0.065f).toArgb()
        c.drawCircle(bx, by, rad, spotPaint)
    }
    return bmp.asImageBitmap()
}

internal class HolidayVectorSpriteAtlas(
    val icons: List<ImageBitmap>,
)

/**
 * Shared process-wide cache for pre-tinted holiday vector sprites and low-res backdrop bitmaps.
 * Rasterizes off the main thread on Dispatchers.Default and releases cleanly on AppMemory trim.
 */
object HolidayVectorAtlasCache {
    private val cache = ConcurrentHashMap<Holiday, HolidayVectorSpriteAtlas>()
    private val backdropCache = ConcurrentHashMap<Int, ImageBitmap>()

    internal fun peek(holiday: Holiday): HolidayVectorSpriteAtlas? = cache[holiday]

    internal fun peekBackdrop(holiday: Holiday, isDark: Boolean): ImageBitmap? =
        backdropCache[holiday.ordinal * 2 + if (isDark) 1 else 0]

    internal fun getOrBuild(context: Context, holiday: Holiday): HolidayVectorSpriteAtlas? {
        cache[holiday]?.let { return it }
        val ids = holiday.vectorDrawableResIds()
        if (ids.isEmpty()) return null
        val palette = holiday.palette.ifEmpty { listOf(Color.White) }
        val rasterSize = when (holiday) {
            Holiday.MID_AUTUMN -> 72
            else -> 64
        }
        val glowArgb = when (holiday) {
            Holiday.CHRISTMAS -> 0x44B3E5FC
            Holiday.MID_AUTUMN -> 0x66FFAB00
            else -> 0
        }
        val appContext = context.applicationContext ?: context
        val bitmaps = buildList(ids.size) {
            for (i in ids.indices) {
                val tintArgb = palette[i % palette.size].toArgb()
                rasterizeTintedSprite(appContext, ids[i], tintArgb, rasterSize, glowArgb)?.let(::add)
            }
        }
        if (bitmaps.isEmpty()) return null
        val atlas = HolidayVectorSpriteAtlas(bitmaps)
        return cache.putIfAbsent(holiday, atlas) ?: atlas
    }

    internal fun getOrBuildBackdrop(holiday: Holiday, isDark: Boolean): ImageBitmap? {
        if (holiday == Holiday.NONE) return null
        val key = holiday.ordinal * 2 + if (isDark) 1 else 0
        backdropCache[key]?.let { return it }
        val bmp = bakeHolidayBackdropBitmap(holiday, isDark) ?: return null
        return backdropCache.putIfAbsent(key, bmp) ?: bmp
    }

    fun clear() {
        cache.clear()
        backdropCache.clear()
    }
}

@Composable
internal fun rememberHolidayVectorAtlas(holiday: Holiday): HolidayVectorSpriteAtlas? {
    val context = LocalContext.current
    if (holiday == Holiday.NONE) return null
    val atlas by produceState<HolidayVectorSpriteAtlas?>(
        initialValue = HolidayVectorAtlasCache.peek(holiday),
        key1 = holiday,
    ) {
        if (value == null) {
            value = withContext(Dispatchers.Default) {
                HolidayVectorAtlasCache.getOrBuild(context, holiday)
            }
        }
    }
    return atlas
}

@Composable
internal fun rememberHolidayBackdropBitmap(holiday: Holiday, isDark: Boolean): ImageBitmap? {
    if (holiday == Holiday.NONE) return null
    val bmp by produceState<ImageBitmap?>(
        initialValue = HolidayVectorAtlasCache.peekBackdrop(holiday, isDark),
        key1 = holiday,
        key2 = isDark,
    ) {
        if (value == null) {
            value = withContext(Dispatchers.Default) {
                HolidayVectorAtlasCache.getOrBuildBackdrop(holiday, isDark)
            }
        }
    }
    return bmp
}

// --------------------------------------------------------------------------------------------
// Pre-allocated 60fps Particle Pool + PathMeasure Trim-Path Firework Pool (Zero Per-Frame GC)
// --------------------------------------------------------------------------------------------

private const val VECTOR_POOL_SIZE = 72
private const val FIREWORK_POOL_SIZE = 10

private class VectorParticle {
    var active = false
    var isBurst = false
    var holidayOrdinal = 0
    var iconIndex = 0
    var depth = 1 // 0=foreground, 1=midground, 2=distant
    var x = 0f
    var y = 0f
    var vx = 0f
    var vy = 0f
    var swayAmp = 0f
    var swayFreq = 1f
    var size = 24f
    var baseAlpha = 0.85f
    var angle = 0f
    var spin = 0f
    var phase = 0f
    var life = 0f
    var maxLife = 6f
    var color = Color.White
}

private class FireworkTrimBurst {
    var active = false
    var cx = 0f
    var cy = 0f
    var radius = 120f
    var patternIndex = 0
    var primaryColor = Color(0xFFFFD700)
    var secondaryColor = Color(0xFFFF4081)
    var rotationRad = 0f
    var age = 0f
    var duration = 1.35f
    var strokeBasePx = 2.4f
}

private fun easeOutCubic(t: Float): Float {
    val u = (1f - t.coerceIn(0f, 1f))
    return 1f - u * u * u
}

/**
 * Smooth fade-in (first 16%) and fade-out (last 24%) envelope for gentle Tet blossoms & Valentine hearts.
 */
private fun smoothFadeInOut(progress: Float): Float {
    val p = progress.coerceIn(0f, 1f)
    return when {
        p < 0.16f -> (p / 0.16f)
        p > 0.76f -> ((1f - p) / 0.24f)
        else -> 1f
    }
}

private fun spawnVectorAmbient(
    p: VectorParticle,
    holiday: Holiday,
    iconCount: Int,
    width: Float,
    height: Float,
    dpPx: Float,
    initialSpread: Boolean,
    compactStage: Boolean,
) {
    if (holiday == Holiday.NONE || iconCount <= 0) {
        p.active = false
        return
    }
    p.active = true
    p.isBurst = false
    p.holidayOrdinal = holiday.ordinal
    p.iconIndex = Random.nextInt(iconCount)
    val roll = Random.nextFloat()
    p.depth = when {
        roll < 0.26f -> 0
        roll < 0.70f -> 1
        else -> 2
    }
    p.color = holiday.palette[Random.nextInt(holiday.palette.size)]
    p.phase = Random.nextFloat() * (2f * PI.toFloat())
    p.angle = Random.nextFloat() * 360f
    p.life = if (initialSpread) Random.nextFloat() * 5f else 0f

    val depthScale = when (p.depth) {
        0 -> 1.32f
        1 -> 0.94f
        else -> 0.64f
    } * if (compactStage) 0.78f else 1.0f
    val speedScale = when (p.depth) {
        0 -> 1.15f
        1 -> 0.90f
        else -> 0.64f
    } * if (compactStage) 0.68f else 1.0f

    when (holiday) {
        Holiday.CHRISTMAS -> {
            // Bông tuyết rơi, xoay chậm, lắc ngang nhẹ
            p.size = (16f + Random.nextFloat() * 14f) * depthScale * dpPx
            p.x = Random.nextFloat() * width
            p.y = if (initialSpread) Random.nextFloat() * height else -p.size * 1.4f
            p.vx = (-4f + Random.nextFloat() * 8f) * speedScale * dpPx
            p.vy = (22f + Random.nextFloat() * 28f) * speedScale * dpPx
            p.swayAmp = (10f + Random.nextFloat() * 14f) * dpPx
            p.swayFreq = 0.85f + Random.nextFloat() * 0.75f
            p.spin = (if (Random.nextBoolean()) 1f else -1f) * (12f + Random.nextFloat() * 22f)
            p.maxLife = 24f
            p.baseAlpha = when (p.depth) {
                0 -> 0.88f
                1 -> 0.68f
                else -> 0.44f
            }
        }
        Holiday.NEW_YEAR -> {
            // Hạt pháo hoa nhỏ lấp lánh kết hợp pháo hoa PathMeasure bung nét từ tâm
            p.size = (12f + Random.nextFloat() * 11f) * depthScale * dpPx
            p.x = Random.nextFloat() * width
            p.y = if (initialSpread) Random.nextFloat() * height else -p.size
            p.vx = (-8f + Random.nextFloat() * 16f) * speedScale * dpPx
            p.vy = (14f + Random.nextFloat() * 22f) * speedScale * dpPx
            p.swayAmp = 6f * dpPx
            p.swayFreq = 1.4f
            p.spin = -35f + Random.nextFloat() * 70f
            p.maxLife = 5.5f + Random.nextFloat() * 3.5f
            p.baseAlpha = 0.55f + Random.nextFloat() * 0.35f
        }
        Holiday.TET -> {
            // Hoa đào / hoa mai rơi nhẹ, fade in/out mượt mà
            val isPetal = p.iconIndex >= 2
            p.size = (if (isPetal) 12f + Random.nextFloat() * 8f else 20f + Random.nextFloat() * 12f) * depthScale * dpPx
            p.x = if (initialSpread) Random.nextFloat() * width else width * (0.05f + Random.nextFloat() * 1.05f)
            p.y = if (initialSpread) Random.nextFloat() * height else -p.size * 1.3f
            p.vx = (-18f - Random.nextFloat() * 18f) * speedScale * dpPx
            p.vy = (22f + Random.nextFloat() * 24f) * speedScale * dpPx
            p.swayAmp = (12f + Random.nextFloat() * 14f) * dpPx
            p.swayFreq = 1.25f + Random.nextFloat() * 0.85f
            p.spin = (-36f + Random.nextFloat() * 72f)
            p.maxLife = 5.2f + Random.nextFloat() * 3.8f
            p.life = if (initialSpread) Random.nextFloat() * p.maxLife else 0f
            p.baseAlpha = 0.72f + Random.nextFloat() * 0.24f
        }
        Holiday.VALENTINE -> {
            // Tim rơi nhẹ, lắc dịu, fade in/out mềm mại
            p.size = (14f + Random.nextFloat() * 12f) * depthScale * dpPx
            p.x = Random.nextFloat() * width
            p.y = if (initialSpread) Random.nextFloat() * height else -p.size * 1.3f
            p.vx = (-6f + Random.nextFloat() * 12f) * speedScale * dpPx
            p.vy = (18f + Random.nextFloat() * 22f) * speedScale * dpPx
            p.swayAmp = (10f + Random.nextFloat() * 12f) * dpPx
            p.swayFreq = 1.15f + Random.nextFloat() * 0.75f
            p.spin = (-16f + Random.nextFloat() * 32f)
            p.maxLife = 5.0f + Random.nextFloat() * 3.4f
            p.life = if (initialSpread) Random.nextFloat() * p.maxLife else 0f
            p.baseAlpha = 0.68f + Random.nextFloat() * 0.28f
        }
        Holiday.MID_AUTUMN -> {
            // Đèn lồng cổ điển trôi lên chậm rãi, đung đưa nhẹ như thả đèn trời
            p.size = (24f + Random.nextFloat() * 16f) * depthScale * dpPx
            p.x = width * (0.06f + Random.nextFloat() * 0.88f)
            p.y = if (initialSpread) Random.nextFloat() * height else height + p.size * 1.4f
            p.vx = (-4f + Random.nextFloat() * 8f) * speedScale * dpPx
            p.vy = -(16f + Random.nextFloat() * 22f) * speedScale * dpPx
            p.swayAmp = (8f + Random.nextFloat() * 10f) * dpPx
            p.swayFreq = 0.72f + Random.nextFloat() * 0.55f
            p.angle = 0f
            p.spin = 0f
            p.maxLife = 24f
            p.baseAlpha = when (p.depth) {
                0 -> 0.92f
                1 -> 0.74f
                else -> 0.48f
            }
        }
        Holiday.HALLOWEEN -> {
            // Dơi & các icon Halloween (bí ngô, ma, mũ phù thủy, nhện, mạng nhện) bay lượn mượt
            val fromLeft = Random.nextBoolean()
            val isBat = p.iconIndex == 0
            p.size = (if (isBat) 22f + Random.nextFloat() * 13f else 17f + Random.nextFloat() * 12f) * depthScale * dpPx
            p.x = if (initialSpread) Random.nextFloat() * width else if (fromLeft) -p.size * 1.4f else width + p.size * 1.4f
            p.y = height * (0.10f + Random.nextFloat() * 0.76f)
            val glideSpeed = (if (isBat) 46f + Random.nextFloat() * 44f else 24f + Random.nextFloat() * 26f) * speedScale * dpPx
            p.vx = if (fromLeft) glideSpeed else -glideSpeed
            p.vy = (-10f + Random.nextFloat() * 20f) * dpPx
            p.swayAmp = (if (isBat) 22f else 14f) * dpPx
            p.swayFreq = if (isBat) 2.2f + Random.nextFloat() * 1.2f else 1.1f + Random.nextFloat() * 0.7f
            p.angle = 0f
            p.spin = if (isBat || p.iconIndex == 2) 0f else (-18f + Random.nextFloat() * 36f)
            p.maxLife = 24f
            p.baseAlpha = when (p.depth) {
                0 -> 0.90f
                1 -> 0.72f
                else -> 0.46f
            }
        }
        Holiday.NONE -> p.active = false
    }
}

private fun spawnFireworkTrimBurst(
    pool: Array<FireworkTrimBurst>,
    cx: Float,
    cy: Float,
    radius: Float,
    dpPx: Float,
    patternIndex: Int = Random.nextInt(HolidayFireworkPaths.patterns.size),
    duration: Float = 1.25f + Random.nextFloat() * 0.45f,
) {
    val slot = pool.firstOrNull { !it.active } ?: pool.maxByOrNull { it.age } ?: return
    val palette = Holiday.NEW_YEAR.palette
    slot.active = true
    slot.cx = cx
    slot.cy = cy
    slot.radius = radius
    slot.patternIndex = patternIndex % HolidayFireworkPaths.patterns.size
    slot.primaryColor = palette[Random.nextInt(palette.size)]
    slot.secondaryColor = palette[Random.nextInt(palette.size)]
    slot.rotationRad = (Random.nextFloat() - 0.5f) * 0.35f
    slot.age = 0f
    slot.duration = duration
    slot.strokeBasePx = (1.6f + Random.nextFloat() * 1.1f) * dpPx
}

private fun DrawScope.drawFireworkTrimBurst(
    burst: FireworkTrimBurst,
    rayPath: Path,
    segmentPath: Path,
    pathMeasure: PathMeasure,
    dpPx: Float,
) {
    val patterns = HolidayFireworkPaths.patterns
    if (patterns.isEmpty()) return
    val rays = patterns[burst.patternIndex % patterns.size]
    val p = (burst.age / burst.duration).coerceIn(0f, 1f)
    if (p >= 1f) return

    // Trim-path expansion from center (0 -> 1), then trailing tail catches up (0 -> 1)
    val growPhase = (p / 0.56f).coerceIn(0f, 1f)
    val fadePhase = ((p - 0.56f) / 0.44f).coerceIn(0f, 1f)
    val trimEnd = easeOutCubic(growPhase)
    val trimStart = if (p < 0.56f) {
        (trimEnd - 0.58f).coerceAtLeast(0f)
    } else {
        (0.42f + 0.58f * easeOutCubic(fadePhase)).coerceIn(0f, 1f)
    }
    if (trimEnd <= trimStart + 0.005f) return

    val alpha = (1f - fadePhase * fadePhase).coerceIn(0f, 1f)
    val gravityDrop = p * p * 18f * dpPx
    val cosR = cos(burst.rotationRad)
    val sinR = sin(burst.rotationRad)
    val r = burst.radius * (0.35f + 0.65f * easeOutCubic(growPhase))

    // Center flash core during ignition (first 25%)
    if (p < 0.28f) {
        val flashA = (1f - p / 0.28f) * 0.72f
        drawCircle(
            color = Color.White.copy(alpha = flashA),
            radius = burst.radius * (0.08f + p * 0.45f),
            center = Offset(burst.cx, burst.cy),
        )
    }

    val coreStroke = Stroke(width = burst.strokeBasePx, cap = StrokeCap.Round)
    val glowStroke = Stroke(width = burst.strokeBasePx * 2.5f, cap = StrokeCap.Round)

    for (i in rays.indices) {
        val ray = rays[i]
        val sx = burst.cx + (ray.sx * cosR - ray.sy * sinR) * r
        val sy = burst.cy + (ray.sx * sinR + ray.sy * cosR) * r + gravityDrop * 0.35f
        val qx = burst.cx + (ray.qx * cosR - ray.qy * sinR) * r
        val qy = burst.cy + (ray.qx * sinR + ray.qy * cosR) * r + gravityDrop * 0.65f
        val ex = burst.cx + (ray.ex * cosR - ray.ey * sinR) * r
        val ey = burst.cy + (ray.ex * sinR + ray.ey * cosR) * r + gravityDrop

        rayPath.reset()
        rayPath.moveTo(sx, sy)
        rayPath.quadraticTo(qx, qy, ex, ey)

        pathMeasure.setPath(rayPath, false)
        val totalLen = pathMeasure.length
        if (totalLen <= 0.5f) continue

        segmentPath.reset()
        val ok = pathMeasure.getSegment(
            startDistance = totalLen * trimStart,
            stopDistance = totalLen * trimEnd,
            destination = segmentPath,
            startWithMoveTo = true,
        )
        if (!ok) continue

        val rayColor = if (i % 3 == 0) burst.secondaryColor else burst.primaryColor
        drawPath(
            path = segmentPath,
            color = rayColor.copy(alpha = (alpha * 0.28f).coerceIn(0f, 1f)),
            style = glowStroke,
        )
        drawPath(
            path = segmentPath,
            color = rayColor.copy(alpha = (alpha * 0.94f).coerceIn(0f, 1f)),
            style = coreStroke,
        )
        // Bright sparkling tip right at trimEnd
        if (i % 2 == 0 && alpha > 0.15f) {
            val tip = pathMeasure.getPosition(totalLen * trimEnd)
            drawCircle(
                color = Color.White.copy(alpha = (alpha * 0.9f).coerceIn(0f, 1f)),
                radius = burst.strokeBasePx * 0.85f,
                center = tip,
            )
        }
    }
}

private fun DrawScope.drawTintedVectorParticle(
    p: VectorParticle,
    atlas: HolidayVectorSpriteAtlas,
    alpha: Float,
    timeSec: Float,
) {
    if (atlas.icons.isEmpty() || alpha <= 0.01f) return
    val icon = atlas.icons[p.iconIndex % atlas.icons.size]
    val d = p.size.roundToInt().coerceAtLeast(8)
    val half = d / 2
    val clampedAlpha = alpha.coerceIn(0f, 1f)

    // Fast path for distant flakes: skip Canvas save/transform/restore completely
    if (p.depth == 2 && p.holidayOrdinal == Holiday.CHRISTMAS.ordinal) {
        drawImage(
            image = icon,
            dstOffset = IntOffset(p.x.roundToInt() - half, p.y.roundToInt() - half),
            dstSize = IntSize(d, d),
            alpha = clampedAlpha,
        )
        return
    }

    // Subtle seasonal secondary motion per holiday (zero ColorFilter allocations, 1 single drawImage)
    var rotDeg = p.angle
    var scaleX = 1f
    var scaleY = 1f

    when (p.holidayOrdinal) {
        Holiday.VALENTINE.ordinal -> {
            val beat = 1f + sin(timeSec * 3.0f + p.phase) * 0.08f
            scaleX = beat
            scaleY = beat
            rotDeg = sin(timeSec * 1.4f + p.phase) * 12f
        }
        Holiday.TET.ordinal -> {
            scaleY = 0.62f + 0.38f * abs(cos(timeSec * 2.1f + p.phase))
        }
        Holiday.MID_AUTUMN.ordinal -> {
            rotDeg = sin(timeSec * 1.3f + p.phase) * 5.5f
        }
        Holiday.HALLOWEEN.ordinal -> {
            if (p.iconIndex == 0) {
                scaleY = 0.56f + 0.44f * abs(sin(timeSec * 7.8f + p.phase))
                rotDeg = if (p.vx >= 0f) 7f else -7f
            } else if (p.iconIndex == 2) {
                rotDeg = sin(timeSec * 2.0f + p.phase) * 8f
            }
        }
        Holiday.NEW_YEAR.ordinal -> {
            val twinkle = 0.68f + 0.32f * abs(sin(timeSec * 3.4f + p.phase))
            scaleX = twinkle
            scaleY = twinkle
        }
    }

    withTransform({
        translate(left = p.x, top = p.y)
        if (rotDeg != 0f) rotate(degrees = rotDeg, pivot = Offset.Zero)
        if (scaleX != 1f || scaleY != 1f) scale(scaleX = scaleX, scaleY = scaleY, pivot = Offset.Zero)
    }) {
        drawImage(
            image = icon,
            dstOffset = IntOffset(-half, -half),
            dstSize = IntSize(d, d),
            alpha = clampedAlpha,
        )
    }
}

/**
 * Full-screen 60fps vector particle + PathMeasure trim-path firework overlay.
 * Replaces legacy procedural sprites with monochrome #FFFFFF VectorDrawables tinted per holiday.
 */
@Composable
internal fun HolidayVectorOverlayContent(
    modifier: Modifier = Modifier,
    playerProgress: () -> Float = { 0f },
) {
    val context = LocalContext.current
    val currentPlayerProgress by rememberUpdatedState(playerProgress)
    val activeHoliday by HolidayEngine.effectiveHoliday.collectAsState()
    val intensity by HolidayEngine.intensity.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current
    val windowInfo = LocalWindowInfo.current
    val density = LocalDensity.current
    val dpPx = with(density) { 1.dp.toPx() }

    val pool = remember { Array(VECTOR_POOL_SIZE) { VectorParticle() } }
    val fireworks = remember { Array(FIREWORK_POOL_SIZE) { FireworkTrimBurst() } }
    val rayPath = remember { Path() }
    val segmentPath = remember { Path() }
    val pathMeasure = remember { PathMeasure() }
    val burstFlash = remember { Animatable(0f) }

    val frameTick = remember { mutableLongStateOf(0L) }
    val hasActiveBursts = remember { mutableStateOf(false) }
    val lastBurstHoliday = remember { mutableStateOf(Holiday.NONE) }
    val canvasSize = remember { arrayOf(Size.Zero) }

    val atlasHoliday = if (activeHoliday != Holiday.NONE) activeHoliday else lastBurstHoliday.value
    val atlas = rememberHolidayVectorAtlas(atlasHoliday)

    fun launchBurst(event: HolidayBurstEvent, width: Float, height: Float) {
        if (width <= 0f || height <= 0f || event.holiday == Holiday.NONE) return
        val origin = event.origin ?: Offset(width * 0.5f, height * 0.30f)

        if (event.holiday == Holiday.NEW_YEAR) {
            // Grand multi-burst PathMeasure trim-path firework explosion!
            val burstCount = if (event.count >= 30) 4 else 2
            for (b in 0 until burstCount) {
                val bx = if (b == 0 && event.origin != null) origin.x else width * (0.18f + Random.nextFloat() * 0.64f)
                val by = if (b == 0 && event.origin != null) origin.y else height * (0.14f + Random.nextFloat() * 0.34f)
                val rad = min(width, height) * (0.18f + Random.nextFloat() * 0.14f)
                spawnFireworkTrimBurst(
                    pool = fireworks,
                    cx = bx,
                    cy = by,
                    radius = rad,
                    dpPx = dpPx,
                    patternIndex = (b + Random.nextInt(HolidayFireworkPaths.patterns.size)) % HolidayFireworkPaths.patterns.size,
                    duration = 1.15f + Random.nextFloat() * 0.45f,
                )
            }
        }

        val iconCount = event.holiday.vectorDrawableResIds().size.coerceAtLeast(1)
        var spawned = 0
        val targetCount = if (event.holiday == Holiday.NEW_YEAR) (event.count / 2).coerceIn(10, 22) else event.count
        for (p in pool) {
            if (spawned >= targetCount) break
            if (!p.active || !p.isBurst) {
                p.active = true
                p.isBurst = true
                p.holidayOrdinal = event.holiday.ordinal
                p.iconIndex = Random.nextInt(iconCount)
                p.depth = 0
                p.color = event.holiday.palette[Random.nextInt(event.holiday.palette.size)]
                p.x = origin.x
                p.y = origin.y
                val theta = Random.nextFloat() * (2f * PI.toFloat())
                val speed = (90f + Random.nextFloat() * 210f) * dpPx
                p.vx = cos(theta) * speed
                p.vy = sin(theta) * speed - 70f * dpPx
                p.swayAmp = 0f
                p.swayFreq = 1f
                p.size = (16f + Random.nextFloat() * 14f) * dpPx
                p.angle = Random.nextFloat() * 360f
                p.spin = -160f + Random.nextFloat() * 320f
                p.phase = Random.nextFloat() * 6.28f
                p.life = 0f
                p.maxLife = 1.45f + Random.nextFloat() * 0.95f
                p.baseAlpha = 0.96f
                spawned++
            }
        }
        hasActiveBursts.value = true
    }

    LaunchedEffect(Unit) {
        HolidayEngine.bursts.collect { event ->
            if (!isReducedMotionEnabled(context)) {
                lastBurstHoliday.value = event.holiday
                val sz = canvasSize[0]
                if (sz.width > 0f && sz.height > 0f) {
                    launchBurst(event, sz.width, sz.height)
                    launch {
                        burstFlash.snapTo(1f)
                        burstFlash.animateTo(0f, tween(durationMillis = 520, easing = FastOutSlowInEasing))
                    }
                }
            }
        }
    }

    LaunchedEffect(activeHoliday, intensity, lifecycleOwner, windowInfo) {
        if (activeHoliday == Holiday.NONE) {
            for (p in pool) if (!p.isBurst) p.active = false
        }
        if (isReducedMotionEnabled(context)) return@LaunchedEffect

        snapshotFlow {
            windowInfo.isWindowFocused &&
                lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) &&
                currentPlayerProgress() < 0.18f &&
                (activeHoliday != Holiday.NONE || hasActiveBursts.value)
        }.collectLatest { shouldRun ->
            if (!shouldRun) return@collectLatest
            var lastNs = -1L
            var ambientInitializedFor = -1
            var nextFireworkMs = 0L
            // Pace calm ambient drift to ~30fps (halving full-screen GPU compositing) and burst/fireworks to ~60fps
            val ambientStepNs = 31_000_000L
            val burstStepNs = 15_500_000L
            val deviceTierScale = if (DefaultBlurQuality == BlurQuality.LOW) 0.72f else 1.0f

            while (isActive) {
                withFrameNanos { nowNs ->
                    val sz = canvasSize[0]
                    val w = sz.width
                    val h = sz.height
                    if (w <= 0f || h <= 0f) {
                        lastNs = nowNs
                        return@withFrameNanos
                    }
                    val stepNs = if (hasActiveBursts.value || activeHoliday == Holiday.NEW_YEAR) burstStepNs else ambientStepNs
                    if (lastNs >= 0L && nowNs - lastNs < stepNs) {
                        return@withFrameNanos
                    }
                    val dt = if (lastNs < 0L) 0.032f else ((nowNs - lastNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                    lastNs = nowNs

                    val iconCount = activeHoliday.vectorDrawableResIds().size
                    val initKey = activeHoliday.ordinal * 8 + intensity.ordinal
                    if (activeHoliday != Holiday.NONE && ambientInitializedFor != initKey) {
                        ambientInitializedFor = initKey
                        val baseCap = if (activeHoliday == Holiday.NEW_YEAR) 10 else activeHoliday.maxParticles
                        val cap = (baseCap * intensity.particleScale * deviceTierScale).roundToInt().coerceIn(6, 22)
                        for (i in 0 until VECTOR_POOL_SIZE) {
                            if (i < cap && !pool[i].isBurst) {
                                spawnVectorAmbient(pool[i], activeHoliday, iconCount, w, h, dpPx, initialSpread = true, compactStage = false)
                            } else if (!pool[i].isBurst) {
                                pool[i].active = false
                            }
                        }
                        if (activeHoliday == Holiday.NEW_YEAR) {
                            spawnFireworkTrimBurst(
                                pool = fireworks,
                                cx = w * 0.5f,
                                cy = h * 0.24f,
                                radius = min(w, h) * 0.24f,
                                dpPx = dpPx,
                                patternIndex = 0,
                            )
                            nextFireworkMs = nowNs / 1_000_000L + 1350L
                        }
                    }

                    // Ambient periodic PathMeasure fireworks for New Year
                    val nowMs = nowNs / 1_000_000L
                    if (activeHoliday == Holiday.NEW_YEAR && nowMs >= nextFireworkMs) {
                        nextFireworkMs = nowMs + 1500L + Random.nextLong(900L)
                        spawnFireworkTrimBurst(
                            pool = fireworks,
                            cx = w * (0.16f + Random.nextFloat() * 0.68f),
                            cy = h * (0.12f + Random.nextFloat() * 0.30f),
                            radius = min(w, h) * (0.16f + Random.nextFloat() * 0.14f),
                            dpPx = dpPx,
                        )
                    }

                    var anyBurstLeft = false
                    for (fw in fireworks) {
                        if (!fw.active) continue
                        fw.age += dt
                        if (fw.age >= fw.duration) {
                            fw.active = false
                        } else {
                            anyBurstLeft = true
                        }
                    }

                    val timeSec = nowNs / 1_000_000_000f
                    for (p in pool) {
                        if (!p.active) continue
                        p.life += dt
                        if (p.isBurst) {
                            if (p.life >= p.maxLife) {
                                p.active = false
                                continue
                            }
                            anyBurstLeft = true
                            p.vy += 240f * dpPx * dt
                            p.vx *= (1f - 0.85f * dt).coerceAtLeast(0.84f)
                            p.x += p.vx * dt
                            p.y += p.vy * dt
                            p.angle += p.spin * dt
                        } else {
                            if (p.holidayOrdinal == Holiday.HALLOWEEN.ordinal) {
                                p.x += p.vx * dt
                                p.y += (p.vy + cos(timeSec * p.swayFreq + p.phase) * p.swayAmp) * dt
                            } else {
                                p.x += (p.vx + sin(timeSec * p.swayFreq + p.phase) * p.swayAmp) * dt
                                p.y += p.vy * dt
                            }
                            p.angle += p.spin * dt

                            val expired = (p.holidayOrdinal == Holiday.TET.ordinal || p.holidayOrdinal == Holiday.VALENTINE.ordinal || p.holidayOrdinal == Holiday.NEW_YEAR.ordinal) &&
                                p.life >= p.maxLife
                            val offscreen = p.x < -p.size * 2.5f || p.x > w + p.size * 2.5f ||
                                p.y < -p.size * 2.5f || p.y > h + p.size * 2.5f
                            if (expired || offscreen) {
                                if (activeHoliday != Holiday.NONE && p.holidayOrdinal == activeHoliday.ordinal) {
                                    spawnVectorAmbient(p, activeHoliday, iconCount, w, h, dpPx, initialSpread = false, compactStage = false)
                                } else {
                                    p.active = false
                                }
                            }
                        }
                    }

                    hasActiveBursts.value = anyBurstLeft
                    frameTick.longValue = nowNs
                }
            }
        }
    }

    if (activeHoliday == Holiday.NONE && !hasActiveBursts.value) return

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                val p = currentPlayerProgress().coerceIn(0f, 1f)
                alpha = (1f - p / 0.18f).coerceIn(0f, 1f)
            },
    ) {
        canvasSize[0] = size
        if (currentPlayerProgress() >= 0.18f) return@Canvas
        val tick = frameTick.longValue
        val timeSec = tick / 1_000_000_000f

        // 1. Subtle burst shockwave ring driven by Animatable
        val flash = burstFlash.value
        val flashHoliday = if (activeHoliday != Holiday.NONE) activeHoliday else lastBurstHoliday.value
        if (flash > 0.01f && flashHoliday != Holiday.NONE) {
            val ringProgress = 1f - flash
            drawCircle(
                color = flashHoliday.accentColor.copy(alpha = flash * 0.28f),
                radius = min(size.width, size.height) * (0.08f + ringProgress * 0.36f),
                center = Offset(size.width * 0.5f, size.height * 0.30f),
                style = Stroke(width = (3f * flash + 1f) * dpPx),
            )
        }

        // 2. PathMeasure trim-path New Year fireworks
        for (fw in fireworks) {
            if (fw.active) {
                drawFireworkTrimBurst(fw, rayPath, segmentPath, pathMeasure, dpPx)
            }
        }

        // 3. Tinted #FFFFFF VectorDrawable particles
        val activeAtlas = atlas ?: return@Canvas
        for (p in pool) {
            if (!p.active) continue
            if (p.holidayOrdinal != activeHoliday.ordinal && !p.isBurst) continue
            val lifeAlpha = when {
                p.isBurst -> (1f - (p.life / p.maxLife)).coerceIn(0f, 1f)
                p.holidayOrdinal == Holiday.TET.ordinal ||
                    p.holidayOrdinal == Holiday.VALENTINE.ordinal ||
                    p.holidayOrdinal == Holiday.NEW_YEAR.ordinal -> smoothFadeInOut(p.life / p.maxLife)
                else -> 1f
            }
            val bottomFade = if (!p.isBurst && size.height > 0f && p.y > size.height * 0.86f) {
                (1f - (p.y - size.height * 0.86f) / (size.height * 0.16f)).coerceIn(0.20f, 1f)
            } else 1f
            val alpha = (p.baseAlpha * lifeAlpha * bottomFade).coerceIn(0f, 1f)
            if (alpha <= 0.01f) continue
            drawTintedVectorParticle(p, activeAtlas, alpha, timeSec)
        }
    }
}
