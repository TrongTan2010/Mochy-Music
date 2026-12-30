// SeasonalNoelOverlay.kt — Self-drawn procedural winter snowfall & snowman art for Mochy's native OverlaySurface engine.

package com.mochyy.mochymusic.ui.overlay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.ui.graphics.Color
import com.mochyy.mochymusic.modules.skin.OverlayMotion
import com.mochyy.mochymusic.modules.skin.OverlayPile
import com.mochyy.mochymusic.modules.skin.OverlayShape
import com.mochyy.mochymusic.modules.skin.OverlayWay
import com.mochyy.mochymusic.modules.skin.SkinOverlay
import com.mochyy.mochymusic.modules.skin.SkinStack
import com.mochyy.mochymusic.modules.skin.StackPart
import com.mochyy.mochymusic.modules.skin.StackSpot
import com.mochyy.mochymusic.ui.holiday.HolidayIntensity
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal data object SeasonalNoelOverlayKey

private val NoelTwigArmsPart = StackPart(
    art = "seasonal_noel_arms",
    on = StackSpot.Second,
    width = 3.15f,
    x = 0f,
    y = 0.04f,
    from = 2,
    behind = true,
)

private val NoelScarfPart = StackPart(
    art = "seasonal_noel_scarf",
    on = StackSpot.Second,
    width = 2.10f,
    x = 0.04f,
    y = -0.82f,
    from = 2,
    behind = false,
)

private val NoelFacePart = StackPart(
    art = "seasonal_noel_face",
    on = StackSpot.Top,
    width = 1.62f,
    x = 0.06f,
    y = 0.06f,
    from = 2,
    behind = false,
)

private val NoelHatPart = StackPart(
    art = "seasonal_noel_hat",
    on = StackSpot.Top,
    width = 1.82f,
    x = 0f,
    y = -0.96f,
    from = 2,
    behind = false,
)

internal fun buildSeasonalNoelOverlay(intensity: HolidayIntensity): SkinOverlay {
    val amount = when (intensity) {
        HolidayIntensity.SUBTLE -> 0.48f
        HolidayIntensity.BALANCED -> 0.78f
        HolidayIntensity.FESTIVE -> 1.0f
    }
    return SkinOverlay(
        art = emptyList(),
        shape = OverlayShape.Dot,
        colors = listOf(Color(0xFFFFFFFF), Color(0xFFE7F4FF), Color(0xFFD2E9FF)),
        motion = OverlayMotion(
            size = 9.5f,
            speed = 40f,
            way = OverlayWay.Down,
            sway = 18f,
            wind = 6f,
            spin = 24f,
            flutter = 0f,
            twinkle = 0.14f,
            aims = false,
            faintest = 0.30f,
            smallest = 0.34f,
        ),
        amount = amount,
        amountKey = null,
        count = 64,
        splash = false,
        // Cool snow highlight + soft sky-blue underside; PilePath also paints a subtle shadow so it reads cleanly on both Dark and Light themes
        pile = OverlayPile(
            top = Color(0xFFF8FCFF),
            under = Color(0xFFC2DCFA),
        ),
        stack = SkinStack(
            ball = null,
            tallest = 5,
            parts = listOf(NoelTwigArmsPart, NoelScarfPart, NoelFacePart, NoelHatPart),
            condition = null,
        ),
        overPlayer = null,
    )
}

/**
 * Generates lightweight procedural snowfall & snowman bitmaps off the main thread.
 * 100% self-drawn with Android Canvas primitives — crisp on both Dark and Light themes.
 */
internal fun buildSeasonalNoelArt(): OverlayArt = OverlayArt(
    // 3 distinct depth-tier sprites (far soft mist -> mid soft frost star -> near 6-branch dendrite snowflake) — zero flat solid circles
    pieces = listOf(
        drawFarSnowMist(36),
        drawMidFrostStar(52),
        drawSnowflakeCrystal(76),
    ),
    ball = drawShadedSnowball(128),
    parts = listOf(
        NoelTwigArmsPart to drawTwigArms(192, 96),
        NoelScarfPart to drawRedScarf(160, 112),
        NoelFacePart to drawSnowmanFace(128),
        NoelHatPart to drawWinterBeanie(160, 128),
    ),
)

private fun drawFarSnowMist(size: Int): Bitmap {
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val cx = size * 0.5f
    val r = size * 0.45f
    val halo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            cx, cx, r,
            intArrayOf(0xF5FFFFFF.toInt(), 0x99E1F1FF.toInt(), 0x2CBADCFF, 0x00BADCFF),
            floatArrayOf(0f, 0.44f, 0.78f, 1f),
            Shader.TileMode.CLAMP,
        )
    }
    c.drawCircle(cx, cx, r, halo)
    return bmp
}

