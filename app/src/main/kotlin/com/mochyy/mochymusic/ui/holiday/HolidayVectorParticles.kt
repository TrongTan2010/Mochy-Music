// HolidayVectorParticles.kt — 60fps Jetpack Compose VectorDrawable + PathMeasure particle engine
// powered by monochrome #FFFFFF Android VectorDrawables tinted per holiday season.

package com.mochyy.mochymusic.ui.holiday

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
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
import androidx.compose.ui.graphics.Brush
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
        R.drawable.ic_holiday_tet_sparkle,
        R.drawable.ic_holiday_tet_lixi,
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

internal fun Holiday.usesFullColorSprites(): Boolean = this == Holiday.TET

@DrawableRes
internal fun Holiday.atmosphereDrawableRes(): Int = when (this) {
    Holiday.TET -> R.drawable.bg_holiday_tet_atmosphere
    else -> 0
}

/**
 * Fast pure-Kotlin 2-pass separable box blur executed ONCE off-thread during sprite atlas baking
 * (zero realtime GPU blur cost, identical optical foreground DOF bokeh across Android API 24–37).
 */
private fun boxBlurBitmap(src: Bitmap, radius: Int): Bitmap {
    val w = src.width
    val h = src.height
    if (radius <= 0 || w <= 2 || h <= 2) return src
    var cur = IntArray(w * h)
    src.getPixels(cur, 0, w, 0, 0, w, h)
    var tmp = IntArray(w * h)
    val div = radius * 2 + 1

    repeat(2) {
        // Horizontal pass
        for (y in 0 until h) {
            val row = y * w
            var aSum = 0; var rSum = 0; var gSum = 0; var bSum = 0
            for (k in -radius..radius) {
                val p = cur[row + k.coerceIn(0, w - 1)]
                aSum += (p ushr 24) and 0xFF
                rSum += (p ushr 16) and 0xFF
                gSum += (p ushr 8) and 0xFF
                bSum += p and 0xFF
            }
            for (x in 0 until w) {
                tmp[row + x] = ((aSum / div) shl 24) or ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
                val outP = cur[row + (x - radius).coerceIn(0, w - 1)]
                val inP = cur[row + (x + radius + 1).coerceIn(0, w - 1)]
                aSum += ((inP ushr 24) and 0xFF) - ((outP ushr 24) and 0xFF)
                rSum += ((inP ushr 16) and 0xFF) - ((outP ushr 16) and 0xFF)
                gSum += ((inP ushr 8) and 0xFF) - ((outP ushr 8) and 0xFF)
                bSum += (inP and 0xFF) - (outP and 0xFF)
            }
        }
        // Vertical pass
        for (x in 0 until w) {
            var aSum = 0; var rSum = 0; var gSum = 0; var bSum = 0
            for (k in -radius..radius) {
                val p = tmp[k.coerceIn(0, h - 1) * w + x]
                aSum += (p ushr 24) and 0xFF
                rSum += (p ushr 16) and 0xFF
                gSum += (p ushr 8) and 0xFF
                bSum += p and 0xFF
            }
            for (y in 0 until h) {
                cur[y * w + x] = ((aSum / div) shl 24) or ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
                val outP = tmp[(y - radius).coerceIn(0, h - 1) * w + x]
                val inP = tmp[(y + radius + 1).coerceIn(0, h - 1) * w + x]
                aSum += ((inP ushr 24) and 0xFF) - ((outP ushr 24) and 0xFF)
                rSum += ((inP ushr 16) and 0xFF) - ((outP ushr 16) and 0xFF)
                gSum += ((inP ushr 8) and 0xFF) - ((outP ushr 8) and 0xFF)
                bSum += (inP and 0xFF) - (outP and 0xFF)
            }
        }
    }

    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    out.setPixels(cur, 0, w, 0, 0, w, h)
    return out
}

