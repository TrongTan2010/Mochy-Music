// HolidayOverlaySurface.kt — Dedicated off-UI-thread hardware SurfaceView for holiday fireworks & seasonal particles.
// Mirrors Mochy's native OverlaySurface so 90fps holiday overlays NEVER invalidate the Compose window,
// NEVER trigger glassRoot re-recordings, and add 0.0ms to app scrolling frame times.

package com.mochyy.mochymusic.ui.holiday

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.view.Choreographer
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import androidx.annotation.RequiresApi
import androidx.compose.ui.geometry.Offset
import com.mochyy.mochymusic.constants.BlurQuality
import com.mochyy.mochymusic.ui.component.DefaultBlurQuality
import timber.log.Timber
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

@SuppressLint("ViewConstructor")
@RequiresApi(Build.VERSION_CODES.O)
internal class HolidayOverlaySurface(context: Context) : SurfaceView(context), SurfaceHolder.Callback {

    private val density = resources.displayMetrics.density
    // Render overlay at capped density (~1.65x = ~3x fewer GPU fill pixels on 3x phones while looking crisp)
    private val sharpness = (MaxDensity / density).coerceAtMost(1f)
    private val dpPx = density

    private val surfaceLock = Any()
    private val stateLock = Any()

    private var thread: HandlerThread? = null
    private var handler: Handler? = null
    @Volatile private var ready = false
    @Volatile private var ticking = false

    // Simulation state guarded by stateLock
    private val pool = Array(SURFACE_VECTOR_POOL_SIZE) { VectorParticle() }
    private val pyroEngine = RealisticFireworkEngine()
    private var activeHoliday: Holiday = Holiday.NONE
    private var intensity: HolidayIntensity = HolidayIntensity.FESTIVE
    private var isDark: Boolean = true
    private var paused: Boolean = false
    private var overlayAlpha: Float = 1f
    private var atlas: HolidayVectorSpriteAtlas? = null
    private var ambientInitializedFor: Int = -1
    private var nextFireworkMs: Long = 0L
    private var simTimeSec: Float = 0f

    // Reused native drawing helpers (zero per-frame GC)
    private val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val spriteMatrix = Matrix()

    init {
        setZOrderOnTop(true)
        holder.setFormat(PixelFormat.TRANSLUCENT)
        holder.addCallback(this)
        isClickable = false
        isFocusable = false
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }

    fun configure(
        holiday: Holiday,
        intensity: HolidayIntensity,
        isDark: Boolean,
        atlas: HolidayVectorSpriteAtlas?,
    ) {
        synchronized(stateLock) {
            val changed = this.activeHoliday != holiday || this.intensity != intensity
            this.activeHoliday = holiday
            this.intensity = intensity
            this.isDark = isDark
            this.atlas = atlas
            if (holiday == Holiday.NONE) {
                for (p in pool) if (!p.isBurst) p.active = false
            }
            if (changed) {
                ambientInitializedFor = -1
            }
        }
        wake()
    }

    fun setOverlayVisibility(paused: Boolean, alpha: Float) {
        val wasPaused: Boolean
        synchronized(stateLock) {
            wasPaused = this.paused
            this.paused = paused
            this.overlayAlpha = alpha.coerceIn(0f, 1f)
        }
        if (paused) {
            if (!wasPaused || alpha <= 0.01f) clearSurfaceOnce()
        } else {
            wake()
        }
    }

    fun postTapSpark(pos: Offset, forTet: Boolean) {
        synchronized(stateLock) {
            if (paused || overlayAlpha <= 0.02f) return
            pyroEngine.spawnTapBurst(pos, dpPx, forTet = forTet)
        }
        wake()
    }