private fun drawMidFrostStar(size: Int): Bitmap {
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val cx = size * 0.5f
    val r = size * 0.44f
    val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            cx, cx, r,
            intArrayOf(0xF5FFFFFF.toInt(), 0x9EE4F3FF.toInt(), 0x26B0D6FA, 0x00B0D6FA),
            floatArrayOf(0f, 0.36f, 0.74f, 1f),
            Shader.TileMode.CLAMP,
        )
    }
    c.drawCircle(cx, cx, r, glow)

    val armR = size * 0.28f
    val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = 0x361E3A5F
        strokeWidth = size * 0.068f
    }
    val core = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = 0xF5FFFFFF.toInt()
        strokeWidth = size * 0.038f
    }
    for (p in arrayOf(shadow, core)) {
        for (i in 0 until 6) {
            val rad = i * (PI / 3.0)
            c.drawLine(cx, cx, cx + cos(rad).toFloat() * armR, cx + sin(rad).toFloat() * armR, p)
        }
    }
    return bmp
}

private fun drawSnowflakeCrystal(size: Int): Bitmap {
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val cx = size * 0.5f
    val cy = size * 0.5f
    val haloR = size * 0.45f
    val halo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            cx, cy, haloR,
            intArrayOf(0x88FFFFFF.toInt(), 0x30CDE8FF, 0x00CDE8FF),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP,
        )
    }
    c.drawCircle(cx, cy, haloR, halo)

    val r = size * 0.36f
    val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = 0x4818345C
        strokeWidth = size * 0.056f
    }
    val core = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = 0xFAFFFFFF.toInt()
        strokeWidth = size * 0.030f
    }

    fun paintArms(p: Paint) {
        for (i in 0 until 6) {
            val rad = i * (PI / 3.0)
            val cosA = cos(rad).toFloat()
            val sinA = sin(rad).toFloat()
            c.drawLine(cx, cy, cx + cosA * r, cy + sinA * r, p)
            // Two pairs of dendrite side-twigs along each arm
            for ((frac, lenMul) in arrayOf(0.48f to 0.30f, 0.74f to 0.21f)) {
                val mx = cx + cosA * r * frac
                val my = cy + sinA * r * frac
                val bLen = r * lenMul
                val leftRad = rad - 0.66
                val rightRad = rad + 0.66
                c.drawLine(mx, my, mx + cos(leftRad).toFloat() * bLen, my + sin(leftRad).toFloat() * bLen, p)
                c.drawLine(mx, my, mx + cos(rightRad).toFloat() * bLen, my + sin(rightRad).toFloat() * bLen, p)
            }
        }
    }

    paintArms(shadow)
    paintArms(core)
    return bmp
}

private fun drawShadedSnowball(size: Int): Bitmap {
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val cx = size * 0.5f
    val r = size * 0.45f
    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            cx - r * 0.30f, cx - r * 0.32f, r * 1.32f,
            intArrayOf(0xFFFFFFFF.toInt(), 0xFFEDF5FF.toInt(), 0xFFC3DAF6.toInt(), 0xFF9AB9DF.toInt()),
            floatArrayOf(0f, 0.50f, 0.84f, 1f),
            Shader.TileMode.CLAMP,
        )
    }
    c.drawCircle(cx, cx, r, fill)

    // Subtle packed-snow dimples, speckles & crescent texture so rolling rotation is clearly visible!
    val dimpleDark = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x5282A8D6 }
    val dimpleLight = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xA8FFFFFF.toInt() }
    val specks = arrayOf(
        Triple(0.35f, -0.34f, 0.11f),
        Triple(-0.42f, 0.24f, 0.12f),
        Triple(0.18f, 0.44f, 0.10f),
        Triple(-0.16f, -0.46f, 0.09f),
        Triple(0.50f, 0.10f, 0.085f),
        Triple(-0.48f, -0.18f, 0.085f),
    )
    specks.forEachIndexed { idx, (ox, oy, sr) ->
        val px = cx + ox * r
        val py = cx + oy * r
        val rad = sr * r
        val oval = RectF(px - rad * 1.3f, py - rad * 0.85f, px + rad * 1.3f, py + rad * 0.85f)
        c.drawOval(oval, if (idx % 2 == 0) dimpleDark else dimpleLight)
    }
    val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = size * 0.032f
        color = 0x4C94B8E0
    }
    c.drawArc(RectF(cx - r * 0.58f, cx - r * 0.58f, cx + r * 0.58f, cx + r * 0.58f), 18f, 66f, false, arcPaint)

    // Crisp subtle slate rim so snowballs stand out cleanly on Light theme too
    val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = size * 0.026f
        color = 0x3C264872
    }
    c.drawCircle(cx, cx, r - rim.strokeWidth * 0.5f, rim)
    return bmp
}