private fun rasterizeRawBitmap(
    context: Context,
    @DrawableRes resId: Int,
    tintArgb: Int,
    widthPx: Int,
    heightPx: Int = widthPx,
    glowArgb: Int = 0,
): Bitmap? {
    val drawable = ContextCompat.getDrawable(context, resId)?.mutate() ?: return null
    val bmp = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bmp)
    val halfW = widthPx * 0.5f
    val halfH = heightPx * 0.5f
    val rad = min(halfW, halfH)
    if (glowArgb != 0) {
        val glowPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            shader = AndroidRadialGradient(
                halfW, halfH, rad,
                intArrayOf(glowArgb, (glowArgb and 0x00FFFFFF) or 0x22000000, 0x00000000),
                floatArrayOf(0f, 0.48f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawCircle(halfW, halfH, rad, glowPaint)
    }
    val insetX = if (glowArgb != 0) (widthPx * 0.14f).roundToInt() else (widthPx * 0.04f).roundToInt()
    val insetY = if (glowArgb != 0) (heightPx * 0.14f).roundToInt() else (heightPx * 0.04f).roundToInt()
    if (tintArgb != 0) {
        drawable.colorFilter = PorterDuffColorFilter(tintArgb, PorterDuff.Mode.SRC_IN)
    }
    drawable.setBounds(insetX, insetY, widthPx - insetX, heightPx - insetY)
    drawable.draw(canvas)
    return bmp
}

private fun drawBakedTetCanopy(c: AndroidCanvas, w: Float, h: Float, isDark: Boolean) {
    val alphaScale = if (isDark) 1.0f else 0.65f
    val branchPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        style = AndroidPaint.Style.STROKE
        strokeCap = AndroidPaint.Cap.ROUND
    }
    val fillPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        style = AndroidPaint.Style.FILL
    }

    fun drawWarmHalo(cx: Float, cy: Float, radius: Float, argbInner: Int, argbMid: Int) {
        fillPaint.shader = AndroidRadialGradient(
            cx, cy, radius,
            intArrayOf(argbInner, argbMid, 0x00000000),
            floatArrayOf(0f, 0.50f, 1f),
            Shader.TileMode.CLAMP,
        )
        c.drawCircle(cx, cy, radius, fillPaint)
        fillPaint.shader = null
    }

    fun drawFivePetalBlossom(cx: Float, cy: Float, r: Float, petalColor: Int, centerColor: Int, alpha: Float) {
        val aInt = (alpha * alphaScale * 255f).roundToInt().coerceIn(0, 255)
        fillPaint.color = (petalColor and 0x00FFFFFF) or (aInt shl 24)
        for (i in 0 until 5) {
            val rad = Math.toRadians(-90.0 + i * 72.0 + (i % 2) * 3.0)
            val px = cx + (cos(rad) * r * 0.54).toFloat()
            val py = cy + (sin(rad) * r * 0.54).toFloat()
            c.drawCircle(px, py, r * (0.42f + (i % 2) * 0.04f), fillPaint)
        }
        val cAlpha = (alpha * alphaScale * 255f * 1.05f).roundToInt().coerceIn(0, 255)
        fillPaint.color = (centerColor and 0x00FFFFFF) or (cAlpha shl 24)
        c.drawCircle(cx, cy, r * 0.27f, fillPaint)
    }

    // Warm golden backlight behind the top-left Hoa Mai canopy (gives translucent sunlit depth like Tet Que Huong)
    drawWarmHalo(
        cx = w * 0.16f,
        cy = h * 0.11f,
        radius = w * 0.44f,
        argbInner = ((0.22f * alphaScale * 255f).roundToInt().coerceIn(0, 255) shl 24) or 0x00FF9E44,
        argbMid = ((0.09f * alphaScale * 255f).roundToInt().coerceIn(0, 255) shl 24) or 0x00F59E0B,
    )

    // Distant blurred warm crimson lantern ambience on upper-right (foreground lanterns sway live in HolidayOverlay)
    drawWarmHalo(
        cx = w * 0.85f,
        cy = h * 0.11f,
        radius = w * 0.42f,
        argbInner = ((0.20f * alphaScale * 255f).roundToInt().coerceIn(0, 255) shl 24) or 0x00DC2626,
        argbMid = ((0.08f * alphaScale * 255f).roundToInt().coerceIn(0, 255) shl 24) or 0x00FF7A00,
    )

    // 1. Gnarled dark-mahogany Hoa Mai branch from top-left + subtle warm golden rim highlight on sunlit edge
    val leftBranch = android.graphics.Path().apply {
        moveTo(-w * 0.04f, h * 0.055f)
        cubicTo(w * 0.12f, h * 0.088f, w * 0.25f, h * 0.062f, w * 0.42f, h * 0.130f)
        moveTo(w * 0.11f, h * 0.078f)
        quadTo(w * 0.18f, h * 0.122f, w * 0.24f, h * 0.160f)
        moveTo(w * 0.26f, h * 0.086f)
        quadTo(w * 0.32f, h * 0.058f, w * 0.39f, h * 0.052f)
    }
    branchPaint.strokeWidth = 4.6f
    branchPaint.color = ((0.36f * alphaScale * 255f).roundToInt().coerceIn(0, 255) shl 24) or 0x003E2723
    c.drawPath(leftBranch, branchPaint)
    branchPaint.strokeWidth = 1.4f
    branchPaint.color = ((0.22f * alphaScale * 255f).roundToInt().coerceIn(0, 255) shl 24) or 0x00FDE68A
    c.drawPath(leftBranch, branchPaint)

    // Backlit golden Hoa Mai clusters along top-left branch
    val maiBlossoms = listOf(
        Triple(w * 0.07f, h * 0.080f, 12.0f),
        Triple(w * 0.16f, h * 0.068f, 10.0f),
        Triple(w * 0.22f, h * 0.112f, 12.5f),
        Triple(w * 0.13f, h * 0.134f, 8.8f),
        Triple(w * 0.24f, h * 0.158f, 10.5f),
        Triple(w * 0.33f, h * 0.084f, 10.8f),
        Triple(w * 0.40f, h * 0.128f, 9.2f),
        Triple(w * 0.38f, h * 0.055f, 8.0f),
    )
    for ((bx, by, br) in maiBlossoms) {
        drawWarmHalo(bx, by, br * 2.3f, ((0.18f * alphaScale * 255f).roundToInt() shl 24) or 0x00FEF08A, 0x00000000)
        drawFivePetalBlossom(bx, by, br, 0xFFFBBF24.toInt(), 0xFF92400E.toInt(), 0.29f)
    }

    // 2. Delicate arching peach blossom twig on upper-right (framing behind the 2 live swaying red lanterns)
    val rightBranch = android.graphics.Path().apply {
        moveTo(w * 1.04f, h * 0.052f)
        cubicTo(w * 0.88f, h * 0.092f, w * 0.76f, h * 0.068f, w * 0.62f, h * 0.128f)
        moveTo(w * 0.86f, h * 0.078f)
        quadTo(w * 0.80f, h * 0.115f, w * 0.74f, h * 0.144f)
    }
    branchPaint.strokeWidth = 3.8f
    branchPaint.color = ((0.30f * alphaScale * 255f).roundToInt().coerceIn(0, 255) shl 24) or 0x003E2723
    c.drawPath(rightBranch, branchPaint)

    val daoBlossoms = listOf(
        Triple(w * 0.94f, h * 0.070f, 10.2f),
        Triple(w * 0.81f, h * 0.080f, 9.2f),
        Triple(w * 0.74f, h * 0.142f, 8.5f),
        Triple(w * 0.64f, h * 0.126f, 9.8f),
        Triple(w * 0.70f, h * 0.094f, 7.8f),
    )
    for ((bx, by, br) in daoBlossoms) {
        drawWarmHalo(bx, by, br * 2.0f, ((0.13f * alphaScale * 255f).roundToInt() shl 24) or 0x00F472B6, 0x00000000)
        drawFivePetalBlossom(bx, by, br, 0xFFFBCFE8.toInt(), 0xFFDB2777.toInt(), 0.24f)
    }

    // 3. Smooth vertical vignette in dark mode so center titles stay crisp and lower feed transitions cleanly to pure black
    if (isDark) {
        val vignette = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            shader = android.graphics.LinearGradient(
                0f, h * 0.36f, 0f, h * 0.86f,
                intArrayOf(0x00000000, 0x66000000, 0xCC000000.toInt()),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        c.drawRect(0f, h * 0.36f, w, h, vignette)
    }
}

