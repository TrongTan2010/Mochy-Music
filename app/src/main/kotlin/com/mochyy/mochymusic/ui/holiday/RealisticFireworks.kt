// RealisticFireworks.kt — Zero-allocation 3D-projected pyrotechnic physics & optical-bloom fireworks engine.
// Models rising comet shells, Kamuro golden willow, dual-shell peony + pistil, strobe glitter, and golden palm
// bursts with exponential air drag, gravity droop, tapered multi-segment blackbody trails, and Gaussian sky bloom.

package com.mochyy.mochymusic.ui.holiday

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint as AndroidPaint
import android.graphics.RectF as AndroidRectF
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

internal enum class PyroShellStyle {
    KAMURO_WILLOW,
    PEONY_PISTIL,
    GLITTER_STROBE,
    GOLDEN_PALM,
}

internal data class PyroPalette(
    val glowKey: Int,
    val coreDark: Color,
    val midDark: Color,
    val tailDark: Color,
    val bloomArgb: Int,
    val coreLight: Color,
    val midLight: Color,
    val tailLight: Color,
)

private val PyroPalettes: Array<PyroPalette> = arrayOf(
    // 0: Signature Kamuro Champagne Gold (warm incandescent ivory -> champagne -> rich gold -> amber)
    PyroPalette(
        glowKey = 0,
        coreDark = Color(0xFFFFFDF5),
        midDark = Color(0xFFFFE082),
        tailDark = Color(0xFFD97706),
        bloomArgb = 0xFFFFCA62.toInt(),
        coreLight = Color(0xFFFFB300),
        midLight = Color(0xFFD97706),
        tailLight = Color(0xFF92400E),
    ),
    // 1: Burnished Honey Gold & Copper Amber
    PyroPalette(
        glowKey = 1,
        coreDark = Color(0xFFFFFAF0),
        midDark = Color(0xFFFBBF24),
        tailDark = Color(0xFFB45309),
        bloomArgb = 0xFFF59E0B.toInt(),
        coreLight = Color(0xFFE65100),
        midLight = Color(0xFFB45309),
        tailLight = Color(0xFF78350F),
    ),
    // 2: Champagne Rose Gold & Soft Ruby
    PyroPalette(
        glowKey = 2,
        coreDark = Color(0xFFFFF5F7),
        midDark = Color(0xFFFDA4AF),
        tailDark = Color(0xFFE11D48),
        bloomArgb = 0xFFFB7185.toInt(),
        coreLight = Color(0xFFE11D48),
        midLight = Color(0xFFBE123C),
        tailLight = Color(0xFF881337),
    ),
    // 3: Warm Ivory & Silver Pearl
    PyroPalette(
        glowKey = 3,
        coreDark = Color(0xFFFFFFFF),
        midDark = Color(0xFFFEF3C7),
        tailDark = Color(0xFFCBD5E1),
        bloomArgb = 0xFFFDE68A.toInt(),
        coreLight = Color(0xFF64748B),
        midLight = Color(0xFF94A3B8),
        tailLight = Color(0xFF475569),
    ),
    // 4: Starlight Ice Blue & Champagne
    PyroPalette(
        glowKey = 4,
        coreDark = Color(0xFFF0F9FF),
        midDark = Color(0xFF93C5FD),
        tailDark = Color(0xFF2563EB),
        bloomArgb = 0xFF60A5FA.toInt(),
        coreLight = Color(0xFF2563EB),
        midLight = Color(0xFF1D4ED8),
        tailLight = Color(0xFF1E3A8A),
    ),
)

/**
 * Off-thread pre-baked Gaussian optical point-spread glow sprites in lock-free fixed arrays
 * (zero per-frame shader/Brush or ConcurrentHashMap lookups inside the 90fps spark draw loop).
 */
internal object FireworkGlowCache {
    private val bloomBitmaps = arrayOfNulls<Bitmap>(PyroPalettes.size)
    private val haloBitmaps = arrayOfNulls<Bitmap>(PyroPalettes.size)
    private val blooms = arrayOfNulls<ImageBitmap>(PyroPalettes.size)
    private val halos = arrayOfNulls<ImageBitmap>(PyroPalettes.size)

    private fun bakeGaussianBitmap(sizePx: Int, rgbColor: Int, sharpness: Float): Bitmap {
        val pixels = IntArray(sizePx * sizePx)
        val r = (rgbColor ushr 16) and 0xFF
        val g = (rgbColor ushr 8) and 0xFF
        val b = rgbColor and 0xFF
        val half = (sizePx - 1) * 0.5f
        val invHalf = 1f / half
        for (y in 0 until sizePx) {
            val dy = (y - half) * invHalf
            val dy2 = dy * dy
            val row = y * sizePx
            for (x in 0 until sizePx) {
                val dx = (x - half) * invHalf
                val distSq = dx * dx + dy2
                if (distSq >= 1f) {
                    pixels[row + x] = 0
                } else {
                    // Smooth Gaussian falloff with zero hard edge at r = 1
                    val edgeWindow = (1f - distSq) * (1f - distSq)
                    val falloff = exp(-sharpness * distSq) * edgeWindow
                    val a = (falloff * 255f).roundToInt().coerceIn(0, 255)
                    pixels[row + x] = (a shl 24) or (r shl 16) or (g shl 8) or b
                }
            }
        }
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        bmp.setPixels(pixels, 0, sizePx, 0, 0, sizePx, sizePx)
        return bmp
    }

    fun getBloomBitmap(paletteIndex: Int): Bitmap {
        val idx = paletteIndex.coerceIn(0, PyroPalettes.lastIndex)
        bloomBitmaps[idx]?.let { return it }
        return synchronized(bloomBitmaps) {
            bloomBitmaps[idx] ?: bakeGaussianBitmap(sizePx = 72, rgbColor = PyroPalettes[idx].bloomArgb, sharpness = 4.2f)
                .also { bloomBitmaps[idx] = it }
        }
    }

    fun getStarHaloBitmap(paletteIndex: Int): Bitmap {
        val idx = paletteIndex.coerceIn(0, PyroPalettes.lastIndex)
        haloBitmaps[idx]?.let { return it }
        return synchronized(haloBitmaps) {
            haloBitmaps[idx] ?: bakeGaussianBitmap(sizePx = 32, rgbColor = PyroPalettes[idx].bloomArgb, sharpness = 5.4f)
                .also { haloBitmaps[idx] = it }
        }
    }

    fun getBloom(paletteIndex: Int): ImageBitmap {
        val idx = paletteIndex.coerceIn(0, PyroPalettes.lastIndex)
        blooms[idx]?.let { return it }
        return synchronized(blooms) {
            blooms[idx] ?: getBloomBitmap(idx).asImageBitmap().also { blooms[idx] = it }
        }
    }