private fun drawTwigArms(w: Int, h: Int): Bitmap {
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val cy = h * 0.54f
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = 0xFF6D4C3D.toInt()
        strokeWidth = h * 0.075f
    }
    // Left arm + forked twigs
    c.drawLine(w * 0.34f, cy, w * 0.08f, h * 0.30f, paint)
    paint.strokeWidth = h * 0.052f
    c.drawLine(w * 0.16f, h * 0.38f, w * 0.06f, h * 0.16f, paint)
    c.drawLine(w * 0.16f, h * 0.38f, w * 0.03f, h * 0.44f, paint)

    // Right arm + forked twigs
    paint.strokeWidth = h * 0.075f
    c.drawLine(w * 0.66f, cy, w * 0.92f, h * 0.28f, paint)
    paint.strokeWidth = h * 0.052f
    c.drawLine(w * 0.84f, h * 0.36f, w * 0.94f, h * 0.15f, paint)
    c.drawLine(w * 0.84f, h * 0.36f, w * 0.97f, h * 0.43f, paint)
    return bmp
}

private fun drawRedScarf(w: Int, h: Int): Bitmap {
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val red = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFD9383A.toInt() }
    val darkRed = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF9E1F24.toInt() }
    val stripe = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFDF2E9.toInt() }

    // Hanging scarf tail on the right
    val tail = Path().apply {
        moveTo(w * 0.58f, h * 0.34f)
        quadTo(w * 0.72f, h * 0.62f, w * 0.75f, h * 0.90f)
        lineTo(w * 0.57f, h * 0.92f)
        quadTo(w * 0.56f, h * 0.62f, w * 0.46f, h * 0.38f)
        close()
    }
    c.drawPath(tail, darkRed)
    c.drawRect(w * 0.57f, h * 0.74f, w * 0.73f, h * 0.81f, stripe)

    // Main curved collar band wrapping around the snowman's neck
    val collar = RectF(w * 0.12f, h * 0.18f, w * 0.88f, h * 0.46f)
    c.drawRoundRect(collar, h * 0.14f, h * 0.14f, red)
    c.drawRoundRect(RectF(w * 0.24f, h * 0.24f, w * 0.32f, h * 0.40f), 4f, 4f, stripe)
    c.drawRoundRect(RectF(w * 0.66f, h * 0.24f, w * 0.74f, h * 0.40f), 4f, 4f, stripe)
    return bmp
}

private fun drawSnowmanFace(size: Int): Bitmap {
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val coal = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF1E242B.toInt() }
    val glint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }

    // Two cheerful charcoal eyes
    c.drawCircle(size * 0.37f, size * 0.40f, size * 0.055f, coal)
    c.drawCircle(size * 0.63f, size * 0.40f, size * 0.055f, coal)
    c.drawCircle(size * 0.355f, size * 0.385f, size * 0.018f, glint)
    c.drawCircle(size * 0.615f, size * 0.385f, size * 0.018f, glint)

    // Tapered orange carrot nose pointing cheerfully right
    val carrot = Path().apply {
        moveTo(size * 0.48f, size * 0.47f)
        lineTo(size * 0.78f, size * 0.54f)
        lineTo(size * 0.48f, size * 0.58f)
        close()
    }
    val nosePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFF7A1A.toInt() }
    val noseShade = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = size * 0.016f
        color = 0xFFC2410C.toInt()
    }
    c.drawPath(carrot, nosePaint)
    c.drawPath(carrot, noseShade)

    // Dotted coal smile arc
    val smilePts = arrayOf(
        0.34f to 0.67f,
        0.41f to 0.72f,
        0.50f to 0.74f,
        0.59f to 0.72f,
        0.66f to 0.67f,
    )
    for ((sx, sy) in smilePts) {
        c.drawCircle(size * sx, size * sy, size * 0.028f, coal)
    }
    return bmp
}

private fun drawWinterBeanie(w: Int, h: Int): Bitmap {
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val domePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFCC2936.toInt() }
    val ribPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = w * 0.022f
        color = 0x557F1D1D
    }
    val cuffPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF5F9FF.toInt() }
    val cuffRim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = w * 0.018f
        color = 0x33264468
    }

    // Knit beanie dome
    val dome = Path().apply {
        moveTo(w * 0.16f, h * 0.72f)
        cubicTo(w * 0.16f, h * 0.24f, w * 0.84f, h * 0.24f, w * 0.84f, h * 0.72f)
        close()
    }
    c.drawPath(dome, domePaint)
    c.drawLine(w * 0.36f, h * 0.34f, w * 0.30f, h * 0.70f, ribPaint)
    c.drawLine(w * 0.50f, h * 0.30f, w * 0.50f, h * 0.70f, ribPaint)
    c.drawLine(w * 0.64f, h * 0.34f, w * 0.70f, h * 0.70f, ribPaint)

    // Fluffy white knit cuff
    val cuff = RectF(w * 0.11f, h * 0.66f, w * 0.89f, h * 0.88f)
    c.drawRoundRect(cuff, h * 0.11f, h * 0.11f, cuffPaint)
    c.drawRoundRect(cuff, h * 0.11f, h * 0.11f, cuffRim)

    // Pom-pom on top
    c.drawCircle(w * 0.50f, h * 0.22f, w * 0.11f, cuffPaint)
    c.drawCircle(w * 0.50f, h * 0.22f, w * 0.11f, cuffRim)
    return bmp
}