private fun bakeHolidayBackdropBitmap(holiday: Holiday, isDark: Boolean): ImageBitmap? {
    if (holiday == Holiday.NONE) return null
    val w = if (holiday == Holiday.TET) 360 else 180
    val h = if (holiday == Holiday.TET) 720 else 360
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
    drawRadialGlow(w * 0.10f, h * 0.20f, minDim * 0.80f, palette.secondaryGlow, palette.secondaryAlpha)
    drawRadialGlow(w * 0.50f, h * 0.96f, minDim * 0.68f, palette.accentGlow, palette.accentAlpha)

    val scale = w / 180f
    val rng = Random(holiday.ordinal * 7919 + 37)
    val spotPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG)
    val spotCount = if (holiday == Holiday.TET) 18 else 10
    for (idx in 0 until spotCount) {
        val topCorner = idx < (spotCount * 7 / 10)
        val bx = if (topCorner) {
            if (idx % 2 == 0) w * (0.58f + rng.nextFloat() * 0.38f) else w * (0.04f + rng.nextFloat() * 0.36f)
        } else {
            w * (0.08f + rng.nextFloat() * 0.84f)
        }
        val by = if (topCorner) {
            h * (0.03f + rng.nextFloat() * 0.24f)
        } else {
            h * (0.78f + rng.nextFloat() * 0.18f)
        }
        val rad = (1.6f + rng.nextFloat() * 6.8f) * scale
        val col = when (idx % 3) {
            0 -> palette.primaryGlow
            1 -> palette.secondaryGlow
            else -> palette.motifStroke
        }
        spotPaint.color = col.copy(alpha = 0.055f + rng.nextFloat() * 0.075f).toArgb()
        c.drawCircle(bx, by, rad, spotPaint)
    }

    if (holiday == Holiday.TET) {
        drawBakedTetCanopy(c, w.toFloat(), h.toFloat(), isDark)
    }
    return bmp.asImageBitmap()
}

internal class HolidayVectorSpriteAtlas(
    val icons: List<ImageBitmap>,
    val blurredIcons: List<ImageBitmap> = emptyList(),
    val lanternBody: ImageBitmap? = null,
    val lanternTassel: ImageBitmap? = null,
)

/**
 * Shared process-wide cache for pre-tinted holiday vector sprites and low-res backdrop bitmaps.
 * Rasterizes off the main thread on Dispatchers.Default and releases cleanly on AppMemory trim.
 */
object HolidayVectorAtlasCache {
    private val cache = ConcurrentHashMap<Holiday, HolidayVectorSpriteAtlas>()
    private val backdropCache = ConcurrentHashMap<Int, ImageBitmap>()
    private val atmosphereCache = ConcurrentHashMap<Holiday, ImageBitmap>()

    internal fun peek(holiday: Holiday): HolidayVectorSpriteAtlas? = cache[holiday]

    internal fun peekBackdrop(holiday: Holiday, isDark: Boolean): ImageBitmap? =
        backdropCache[holiday.ordinal * 2 + if (isDark) 1 else 0]

    internal fun peekAtmosphere(holiday: Holiday): ImageBitmap? = atmosphereCache[holiday]