    fun getStarHalo(paletteIndex: Int): ImageBitmap {
        val idx = paletteIndex.coerceIn(0, PyroPalettes.lastIndex)
        halos[idx]?.let { return it }
        return synchronized(halos) {
            halos[idx] ?: getStarHaloBitmap(idx).asImageBitmap().also { halos[idx] = it }
        }
    }

    fun warmAll() {
        for (i in PyroPalettes.indices) {
            getBloomBitmap(i)
            getStarHaloBitmap(i)
        }
    }

    fun clear() {
        synchronized(blooms) { blooms.fill(null) }
        synchronized(halos) { halos.fill(null) }
        synchronized(bloomBitmaps) { bloomBitmaps.fill(null) }
        synchronized(haloBitmaps) { haloBitmaps.fill(null) }
    }
}

internal const val PYRO_TRAIL_LEN = 5
private const val PYRO_SHELL_POOL = 4
private const val PYRO_SPARK_POOL = 260
private const val PYRO_BLOOM_POOL = 6
private const val PYRO_EMBER_POOL = 16
private const val GOLDEN_ANGLE = 2.3999632f

internal class RisingShell {
    var active = false
    var x = 0f
    var y = 0f
    var vx = 0f
    var vy = 0f
    var gravity = 0f
    var targetY = 0f
    var paletteIndex = 0
    var secondaryPaletteIndex = 1
    var style = PyroShellStyle.KAMURO_WILLOW
    var burstScale = 1f
    var shedAccum = 0f
    val trailX = FloatArray(PYRO_TRAIL_LEN)
    val trailY = FloatArray(PYRO_TRAIL_LEN)
    var trailCount = 0
    var trailHead = 0

    fun resetTrail(px: Float, py: Float) {
        trailHead = 0
        trailCount = 1
        trailX[0] = px
        trailY[0] = py
    }

    fun pushTrail(px: Float, py: Float) {
        trailHead = (trailHead + 1) % PYRO_TRAIL_LEN
        trailX[trailHead] = px
        trailY[trailHead] = py
        if (trailCount < PYRO_TRAIL_LEN) trailCount++
    }
}

internal class PyroSpark {
    var active = false
    var x = 0f
    var y = 0f
    var vx = 0f
    var vy = 0f
    var depthScale = 1f
    var drag = 2.1f
    var gravity = 72f
    var age = 0f
    var maxLife = 1.6f
    var widthDp = 1.0f
    var paletteIndex = 0
    var strobeFreq = 0f
    var strobePhase = 0f
    var isGlitter = false
    var shedChildTimer = 0f
    var shedsGlitter = false
    val trailX = FloatArray(PYRO_TRAIL_LEN)
    val trailY = FloatArray(PYRO_TRAIL_LEN)
    var trailCount = 0
    var trailHead = 0
    var trailTimer = 0f

    fun resetTrail(px: Float, py: Float) {
        trailHead = 0
        trailCount = 1
        trailX[0] = px
        trailY[0] = py
        trailTimer = 0f
    }

    fun pushTrail(px: Float, py: Float) {
        trailHead = (trailHead + 1) % PYRO_TRAIL_LEN
        trailX[trailHead] = px
        trailY[trailHead] = py
        if (trailCount < PYRO_TRAIL_LEN) trailCount++
    }
}

internal class SkyBloomFlash {
    var active = false
    var x = 0f
    var y = 0f
    var maxRadius = 140f
    var age = 0f
    var duration = 0.56f
    var paletteIndex = 0
    var peakAlpha = 0.42f
}

internal class AmbientGoldEmber {
    var active = false
    var x = 0f
    var y = 0f
    var vx = 0f
    var vy = 0f
    var radiusDp = 1.6f
    var phase = 0f
    var freq = 1.4f
    var life = 0f
    var maxLife = 6.5f
    var paletteIndex = 0
    var isBokeh = false
}