    fun postBurst(event: HolidayBurstEvent) {
        synchronized(stateLock) {
            if (paused || event.holiday == Holiday.NONE) return
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return
            val origin = event.origin ?: Offset(w * 0.5f, h * 0.28f)
            if (event.holiday == Holiday.NEW_YEAR || event.holiday == Holiday.TET) {
                val isTet = event.holiday == Holiday.TET
                val burstCount = if (isTet) 2 else if (event.count >= 30) 3 else 2
                for (b in 0 until burstCount) {
                    val bx = if (b == 0 && event.origin != null) origin.x else w * (0.20f + Random.nextFloat() * 0.60f)
                    val by = if (b == 0 && event.origin != null) origin.y else h * (0.14f + Random.nextFloat() * 0.24f)
                    val style = when (b % 3) {
                        0 -> PyroShellStyle.KAMURO_WILLOW
                        1 -> PyroShellStyle.PEONY_PISTIL
                        else -> PyroShellStyle.GLITTER_STROBE
                    }
                    pyroEngine.detonateShell(
                        cx = bx,
                        cy = by,
                        dpPx = dpPx,
                        style = style,
                        paletteIndex = if (isTet && b % 2 == 1) 2 else 0,
                        secondaryPaletteIndex = if (b % 2 == 0) 3 else 1,
                        burstScale = if (b == 0) 1.05f else 0.86f,
                    )
                }
                if (event.holiday == Holiday.NEW_YEAR) {
                    wake()
                    return
                }
            }
            val iconCount = event.holiday.vectorDrawableResIds().size.coerceAtLeast(1)
            var spawned = 0
            for (p in pool) {
                if (spawned >= event.count) break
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
        }
        wake()
    }

    fun wake() {
        val h = handler ?: return
        h.post { if (ready && !ticking) startLoop() }
    }

    private fun clearSurfaceOnce() {
        val h = handler ?: return
        h.post {
            synchronized(surfaceLock) {
                val s = holder.surface
                if (ready && s.isValid) {
                    runCatching {
                        val c = s.lockHardwareCanvas()
                        try {
                            c.drawColor(0, PorterDuff.Mode.CLEAR)
                        } finally {
                            s.unlockCanvasAndPost(c)
                        }
                    }
                }
            }
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0) {
            holder.setFixedSize((w * sharpness).roundToInt().coerceAtLeast(1), (h * sharpness).roundToInt().coerceAtLeast(1))
        }
    }

    override fun surfaceCreated(holder: SurfaceHolder) = Unit

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        ready = true
        // Opt out of SurfaceFlinger frame-rate voting so this translucent overlay never drops 90Hz/120Hz to 60Hz
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                holder.surface.setFrameRate(
                    0f,
                    Surface.FRAME_RATE_COMPATIBILITY_DEFAULT,
                    Surface.CHANGE_FRAME_RATE_ONLY_IF_SEAMLESS,
                )
            }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                holder.surface.setFrameRate(0f, Surface.FRAME_RATE_COMPATIBILITY_DEFAULT)
            }
        }
        if (thread == null) {
            thread = HandlerThread("HolidayFX").also {
                it.start()
                handler = Handler(it.looper)
            }
        }
        wake()
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        synchronized(surfaceLock) { ready = false }
        thread?.quitSafely()
        thread = null
        handler = null
        ticking = false
    }

    // ---- dedicated HolidayFX HandlerThread loop ----

    private var lastFrameNs = 0L
    private val nextFrame = Choreographer.FrameCallback { now -> onVsync(now) }

    private fun startLoop() {
        ticking = true
        lastFrameNs = 0L
        Choreographer.getInstance().postFrameCallback(nextFrame)
    }

    private fun onVsync(nowNs: Long) {
        if (!ready) {
            ticking = false
            return
        }
        val minStepNs = synchronized(stateLock) {
            if (paused || overlayAlpha <= 0.01f) {
                ticking = false
                clearSurfaceOnce()
                return
            }
            if (activeHoliday == Holiday.NEW_YEAR || pyroEngine.hasActiveEffects()) {
                FireworkMinStepNs
            } else {
                AmbientMinStepNs
            }
        }
        if (lastFrameNs != 0L && nowNs - lastFrameNs < minStepNs) {
            Choreographer.getInstance().postFrameCallback(nextFrame)
            return
        }
        val dt = if (lastFrameNs == 0L) 0.016f else ((nowNs - lastFrameNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
        lastFrameNs = nowNs

        val keepRunning = renderFrame(nowNs, dt)
        if (keepRunning) {
            Choreographer.getInstance().postFrameCallback(nextFrame)
        } else {
            ticking = false
        }
    }

    private fun renderFrame(nowNs: Long, dt: Float): Boolean = synchronized(surfaceLock) {
        val surface = holder.surface
        if (!ready || !surface.isValid) return false
        var keepRunning = false
        try {
            val canvas = surface.lockHardwareCanvas()
            try {
                canvas.drawColor(0, PorterDuff.Mode.CLEAR)
                val fullW = canvas.width / sharpness
                val fullH = canvas.height / sharpness
                if (fullW > 1f && fullH > 1f) {
                    canvas.save()
                    canvas.scale(sharpness, sharpness)
                    synchronized(stateLock) {
                        keepRunning = stepAndDrawLocked(canvas, nowNs, dt, fullW, fullH)
                    }
                    canvas.restore()
                }
            } finally {
                surface.unlockCanvasAndPost(canvas)
            }
        } catch (e: RuntimeException) {
            Timber.tag("HolidaySurface").w(e, "Lost holiday overlay surface")
            return false
        }
        return keepRunning
    }

    private fun stepAndDrawLocked(
        canvas: Canvas,
        nowNs: Long,
        dt: Float,
        w: Float,
        h: Float,
    ): Boolean {
        if (paused || overlayAlpha <= 0.01f) return false

        val holiday = activeHoliday
        val curIntensity = intensity
        val iconCount = holiday.vectorDrawableResIds().size
        val initKey = holiday.ordinal * 8 + curIntensity.ordinal
        val deviceTierScale = if (holiday == Holiday.TET) {
            if (DefaultBlurQuality == BlurQuality.LOW) 0.90f else 1.0f
        } else {
            if (DefaultBlurQuality == BlurQuality.LOW) 0.72f else 1.0f
        }

        if (holiday != Holiday.NONE && ambientInitializedFor != initKey) {
            ambientInitializedFor = initKey
            if (holiday == Holiday.NEW_YEAR) {
                for (p in pool) if (!p.isBurst) p.active = false
                pyroEngine.initAmbientEmbers(w, h, dpPx)
                pyroEngine.detonateShell(
                    cx = w * 0.68f,
                    cy = h * 0.19f,
                    dpPx = dpPx,
                    style = PyroShellStyle.KAMURO_WILLOW,
                    paletteIndex = 0,
                    secondaryPaletteIndex = 3,
                    burstScale = 1.05f,
                )
                pyroEngine.launchSkyShell(
                    width = w,
                    height = h,
                    dpPx = dpPx,
                    targetX = w * 0.28f,
                    targetY = h * 0.23f,
                    style = PyroShellStyle.PEONY_PISTIL,
                    burstScale = 0.90f,
                )
                nextFireworkMs = nowNs / 1_000_000L + 1600L
            } else {
                val cap = (holiday.maxParticles * curIntensity.particleScale * deviceTierScale)
                    .roundToInt()
                    .coerceIn(6, if (holiday == Holiday.TET) 96 else 22)
                for (i in 0 until SURFACE_VECTOR_POOL_SIZE) {
                    if (i < cap && !pool[i].isBurst) {
                        spawnVectorAmbient(pool[i], holiday, iconCount, w, h, dpPx, initialSpread = true, compactStage = false)
                    } else if (!pool[i].isBurst) {
                        pool[i].active = false
                    }
                }
            }
        }

        val nowMs = nowNs / 1_000_000L
        if (holiday == Holiday.NEW_YEAR && nowMs >= nextFireworkMs) {
            val baseDelay = if (DefaultBlurQuality == BlurQuality.LOW) 1850L else 1450L
            nextFireworkMs = nowMs + baseDelay + Random.nextLong(1000L)
            pyroEngine.launchSkyShell(width = w, height = h, dpPx = dpPx)
            if (Random.nextFloat() < 0.26f && DefaultBlurQuality != BlurQuality.LOW) {
                pyroEngine.launchSkyShell(
                    width = w,
                    height = h,
                    dpPx = dpPx,
                    burstScale = 0.72f + Random.nextFloat() * 0.20f,
                )
            }
        }

        if (holiday == Holiday.NEW_YEAR || pyroEngine.hasActiveEffects()) {
            pyroEngine.step(
                dt = dt,
                width = w,
                height = h,
                dpPx = dpPx,
                ambientActive = holiday == Holiday.NEW_YEAR,
            )
        }

        simTimeSec = (simTimeSec + dt) % 628.3185f
        val timeSec = simTimeSec
        val tetWindPx = (sin(timeSec * 0.34f) * 26f + sin(timeSec * 0.89f + 1.5f) * 12f) * dpPx

        var anyVectorActive = false
        for (p in pool) {
            if (!p.active) continue
            p.life += dt
            if (p.isBurst) {
                if (p.life >= p.maxLife) {
                    p.active = false
                    continue
                }
                anyVectorActive = true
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
                val expired = (isTetDust || p.holidayOrdinal == Holiday.VALENTINE.ordinal) && p.life >= p.maxLife
                val offscreen = p.x < -p.size * 2.5f || p.x > w + p.size * 2.5f ||
                    p.y < -p.size * 2.5f || p.y > h + p.size * 2.5f
                if (expired || offscreen) {
                    if (holiday != Holiday.NONE && p.holidayOrdinal == holiday.ordinal) {
                        spawnVectorAmbient(p, holiday, iconCount, w, h, dpPx, initialSpread = false, compactStage = false)
                        anyVectorActive = true
                    } else {
                        p.active = false
                    }
                } else {
                    anyVectorActive = true
                }
            }
        }

        // Draw seasonal vector/Path flora sprites (Tet, Valentine, Mid-Autumn, Halloween)
        val curAtlas = atlas
        if (curAtlas != null && curAtlas.rawIcons.isNotEmpty() && anyVectorActive) {
            val sharp = curAtlas.rawIcons
            val blurred = curAtlas.rawBlurredIcons
            for (p in pool) {
                if (!p.active) continue
                if (p.holidayOrdinal != holiday.ordinal && !p.isBurst) continue
                val lifeAlpha = when {
                    p.isBurst -> (1f - (p.life / p.maxLife)).coerceIn(0f, 1f)
                    (p.holidayOrdinal == Holiday.TET.ordinal && p.iconIndex == 5) ||
                        p.holidayOrdinal == Holiday.VALENTINE.ordinal -> smoothFadeInOut(p.life / p.maxLife)
                    p.holidayOrdinal == Holiday.TET.ordinal && h > 0f && p.y < h * 0.08f ->
                        ((p.y + p.size) / (h * 0.08f + p.size)).coerceIn(0f, 1f)
                    else -> 1f
                }
                val bottomFade = if (!p.isBurst && h > 0f && p.y > h * 0.86f) {
                    (1f - (p.y - h * 0.86f) / (h * 0.16f)).coerceIn(0.20f, 1f)
                } else 1f
                val alpha = (p.baseAlpha * lifeAlpha * bottomFade * overlayAlpha).coerceIn(0f, 1f)
                if (alpha <= 0.01f) continue

                val useBlurred = p.holidayOrdinal == Holiday.TET.ordinal && !p.isBurst && p.depth == 0 && blurred.isNotEmpty()
                val source = if (useBlurred) blurred else sharp
                val bmp: Bitmap = source[p.iconIndex % source.size]
                drawNativeSprite(canvas, bmp, p, alpha, timeSec)
            }
        }

        // Draw 3D pyrotechnic fireworks (New Year sky show + tap bursts on New Year & Tet)
        if (holiday == Holiday.NEW_YEAR || pyroEngine.hasActiveEffects()) {
            pyroEngine.drawNative(
                canvas = canvas,
                dpPx = dpPx,
                isDark = isDark,
                drawAmbientEmbers = holiday == Holiday.NEW_YEAR,
                alphaScale = overlayAlpha,
            )
        }

        return holiday != Holiday.NONE || anyVectorActive || pyroEngine.hasActiveEffects()
    }

    private fun drawNativeSprite(
        canvas: Canvas,
        bmp: Bitmap,
        p: VectorParticle,
        alpha: Float,
        timeSec: Float,
    ) {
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
                    2, 3, 4 -> {
                        scaleX = 0.72f + 0.28f * abs(sin(timeSec * 1.75f + p.phase))
                        scaleY = 0.34f + 0.66f * abs(cos(timeSec * 2.25f + p.phase))
                        rotDeg = p.angle + sin(timeSec * 1.70f + p.phase) * 24f
                    }
                    5 -> {
                        val twinkle = 0.56f + 0.44f * abs(sin(timeSec * 2.1f + p.phase))
                        scaleX = twinkle
                        scaleY = twinkle
                    }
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
        }
        val bw = bmp.width.coerceAtLeast(1).toFloat()
        val bh = bmp.height.coerceAtLeast(1).toFloat()
        val fitScale = p.size / bw
        spriteMatrix.reset()
        spriteMatrix.postTranslate(-bw * 0.5f, -bh * 0.5f)
        spriteMatrix.postScale(fitScale * scaleX, fitScale * scaleY)
        if (rotDeg != 0f) spriteMatrix.postRotate(rotDeg)
        spriteMatrix.postTranslate(p.x, p.y)
        bmpPaint.alpha = (alpha * 255f).roundToInt().coerceIn(0, 255)
        canvas.drawBitmap(bmp, spriteMatrix, bmpPaint)
    }

    private companion object {
        const val SURFACE_VECTOR_POOL_SIZE = 136
        // 1.65x caps full-screen SurfaceView pixels (~3x less GPU fill on 3x Redmi panels) while staying crisp
        const val MaxDensity = 1.65f
        // Native 90Hz pacing (~9.8ms) for fireworks; clean 45fps divisor (~20.5ms) for calm floating petals
        const val FireworkMinStepNs = 9_800_000L
        const val AmbientMinStepNs = 20_500_000L
    }
}