    internal fun getOrBuild(context: Context, holiday: Holiday): HolidayVectorSpriteAtlas? {
        cache[holiday]?.let { return it }
        val ids = holiday.vectorDrawableResIds()
        if (ids.isEmpty()) return null
        val palette = holiday.palette.ifEmpty { listOf(Color.White) }
        val rasterSize = when (holiday) {
            Holiday.TET -> 84
            Holiday.MID_AUTUMN -> 72
            else -> 64
        }
        val fullColor = holiday.usesFullColorSprites()
        val appContext = context.applicationContext ?: context
        val sharpBitmaps = mutableListOf<ImageBitmap>()
        val blurredBitmaps = mutableListOf<ImageBitmap>()
        if (holiday == Holiday.TET) {
            // 100% Path-drawn Tet flora (Hoa Mai, Hoa Dao, La Loc Non, single petals, soft golden bokeh)
            for (raw in buildTetPathFloraBitmaps()) {
                sharpBitmaps += raw.asImageBitmap()
                blurredBitmaps += boxBlurBitmap(raw, radius = 3).asImageBitmap()
            }
        } else {
            for (i in ids.indices) {
                val tintArgb = if (fullColor) 0 else palette[i % palette.size].toArgb()
                val glowArgb = when (holiday) {
                    Holiday.CHRISTMAS -> 0x44B3E5FC
                    Holiday.MID_AUTUMN -> 0x66FFAB00
                    else -> 0
                }
                val raw = rasterizeRawBitmap(appContext, ids[i], tintArgb, rasterSize, rasterSize, glowArgb) ?: continue
                sharpBitmaps += raw.asImageBitmap()
            }
        }
        if (sharpBitmaps.isEmpty()) return null
        val lanternBody = if (holiday == Holiday.TET) {
            rasterizeRawBitmap(appContext, R.drawable.ic_holiday_tet_lantern_body, tintArgb = 0, widthPx = 96, heightPx = 108)?.asImageBitmap()
        } else null
        val lanternTassel = if (holiday == Holiday.TET) {
            rasterizeRawBitmap(appContext, R.drawable.ic_holiday_tet_lantern_tassel, tintArgb = 0, widthPx = 48, heightPx = 54)?.asImageBitmap()
        } else null
        val atlas = HolidayVectorSpriteAtlas(
            icons = sharpBitmaps,
            blurredIcons = blurredBitmaps,
            lanternBody = lanternBody,
            lanternTassel = lanternTassel,
        )
        return cache.putIfAbsent(holiday, atlas) ?: atlas
    }

    internal fun getOrBuildBackdrop(holiday: Holiday, isDark: Boolean): ImageBitmap? {
        if (holiday == Holiday.NONE) return null
        val key = holiday.ordinal * 2 + if (isDark) 1 else 0
        backdropCache[key]?.let { return it }
        val bmp = bakeHolidayBackdropBitmap(holiday, isDark) ?: return null
        return backdropCache.putIfAbsent(key, bmp) ?: bmp
    }

    internal fun getOrBuildAtmosphere(context: Context, holiday: Holiday): ImageBitmap? {
        val resId = holiday.atmosphereDrawableRes()
        if (resId == 0) return null
        atmosphereCache[holiday]?.let { return it }
        val appContext = context.applicationContext ?: context
        val opts = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.RGB_565
            inScaled = false
        }
        val bmp = runCatching {
            BitmapFactory.decodeResource(appContext.resources, resId, opts)?.asImageBitmap()
        }.getOrNull() ?: return null
        return atmosphereCache.putIfAbsent(holiday, bmp) ?: bmp
    }

    fun clear() {
        cache.clear()
        backdropCache.clear()
        atmosphereCache.clear()
    }
}