internal class RealisticFireworkEngine(
    private val rng: Random = Random.Default,
) {
    val shells = Array(PYRO_SHELL_POOL) { RisingShell() }
    val sparks = Array(PYRO_SPARK_POOL) { PyroSpark() }
    val blooms = Array(PYRO_BLOOM_POOL) { SkyBloomFlash() }
    val embers = Array(PYRO_EMBER_POOL) { AmbientGoldEmber() }

    private var sparkCursor = 0
    private var embersInitialized = false
    private var timeSec = 0f

    fun clearAll() {
        for (s in shells) s.active = false
        for (p in sparks) p.active = false
        for (b in blooms) b.active = false
        for (e in embers) e.active = false
        embersInitialized = false
    }

    fun hasActiveEffects(): Boolean {
        for (s in shells) if (s.active) return true
        for (p in sparks) if (p.active) return true
        for (b in blooms) if (b.active) return true
        return false
    }

    fun activeSparkCount(): Int {
        var count = 0
        for (p in sparks) if (p.active) count++
        return count
    }

    fun activeShellCount(): Int {
        var count = 0
        for (s in shells) if (s.active) count++
        return count
    }

    private fun pickNewYearPaletteIndex(): Int {
        val roll = rng.nextFloat()
        return when {
            roll < 0.46f -> 0 // Signature Kamuro Champagne Gold
            roll < 0.68f -> 1 // Burnished Honey Gold
            roll < 0.82f -> 2 // Champagne Rose Gold
            roll < 0.92f -> 3 // Warm Ivory Pearl
            else -> 4 // Starlight Ice Blue
        }
    }

    private fun pickTetPaletteIndex(): Int {
        val roll = rng.nextFloat()
        return when {
            roll < 0.50f -> 0 // Kamuro Gold
            roll < 0.78f -> 2 // Crimson / Peach Rose Gold
            else -> 1 // Warm Amber Gold
        }
    }

    private fun pickShellStyle(): PyroShellStyle {
        val roll = rng.nextFloat()
        return when {
            roll < 0.44f -> PyroShellStyle.KAMURO_WILLOW
            roll < 0.70f -> PyroShellStyle.PEONY_PISTIL
            roll < 0.88f -> PyroShellStyle.GLITTER_STROBE
            else -> PyroShellStyle.GOLDEN_PALM
        }
    }

    private fun acquireSpark(): PyroSpark {
        // Prefer an inactive slot; fall back to recycling the oldest glitter/spark cleanly
        for (attempt in 0 until PYRO_SPARK_POOL) {
            val idx = (sparkCursor + attempt) % PYRO_SPARK_POOL
            val candidate = sparks[idx]
            if (!candidate.active) {
                sparkCursor = (idx + 1) % PYRO_SPARK_POOL
                return candidate
            }
        }
        var oldest = sparks[0]
        var bestScore = -1f
        for (p in sparks) {
            val score = (p.age / p.maxLife.coerceAtLeast(0.1f)) + if (p.isGlitter) 0.5f else 0f
            if (score > bestScore) {
                bestScore = score
                oldest = p
            }
        }
        return oldest
    }

    fun initAmbientEmbers(width: Float, height: Float, dpPx: Float) {
        if (width <= 0f || height <= 0f) return
        embersInitialized = true
        for (e in embers) {
            spawnAmbientEmber(e, width, height, dpPx, initialSpread = true)
        }
    }

    private fun spawnAmbientEmber(
        e: AmbientGoldEmber,
        width: Float,
        height: Float,
        dpPx: Float,
        initialSpread: Boolean,
    ) {
        e.active = true
        e.isBokeh = rng.nextFloat() < 0.35f
        e.x = width * (0.04f + rng.nextFloat() * 0.92f)
        e.y = if (initialSpread) height * (0.04f + rng.nextFloat() * 0.72f) else height * (0.03f + rng.nextFloat() * 0.45f)
        e.vx = (-4f + rng.nextFloat() * 8f) * dpPx
        e.vy = (3f + rng.nextFloat() * 9f) * dpPx
        e.radiusDp = if (e.isBokeh) 4.5f + rng.nextFloat() * 5.5f else 0.9f + rng.nextFloat() * 1.4f
        e.phase = rng.nextFloat() * (2f * PI.toFloat())
        e.freq = 1.1f + rng.nextFloat() * 1.8f
        e.maxLife = 4.8f + rng.nextFloat() * 4.5f
        e.life = if (initialSpread) rng.nextFloat() * e.maxLife else 0f
        e.paletteIndex = if (rng.nextFloat() < 0.78f) 0 else 1
    }

    /**
     * Launches a slender golden rising rocket that arcs smoothly to [targetY] in the upper sky,
     * slows near apex under gravity, then detonates into a full 3D-projected pyrotechnic shell.
     */
    fun launchSkyShell(
        width: Float,
        height: Float,
        dpPx: Float,
        targetX: Float = width * (0.14f + rng.nextFloat() * 0.72f),
        targetY: Float = height * (0.10f + rng.nextFloat() * 0.24f),
        style: PyroShellStyle = pickShellStyle(),
        burstScale: Float = 0.86f + rng.nextFloat() * 0.34f,
        forTet: Boolean = false,
    ) {
        if (width <= 0f || height <= 0f) return
        val slot = shells.firstOrNull { !it.active } ?: return
        val startY = (targetY + height * (0.24f + rng.nextFloat() * 0.14f)).coerceAtMost(height * 0.68f)
        val driftX = (-24f + rng.nextFloat() * 48f) * dpPx
        val startX = (targetX - driftX).coerceIn(width * 0.08f, width * 0.92f)
        val dy = (startY - targetY).coerceAtLeast(60f * dpPx)
        val gravity = 280f * dpPx
        // v0 = sqrt(2 * g * dy) so rocket reaches apex right at targetY
        val vy0 = -sqrt(2f * gravity * dy)
        val flightTime = (-vy0 / gravity).coerceAtLeast(0.35f)
        val vx0 = (targetX - startX) / flightTime

        val palIdx = if (forTet) pickTetPaletteIndex() else pickNewYearPaletteIndex()
        val secIdx = when (palIdx) {
            0 -> if (rng.nextBoolean()) 3 else 1
            2 -> 0
            4 -> 0
            else -> 0
        }

        slot.active = true
        slot.x = startX
        slot.y = startY
        slot.vx = vx0
        slot.vy = vy0
        slot.gravity = gravity
        slot.targetY = targetY
        slot.paletteIndex = palIdx
        slot.secondaryPaletteIndex = secIdx
        slot.style = style
        slot.burstScale = burstScale
        slot.shedAccum = 0f
        slot.resetTrail(startX, startY)
    }

    /**
     * Immediate aerial detonation at (cx, cy) — used for initial welcome bloom, search bursts, and shell apex.
     */
    fun detonateShell(
        cx: Float,
        cy: Float,
        dpPx: Float,
        style: PyroShellStyle = pickShellStyle(),
        paletteIndex: Int = pickNewYearPaletteIndex(),
        secondaryPaletteIndex: Int = 0,
        burstScale: Float = 1.0f,
    ) {
        // 1. Soft Gaussian optical sky-illumination bloom (never a hard opaque circle!)
        val bloom = blooms.firstOrNull { !it.active } ?: blooms.maxByOrNull { it.age }
        if (bloom != null) {
            bloom.active = true
            bloom.x = cx
            bloom.y = cy
            bloom.maxRadius = (165f + rng.nextFloat() * 55f) * burstScale * dpPx
            bloom.age = 0f
            bloom.duration = 0.68f
            bloom.paletteIndex = paletteIndex
            bloom.peakAlpha = 0.46f
        }

        // 2. 3D Fibonacci spherical burst projection with organic jitter
        val tiltX = (rng.nextFloat() - 0.5f) * 0.7f
        val tiltY = (rng.nextFloat() - 0.5f) * 0.7f
        val cosTx = cos(tiltX)
        val sinTx = sin(tiltX)
        val cosTy = cos(tiltY)
        val sinTy = sin(tiltY)

        fun emit3DSphere(
            count: Int,
            baseSpeedDp: Float,
            speedJitter: Float,
            drag: Float,
            gravityDp: Float,
            lifeBase: Float,
            lifeJitter: Float,
            widthDp: Float,
            palIdx: Int,
            strobeChance: Float,
            shedsGlitter: Boolean,
        ) {
            for (i in 0 until count) {
                // Uniform Fibonacci sphere + subtle organic angular irregularity
                val u = (i + 0.5f) / count.toFloat()
                val rawZ = 1f - 2f * u
                val rXY = sqrt((1f - rawZ * rawZ).coerceAtLeast(0f))
                val theta = GOLDEN_ANGLE * i + (rng.nextFloat() - 0.5f) * 0.24f
                var sx = rXY * cos(theta)
                var sy = rXY * sin(theta)
                var sz = rawZ

                // Rotate shell randomly in 3D so every burst has unique volumetric depth
                val y1 = sy * cosTx - sz * sinTx
                val z1 = sy * sinTx + sz * cosTx
                val x2 = sx * cosTy + z1 * sinTy
                val z2 = -sx * sinTy + z1 * cosTy
                sx = x2; sy = y1; sz = z2

                val speed = (baseSpeedDp * (1f - speedJitter * 0.5f + rng.nextFloat() * speedJitter)) * burstScale * dpPx
                val depthScale = 0.66f + 0.34f * ((sz + 1f) * 0.5f)

                val p = acquireSpark()
                p.active = true
                p.x = cx
                p.y = cy
                p.vx = sx * speed
                p.vy = sy * speed - 12f * dpPx
                p.depthScale = depthScale
                p.drag = drag * (0.90f + rng.nextFloat() * 0.20f)
                p.gravity = gravityDp * dpPx * (0.88f + rng.nextFloat() * 0.24f)
                p.age = 0f
                p.maxLife = lifeBase + rng.nextFloat() * lifeJitter
                p.widthDp = widthDp * (0.78f + 0.40f * depthScale)
                p.paletteIndex = palIdx
                p.strobeFreq = if (rng.nextFloat() < strobeChance) 14f + rng.nextFloat() * 14f else 0f
                p.strobePhase = rng.nextFloat() * 6.283f
                p.isGlitter = false
                p.shedsGlitter = shedsGlitter
                p.shedChildTimer = 0.04f + rng.nextFloat() * 0.08f
                p.resetTrail(cx, cy)
            }
        }

        when (style) {
            PyroShellStyle.KAMURO_WILLOW -> {
                // Signature sweeping champagne-gold weeping willow trails + inner sparkle core
                emit3DSphere(
                    count = 50,
                    baseSpeedDp = 255f,
                    speedJitter = 0.28f,
                    drag = 1.32f,
                    gravityDp = 136f,
                    lifeBase = 1.85f,
                    lifeJitter = 0.55f,
                    widthDp = 1.24f,
                    palIdx = paletteIndex,
                    strobeChance = 0.38f,
                    shedsGlitter = true,
                )
                emit3DSphere(
                    count = 12,
                    baseSpeedDp = 128f,
                    speedJitter = 0.22f,
                    drag = 2.15f,
                    gravityDp = 76f,
                    lifeBase = 1.05f,
                    lifeJitter = 0.34f,
                    widthDp = 0.94f,
                    palIdx = secondaryPaletteIndex,
                    strobeChance = 0.65f,
                    shedsGlitter = false,
                )
            }
            PyroShellStyle.PEONY_PISTIL -> {
                // Volumetric spherical outer chrysanthemum shell + contrasting hot inner pistil
                emit3DSphere(
                    count = 44,
                    baseSpeedDp = 265f,
                    speedJitter = 0.16f,
                    drag = 1.85f,
                    gravityDp = 92f,
                    lifeBase = 1.42f,
                    lifeJitter = 0.42f,
                    widthDp = 1.26f,
                    palIdx = paletteIndex,
                    strobeChance = 0.20f,
                    shedsGlitter = false,
                )
                emit3DSphere(
                    count = 18,
                    baseSpeedDp = 132f,
                    speedJitter = 0.14f,
                    drag = 2.35f,
                    gravityDp = 68f,
                    lifeBase = 1.12f,
                    lifeJitter = 0.30f,
                    widthDp = 1.02f,
                    palIdx = secondaryPaletteIndex,
                    strobeChance = 0.50f,
                    shedsGlitter = false,
                )
            }
            PyroShellStyle.GLITTER_STROBE -> {
                // Rapid crisp blossom that stalls smoothly in air drag and shimmers with asynchronous twinkle
                emit3DSphere(
                    count = 52,
                    baseSpeedDp = 285f,
                    speedJitter = 0.30f,
                    drag = 2.65f,
                    gravityDp = 64f,
                    lifeBase = 1.60f,
                    lifeJitter = 0.52f,
                    widthDp = 1.08f,
                    palIdx = paletteIndex,
                    strobeChance = 0.90f,
                    shedsGlitter = false,
                )
            }
            PyroShellStyle.GOLDEN_PALM -> {
                // 14 thick graceful arching golden palm fronds shedding crackling glitter dust along their arcs
                emit3DSphere(
                    count = 14,
                    baseSpeedDp = 270f,
                    speedJitter = 0.20f,
                    drag = 1.15f,
                    gravityDp = 152f,
                    lifeBase = 1.60f,
                    lifeJitter = 0.38f,
                    widthDp = 1.72f,
                    palIdx = 0,
                    strobeChance = 0.15f,
                    shedsGlitter = true,
                )
                emit3DSphere(
                    count = 24,
                    baseSpeedDp = 152f,
                    speedJitter = 0.28f,
                    drag = 2.25f,
                    gravityDp = 82f,
                    lifeBase = 1.24f,
                    lifeJitter = 0.36f,
                    widthDp = 0.94f,
                    palIdx = secondaryPaletteIndex,
                    strobeChance = 0.65f,
                    shedsGlitter = false,
                )
            }
        }
    }

    /**
     * Dainty, responsive 3D miniature firework triggered on empty-space tap (New Year or Tet).
     */
    fun spawnTapBurst(origin: Offset, dpPx: Float, forTet: Boolean) {
        val palIdx = if (forTet) pickTetPaletteIndex() else pickNewYearPaletteIndex()
        val bloom = blooms.firstOrNull { !it.active } ?: blooms.maxByOrNull { it.age }
        if (bloom != null) {
            bloom.active = true
            bloom.x = origin.x
            bloom.y = origin.y
            bloom.maxRadius = 64f * dpPx
            bloom.age = 0f
            bloom.duration = 0.38f
            bloom.paletteIndex = palIdx
            bloom.peakAlpha = 0.36f
        }

        val count = 34
        for (i in 0 until count) {
            val u = (i + 0.5f) / count.toFloat()
            val sz = 1f - 2f * u
            val rXY = sqrt((1f - sz * sz).coerceAtLeast(0f))
            val theta = GOLDEN_ANGLE * i + (rng.nextFloat() - 0.5f) * 0.30f
            val speed = (86f + rng.nextFloat() * 72f) * dpPx
            val depthScale = 0.68f + 0.32f * ((sz + 1f) * 0.5f)

            val p = acquireSpark()
            p.active = true
            p.x = origin.x
            p.y = origin.y
            p.vx = rXY * cos(theta) * speed
            p.vy = rXY * sin(theta) * speed - 18f * dpPx
            p.depthScale = depthScale
            p.drag = 2.4f + rng.nextFloat() * 0.6f
            p.gravity = 88f * dpPx
            p.age = 0f
            p.maxLife = 0.82f + rng.nextFloat() * 0.42f
            p.widthDp = 0.92f * (0.8f + 0.35f * depthScale)
            p.paletteIndex = if (i % 4 == 0 && forTet) 0 else palIdx
            p.strobeFreq = if (i % 2 == 0) 16f + rng.nextFloat() * 10f else 0f
            p.strobePhase = rng.nextFloat() * 6.283f
            p.isGlitter = false
            p.shedsGlitter = false
            p.resetTrail(origin.x, origin.y)
        }
    }

    private fun shedMicroGlitter(x: Float, y: Float, parentVx: Float, parentVy: Float, dpPx: Float, palIdx: Int) {
        val g = acquireSpark()
        g.active = true
        g.x = x + (-2f + rng.nextFloat() * 4f) * dpPx
        g.y = y + (-2f + rng.nextFloat() * 4f) * dpPx
        g.vx = parentVx * 0.22f + (-14f + rng.nextFloat() * 28f) * dpPx
        g.vy = parentVy * 0.22f + (-10f + rng.nextFloat() * 22f) * dpPx
        g.depthScale = 0.72f
        g.drag = 3.6f
        g.gravity = 38f * dpPx
        g.age = 0f
        g.maxLife = 0.36f + rng.nextFloat() * 0.32f
        g.widthDp = 0.65f
        g.paletteIndex = palIdx
        g.strobeFreq = 22f + rng.nextFloat() * 12f
        g.strobePhase = rng.nextFloat() * 6.283f
        g.isGlitter = true
        g.shedsGlitter = false
        g.resetTrail(g.x, g.y)
    }

    fun step(
        dt: Float,
        width: Float,
        height: Float,
        dpPx: Float,
        ambientActive: Boolean,
    ) {
        if (dt <= 0f || width <= 0f || height <= 0f) return
        timeSec += dt
        val windPx = sin(timeSec * 0.42f) * 8f * dpPx

        // 1. Advance rising comet shells -> detonate at apex
        for (s in shells) {
            if (!s.active) continue
            s.vy += s.gravity * dt
            s.x += s.vx * dt
            s.y += s.vy * dt
            s.pushTrail(s.x, s.y)

            s.shedAccum += dt
            if (s.shedAccum >= 0.048f) {
                s.shedAccum = 0f
                shedMicroGlitter(s.x, s.y, s.vx * 0.1f, s.vy * 0.15f, dpPx, s.paletteIndex)
            }

            if (s.vy >= -22f * dpPx || s.y <= s.targetY) {
                s.active = false
                detonateShell(
                    cx = s.x,
                    cy = s.y,
                    dpPx = dpPx,
                    style = s.style,
                    paletteIndex = s.paletteIndex,
                    secondaryPaletteIndex = s.secondaryPaletteIndex,
                    burstScale = s.burstScale,
                )
            }
        }

        // 2. Advance optical sky blooms
        for (b in blooms) {
            if (!b.active) continue
            b.age += dt
            if (b.age >= b.duration) b.active = false
        }

        // 3. Advance 3D pyrotechnic sparks with exponential air drag & gravity droop
        for (p in sparks) {
            if (!p.active) continue
            p.age += dt
            if (p.age >= p.maxLife) {
                p.active = false
                continue
            }
            val dragFactor = exp(-p.drag * dt)
            p.vx = p.vx * dragFactor + windPx * dt * (if (p.isGlitter) 0.9f else 0.35f)
            p.vy = p.vy * dragFactor + p.gravity * dt
            p.x += p.vx * dt
            p.y += p.vy * dt

            // Record trail sample roughly every 22ms so trails stay smooth and silky at 90Hz with fewer GPU lines
            p.trailTimer += dt
            if (p.trailTimer >= 0.022f) {
                p.trailTimer = 0f
                p.pushTrail(p.x, p.y)
            }

            // Willow & palm fronds shed fine lingering golden glitter dust mid-flight
            if (p.shedsGlitter && p.age > 0.20f && p.age < p.maxLife * 0.70f) {
                p.shedChildTimer -= dt
                if (p.shedChildTimer <= 0f) {
                    p.shedChildTimer = 0.22f + rng.nextFloat() * 0.20f
                    if (rng.nextFloat() < 0.35f) {
                        shedMicroGlitter(p.x, p.y, p.vx, p.vy, dpPx, p.paletteIndex)
                    }
                }
            }
        }

        // 4. Advance subtle ambient champagne embers (New Year only)
        if (ambientActive) {
            if (!embersInitialized) {
                initAmbientEmbers(width, height, dpPx)
            }
            for (e in embers) {
                if (!e.active) {
                    spawnAmbientEmber(e, width, height, dpPx, initialSpread = false)
                    continue
                }
                e.life += dt
                e.x += (e.vx + sin(timeSec * e.freq + e.phase) * 5f * dpPx) * dt
                e.y += e.vy * dt
                if (e.life >= e.maxLife || e.y > height * 0.88f || e.x < -16f || e.x > width + 16f) {
                    spawnAmbientEmber(e, width, height, dpPx, initialSpread = false)
                }
            }
        } else if (embersInitialized) {
            for (e in embers) e.active = false
            embersInitialized = false
        }
    }

    fun draw(scope: DrawScope, dpPx: Float, isDark: Boolean, drawAmbientEmbers: Boolean) {
        val blend = if (isDark) BlendMode.Plus else BlendMode.SrcOver
        val alphaBoost = if (isDark) 1.0f else 0.92f

        // 1. Subtle ambient golden embers / soft distant bokeh (zero clip-art stickers!)
        if (drawAmbientEmbers) {
            for (e in embers) {
                if (!e.active) continue
                val progress = (e.life / e.maxLife).coerceIn(0f, 1f)
                val env = when {
                    progress < 0.20f -> progress / 0.20f
                    progress > 0.72f -> (1f - progress) / 0.28f
                    else -> 1f
                }
                val twinkle = 0.42f + 0.58f * abs(sin(timeSec * e.freq + e.phase))
                val pal = PyroPalettes[e.paletteIndex]
                if (e.isBokeh) {
                    val a = (env * twinkle * (if (isDark) 0.20f else 0.14f)).coerceIn(0f, 1f)
                    if (a > 0.01f) {
                        val sprite = FireworkGlowCache.getStarHalo(e.paletteIndex)
                        val d = (e.radiusDp * 3.2f * dpPx).roundToInt().coerceAtLeast(8)
                        scope.drawImage(
                            image = sprite,
                            dstOffset = IntOffset(e.x.roundToInt() - d / 2, e.y.roundToInt() - d / 2),
                            dstSize = IntSize(d, d),
                            alpha = a,
                            blendMode = blend,
                        )
                    }
                } else {
                    val a = (env * twinkle * (if (isDark) 0.65f else 0.52f)).coerceIn(0f, 1f)
                    if (a > 0.01f) {
                        scope.drawCircle(
                            color = (if (isDark) pal.midDark else pal.midLight).copy(alpha = a),
                            radius = e.radiusDp * dpPx,
                            center = Offset(e.x, e.y),
                            blendMode = blend,
                        )
                    }
                }
            }
        }

        // 2. Soft optical Gaussian sky blooms behind detonations
        for (b in blooms) {
            if (!b.active) continue
            val t = (b.age / b.duration).coerceIn(0f, 1f)
            // Fast ignition peak at t = 0.12, then silky exponential decay
            val envelope = if (t < 0.12f) {
                t / 0.12f
            } else {
                val u = (t - 0.12f) / 0.88f
                (1f - u) * (1f - u) * (1f - u * 0.4f)
            }
            val a = (envelope * b.peakAlpha * (if (isDark) 1.0f else 0.55f)).coerceIn(0f, 1f)
            if (a <= 0.008f) continue
            val radius = b.maxRadius * (0.28f + 0.72f * (1f - (1f - t) * (1f - t)))
            val d = (radius * 2f).roundToInt().coerceAtLeast(16)
            val bloomSprite = FireworkGlowCache.getBloom(b.paletteIndex)
            scope.drawImage(
                image = bloomSprite,
                dstOffset = IntOffset(b.x.roundToInt() - d / 2, b.y.roundToInt() - d / 2),
                dstSize = IntSize(d, d),
                alpha = a,
                blendMode = blend,
            )
            // Tight hot core glare during first 18% of burst
            if (t < 0.18f && isDark) {
                val hotA = ((1f - t / 0.18f) * 0.72f).coerceIn(0f, 1f)
                val coreD = (radius * 0.42f).roundToInt().coerceAtLeast(10)
                val haloSprite = FireworkGlowCache.getStarHalo(3) // ivory-white core
                scope.drawImage(
                    image = haloSprite,
                    dstOffset = IntOffset(b.x.roundToInt() - coreD / 2, b.y.roundToInt() - coreD / 2),
                    dstSize = IntSize(coreD, coreD),
                    alpha = hotA,
                    blendMode = BlendMode.Plus,
                )
            }
        }

        // 3. Rising comet shells (delicate upward golden rocket streaks)
        for (s in shells) {
            if (!s.active || s.trailCount < 2) continue
            val pal = PyroPalettes[s.paletteIndex]
            val count = s.trailCount
            val oldestIdx = (s.trailHead - count + 1 + PYRO_TRAIL_LEN) % PYRO_TRAIL_LEN
            for (k in 0 until count - 1) {
                val i0 = (oldestIdx + k) % PYRO_TRAIL_LEN
                val i1 = (oldestIdx + k + 1) % PYRO_TRAIL_LEN
                val u = (k + 1).toFloat() / (count - 1).toFloat()
                val segColor = if (u > 0.72f) {
                    if (isDark) pal.coreDark else pal.coreLight
                } else {
                    if (isDark) pal.tailDark else pal.tailLight
                }
                scope.drawLine(
                    color = segColor.copy(alpha = (u * u * 0.78f).coerceIn(0f, 1f)),
                    start = Offset(s.trailX[i0], s.trailY[i0]),
                    end = Offset(s.trailX[i1], s.trailY[i1]),
                    strokeWidth = (0.55f + u * 1.15f) * dpPx,
                    cap = StrokeCap.Round,
                    blendMode = blend,
                )
            }
            val headHalo = FireworkGlowCache.getStarHalo(s.paletteIndex)
            val hd = (10f * dpPx).roundToInt().coerceAtLeast(8)
            scope.drawImage(
                image = headHalo,
                dstOffset = IntOffset(s.x.roundToInt() - hd / 2, s.y.roundToInt() - hd / 2),
                dstSize = IntSize(hd, hd),
                alpha = if (isDark) 0.72f else 0.45f,
                blendMode = blend,
            )
            scope.drawCircle(
                color = if (isDark) Color(0xFFFFFEF8) else pal.coreLight,
                radius = 1.4f * dpPx,
                center = Offset(s.x, s.y),
                blendMode = blend,
            )
        }

        // 4. Tapered multi-segment 3D pyrotechnic spark trails + soft glowing star heads
        for (p in sparks) {
            if (!p.active) continue
            val lifeFrac = (p.age / p.maxLife).coerceIn(0f, 1f)
            // Smooth physical blackbody burn curve: crisp brightness then gentle cooling decay
            val baseEnv = (1f - lifeFrac * lifeFrac).coerceIn(0f, 1f)
            val strobe = if (p.strobeFreq > 0f && lifeFrac > 0.34f) {
                val flick = 0.25f + 0.75f * abs(sin(timeSec * p.strobeFreq + p.strobePhase))
                // Blend strobe in gradually after initial burst
                val w = ((lifeFrac - 0.34f) / 0.24f).coerceIn(0f, 1f)
                1f - w + w * flick
            } else 1f

            val sparkAlpha = (baseEnv * strobe * p.depthScale * alphaBoost).coerceIn(0f, 1f)
            if (sparkAlpha <= 0.015f) continue

            val pal = PyroPalettes[p.paletteIndex]
            val coreColor = if (isDark) pal.coreDark else pal.coreLight
            val midColor = if (isDark) pal.midDark else pal.midLight
            val tailColor = if (isDark) pal.tailDark else pal.tailLight

            if (p.isGlitter) {
                // Fine glittering gold dust particle
                val r = (p.widthDp * (0.6f + 0.5f * (1f - lifeFrac))) * dpPx
                scope.drawCircle(
                    color = midColor.copy(alpha = sparkAlpha * 0.92f),
                    radius = r,
                    center = Offset(p.x, p.y),
                    blendMode = blend,
                )
                continue
            }

            // Draw tapered curved trail from oldest sample -> live head (p.x, p.y)
            val count = p.trailCount
            if (count >= 1) {
                val oldestIdx = (p.trailHead - count + 1 + PYRO_TRAIL_LEN) % PYRO_TRAIL_LEN
                val totalSegs = count // (count - 1) stored segments + 1 final segment to live (p.x, p.y)
                for (k in 0 until totalSegs) {
                    val i0 = (oldestIdx + k) % PYRO_TRAIL_LEN
                    val x0 = p.trailX[i0]
                    val y0 = p.trailY[i0]
                    val x1: Float
                    val y1: Float
                    if (k < count - 1) {
                        val i1 = (oldestIdx + k + 1) % PYRO_TRAIL_LEN
                        x1 = p.trailX[i1]
                        y1 = p.trailY[i1]
                    } else {
                        x1 = p.x
                        y1 = p.y
                    }
                    // Skip microscopic zero-length head steps
                    if (abs(x1 - x0) + abs(y1 - y0) < 0.25f) continue

                    val u = (k + 1).toFloat() / totalSegs.toFloat()
                    // Blackbody cooling along the tail: cool amber/crimson tail -> warm mid -> hot incandescent head
                    val segColor = when {
                        u > 0.78f && lifeFrac < 0.65f -> coreColor
                        u > 0.36f -> midColor
                        else -> tailColor
                    }
                    val segAlpha = (sparkAlpha * (0.10f + 0.86f * u * u)).coerceIn(0f, 1f)
                    val segWidth = (p.widthDp * (0.24f + 0.86f * u) * (1f - lifeFrac * 0.38f)).coerceAtLeast(0.32f) * dpPx

                    // Soft wider warm under-glow on the hottest leading segment only (keeps incandescent bloom at half the GPU draw calls)
                    if (isDark && k == totalSegs - 1 && sparkAlpha > 0.24f) {
                        scope.drawLine(
                            color = midColor.copy(alpha = (segAlpha * 0.26f).coerceIn(0f, 0.36f)),
                            start = Offset(x0, y0),
                            end = Offset(x1, y1),
                            strokeWidth = segWidth * 2.5f,
                            cap = StrokeCap.Round,
                            blendMode = BlendMode.Plus,
                        )
                    }

                    scope.drawLine(
                        color = segColor.copy(alpha = segAlpha),
                        start = Offset(x0, y0),
                        end = Offset(x1, y1),
                        strokeWidth = segWidth,
                        cap = StrokeCap.Round,
                        blendMode = blend,
                    )
                }
            }

            // Luminous star head: soft pre-baked Gaussian halo (skipped on dim dying embers) + razor-crisp incandescent pinpoint
            if (sparkAlpha > 0.14f) {
                if (sparkAlpha > 0.24f) {
                    val headHaloR = (p.widthDp * (3.6f + 2.2f * (1f - lifeFrac))) * dpPx
                    val hd = (headHaloR * 2f).roundToInt().coerceAtLeast(6)
                    val haloSprite = FireworkGlowCache.getStarHalo(p.paletteIndex)
                    scope.drawImage(
                        image = haloSprite,
                        dstOffset = IntOffset(p.x.roundToInt() - hd / 2, p.y.roundToInt() - hd / 2),
                        dstSize = IntSize(hd, hd),
                        alpha = (sparkAlpha * (if (isDark) 0.46f else 0.22f)).coerceIn(0f, 1f),
                        blendMode = blend,
                    )
                }
                scope.drawCircle(
                    color = coreColor.copy(alpha = (sparkAlpha * 0.96f).coerceIn(0f, 1f)),
                    radius = (p.widthDp * 0.78f * (1f - lifeFrac * 0.32f)).coerceAtLeast(0.55f) * dpPx,
                    center = Offset(p.x, p.y),
                    blendMode = blend,
                )
            }
        }
    }

    // Lazily pre-allocated native Paints & RectF (keeps constructor 100% pure-JVM testable while zero-GC per frame on Android)
    private val nativeLinePaint by lazy(LazyThreadSafetyMode.NONE) {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            style = AndroidPaint.Style.STROKE
            strokeCap = AndroidPaint.Cap.ROUND
        }
    }
    private val nativeFillPaint by lazy(LazyThreadSafetyMode.NONE) {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            style = AndroidPaint.Style.FILL
        }
    }
    private val nativeBmpPaint by lazy(LazyThreadSafetyMode.NONE) {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.FILTER_BITMAP_FLAG)
    }
    private val nativeDstRect by lazy(LazyThreadSafetyMode.NONE) { AndroidRectF() }

    private fun argbWithAlpha(rgbArgb: Int, alpha: Float): Int {
        val a = (alpha * 255f).roundToInt().coerceIn(0, 255)
        return (a shl 24) or (rgbArgb and 0x00FFFFFF)
    }

    /**
     * Zero-allocation native android.graphics.Canvas renderer executed on HolidayOverlaySurface's
     * dedicated HandlerThread so Compose UI & glassRoot NEVER repaint for fireworks.
     */
    fun drawNative(
        canvas: AndroidCanvas,
        dpPx: Float,
        isDark: Boolean,
        drawAmbientEmbers: Boolean,
        alphaScale: Float = 1f,
    ) {
        if (alphaScale <= 0.01f) return
        val alphaBoost = (if (isDark) 1.0f else 0.92f) * alphaScale
        val linePaint = nativeLinePaint
        val fillPaint = nativeFillPaint
        val bmpPaint = nativeBmpPaint
        val dst = nativeDstRect

        // 1. Subtle ambient golden champagne dust & soft distant bokeh
        if (drawAmbientEmbers) {
            for (e in embers) {
                if (!e.active) continue
                val progress = (e.life / e.maxLife).coerceIn(0f, 1f)
                val env = when {
                    progress < 0.20f -> progress / 0.20f
                    progress > 0.72f -> (1f - progress) / 0.28f
                    else -> 1f
                }
                val twinkle = 0.42f + 0.58f * abs(sin(timeSec * e.freq + e.phase))
                val pal = PyroPalettes[e.paletteIndex]
                if (e.isBokeh) {
                    val a = (env * twinkle * (if (isDark) 0.22f else 0.14f) * alphaScale).coerceIn(0f, 1f)
                    if (a > 0.01f) {
                        val sprite = FireworkGlowCache.getStarHaloBitmap(e.paletteIndex)
                        val half = e.radiusDp * 1.6f * dpPx
                        dst.set(e.x - half, e.y - half, e.x + half, e.y + half)
                        bmpPaint.alpha = (a * 255f).roundToInt().coerceIn(0, 255)
                        canvas.drawBitmap(sprite, null, dst, bmpPaint)
                    }
                } else {
                    val a = (env * twinkle * (if (isDark) 0.65f else 0.52f) * alphaScale).coerceIn(0f, 1f)
                    if (a > 0.01f) {
                        fillPaint.color = argbWithAlpha((if (isDark) pal.midDark else pal.midLight).toArgb(), a)
                        canvas.drawCircle(e.x, e.y, e.radiusDp * dpPx, fillPaint)
                    }
                }
            }
        }

        // 2. Soft optical Gaussian sky blooms behind detonations
        for (b in blooms) {
            if (!b.active) continue
            val t = (b.age / b.duration).coerceIn(0f, 1f)
            val envelope = if (t < 0.12f) {
                t / 0.12f
            } else {
                val u = (t - 0.12f) / 0.88f
                (1f - u) * (1f - u) * (1f - u * 0.4f)
            }
            val a = (envelope * b.peakAlpha * (if (isDark) 1.0f else 0.55f) * alphaScale).coerceIn(0f, 1f)
            if (a <= 0.008f) continue
            val radius = b.maxRadius * (0.28f + 0.72f * (1f - (1f - t) * (1f - t)))
            val bloomBmp = FireworkGlowCache.getBloomBitmap(b.paletteIndex)
            dst.set(b.x - radius, b.y - radius, b.x + radius, b.y + radius)
            bmpPaint.alpha = (a * 255f).roundToInt().coerceIn(0, 255)
            canvas.drawBitmap(bloomBmp, null, dst, bmpPaint)

            if (t < 0.18f && isDark) {
                val hotA = ((1f - t / 0.18f) * 0.72f * alphaScale).coerceIn(0f, 1f)
                val halfCore = radius * 0.22f
                val coreBmp = FireworkGlowCache.getStarHaloBitmap(3)
                dst.set(b.x - halfCore, b.y - halfCore, b.x + halfCore, b.y + halfCore)
                bmpPaint.alpha = (hotA * 255f).roundToInt().coerceIn(0, 255)
                canvas.drawBitmap(coreBmp, null, dst, bmpPaint)
            }
        }

        // 3. Rising comet shells (delicate upward golden rocket streaks)
        for (s in shells) {
            if (!s.active || s.trailCount < 2) continue
            val pal = PyroPalettes[s.paletteIndex]
            val coreRgb = (if (isDark) pal.coreDark else pal.coreLight).toArgb()
            val tailRgb = (if (isDark) pal.tailDark else pal.tailLight).toArgb()
            val count = s.trailCount
            val oldestIdx = (s.trailHead - count + 1 + PYRO_TRAIL_LEN) % PYRO_TRAIL_LEN
            for (k in 0 until count - 1) {
                val i0 = (oldestIdx + k) % PYRO_TRAIL_LEN
                val i1 = (oldestIdx + k + 1) % PYRO_TRAIL_LEN
                val u = (k + 1).toFloat() / (count - 1).toFloat()
                linePaint.color = argbWithAlpha(if (u > 0.72f) coreRgb else tailRgb, u * u * 0.78f * alphaScale)
                linePaint.strokeWidth = (0.55f + u * 1.15f) * dpPx
                canvas.drawLine(s.trailX[i0], s.trailY[i0], s.trailX[i1], s.trailY[i1], linePaint)
            }
            val headBmp = FireworkGlowCache.getStarHaloBitmap(s.paletteIndex)
            val halfH = 5f * dpPx
            dst.set(s.x - halfH, s.y - halfH, s.x + halfH, s.y + halfH)
            bmpPaint.alpha = ((if (isDark) 0.72f else 0.45f) * alphaScale * 255f).roundToInt().coerceIn(0, 255)
            canvas.drawBitmap(headBmp, null, dst, bmpPaint)
            fillPaint.color = argbWithAlpha(if (isDark) 0xFFFFFEF8.toInt() else coreRgb, alphaScale)
            canvas.drawCircle(s.x, s.y, 1.4f * dpPx, fillPaint)
        }

        // 4. Tapered multi-segment 3D pyrotechnic spark trails + soft glowing star heads
        for (p in sparks) {
            if (!p.active) continue
            val lifeFrac = (p.age / p.maxLife).coerceIn(0f, 1f)
            val baseEnv = (1f - lifeFrac * lifeFrac).coerceIn(0f, 1f)
            val strobe = if (p.strobeFreq > 0f && lifeFrac > 0.34f) {
                val flick = 0.25f + 0.75f * abs(sin(timeSec * p.strobeFreq + p.strobePhase))
                val w = ((lifeFrac - 0.34f) / 0.24f).coerceIn(0f, 1f)
                1f - w + w * flick
            } else 1f

            val sparkAlpha = (baseEnv * strobe * p.depthScale * alphaBoost).coerceIn(0f, 1f)
            if (sparkAlpha <= 0.015f) continue

            val pal = PyroPalettes[p.paletteIndex]
            val coreRgb = (if (isDark) pal.coreDark else pal.coreLight).toArgb()
            val midRgb = (if (isDark) pal.midDark else pal.midLight).toArgb()
            val tailRgb = (if (isDark) pal.tailDark else pal.tailLight).toArgb()

            if (p.isGlitter) {
                val r = (p.widthDp * (0.6f + 0.5f * (1f - lifeFrac))) * dpPx
                fillPaint.color = argbWithAlpha(midRgb, sparkAlpha * 0.92f)
                canvas.drawCircle(p.x, p.y, r, fillPaint)
                continue
            }

            val count = p.trailCount
            if (count >= 1) {
                val oldestIdx = (p.trailHead - count + 1 + PYRO_TRAIL_LEN) % PYRO_TRAIL_LEN
                val totalSegs = count
                for (k in 0 until totalSegs) {
                    val i0 = (oldestIdx + k) % PYRO_TRAIL_LEN
                    val x0 = p.trailX[i0]
                    val y0 = p.trailY[i0]
                    val x1: Float
                    val y1: Float
                    if (k < count - 1) {
                        val i1 = (oldestIdx + k + 1) % PYRO_TRAIL_LEN
                        x1 = p.trailX[i1]
                        y1 = p.trailY[i1]
                    } else {
                        x1 = p.x
                        y1 = p.y
                    }
                    if (abs(x1 - x0) + abs(y1 - y0) < 0.25f) continue

                    val u = (k + 1).toFloat() / totalSegs.toFloat()
                    val segRgb = when {
                        u > 0.78f && lifeFrac < 0.65f -> coreRgb
                        u > 0.36f -> midRgb
                        else -> tailRgb
                    }
                    val segAlpha = (sparkAlpha * (0.10f + 0.86f * u * u)).coerceIn(0f, 1f)
                    val segWidth = (p.widthDp * (0.24f + 0.86f * u) * (1f - lifeFrac * 0.38f)).coerceAtLeast(0.32f) * dpPx

                    if (isDark && k == totalSegs - 1 && sparkAlpha > 0.24f) {
                        linePaint.color = argbWithAlpha(midRgb, (segAlpha * 0.28f).coerceIn(0f, 0.38f))
                        linePaint.strokeWidth = segWidth * 2.5f
                        canvas.drawLine(x0, y0, x1, y1, linePaint)
                    }

                    linePaint.color = argbWithAlpha(segRgb, segAlpha)
                    linePaint.strokeWidth = segWidth
                    canvas.drawLine(x0, y0, x1, y1, linePaint)
                }
            }

            if (sparkAlpha > 0.14f) {
                if (sparkAlpha > 0.24f) {
                    val headHaloR = (p.widthDp * (3.6f + 2.2f * (1f - lifeFrac))) * dpPx
                    val haloBmp = FireworkGlowCache.getStarHaloBitmap(p.paletteIndex)
                    dst.set(p.x - headHaloR, p.y - headHaloR, p.x + headHaloR, p.y + headHaloR)
                    bmpPaint.alpha = ((sparkAlpha * (if (isDark) 0.50f else 0.22f)).coerceIn(0f, 1f) * 255f).roundToInt()
                    canvas.drawBitmap(haloBmp, null, dst, bmpPaint)
                }
                fillPaint.color = argbWithAlpha(coreRgb, (sparkAlpha * 0.96f).coerceIn(0f, 1f))
                val r = (p.widthDp * 0.78f * (1f - lifeFrac * 0.32f)).coerceAtLeast(0.55f) * dpPx
                canvas.drawCircle(p.x, p.y, r, fillPaint)
            }
        }
    }
}