@Composable
internal fun rememberHolidayAtmosphereBitmap(holiday: Holiday): ImageBitmap? {
    if (holiday.atmosphereDrawableRes() == 0) return null
    val context = LocalContext.current
    val bmp by produceState<ImageBitmap?>(
        initialValue = HolidayVectorAtlasCache.peekAtmosphere(holiday),
        key1 = holiday,
    ) {
        if (value == null) {
            value = withContext(Dispatchers.Default) {
                HolidayVectorAtlasCache.getOrBuildAtmosphere(context, holiday)
            }
        }
    }
    return bmp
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

private const val VECTOR_POOL_SIZE = 104
private const val FIREWORK_POOL_SIZE = 10
private const val TAP_SPARK_POOL_SIZE = 240
private const val TAP_FLASH_POOL_SIZE = 8

private val TetTapSparkColors = listOf(
    Color(0xFFFEF08A),
    Color(0xFFFBBF24),
    Color(0xFFFB7185),
    Color(0xFFF472B6),
    Color(0xFFF97316),
    Color(0xFF7DD3FC),
)

private class TapSpark {
    var active = false
    var x = 0f
    var y = 0f
    var px = 0f
    var py = 0f
    var vx = 0f
    var vy = 0f
    var life = 0f
    var maxLife = 0.9f
    var color = Color.White
}

private class TapFlash {
    var active = false
    var x = 0f
    var y = 0f
    var radius = 8f
    var maxRadius = 38f
    var life = 0f
    var maxLife = 0.26f
    var color = Color(0xFFFEF08A)
}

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
            // Dense 3-layer Tet floral shower: 100% Path-drawn Hoa Mai (0), Hoa Dao (1), La Loc Non (2),
            // single sculpted Mai/Dao petals (3, 4), and warm feathered gold bokeh dust (5).
            val layerRoll = Random.nextFloat()
            when {
                // Layer 2 (Far — 22%): distant smaller flora + soft warm feathered gold bokeh
                layerRoll < 0.22f -> {
                    p.depth = 2
                    val farKind = Random.nextFloat()
                    p.iconIndex = when {
                        farKind < 0.36f -> 5 // soft gold bokeh
                        farKind < 0.56f -> 3 // distant golden mai petal
                        farKind < 0.76f -> 4 // distant pink dao petal
                        else -> 2 // distant fresh green spring leaf
                    }.coerceAtMost((iconCount - 1).coerceAtLeast(0))
                    val isBokeh = p.iconIndex == 5
                    p.size = (if (isBokeh) 5.5f + Random.nextFloat() * 4.5f else 10f + Random.nextFloat() * 4.5f) *
                        (if (compactStage) 0.82f else 1f) * dpPx
                    p.x = Random.nextFloat() * width
                    p.y = if (initialSpread) Random.nextFloat() * height else if (isBokeh) height * (0.14f + Random.nextFloat() * 0.80f) else -p.size * 1.4f
                    p.vx = (-4f + Random.nextFloat() * 8f) * dpPx
                    p.vy = if (isBokeh) -(5f + Random.nextFloat() * 8f) * dpPx else (16f + Random.nextFloat() * 14f) * dpPx
                    p.swayAmp = (8f + Random.nextFloat() * 8f) * dpPx
                    p.swayFreq = 0.80f + Random.nextFloat() * 0.65f
                    p.spin = (-24f + Random.nextFloat() * 48f)
                    p.maxLife = if (isBokeh) 4.6f + Random.nextFloat() * 4.0f else 26f
                    p.life = if (initialSpread && isBokeh) Random.nextFloat() * p.maxLife else 0f
                    p.baseAlpha = if (isBokeh) 0.34f + Random.nextFloat() * 0.26f else 0.44f + Random.nextFloat() * 0.18f
                }
                // Layer 1 (Midground — 58%): dense rotating & 3D-tilting Hoa Mai, Hoa Dao, La Loc Non & petals
                layerRoll < 0.80f -> {
                    p.depth = 1
                    val kindRoll = Random.nextFloat()
                    p.iconIndex = when {
                        kindRoll < 0.24f -> 0 // Hoa Mai vang 5 canh (Path)
                        kindRoll < 0.48f -> 1 // Hoa Dao hong 5 canh (Path)
                        kindRoll < 0.70f -> 2 // La Loc Non xanh nhat (Path)
                        kindRoll < 0.86f -> 3 // Canh Mai don (Path)
                        else -> 4 // Canh Dao don (Path)
                    }.coerceAtMost((iconCount - 1).coerceAtLeast(0))
                    val isFullOrLeaf = p.iconIndex <= 2
                    p.size = (if (isFullOrLeaf) 15f + Random.nextFloat() * 6.5f else 12f + Random.nextFloat() * 5.5f) * dpPx
                    p.x = if (initialSpread) Random.nextFloat() * width else width * (-0.06f + Random.nextFloat() * 1.12f)
                    p.y = if (initialSpread) Random.nextFloat() * height else -p.size * 1.4f
                    p.vx = (-8f + Random.nextFloat() * 16f) * dpPx
                    p.vy = (28f + Random.nextFloat() * 22f) * dpPx
                    p.swayAmp = (16f + Random.nextFloat() * 16f) * dpPx
                    p.swayFreq = 1.15f + Random.nextFloat() * 0.85f
                    p.spin = (-56f + Random.nextFloat() * 112f)
                    p.maxLife = 26f
                    p.baseAlpha = 0.84f + Random.nextFloat() * 0.15f
                }
                // Layer 0 (Near Foreground DOF — 20%): larger foreground blossoms, petals & spring leaves
                else -> {
                    p.depth = 0
                    val kindRoll = Random.nextFloat()
                    p.iconIndex = when {
                        kindRoll < 0.28f -> 3 // Mai petal
                        kindRoll < 0.56f -> 4 // Dao petal
                        kindRoll < 0.78f -> 2 // La Loc Non
                        kindRoll < 0.90f -> 0 // Hoa Mai
                        else -> 1 // Hoa Dao
                    }.coerceAtMost((iconCount - 1).coerceAtLeast(0))
                    p.size = (21f + Random.nextFloat() * 7.5f) * dpPx
                    p.x = if (initialSpread) Random.nextFloat() * width else width * (-0.05f + Random.nextFloat() * 1.10f)
                    p.y = if (initialSpread) Random.nextFloat() * height else -p.size * 1.6f
                    p.vx = (-12f + Random.nextFloat() * 24f) * dpPx
                    p.vy = (44f + Random.nextFloat() * 24f) * dpPx
                    p.swayAmp = (20f + Random.nextFloat() * 16f) * dpPx
                    p.swayFreq = 1.30f + Random.nextFloat() * 0.80f
                    p.spin = (-64f + Random.nextFloat() * 128f)
                    p.maxLife = 26f
                    p.baseAlpha = 0.72f + Random.nextFloat() * 0.22f
                }
            }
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
    palette: List<Color> = Holiday.NEW_YEAR.palette,
) {
    val slot = pool.firstOrNull { !it.active } ?: pool.maxByOrNull { it.age } ?: return
    val colors = palette.ifEmpty { Holiday.NEW_YEAR.palette }
    slot.active = true
    slot.cx = cx
    slot.cy = cy
    slot.radius = radius
    slot.patternIndex = patternIndex % HolidayFireworkPaths.patterns.size
    slot.primaryColor = colors[Random.nextInt(colors.size)]
    slot.secondaryColor = colors[Random.nextInt(colors.size)]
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

private fun DrawScope.drawSwingingTetLanterns(
    atlas: HolidayVectorSpriteAtlas,
    timeSec: Float,
    dpPx: Float,
    intensityAlpha: Float,
) {
    val body = atlas.lanternBody ?: return
    val tassel = atlas.lanternTassel ?: return
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f || intensityAlpha <= 0.02f) return

    val twoPi = (2.0 * PI).toFloat()

    // Live breathing amber candlelight shimmer harmonizing with the upper-right lanterns in the Tet atmosphere backdrop
    val primaryPulse = 0.14f + 0.09f * (0.5f + 0.5f * sin(timeSec * 1.55f))
    val secondaryPulse = 0.11f + 0.07f * (0.5f + 0.5f * sin(timeSec * 1.25f + 1.4f))
    val halo1Center = Offset(w * 0.85f, h * 0.21f)
    val halo1R = w * 0.24f
    drawCircle(
        brush = Brush.radialGradient(
            0.0f to Color(0xFFFF8A1F).copy(alpha = (primaryPulse * intensityAlpha).coerceIn(0f, 0.24f)),
            0.55f to Color(0xFFDC2626).copy(alpha = (primaryPulse * 0.36f * intensityAlpha).coerceIn(0f, 0.12f)),
            1.0f to Color.Transparent,
            center = halo1Center,
            radius = halo1R,
        ),
        radius = halo1R,
        center = halo1Center,
    )
    val halo2Center = Offset(w * 0.62f, h * 0.23f)
    val halo2R = w * 0.18f
    drawCircle(
        brush = Brush.radialGradient(
            0.0f to Color(0xFFFF9E44).copy(alpha = (secondaryPulse * intensityAlpha).coerceIn(0f, 0.18f)),
            0.60f to Color(0xFFDC2626).copy(alpha = (secondaryPulse * 0.30f * intensityAlpha).coerceIn(0f, 0.09f)),
            1.0f to Color.Transparent,
            center = halo2Center,
            radius = halo2R,
        ),
        radius = halo2R,
        center = halo2Center,
    )

    fun drawPendulumLantern(
        anchorX: Float,
        anchorY: Float,
        bodyW: Float,
        bodyH: Float,
        periodSec: Float,
        maxSwingDeg: Float,
        phaseOffset: Float,
        alpha: Float,
    ) {
        val omega = twoPi / periodSec
        val bodyAngle = sin(timeSec * omega + phaseOffset) * maxSwingDeg
        // Silk tassel follows the lantern with a realistic +0.35s pendulum phase lag
        val tasselLagAngle = sin((timeSec - 0.35f) * omega + phaseOffset) * (maxSwingDeg * 1.55f) - bodyAngle
        val glowPulse = 0.14f + 0.09f * (0.5f + 0.5f * sin(timeSec * 1.7f + phaseOffset))

        // Breathing warm amber candlelight halo radiating behind the swaying lantern
        val haloCx = anchorX + sin(bodyAngle * PI.toFloat() / 180f) * bodyH * 0.58f
        val haloCy = anchorY + bodyH * 0.58f
        val haloR = bodyW * 2.1f
        drawCircle(
            brush = Brush.radialGradient(
                0.0f to Color(0xFFFF7A00).copy(alpha = (glowPulse * alpha).coerceIn(0f, 0.28f)),
                0.55f to Color(0xFFDC2626).copy(alpha = (glowPulse * 0.36f * alpha).coerceIn(0f, 0.14f)),
                1.0f to Color.Transparent,
                center = Offset(haloCx, haloCy),
                radius = haloR,
            ),
            radius = haloR,
            center = Offset(haloCx, haloCy),
        )

        val bw = bodyW.roundToInt().coerceAtLeast(12)
        val bh = bodyH.roundToInt().coerceAtLeast(14)
        val tw = (bodyW * 0.46f).roundToInt().coerceAtLeast(8)
        val th = (bodyH * 0.42f).roundToInt().coerceAtLeast(10)

        withTransform({
            translate(left = anchorX, top = anchorY)
            rotate(degrees = bodyAngle, pivot = Offset.Zero)
        }) {
            drawImage(
                image = body,
                dstOffset = IntOffset(-bw / 2, 0),
                dstSize = IntSize(bw, bh),
                alpha = alpha,
            )
            withTransform({
                translate(left = 0f, top = bh * 0.94f)
                rotate(degrees = tasselLagAngle, pivot = Offset.Zero)
            }) {
                drawImage(
                    image = tassel,
                    dstOffset = IntOffset(-tw / 2, 0),
                    dstSize = IntSize(tw, th),
                    alpha = alpha * 0.94f,
                )
            }
        }
    }

    // Tuck one delicate swaying silk lantern along the far right margin below the top bar so it never blocks the profile avatar
    val baseAlpha = (0.72f * intensityAlpha).coerceIn(0.32f, 0.82f)
    drawPendulumLantern(
        anchorX = w * 0.945f,
        anchorY = 96f * dpPx,
        bodyW = 24f * dpPx,
        bodyH = 28f * dpPx,
        periodSec = 5.0f,
        maxSwingDeg = 2.6f,
        phaseOffset = 0.4f,
        alpha = baseAlpha,
    )
}

private fun DrawScope.drawTintedVectorParticle(
    p: VectorParticle,
    atlas: HolidayVectorSpriteAtlas,
    alpha: Float,
    timeSec: Float,
) {
    if (atlas.icons.isEmpty() || alpha <= 0.01f) return
    val useBlurredDof = p.holidayOrdinal == Holiday.TET.ordinal &&
        !p.isBurst &&
        p.depth == 0 &&
        atlas.blurredIcons.isNotEmpty()
    val sourceIcons = if (useBlurredDof) atlas.blurredIcons else atlas.icons
    val icon = sourceIcons[p.iconIndex % sourceIcons.size]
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
            when (p.iconIndex) {
                // Single petals & tender spring bud leaf tumble & tilt gracefully in 3D as they catch the breeze
                2, 3, 4 -> {
                    scaleX = 0.72f + 0.28f * abs(sin(timeSec * 1.75f + p.phase))
                    scaleY = 0.34f + 0.66f * abs(cos(timeSec * 2.25f + p.phase))
                    rotDeg = p.angle + sin(timeSec * 1.70f + p.phase) * 24f
                }
                // Soft warm golden bokeh ember gently twinkles
                5 -> {
                    val twinkle = 0.56f + 0.44f * abs(sin(timeSec * 2.1f + p.phase))
                    scaleX = twinkle
                    scaleY = twinkle
                }
                // Full 5-petal Hoa Mai & Hoa Dao blossoms tilt & sway in 3D
                else -> {
                    scaleX = 0.84f + 0.16f * abs(cos(timeSec * 1.35f + p.phase))
                    scaleY = 0.48f + 0.52f * abs(cos(timeSec * 1.85f + p.phase))
                }
            }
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
    // When Mochy's native OverlaySurface + StackBodies engine runs interactive Noel snow (API 26+), avoid double snowfall
    if (activeHoliday == Holiday.CHRISTMAS &&
        android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O &&
        com.mochyy.mochymusic.ui.overlay.Overlay.stage != null
    ) {
        return
    }
    val backdropEnabled by HolidayEngine.backdropEnabled.collectAsState()
    val intensity by HolidayEngine.intensity.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current
    val windowInfo = LocalWindowInfo.current
    val density = LocalDensity.current
    val dpPx = with(density) { 1.dp.toPx() }

    val pool = remember { Array(VECTOR_POOL_SIZE) { VectorParticle() } }
    val fireworks = remember { Array(FIREWORK_POOL_SIZE) { FireworkTrimBurst() } }
    val tapSparks = remember { Array(TAP_SPARK_POOL_SIZE) { TapSpark() } }
    val tapFlashes = remember { Array(TAP_FLASH_POOL_SIZE) { TapFlash() } }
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

        if (event.holiday == Holiday.NEW_YEAR || event.holiday == Holiday.TET) {
            val isTet = event.holiday == Holiday.TET
            val burstCount = if (isTet) 2 else if (event.count >= 30) 4 else 2
            val fwPalette = if (isTet) {
                listOf(Color(0xFFFFD54F), Color(0xFFEF4444), Color(0xFFFDE047), Color(0xFFFF80AB))
            } else {
                Holiday.NEW_YEAR.palette
            }
            for (b in 0 until burstCount) {
                val bx = if (b == 0 && event.origin != null) origin.x else width * (0.20f + Random.nextFloat() * 0.60f)
                val by = if (b == 0 && event.origin != null) origin.y else height * (0.14f + Random.nextFloat() * 0.30f)
                val rad = min(width, height) * (0.17f + Random.nextFloat() * 0.13f)
                spawnFireworkTrimBurst(
                    pool = fireworks,
                    cx = bx,
                    cy = by,
                    radius = rad,
                    dpPx = dpPx,
                    patternIndex = (b + Random.nextInt(HolidayFireworkPaths.patterns.size)) % HolidayFireworkPaths.patterns.size,
                    duration = 1.15f + Random.nextFloat() * 0.45f,
                    palette = fwPalette,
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

    fun spawnTapSparkBurst(origin: Offset, holiday: Holiday) {
        var activeCount = 0
        for (s in tapSparks) if (s.active) activeCount++
        if (activeCount >= 180) return
        val palette = if (holiday == Holiday.TET) TetTapSparkColors else holiday.palette.ifEmpty { TetTapSparkColors }
        val primary = palette[Random.nextInt(palette.size)]
        val secondary = palette[Random.nextInt(palette.size)]

        // Soft radial center ignition flash
        val flash = tapFlashes.firstOrNull { !it.active } ?: tapFlashes[0]
        flash.active = true
        flash.x = origin.x
        flash.y = origin.y
        flash.radius = 6f * dpPx
        flash.maxRadius = 36f * dpPx
        flash.life = 0.26f
        flash.maxLife = 0.26f
        flash.color = primary

        // 26 delicate comet-streak rays radiating outward with slight organic scatter
        val sparkCount = 26
        var spawned = 0
        for (s in tapSparks) {
            if (spawned >= sparkCount) break
            if (!s.active) {
                val angle = (spawned / sparkCount.toFloat()) * 6.2831855f + (Random.nextFloat() - 0.5f) * 0.14f
                val speed = (75f + Random.nextFloat() * 145f) * dpPx
                s.active = true
                s.x = origin.x
                s.y = origin.y
                s.px = origin.x
                s.py = origin.y
                s.vx = cos(angle) * speed
                s.vy = sin(angle) * speed - 20f * dpPx
                s.maxLife = 0.68f + Random.nextFloat() * 0.34f
                s.life = s.maxLife
                s.color = if (spawned % 3 == 0) secondary else primary
                spawned++
            }
        }
        if (spawned > 0) {
            hasActiveBursts.value = true
        }
    }

    LaunchedEffect(Unit) {
        HolidayEngine.tapSparks.collect { pos ->
            if (!isReducedMotionEnabled(context) && currentPlayerProgress() < 0.18f) {
                val holiday = HolidayEngine.effectiveHoliday.value
                if (holiday.supportsTapSparks()) {
                    spawnTapSparkBurst(pos, holiday)
                }
            }
        }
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
                        val maxCap = if (activeHoliday == Holiday.TET) 64 else 22
                        val cap = (baseCap * intensity.particleScale * deviceTierScale).roundToInt().coerceIn(6, maxCap)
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
                    // Gentle shifting dual-harmonic spring wind so petals & leaves drift with authentic aerodynamic inertia
                    val tetWindPx = (sin(timeSec * 0.34f) * 26f + sin(timeSec * 0.89f + 1.5f) * 12f) * dpPx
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
                            } else if (p.holidayOrdinal == Holiday.TET.ordinal && p.iconIndex != 5) {
                                val depthMul = when (p.depth) {
                                    0 -> 1.05f
                                    1 -> 0.74f
                                    else -> 0.40f
                                }
                                val wantVx = tetWindPx * depthMul + sin(timeSec * p.swayFreq + p.phase) * p.swayAmp
                                p.vx += (wantVx - p.vx) * (dt * 2.6f).coerceAtMost(1f)
                                p.x += p.vx * dt
                                p.y += p.vy * dt
                            } else {
                                p.x += (p.vx + sin(timeSec * p.swayFreq + p.phase) * p.swayAmp) * dt
                                p.y += p.vy * dt
                            }
                            p.angle += p.spin * dt

                            val isTetDust = p.holidayOrdinal == Holiday.TET.ordinal && p.iconIndex == 5
                            val expired = (isTetDust || p.holidayOrdinal == Holiday.VALENTINE.ordinal || p.holidayOrdinal == Holiday.NEW_YEAR.ordinal) &&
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

                    val sparkDrag = (1f - 2.1f * dt).coerceAtLeast(0.75f)
                    for (f in tapFlashes) {
                        if (!f.active) continue
                        f.life -= dt
                        if (f.life <= 0f) {
                            f.active = false
                        } else {
                            f.radius += (f.maxRadius - f.radius) * (dt * 14f).coerceAtMost(1f)
                            anyBurstLeft = true
                        }
                    }
                    for (s in tapSparks) {
                        if (!s.active) continue
                        s.px = s.x
                        s.py = s.y
                        s.vx *= sparkDrag
                        s.vy = s.vy * sparkDrag + 150f * dpPx * dt
                        s.x += s.vx * dt
                        s.y += s.vy * dt
                        s.life -= dt
                        if (s.life <= 0f) {
                            s.active = false
                        } else {
                            anyBurstLeft = true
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

        // 3. Living pendulum red lanterns + breathing candlelight glow in top-right (Tet only; outside glassRoot so 0 blur thrash)
        val activeAtlas = atlas
        if (activeAtlas != null) {
            if (activeHoliday == Holiday.TET && backdropEnabled) {
                drawSwingingTetLanterns(
                    atlas = activeAtlas,
                    timeSec = timeSec,
                    dpPx = dpPx,
                    intensityAlpha = intensity.canopyAlpha,
                )
            }

            // 4. Multi-color / tinted VectorDrawable particles (with pre-baked DOF foreground bokeh for Tet)
            for (p in pool) {
                if (!p.active) continue
                if (p.holidayOrdinal != activeHoliday.ordinal && !p.isBurst) continue
                val lifeAlpha = when {
                    p.isBurst -> (1f - (p.life / p.maxLife)).coerceIn(0f, 1f)
                    (p.holidayOrdinal == Holiday.TET.ordinal && p.iconIndex == 5) ||
                        p.holidayOrdinal == Holiday.VALENTINE.ordinal ||
                        p.holidayOrdinal == Holiday.NEW_YEAR.ordinal -> smoothFadeInOut(p.life / p.maxLife)
                    p.holidayOrdinal == Holiday.TET.ordinal && size.height > 0f && p.y < size.height * 0.08f ->
                        ((p.y + p.size) / (size.height * 0.08f + p.size)).coerceIn(0f, 1f)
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

        // 5. Delicate mini comet-streak fireworks on empty-space taps (soft radial flash + tapered glowing tails)
        for (f in tapFlashes) {
            if (!f.active) continue
            val a = (f.life / f.maxLife).coerceIn(0f, 1f)
            if (a <= 0.01f) continue
            val center = Offset(f.x, f.y)
            drawCircle(
                brush = Brush.radialGradient(
                    0.0f to f.color.copy(alpha = a * 0.68f),
                    1.0f to Color.Transparent,
                    center = center,
                    radius = f.radius,
                ),
                radius = f.radius,
                center = center,
            )
        }
        val tipGlowR = 5.5f * dpPx
        for (s in tapSparks) {
            if (!s.active) continue
            val a = (s.life / s.maxLife).coerceIn(0f, 1f)
            if (a <= 0.01f) continue
            val tailStart = Offset(s.px - s.vx * 0.028f, s.py - s.vy * 0.028f)
            val head = Offset(s.x, s.y)
            drawLine(
                color = s.color.copy(alpha = a * 0.92f),
                start = tailStart,
                end = head,
                strokeWidth = (2.1f * a + 0.6f) * dpPx,
                cap = StrokeCap.Round,
            )
            drawCircle(
                brush = Brush.radialGradient(
                    0.0f to Color.White.copy(alpha = a * 0.95f),
                    1.0f to Color.Transparent,
                    center = head,
                    radius = tipGlowR,
                ),
                radius = tipGlowR,
                center = head,
            )
        }
    }
}
