// HolidaySecrets.kt — Lightweight, battery-friendly pure-Canvas holiday Easter eggs for Mochy Music.

package com.mochyy.mochymusic.ui.holiday

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint as AndroidPaint
import android.graphics.Path as AndroidPath
import android.graphics.RadialGradient as AndroidRadialGradient
import android.graphics.Shader
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.mochyy.mochymusic.LocalAppContentObscured
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.constants.HolidayBackdropDisabledKey
import com.mochyy.mochymusic.constants.HolidayDisabledKey
import com.mochyy.mochymusic.constants.HolidayIntensityKey
import com.mochyy.mochymusic.ui.component.HapticCue
import com.mochyy.mochymusic.ui.component.MochyHaptics
import com.mochyy.mochymusic.ui.component.PopupSheetState
import com.mochyy.mochymusic.ui.component.TopToaster
import com.mochyy.mochymusic.ui.component.damageBoundary
import com.mochyy.mochymusic.ui.player.menu.MenuRowSurface
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.utils.dataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.Normalizer
import java.time.LocalDate
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

enum class Holiday(
    val viName: String,
    val enName: String,
    val dateHint: String,
    val badgeText: String,
    val viGreeting: String,
    val enGreeting: String,
    val maxParticles: Int,
    val accentColor: Color,
    val palette: List<Color>,
) {
    NONE(
        viName = "Ngày thường",
        enName = "Regular",
        dateHint = "",
        badgeText = "",
        viGreeting = "",
        enGreeting = "",
        maxParticles = 0,
        accentColor = Color.White,
        palette = emptyList(),
    ),
    CHRISTMAS(
        viName = "Giáng sinh",
        enName = "Christmas",
        dateHint = "20/12 – 26/12",
        badgeText = "Noel",
        viGreeting = "Mochy chúc bạn Giáng sinh ấm áp",
        enGreeting = "Mochy wishes you a cozy Christmas",
        maxParticles = 40,
        accentColor = Color(0xFFB3E5FC),
        palette = listOf(Color(0xFFFFFFFF), Color(0xFFE0F7FA), Color(0xFFB3E5FC)),
    ),
    NEW_YEAR(
        viName = "Năm mới",
        enName = "New Year",
        dateHint = "31/12 – 02/01",
        badgeText = "Happy New Year",
        viGreeting = "Chúc mừng năm mới cùng Mochy!",
        enGreeting = "Happy New Year from Mochy!",
        maxParticles = 45,
        accentColor = Color(0xFFFFD700),
        palette = listOf(Color(0xFFFFD700), Color(0xFFFF4081), Color(0xFF00E5FF), Color(0xFFFFFFFF)),
    ),
    TET(
        viName = "Tết Nguyên Đán",
        enName = "Lunar New Year",
        dateHint = "28 Tết – Mùng 5",
        badgeText = "Lì xì",
        viGreeting = "Chúc mừng năm mới — Nghe nhạc phát tài!",
        enGreeting = "Happy Lunar New Year — Good fortune ahead!",
        maxParticles = 35,
        accentColor = Color(0xFFFFD54F),
        palette = listOf(Color(0xFFFFD54F), Color(0xFFFFB300), Color(0xFFFF80AB), Color(0xFFFFCDD2), Color(0xFFD32F2F)),
    ),
    VALENTINE(
        viName = "Valentine",
        enName = "Valentine's Day",
        dateHint = "14/02",
        badgeText = "Love",
        viGreeting = "Chúc bạn một ngày Valentine ngọt ngào",
        enGreeting = "Happy Valentine's Day from Mochy",
        maxParticles = 30,
        accentColor = Color(0xFFFF4081),
        palette = listOf(Color(0xFFFF1744), Color(0xFFFF80AB), Color(0xFFF8BBD0)),
    ),
    MID_AUTUMN(
        viName = "Trung Thu",
        enName = "Mid-Autumn",
        dateHint = "13/08 – 16/08 ÂL",
        badgeText = "Trung Thu",
        viGreeting = "Phá cỗ nghe nhạc cùng Mochy nhé!",
        enGreeting = "Happy Mid-Autumn Festival with Mochy!",
        maxParticles = 25,
        accentColor = Color(0xFFFFAB00),
        palette = listOf(Color(0xFFFFAB00), Color(0xFFFF6D00), Color(0xFFFFF59D)),
    ),
    HALLOWEEN(
        viName = "Halloween",
        enName = "Halloween",
        dateHint = "30/10 – 31/10",
        badgeText = "Trick or Beat",
        viGreeting = "Trick or Beat? Nghe nhạc xuyên màn đêm!",
        enGreeting = "Trick or Beat? Spooky vibes on Mochy!",
        maxParticles = 28,
        accentColor = Color(0xFFFF6F00),
        palette = listOf(Color(0xFFFF6F00), Color(0xFF7C4DFF), Color(0xFFB388FF), Color(0xFFFF9E40)),
    );

    fun localizedName(vi: Boolean): String = if (vi) viName else enName
    fun localizedGreeting(vi: Boolean): String = if (vi) viGreeting else enGreeting

    companion object {
        val selectable: List<Holiday> = listOf(CHRISTMAS, NEW_YEAR, TET, VALENTINE, MID_AUTUMN, HALLOWEEN)
    }
}

enum class HolidayIntensity(
    val viLabel: String,
    val enLabel: String,
    val canopyAlpha: Float,
    val heroTintAlpha: Float,
    val particleScale: Float,
) {
    SUBTLE("Nhẹ", "Subtle", canopyAlpha = 0.50f, heroTintAlpha = 0.16f, particleScale = 0.48f),
    BALANCED("Vừa", "Balanced", canopyAlpha = 0.78f, heroTintAlpha = 0.24f, particleScale = 0.72f),
    FESTIVE("Rực rỡ", "Festive", canopyAlpha = 0.94f, heroTintAlpha = 0.34f, particleScale = 1.0f);

    fun label(vi: Boolean): String = if (vi) viLabel else enLabel

    companion object {
        fun fromOrdinal(raw: Int?): HolidayIntensity = entries.getOrElse(raw ?: BALANCED.ordinal) { BALANCED }
    }
}

sealed interface HolidayMode {
    data object Auto : HolidayMode
    data object Off : HolidayMode
    data class Force(val holiday: Holiday) : HolidayMode
}

sealed interface SearchHolidayTrigger {
    data object OpenSheet : SearchHolidayTrigger
    data class Burst(val holiday: Holiday) : SearchHolidayTrigger
    data object BurstRandom : SearchHolidayTrigger
}

/**
 * Pure Kotlin holiday date & secret-keyword resolver (zero Android dependencies for fast unit testing).
 */
object HolidayResolver {
    // 1st day of Lunar New Year (Mùng 1 Tết) for 2025–2035
    private val TetDates: Map<Int, LocalDate> = mapOf(
        2025 to LocalDate.of(2025, 1, 29),
        2026 to LocalDate.of(2026, 2, 17),
        2027 to LocalDate.of(2027, 2, 6),
        2028 to LocalDate.of(2028, 1, 26),
        2029 to LocalDate.of(2029, 2, 13),
        2030 to LocalDate.of(2030, 2, 3),
        2031 to LocalDate.of(2031, 1, 23),
        2032 to LocalDate.of(2032, 2, 11),
        2033 to LocalDate.of(2033, 1, 31),
        2034 to LocalDate.of(2034, 2, 19),
        2035 to LocalDate.of(2035, 2, 8),
    )

    // 15th day of 8th lunar month (Rằm Trung Thu) for 2025–2035
    private val MidAutumnDates: Map<Int, LocalDate> = mapOf(
        2025 to LocalDate.of(2025, 10, 6),
        2026 to LocalDate.of(2026, 9, 25),
        2027 to LocalDate.of(2027, 9, 15),
        2028 to LocalDate.of(2028, 10, 3),
        2029 to LocalDate.of(2029, 9, 22),
        2030 to LocalDate.of(2030, 9, 12),
        2031 to LocalDate.of(2031, 10, 1),
        2032 to LocalDate.of(2032, 9, 19),
        2033 to LocalDate.of(2033, 9, 8),
        2034 to LocalDate.of(2034, 9, 27),
        2035 to LocalDate.of(2035, 9, 16),
    )

    fun tetDate(year: Int): LocalDate? = TetDates[year]

    fun midAutumnDate(year: Int): LocalDate? = MidAutumnDates[year]

    fun detectByDate(today: LocalDate = LocalDate.now()): Holiday {
        val month = today.monthValue
        val day = today.dayOfMonth

        // 1. New Year: Dec 31 – Jan 2
        if ((month == 12 && day == 31) || (month == 1 && day in 1..2)) {
            return Holiday.NEW_YEAR
        }
        // 2. Christmas: Dec 20 – Dec 26
        if (month == 12 && day in 20..26) {
            return Holiday.CHRISTMAS
        }
        // 3. Tết Nguyên Đán: 28 Tết .. Mùng 5 (tetDate - 2 .. tetDate + 4)
        for (yearOffset in -1..1) {
            val tet = TetDates[today.year + yearOffset] ?: continue
            val start = tet.minusDays(2)
            val end = tet.plusDays(4)
            if (!today.isBefore(start) && !today.isAfter(end)) {
                return Holiday.TET
            }
        }
        // 4. Valentine: Feb 14
        if (month == 2 && day == 14) {
            return Holiday.VALENTINE
        }
        // 5. Mid-Autumn: 13/08 – 16/08 ÂL (midAutumnDate - 2 .. midAutumnDate + 1)
        val midAutumn = MidAutumnDates[today.year]
        if (midAutumn != null) {
            val start = midAutumn.minusDays(2)
            val end = midAutumn.plusDays(1)
            if (!today.isBefore(start) && !today.isAfter(end)) {
                return Holiday.MID_AUTUMN
            }
        }
        // 6. Halloween: Oct 30 – Oct 31
        if (month == 10 && day in 30..31) {
            return Holiday.HALLOWEEN
        }
        return Holiday.NONE
    }

    fun resolve(mode: HolidayMode, today: LocalDate = LocalDate.now()): Holiday = when (mode) {
        HolidayMode.Off -> Holiday.NONE
        is HolidayMode.Force -> mode.holiday
        HolidayMode.Auto -> detectByDate(today)
    }

    private val diacriticsRegex = Regex("\\p{InCombiningDiacriticalMarks}+")
    private val whitespaceRegex = Regex("\\s+")

    internal fun normalizeKeyword(input: String): String {
        val decomposed = Normalizer.normalize(input.trim().lowercase(Locale.ROOT), Normalizer.Form.NFD)
        return diacriticsRegex.replace(decomposed, "")
            .replace('đ', 'd')
            .replace('Đ', 'd')
            .replace(whitespaceRegex, " ")
            .trim()
    }

    private fun hasWordOrPhrase(normalized: String, phrase: String): Boolean {
        if (normalized == phrase) return true
        val escaped = Regex.escape(phrase)
        return Regex("(^|[^a-z0-9])$escaped($|[^a-z0-9])").containsMatchIn(normalized)
    }

    fun matchSearchKeyword(rawQuery: String): SearchHolidayTrigger? {
        val raw = rawQuery.trim().lowercase(Locale.ROOT)
        if (raw == "/holiday" || raw == "mochy://holiday" || raw == "/le" || raw == "/secrets") {
            return SearchHolidayTrigger.OpenSheet
        }
        val norm = normalizeKeyword(rawQuery)
        if (norm.isBlank()) return null

        val christmasWords = listOf("noel", "giang sinh", "santa", "jingle")
        if (christmasWords.any { hasWordOrPhrase(norm, it) }) return SearchHolidayTrigger.Burst(Holiday.CHRISTMAS)

        val newYearWords = listOf("happy new year", "phao hoa", "2026", "2027")
        if (newYearWords.any { hasWordOrPhrase(norm, it) }) return SearchHolidayTrigger.Burst(Holiday.NEW_YEAR)

        val tetWords = listOf("tet", "li xi", "chuc mung nam moi", "hoa mai")
        if (tetWords.any { hasWordOrPhrase(norm, it) }) return SearchHolidayTrigger.Burst(Holiday.TET)

        val valentineWords = listOf("valentine", "love", "14/2")
        if (valentineWords.any { hasWordOrPhrase(norm, it) }) return SearchHolidayTrigger.Burst(Holiday.VALENTINE)

        val midAutumnWords = listOf("trung thu", "den long", "chi hang")
        if (midAutumnWords.any { hasWordOrPhrase(norm, it) }) return SearchHolidayTrigger.Burst(Holiday.MID_AUTUMN)

        val halloweenWords = listOf("halloween", "boo", "trick or treat")
        if (halloweenWords.any { hasWordOrPhrase(norm, it) }) return SearchHolidayTrigger.Burst(Holiday.HALLOWEEN)

        if (hasWordOrPhrase(norm, "mochy magic") || hasWordOrPhrase(norm, "secret")) {
            return SearchHolidayTrigger.BurstRandom
        }
        return null
    }
}

internal data class HolidayBurstEvent(
    val holiday: Holiday,
    val count: Int,
    val origin: Offset?,
)

object HolidayEngine {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _mode = MutableStateFlow<HolidayMode>(HolidayMode.Auto)
    val mode: StateFlow<HolidayMode> = _mode.asStateFlow()

    private val _backdropEnabled = MutableStateFlow(true)
    val backdropEnabled: StateFlow<Boolean> = _backdropEnabled.asStateFlow()

    private val _intensity = MutableStateFlow(HolidayIntensity.BALANCED)
    val intensity: StateFlow<HolidayIntensity> = _intensity.asStateFlow()

    private val _logoPulseAtMs = MutableStateFlow(0L)
    val logoPulseAtMs: StateFlow<Long> = _logoPulseAtMs.asStateFlow()

    private val _temporaryHoliday = MutableStateFlow<Holiday>(Holiday.NONE)
    private var temporaryJob: Job? = null

    val effectiveHoliday: StateFlow<Holiday> = combine(_mode, _temporaryHoliday) { mode, temp ->
        val resolved = HolidayResolver.resolve(mode)
        if (resolved != Holiday.NONE) resolved else temp
    }.stateIn(scope, SharingStarted.Eagerly, HolidayResolver.detectByDate())

    internal val bursts = MutableSharedFlow<HolidayBurstEvent>(extraBufferCapacity = 8)

    private var initialized = false
    private var greetedThisSession = false
    private var logoTapCount = 0
    private var logoFirstTapMs = 0L
    private var heartTapCount = 0
    private var heartFirstTapMs = 0L

    fun init(context: Context) {
        if (initialized) return
        initialized = true
        val appContext = context.applicationContext
        scope.launch(Dispatchers.IO) {
            val prefs = runCatching { appContext.dataStore.data.first() }.getOrNull()
            val disabled = prefs?.get(HolidayDisabledKey) == true
            val backdropDisabled = prefs?.get(HolidayBackdropDisabledKey) == true
            val intensityRaw = prefs?.get(HolidayIntensityKey)
            if (disabled && _mode.value == HolidayMode.Auto) {
                _mode.value = HolidayMode.Off
            }
            _backdropEnabled.value = !backdropDisabled
            _intensity.value = HolidayIntensity.fromOrdinal(intensityRaw)
        }
    }

    fun setIntensity(context: Context, level: HolidayIntensity) {
        _intensity.value = level
        val appContext = context.applicationContext
        scope.launch(Dispatchers.IO) {
            runCatching {
                appContext.dataStore.edit { prefs ->
                    prefs[HolidayIntensityKey] = level.ordinal
                }
            }
        }
    }

    fun setBackdropEnabled(context: Context, enabled: Boolean) {
        _backdropEnabled.value = enabled
        val appContext = context.applicationContext
        scope.launch(Dispatchers.IO) {
            runCatching {
                appContext.dataStore.edit { prefs ->
                    prefs[HolidayBackdropDisabledKey] = !enabled
                }
            }
        }
    }

    fun isBackdropActive(): Boolean = effectiveHoliday.value != Holiday.NONE && _backdropEnabled.value

    fun setMode(context: Context, newMode: HolidayMode) {
        _mode.value = newMode
        if (newMode != HolidayMode.Auto) {
            temporaryJob?.cancel()
            _temporaryHoliday.value = Holiday.NONE
        }
        val appContext = context.applicationContext
        // Persist only Off to DataStore so Force cleanly resets to Auto on next launch
        if (newMode is HolidayMode.Off || newMode is HolidayMode.Auto) {
            scope.launch(Dispatchers.IO) {
                runCatching {
                    appContext.dataStore.edit { prefs ->
                        prefs[HolidayDisabledKey] = (newMode is HolidayMode.Off)
                    }
                }
            }
        }
    }

    fun greetIfHolidayOnce() {
        if (greetedThisSession) return
        val active = effectiveHoliday.value
        if (active == Holiday.NONE) return
        greetedThisSession = true
        showHolidayToast(active)
    }

    fun fireBurst(
        holiday: Holiday,
        count: Int = 36,
        origin: Offset? = null,
        temporarySec: Long = 0L,
        showToast: Boolean = false,
    ) {
        if (holiday == Holiday.NONE) return
        if (temporarySec > 0L && HolidayResolver.resolve(_mode.value) == Holiday.NONE) {
            temporaryJob?.cancel()
            _temporaryHoliday.value = holiday
            temporaryJob = scope.launch {
                delay(temporarySec * 1000L)
                _temporaryHoliday.value = Holiday.NONE
            }
        }
        bursts.tryEmit(HolidayBurstEvent(holiday, count.coerceIn(8, 45), origin))
        if (showToast) showHolidayToast(holiday)
    }

    fun onLogoTapped(haptics: MochyHaptics? = null) {
        val now = SystemClock.uptimeMillis()
        _logoPulseAtMs.value = now
        if (now - logoFirstTapMs > 3000L) {
            logoFirstTapMs = now
            logoTapCount = 1
            return
        }
        logoTapCount++
        if (logoTapCount >= 7) {
            logoTapCount = 0
            logoFirstTapMs = 0L
            val active = HolidayResolver.resolve(_mode.value)
            val chosen = if (active != Holiday.NONE) active else Holiday.selectable.random()
            haptics?.play(if (chosen == Holiday.NEW_YEAR) HapticCue.LONG_PRESS else HapticCue.CONFIRM)
            fireBurst(
                holiday = chosen,
                count = 40,
                origin = null,
                temporarySec = if (active == Holiday.NONE) 8L else 0L,
                showToast = true,
            )
        }
    }

    fun onHeartTapped(origin: Offset? = null) {
        val now = SystemClock.uptimeMillis()
        if (now - heartFirstTapMs > 2000L) {
            heartFirstTapMs = now
            heartTapCount = 1
            return
        }
        heartTapCount++
        if (heartTapCount >= 5) {
            heartTapCount = 0
            heartFirstTapMs = 0L
            val active = effectiveHoliday.value.takeIf { it != Holiday.NONE } ?: Holiday.VALENTINE
            fireBurst(holiday = active, count = 20, origin = origin, temporarySec = if (effectiveHoliday.value == Holiday.NONE) 4L else 0L, showToast = false)
        }
    }

    fun triggerSearchSecret(trigger: SearchHolidayTrigger) {
        when (trigger) {
            SearchHolidayTrigger.OpenSheet -> Unit
            SearchHolidayTrigger.BurstRandom -> {
                val chosen = Holiday.selectable.random()
                fireBurst(chosen, count = 36, origin = null, temporarySec = 5L, showToast = true)
            }
            is SearchHolidayTrigger.Burst -> {
                fireBurst(trigger.holiday, count = 36, origin = null, temporarySec = 5L, showToast = true)
            }
        }
    }

    private fun showHolidayToast(holiday: Holiday) {
        val vi = Locale.getDefault().language.equals("vi", ignoreCase = true)
        val icon = when (holiday) {
            Holiday.VALENTINE -> R.drawable.ic_untitled_heart
            Holiday.NEW_YEAR, Holiday.MID_AUTUMN -> R.drawable.ic_np_star_filled
            else -> R.drawable.ic_mochy_mark
        }
        TopToaster.show(
            text = holiday.localizedGreeting(vi),
            iconRes = icon,
            durationMs = 3200L,
        )
    }
}

// --------------------------------------------------------------------------------------------
// Pre-allocated Particle Pool & Zero-GC Canvas Overlay
// --------------------------------------------------------------------------------------------

private const val MAX_POOL_SIZE = 64

private class HolidayParticle {
    var active = false
    var isBurst = false
    var kind = 0 // holiday ordinal
    var variant = 0 // 0=spark/bokeh, 1=secondary, 2..3=hero glowing sprite
    var depth = 1 // 0=foreground large hero, 1=midground, 2=fine background bokeh/dust
    var x = 0f
    var y = 0f
    var vx = 0f
    var vy = 0f
    var size = 12f
    var alpha = 1f
    var angle = 0f
    var spin = 0f
    var phase = 0f
    var life = 0f
    var maxLife = 1f
    var color = Color.White
}

private class HolidaySprites(
    val hero: ImageBitmap,
    val secondary: ImageBitmap,
    val spark: ImageBitmap,
)

private fun bakeGlowOrb(sizePx: Int, coreArgb: Int, midArgb: Int, edgeArgb: Int): ImageBitmap {
    val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val c = AndroidCanvas(bmp)
    val half = sizePx * 0.5f
    val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        shader = AndroidRadialGradient(
            half, half, half,
            intArrayOf(coreArgb, midArgb, edgeArgb),
            floatArrayOf(0f, 0.36f, 1f),
            Shader.TileMode.CLAMP,
        )
    }
    c.drawCircle(half, half, half, paint)
    return bmp.asImageBitmap()
}

private fun bakeStarSpark(sizePx: Int, glowArgb: Int, coreArgb: Int): ImageBitmap {
    val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val c = AndroidCanvas(bmp)
    val half = sizePx * 0.5f
    val glowPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        shader = AndroidRadialGradient(
            half, half, half,
            intArrayOf(glowArgb, (glowArgb and 0x00FFFFFF) or 0x55000000, 0x00000000),
            floatArrayOf(0f, 0.32f, 1f),
            Shader.TileMode.CLAMP,
        )
    }
    c.drawCircle(half, half, half, glowPaint)

    val r = half * 0.78f
    val inner = r * 0.20f
    val starPath = AndroidPath().apply {
        moveTo(half, half - r)
        lineTo(half + inner, half - inner)
        lineTo(half + r, half)
        lineTo(half + inner, half + inner)
        lineTo(half, half + r)
        lineTo(half - inner, half + inner)
        lineTo(half - r, half)
        lineTo(half - inner, half - inner)
        close()
    }
    val starPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        color = coreArgb
        style = AndroidPaint.Style.FILL
    }
    c.drawPath(starPath, starPaint)
    return bmp.asImageBitmap()
}

private fun bakeChristmasSnowflake(sizePx: Int = 96): ImageBitmap {
    val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val c = AndroidCanvas(bmp)
    val cx = sizePx * 0.5f
    val cy = sizePx * 0.5f
    val r = sizePx * 0.38f

    // Soft icy-white radial glow halo
    val glow = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        shader = AndroidRadialGradient(
            cx, cy, sizePx * 0.5f,
            intArrayOf(0x66FFFFFF, 0x26B3E5FC, 0x00000000),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP,
        )
    }
    c.drawCircle(cx, cy, sizePx * 0.5f, glow)

    fun drawCrystal(paint: AndroidPaint) {
        val hexPath = AndroidPath()
        val hexR = r * 0.28f
        for (arm in 0 until 6) {
            val rad = arm * PI / 3.0
            val cosA = cos(rad).toFloat()
            val sinA = sin(rad).toFloat()
            val ex = cx + cosA * r
            val ey = cy + sinA * r
            c.drawLine(cx, cy, ex, ey, paint)

            val hx = cx + cosA * hexR
            val hy = cy + sinA * hexR
            if (arm == 0) hexPath.moveTo(hx, hy) else hexPath.lineTo(hx, hy)

            // Two pairs of outward dendritic chevron barbs per arm
            for ((frac, lenFrac) in arrayOf(0.46f to 0.28f, 0.72f to 0.22f)) {
                val bx = cx + cosA * (r * frac)
                val by = cy + sinA * (r * frac)
                val bLen = r * lenFrac
                for (delta in doubleArrayOf(-0.68, 0.68)) {
                    val a = rad + delta
                    c.drawLine(bx, by, bx + cos(a).toFloat() * bLen, by + sin(a).toFloat() * bLen, paint)
                }
            }
        }
        hexPath.close()
        c.drawPath(hexPath, paint)
    }

    // Blurred bloom pass + crisp crystal pass
    val bloomPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        color = 0xAAFFFFFF.toInt()
        style = AndroidPaint.Style.STROKE
        strokeWidth = sizePx * 0.045f
        strokeCap = AndroidPaint.Cap.ROUND
        maskFilter = BlurMaskFilter(sizePx * 0.06f, BlurMaskFilter.Blur.NORMAL)
    }
    drawCrystal(bloomPaint)

    val crispPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        style = AndroidPaint.Style.STROKE
        strokeWidth = sizePx * 0.022f
        strokeCap = AndroidPaint.Cap.ROUND
    }
    drawCrystal(crispPaint)

    val corePaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        style = AndroidPaint.Style.FILL
    }
    c.drawCircle(cx, cy, sizePx * 0.042f, corePaint)
    return bmp.asImageBitmap()
}

private fun bakeTetMaiBlossom(sizePx: Int = 96): ImageBitmap {
    val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val c = AndroidCanvas(bmp)
    val cx = sizePx * 0.5f
    val cy = sizePx * 0.5f
    val glow = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        shader = AndroidRadialGradient(
            cx, cy, sizePx * 0.5f,
            intArrayOf(0x66FDE047, 0x22EA580C, 0x00000000),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP,
        )
    }
    c.drawCircle(cx, cy, sizePx * 0.5f, glow)
    val pr = sizePx * 0.165f
    val dist = sizePx * 0.19f
    val petalPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        style = AndroidPaint.Style.FILL
        color = 0xFFFDE047.toInt()
    }
    for (i in 0 until 5) {
        val a = (i * 72.0 - 90.0) * PI / 180.0
        val px = cx + (cos(a) * dist).toFloat()
        val py = cy + (sin(a) * dist).toFloat()
        petalPaint.shader = AndroidRadialGradient(
            px, py, pr * 1.15f,
            intArrayOf(0xFFFEF9C3.toInt(), 0xFFFACC15.toInt(), 0xFFEAB308.toInt()),
            floatArrayOf(0f, 0.65f, 1f),
            Shader.TileMode.CLAMP,
        )
        c.drawCircle(px, py, pr, petalPaint)
    }
    val stamen = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply { color = 0xFFEA580C.toInt() }
    c.drawCircle(cx, cy, sizePx * 0.08f, stamen)
    val dot = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFBEB.toInt() }
    c.drawCircle(cx - sizePx * 0.02f, cy - sizePx * 0.02f, sizePx * 0.025f, dot)
    return bmp.asImageBitmap()
}

private fun bakeValentineHeart(sizePx: Int = 96): ImageBitmap {
    val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val c = AndroidCanvas(bmp)
    val cx = sizePx * 0.5f
    val cy = sizePx * 0.52f
    val r = sizePx * 0.30f

    val glow = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        shader = AndroidRadialGradient(
            cx, cy, sizePx * 0.5f,
            intArrayOf(0x77FB7185, 0x33E11D48, 0x00000000),
            floatArrayOf(0f, 0.48f, 1f),
            Shader.TileMode.CLAMP,
        )
    }
    c.drawCircle(cx, cy, sizePx * 0.5f, glow)

    val p = AndroidPath().apply {
        moveTo(cx, cy + r * 0.88f)
        cubicTo(cx - r * 1.35f, cy - r * 0.05f, cx - r * 0.72f, cy - r * 1.15f, cx, cy - r * 0.34f)
        cubicTo(cx + r * 0.72f, cy - r * 1.15f, cx + r * 1.35f, cy - r * 0.05f, cx, cy + r * 0.88f)
        close()
    }
    val fill = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        shader = AndroidRadialGradient(
            cx - r * 0.25f, cy - r * 0.35f, r * 1.4f,
            intArrayOf(0xFFFDA4AF.toInt(), 0xFFF43F5E.toInt(), 0xFFBE123C.toInt()),
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP,
        )
    }
    c.drawPath(p, fill)
    val hi = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply { color = 0xAAFFFFFF.toInt() }
    c.drawCircle(cx - r * 0.35f, cy - r * 0.32f, r * 0.16f, hi)
    return bmp.asImageBitmap()
}

private fun bakeMidAutumnLantern(sizePx: Int = 96): ImageBitmap {
    val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val c = AndroidCanvas(bmp)
    val cx = sizePx * 0.5f
    val cy = sizePx * 0.5f
    val glow = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        shader = AndroidRadialGradient(
            cx, cy + sizePx * 0.05f, sizePx * 0.5f,
            intArrayOf(0x88FFAB00.toInt(), 0x33FF6D00, 0x00000000),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP,
        )
    }
    c.drawCircle(cx, cy + sizePx * 0.05f, sizePx * 0.5f, glow)
    val w = sizePx * 0.44f
    val h = sizePx * 0.56f
    val dome = AndroidPath().apply {
        moveTo(cx - w * 0.36f, cy - h * 0.50f)
        quadTo(cx, cy - h * 0.64f, cx + w * 0.36f, cy - h * 0.50f)
        lineTo(cx + w * 0.52f, cy + h * 0.12f)
        lineTo(cx + w * 0.30f, cy + h * 0.50f)
        lineTo(cx - w * 0.30f, cy + h * 0.50f)
        lineTo(cx - w * 0.52f, cy + h * 0.12f)
        close()
    }
    val domePaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        shader = AndroidRadialGradient(
            cx, cy + h * 0.22f, h * 0.72f,
            intArrayOf(0xFFFFF9C4.toInt(), 0xFFFFAB00.toInt(), 0xFFE65100.toInt()),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP,
        )
    }
    c.drawPath(dome, domePaint)
    return bmp.asImageBitmap()
}

private fun bakeNewYearBurst(sizePx: Int = 96): ImageBitmap {
    val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val c = AndroidCanvas(bmp)
    val cx = sizePx * 0.5f
    val cy = sizePx * 0.5f
    val glow = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        shader = AndroidRadialGradient(
            cx, cy, sizePx * 0.5f,
            intArrayOf(0xAAFFF8DC.toInt(), 0x44FFD54F, 0x00000000),
            floatArrayOf(0f, 0.42f, 1f),
            Shader.TileMode.CLAMP,
        )
    }
    c.drawCircle(cx, cy, sizePx * 0.5f, glow)
    val rayPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFF59D.toInt()
        strokeWidth = sizePx * 0.028f
        strokeCap = AndroidPaint.Cap.ROUND
    }
    for (i in 0 until 8) {
        val a = i * PI / 4.0
        val len = if (i % 2 == 0) sizePx * 0.40f else sizePx * 0.26f
        c.drawLine(cx, cy, cx + cos(a).toFloat() * len, cy + sin(a).toFloat() * len, rayPaint)
    }
    val core = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }
    c.drawCircle(cx, cy, sizePx * 0.06f, core)
    return bmp.asImageBitmap()
}

@Composable
private fun rememberHolidaySprites(holiday: Holiday): HolidaySprites? = remember(holiday) {
    when (holiday) {
        Holiday.CHRISTMAS -> HolidaySprites(
            hero = bakeChristmasSnowflake(96),
            secondary = bakeGlowOrb(64, 0xE6FFFFFF.toInt(), 0x66CBEBFF, 0x00CBEBFF),
            spark = bakeGlowOrb(48, 0xFFFFFFFF.toInt(), 0xAAFFD54F.toInt(), 0x00FFAB00),
        )
        Holiday.TET -> HolidaySprites(
            hero = bakeTetMaiBlossom(96),
            secondary = bakeGlowOrb(64, 0xEEFECDD3.toInt(), 0x77F472B6, 0x00F472B6),
            spark = bakeGlowOrb(48, 0xFFFFF8E1.toInt(), 0xAAFFB300.toInt(), 0x00FF6F00),
        )
        Holiday.NEW_YEAR -> HolidaySprites(
            hero = bakeNewYearBurst(96),
            secondary = bakeGlowOrb(64, 0xFFFFF8DC.toInt(), 0x88FFD54F.toInt(), 0x00FFD54F),
            spark = bakeStarSpark(48, 0xCCFFD54F.toInt(), 0xFFFFFFFF.toInt()),
        )
        Holiday.VALENTINE -> HolidaySprites(
            hero = bakeValentineHeart(96),
            secondary = bakeGlowOrb(64, 0xEEFBCFE8.toInt(), 0x77F43F5E, 0x00F43F5E),
            spark = bakeGlowOrb(48, 0xFFFFE4E6.toInt(), 0x99FB7185.toInt(), 0x00F43F5E),
        )
        Holiday.MID_AUTUMN -> HolidaySprites(
            hero = bakeMidAutumnLantern(96),
            secondary = bakeStarSpark(64, 0xBBFFCA28.toInt(), 0xFFFFFDE7.toInt()),
            spark = bakeGlowOrb(48, 0xFFFFF9C4.toInt(), 0xAAFFAB00.toInt(), 0x00FF6D00),
        )
        Holiday.HALLOWEEN -> HolidaySprites(
            hero = bakeGlowOrb(64, 0xFFFFE0B2.toInt(), 0x99FF6F00.toInt(), 0x00FF6F00),
            secondary = bakeGlowOrb(64, 0xFFEDE7F6.toInt(), 0x887C4DFF.toInt(), 0x007C4DFF),
            spark = bakeGlowOrb(48, 0xFFFFF3E0.toInt(), 0xAAFF9100.toInt(), 0x00FF6F00),
        )
        Holiday.NONE -> null
    }
}

internal fun isReducedMotionEnabled(context: Context): Boolean = runCatching {
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
}.getOrDefault(false)

@Composable
fun HolidayOverlay(modifier: Modifier = Modifier) {
    HolidayVectorOverlayContent(modifier = modifier)
}

@Suppress("unused")
@Composable
private fun LegacyHolidayOverlay(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val activeHoliday by HolidayEngine.effectiveHoliday.collectAsState()
    val intensity by HolidayEngine.intensity.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current
    val windowInfo = LocalWindowInfo.current
    val density = LocalDensity.current
    val dpPx = with(density) { 1.dp.toPx() }

    val pool = remember { Array(MAX_POOL_SIZE) { HolidayParticle() } }
    val reusablePath = remember { Path() }
    val frameTick = remember { mutableLongStateOf(0L) }
    val hasBurstParticles = remember { androidx.compose.runtime.mutableStateOf(false) }

    fun spawnAmbient(p: HolidayParticle, holiday: Holiday, width: Float, height: Float, initialSpread: Boolean) {
        p.active = true
        p.isBurst = false
        p.kind = holiday.ordinal
        p.variant = Random.nextInt(4)
        val depthRoll = Random.nextFloat()
        p.depth = when {
            depthRoll < 0.22f -> 0 // Foreground hero large glowing crystal/blossom/heart/lantern
            depthRoll < 0.64f -> 1 // Midground crisp
            else -> 2 // Fine bokeh/dust depth plane
        }
        p.color = holiday.palette[Random.nextInt(holiday.palette.size)]
        p.phase = Random.nextFloat() * (2f * PI.toFloat())
        p.angle = Random.nextFloat() * 360f
        p.life = 0f
        p.maxLife = 999f

        val depthScale = when (p.depth) {
            0 -> 1.42f
            1 -> 0.96f
            else -> 0.54f
        }
        val speedScale = when (p.depth) {
            0 -> 1.12f
            1 -> 0.90f
            else -> 0.60f
        }

        when (holiday) {
            Holiday.CHRISTMAS -> {
                p.size = (6.5f + Random.nextFloat() * 5.5f) * depthScale * dpPx
                p.x = Random.nextFloat() * width
                p.y = if (initialSpread) Random.nextFloat() * height else -p.size * 2f
                p.vx = (-14f + Random.nextFloat() * 28f) * speedScale * dpPx
                p.vy = (24f + Random.nextFloat() * 38f) * speedScale * dpPx
                p.spin = (-28f + Random.nextFloat() * 56f)
                p.alpha = when (p.depth) {
                    0 -> 0.72f + Random.nextFloat() * 0.24f
                    1 -> 0.54f + Random.nextFloat() * 0.30f
                    else -> 0.38f + Random.nextFloat() * 0.32f
                }
            }
            Holiday.NEW_YEAR -> {
                p.size = (6.0f + Random.nextFloat() * 5.0f) * depthScale * dpPx
                p.x = Random.nextFloat() * width
                p.y = if (initialSpread) Random.nextFloat() * height else -p.size * 2f
                p.vx = (-18f + Random.nextFloat() * 36f) * speedScale * dpPx
                p.vy = (36f + Random.nextFloat() * 52f) * speedScale * dpPx
                p.spin = -120f + Random.nextFloat() * 240f
                p.alpha = 0.62f + Random.nextFloat() * 0.34f
            }
            Holiday.TET -> {
                p.size = (6.8f + Random.nextFloat() * 5.2f) * depthScale * dpPx
                p.x = if (initialSpread) Random.nextFloat() * width else width * (0.12f + Random.nextFloat() * 1.05f)
                p.y = if (initialSpread) Random.nextFloat() * height else -p.size * 2f
                p.vx = (-36f - Random.nextFloat() * 38f) * speedScale * dpPx
                p.vy = (32f + Random.nextFloat() * 44f) * speedScale * dpPx
                p.spin = -90f + Random.nextFloat() * 180f
                p.alpha = 0.65f + Random.nextFloat() * 0.30f
            }
            Holiday.VALENTINE -> {
                p.size = (8.0f + Random.nextFloat() * 5.5f) * depthScale * dpPx
                p.x = Random.nextFloat() * width
                p.y = if (initialSpread) Random.nextFloat() * height else height + p.size * 2f
                p.vx = (-12f + Random.nextFloat() * 24f) * speedScale * dpPx
                p.vy = -(28f + Random.nextFloat() * 38f) * speedScale * dpPx
                p.spin = (-14f + Random.nextFloat() * 28f)
                p.alpha = 0.58f + Random.nextFloat() * 0.35f
            }
            Holiday.MID_AUTUMN -> {
                p.size = (8.5f + Random.nextFloat() * 6.0f) * depthScale * dpPx
                p.x = Random.nextFloat() * width
                p.y = if (initialSpread) Random.nextFloat() * height else height + p.size * 3f
                p.vx = (-8f + Random.nextFloat() * 16f) * speedScale * dpPx
                p.vy = -(18f + Random.nextFloat() * 26f) * speedScale * dpPx
                p.spin = 0f
                p.alpha = 0.60f + Random.nextFloat() * 0.34f
            }
            Holiday.HALLOWEEN -> {
                val fromLeft = Random.nextBoolean()
                p.size = (8.5f + Random.nextFloat() * 5.5f) * depthScale * dpPx
                p.x = if (initialSpread) Random.nextFloat() * width else if (fromLeft) -p.size * 2f else width + p.size * 2f
                p.y = height * (0.06f + Random.nextFloat() * 0.72f)
                val speed = (58f + Random.nextFloat() * 58f) * speedScale * dpPx
                p.vx = if (fromLeft) speed else -speed
                p.vy = (-18f + Random.nextFloat() * 36f) * dpPx
                p.spin = 0f
                p.alpha = 0.62f + Random.nextFloat() * 0.32f
            }
            Holiday.NONE -> p.active = false
        }
    }

    fun spawnBurst(event: HolidayBurstEvent, width: Float, height: Float) {
        if (width <= 0f || height <= 0f || event.holiday == Holiday.NONE) return
        val origin = event.origin ?: when (event.holiday) {
            Holiday.NEW_YEAR -> Offset(
                width * (0.25f + Random.nextFloat() * 0.50f),
                height * (0.18f + Random.nextFloat() * 0.20f),
            )
            else -> Offset(width * 0.5f, height * 0.28f)
        }
        var spawned = 0
        for (p in pool) {
            if (spawned >= event.count) break
            if (!p.active || !p.isBurst) {
                p.active = true
                p.isBurst = true
                p.kind = event.holiday.ordinal
                p.variant = Random.nextInt(4)
                p.color = event.holiday.palette[Random.nextInt(event.holiday.palette.size)]
                p.x = origin.x
                p.y = origin.y
                val theta = Random.nextFloat() * (2f * PI.toFloat())
                val speed = (95f + Random.nextFloat() * 220f) * dpPx
                p.vx = cos(theta) * speed
                p.vy = sin(theta) * speed - 65f * dpPx
                p.size = (5.5f + Random.nextFloat() * 7f) * dpPx
                p.angle = Random.nextFloat() * 360f
                p.spin = -240f + Random.nextFloat() * 480f
                p.phase = Random.nextFloat() * 6.28f
                p.life = 0f
                p.maxLife = 1.6f + Random.nextFloat() * 1.1f
                p.alpha = 0.95f
                spawned++
            }
        }
        hasBurstParticles.value = true
    }

    val canvasSize = remember { arrayOf(Size.Zero) }

    LaunchedEffect(Unit) {
        HolidayEngine.bursts.collect { event ->
            if (!isReducedMotionEnabled(context)) {
                val sz = canvasSize[0]
                if (sz.width > 0f && sz.height > 0f) {
                    spawnBurst(event, sz.width, sz.height)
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
                (activeHoliday != Holiday.NONE || hasBurstParticles.value)
        }.collectLatest { shouldRun ->
            if (!shouldRun) return@collectLatest
            var lastNs = -1L
            var ambientInitializedKey = -1
            var lastNewYearBurstMs = 0L

            while (isActive) {
                withFrameNanos { nowNs ->
                    val sz = canvasSize[0]
                    val w = sz.width
                    val h = sz.height
                    if (w <= 0f || h <= 0f) {
                        lastNs = nowNs
                        return@withFrameNanos
                    }
                    val dt = if (lastNs < 0L) 0.016f else ((nowNs - lastNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                    lastNs = nowNs

                    val initKey = activeHoliday.ordinal * 10 + intensity.ordinal
                    if (activeHoliday != Holiday.NONE && ambientInitializedKey != initKey) {
                        ambientInitializedKey = initKey
                        val scaled = (activeHoliday.maxParticles * intensity.particleScale).roundToInt()
                        val cap = scaled.coerceIn(12, MAX_POOL_SIZE - 16)
                        for (i in 0 until MAX_POOL_SIZE) {
                            if (i < cap && !pool[i].isBurst) {
                                spawnAmbient(pool[i], activeHoliday, w, h, initialSpread = true)
                            } else if (!pool[i].isBurst) {
                                pool[i].active = false
                            }
                        }
                    }

                    // Periodic subtle New Year fireworks burst
                    if (activeHoliday == Holiday.NEW_YEAR) {
                        val nowMs = nowNs / 1_000_000L
                        if (nowMs - lastNewYearBurstMs > 2800L) {
                            lastNewYearBurstMs = nowMs
                            spawnBurst(
                                HolidayBurstEvent(
                                    Holiday.NEW_YEAR,
                                    count = 16,
                                    origin = Offset(w * (0.2f + Random.nextFloat() * 0.6f), h * (0.14f + Random.nextFloat() * 0.22f)),
                                ),
                                w,
                                h,
                            )
                        }
                    }

                    var anyBurstLeft = false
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
                            p.vy += 260f * dpPx * dt
                            p.vx *= (1f - 0.8f * dt).coerceAtLeast(0.85f)
                            p.x += p.vx * dt
                            p.y += p.vy * dt
                            p.angle += p.spin * dt
                        } else {
                            p.x += (p.vx + sin(timeSec * 1.4f + p.phase) * 14f * dpPx) * dt
                            p.y += p.vy * dt
                            p.angle += p.spin * dt
                            val offscreen = p.x < -p.size * 4f || p.x > w + p.size * 4f ||
                                p.y < -p.size * 4f || p.y > h + p.size * 4f
                            if (offscreen) {
                                if (activeHoliday != Holiday.NONE && p.kind == activeHoliday.ordinal) {
                                    spawnAmbient(p, activeHoliday, w, h, initialSpread = false)
                                } else {
                                    p.active = false
                                }
                            }
                        }
                    }
                    hasBurstParticles.value = anyBurstLeft
                    frameTick.longValue = nowNs
                }
            }
        }
    }

    if (activeHoliday == Holiday.NONE && !hasBurstParticles.value) return

    val sprites = rememberHolidaySprites(activeHoliday)

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .damageBoundary(),
    ) {
        canvasSize[0] = size
        val tick = frameTick.longValue
        val timeSec = tick / 1_000_000_000f
        for (p in pool) {
            if (!p.active) continue
            val fade = if (p.isBurst) (1f - (p.life / p.maxLife)).coerceIn(0f, 1f) else 1f
            val effectiveAlpha = (p.alpha * fade).coerceIn(0f, 1f)
            if (effectiveAlpha <= 0.01f) continue
            drawHolidayParticle(p, effectiveAlpha, timeSec, reusablePath, if (p.kind == activeHoliday.ordinal) sprites else null)
        }
    }
}

private fun DrawScope.drawCenteredSprite(
    bitmap: ImageBitmap,
    cx: Float,
    cy: Float,
    diameter: Float,
    alpha: Float,
    angleDeg: Float = 0f,
    scaleX: Float = 1f,
    scaleY: Float = 1f,
) {
    val d = diameter.roundToInt().coerceAtLeast(4)
    val half = d / 2
    if (angleDeg == 0f && scaleX == 1f && scaleY == 1f) {
        drawImage(
            image = bitmap,
            dstOffset = IntOffset(cx.roundToInt() - half, cy.roundToInt() - half),
            dstSize = IntSize(d, d),
            alpha = alpha,
        )
    } else {
        withTransform({
            translate(left = cx, top = cy)
            if (angleDeg != 0f) rotate(degrees = angleDeg, pivot = Offset.Zero)
            if (scaleX != 1f || scaleY != 1f) scale(scaleX = scaleX, scaleY = scaleY, pivot = Offset.Zero)
        }) {
            drawImage(
                image = bitmap,
                dstOffset = IntOffset(-half, -half),
                dstSize = IntSize(d, d),
                alpha = alpha,
            )
        }
    }
}

private fun DrawScope.drawHolidayParticle(
    p: HolidayParticle,
    alpha: Float,
    timeSec: Float,
    path: Path,
    sprites: HolidaySprites? = null,
) {
    val c = p.color.copy(alpha = alpha)
    when (p.kind) {
        Holiday.CHRISTMAS.ordinal -> {
            if (sprites != null) {
                when {
                    p.depth == 2 && p.variant == 0 -> {
                        val tw = 0.55f + 0.45f * abs(sin(timeSec * 2.4f + p.phase))
                        drawCenteredSprite(sprites.spark, p.x, p.y, p.size * 2.1f, (alpha * tw).coerceIn(0f, 1f))
                    }
                    p.variant == 0 -> {
                        drawCenteredSprite(sprites.secondary, p.x, p.y, p.size * 2.2f, alpha * 0.85f)
                    }
                    else -> {
                        drawCenteredSprite(sprites.hero, p.x, p.y, p.size * 2.45f, alpha, angleDeg = p.angle)
                    }
                }
            } else {
                drawCircle(color = c, radius = p.size * 0.55f, center = Offset(p.x, p.y))
            }
        }
        Holiday.NEW_YEAR.ordinal -> {
            if (p.isBurst && p.variant <= 1) {
                val tailX = p.x - p.vx * 0.055f
                val tailY = p.y - p.vy * 0.055f
                if (sprites != null) {
                    drawCenteredSprite(sprites.spark, p.x, p.y, p.size * 2.4f, alpha)
                }
                drawLine(
                    color = c,
                    start = Offset(tailX, tailY),
                    end = Offset(p.x, p.y),
                    strokeWidth = (p.size * 0.28f).coerceAtLeast(1.8f),
                    cap = StrokeCap.Round,
                )
            } else if (sprites != null && p.variant <= 1) {
                val tw = 0.45f + 0.55f * abs(sin(timeSec * 2.8f + p.phase))
                val bmp = if (p.depth == 0) sprites.hero else sprites.spark
                drawCenteredSprite(bmp, p.x, p.y, p.size * (2.1f + 0.45f * tw), (alpha * tw).coerceIn(0f, 1f), angleDeg = p.angle * 0.25f)
            } else {
                val flip = 0.28f + 0.72f * abs(cos(timeSec * 3.8f + p.phase))
                withTransform({
                    rotate(degrees = p.angle, pivot = Offset(p.x, p.y))
                    scale(scaleX = flip, scaleY = 1f, pivot = Offset(p.x, p.y))
                }) {
                    drawRect(
                        color = c,
                        topLeft = Offset(p.x - p.size * 0.55f, p.y - p.size * 0.26f),
                        size = Size(p.size * 1.1f, p.size * 0.52f),
                    )
                }
            }
        }
        Holiday.TET.ordinal -> {
            val flutter = 0.48f + 0.52f * abs(cos(timeSec * 2.4f + p.phase))
            if (sprites != null && p.variant == 0) {
                drawCenteredSprite(sprites.hero, p.x, p.y, p.size * 2.3f, alpha, angleDeg = p.angle, scaleY = flutter)
            } else if (sprites != null && p.variant == 3) {
                val tw = 0.6f + 0.4f * abs(sin(timeSec * 2.2f + p.phase))
                drawCenteredSprite(sprites.spark, p.x, p.y, p.size * 1.9f, (alpha * tw).coerceIn(0f, 1f))
            } else {
                withTransform({
                    rotate(degrees = p.angle, pivot = Offset(p.x, p.y))
                    scale(scaleX = 1f, scaleY = flutter, pivot = Offset(p.x, p.y))
                }) {
                    drawOval(
                        color = c,
                        topLeft = Offset(p.x - p.size * 0.62f, p.y - p.size * 0.36f),
                        size = Size(p.size * 1.24f, p.size * 0.72f),
                    )
                }
            }
        }
        Holiday.VALENTINE.ordinal -> {
            if (sprites != null) {
                val pulse = 1f + sin(timeSec * 2.8f + p.phase) * 0.10f
                val bmp = when {
                    p.variant == 0 -> sprites.spark
                    p.depth == 2 -> sprites.secondary
                    else -> sprites.hero
                }
                drawCenteredSprite(bmp, p.x, p.y, p.size * 2.25f * pulse, alpha, angleDeg = p.angle * 0.15f)
            } else {
                drawCircle(color = c, radius = p.size * 0.55f, center = Offset(p.x, p.y))
            }
        }
        Holiday.MID_AUTUMN.ordinal -> {
            val twinkle = (0.72f + 0.28f * sin(timeSec * 2.5f + p.phase)).coerceIn(0.35f, 1f)
            val a = (alpha * twinkle).coerceIn(0f, 1f)
            if (sprites != null) {
                val bmp = when {
                    p.variant == 0 -> sprites.secondary
                    p.depth == 2 -> sprites.spark
                    else -> sprites.hero
                }
                drawCenteredSprite(bmp, p.x, p.y, p.size * 2.4f, a)
            } else {
                drawCircle(color = c.copy(alpha = a), radius = p.size * 0.5f, center = Offset(p.x, p.y))
            }
        }
        Holiday.HALLOWEEN.ordinal -> {
            if (p.variant <= 1 && sprites != null) {
                val glow = (0.52f + 0.48f * sin(timeSec * 4.2f + p.phase)).coerceIn(0.25f, 1f)
                val bmp = if (p.variant == 0) sprites.spark else sprites.secondary
                drawCenteredSprite(bmp, p.x, p.y, p.size * 2.0f, (alpha * glow).coerceIn(0f, 1f))
            } else {
                val flap = 0.45f + 0.55f * abs(sin(timeSec * 9f + p.phase))
                val r = p.size
                if (sprites != null) {
                    drawCenteredSprite(sprites.secondary, p.x, p.y, r * 1.9f, alpha * 0.35f)
                }
                withTransform({
                    scale(scaleX = 1f, scaleY = flap, pivot = Offset(p.x, p.y))
                }) {
                    path.reset()
                    path.moveTo(p.x - r, p.y + r * 0.15f)
                    path.quadraticTo(p.x - r * 0.55f, p.y - r * 0.65f, p.x - r * 0.18f, p.y - r * 0.15f)
                    path.lineTo(p.x, p.y - r * 0.40f)
                    path.lineTo(p.x + r * 0.18f, p.y - r * 0.15f)
                    path.quadraticTo(p.x + r * 0.55f, p.y - r * 0.65f, p.x + r, p.y + r * 0.15f)
                    path.lineTo(p.x + r * 0.35f, p.y + r * 0.25f)
                    path.lineTo(p.x, p.y + r * 0.55f)
                    path.lineTo(p.x - r * 0.35f, p.y + r * 0.25f)
                    path.close()
                    drawPath(path = path, color = Color(0xFF1A1622).copy(alpha = alpha * 0.94f))
                    drawPath(path = path, color = c.copy(alpha = alpha * 0.45f))
                }
            }
        }
    }
}

// --------------------------------------------------------------------------------------------
// Subtle Micro-Decorations (Home Logo Santa Hat / Moon / Li Xi Dot / Bat / Sparkle)
// --------------------------------------------------------------------------------------------

// --------------------------------------------------------------------------------------------
// Behind-UI Seasonal Background Layer (static cached shaders + vector silhouettes = 0 FPS overhead)
// --------------------------------------------------------------------------------------------

@Immutable
internal data class HolidayBackdropPalette(
    val primaryGlow: Color,
    val secondaryGlow: Color,
    val accentGlow: Color,
    val motifStroke: Color,
    val primaryAlpha: Float,
    val secondaryAlpha: Float,
    val accentAlpha: Float,
    val motifAlpha: Float,
)

internal fun Holiday.backdropPalette(isDark: Boolean = true): HolidayBackdropPalette = when (this) {
    Holiday.CHRISTMAS -> if (isDark) HolidayBackdropPalette(
        primaryGlow = Color(0xFF126B5E),
        secondaryGlow = Color(0xFF5BA4CF),
        accentGlow = Color(0xFFE6A957),
        motifStroke = Color(0xFFD6EEF8),
        primaryAlpha = 0.17f,
        secondaryAlpha = 0.11f,
        accentAlpha = 0.07f,
        motifAlpha = 0.10f,
    ) else HolidayBackdropPalette(
        primaryGlow = Color(0xFF7AB8D9),
        secondaryGlow = Color(0xFF5A9E8F),
        accentGlow = Color(0xFFE6B86A),
        motifStroke = Color(0xFF2B6073),
        primaryAlpha = 0.12f,
        secondaryAlpha = 0.08f,
        accentAlpha = 0.06f,
        motifAlpha = 0.08f,
    )
    Holiday.NEW_YEAR -> if (isDark) HolidayBackdropPalette(
        primaryGlow = Color(0xFFF3C969),
        secondaryGlow = Color(0xFF3347A8),
        accentGlow = Color(0xFFFF4081),
        motifStroke = Color(0xFFF7DC94),
        primaryAlpha = 0.15f,
        secondaryAlpha = 0.13f,
        accentAlpha = 0.07f,
        motifAlpha = 0.10f,
    ) else HolidayBackdropPalette(
        primaryGlow = Color(0xFFD9A73E),
        secondaryGlow = Color(0xFF6C7AD1),
        accentGlow = Color(0xFFE8C166),
        motifStroke = Color(0xFF8C691F),
        primaryAlpha = 0.10f,
        secondaryAlpha = 0.08f,
        accentAlpha = 0.05f,
        motifAlpha = 0.08f,
    )
    Holiday.TET -> if (isDark) HolidayBackdropPalette(
        primaryGlow = Color(0xFFD62B2D),
        secondaryGlow = Color(0xFFF2B705),
        accentGlow = Color(0xFFE64A33),
        motifStroke = Color(0xFFFFD54F),
        primaryAlpha = 0.16f,
        secondaryAlpha = 0.12f,
        accentAlpha = 0.08f,
        motifAlpha = 0.13f,
    ) else HolidayBackdropPalette(
        primaryGlow = Color(0xFFE87A82),
        secondaryGlow = Color(0xFFE8B84B),
        accentGlow = Color(0xFFE0635A),
        motifStroke = Color(0xFF9E2A2B),
        primaryAlpha = 0.11f,
        secondaryAlpha = 0.10f,
        accentAlpha = 0.06f,
        motifAlpha = 0.09f,
    )
    Holiday.VALENTINE -> if (isDark) HolidayBackdropPalette(
        primaryGlow = Color(0xFFD93B7A),
        secondaryGlow = Color(0xFF722160),
        accentGlow = Color(0xFFFF7AA2),
        motifStroke = Color(0xFFFFB3C6),
        primaryAlpha = 0.15f,
        secondaryAlpha = 0.11f,
        accentAlpha = 0.07f,
        motifAlpha = 0.09f,
    ) else HolidayBackdropPalette(
        primaryGlow = Color(0xFFE88AA8),
        secondaryGlow = Color(0xFFB88CE0),
        accentGlow = Color(0xFFF09EB8),
        motifStroke = Color(0xFF9E3B61),
        primaryAlpha = 0.12f,
        secondaryAlpha = 0.08f,
        accentAlpha = 0.06f,
        motifAlpha = 0.07f,
    )
    Holiday.MID_AUTUMN -> if (isDark) HolidayBackdropPalette(
        primaryGlow = Color(0xFFF0A23B),
        secondaryGlow = Color(0xFF1F2E6B),
        accentGlow = Color(0xFFFFC857),
        motifStroke = Color(0xFFFFE5A3),
        primaryAlpha = 0.17f,
        secondaryAlpha = 0.13f,
        accentAlpha = 0.08f,
        motifAlpha = 0.12f,
    ) else HolidayBackdropPalette(
        primaryGlow = Color(0xFFD99B38),
        secondaryGlow = Color(0xFF6E82B8),
        accentGlow = Color(0xFFE8B55D),
        motifStroke = Color(0xFF8C5B18),
        primaryAlpha = 0.11f,
        secondaryAlpha = 0.08f,
        accentAlpha = 0.05f,
        motifAlpha = 0.09f,
    )
    Holiday.HALLOWEEN -> if (isDark) HolidayBackdropPalette(
        primaryGlow = Color(0xFF7A35B8),
        secondaryGlow = Color(0xFFD6601A),
        accentGlow = Color(0xFF4C1C7A),
        motifStroke = Color(0xFFD2B8F0),
        primaryAlpha = 0.16f,
        secondaryAlpha = 0.10f,
        accentAlpha = 0.08f,
        motifAlpha = 0.10f,
    ) else HolidayBackdropPalette(
        primaryGlow = Color(0xFF8A5BB5),
        secondaryGlow = Color(0xFFC97A3E),
        accentGlow = Color(0xFF7C569E),
        motifStroke = Color(0xFF512A75),
        primaryAlpha = 0.10f,
        secondaryAlpha = 0.07f,
        accentAlpha = 0.05f,
        motifAlpha = 0.08f,
    )
    Holiday.NONE -> HolidayBackdropPalette(
        primaryGlow = Color.Transparent,
        secondaryGlow = Color.Transparent,
        accentGlow = Color.Transparent,
        motifStroke = Color.Transparent,
        primaryAlpha = 0f,
        secondaryAlpha = 0f,
        accentAlpha = 0f,
        motifAlpha = 0f,
    )
}

private data class BokehSpot(
    val x: Float,
    val y: Float,
    val radius: Float,
    val color: Color,
    val alpha: Float,
)

private fun buildHolidayMotifPath(holiday: Holiday, w: Float, h: Float): Path = Path().apply {
    when (holiday) {
        Holiday.CHRISTMAS -> {
            // Subtle starlight constellation + 4-point star anchors in upper-right sky
            val pts = listOf(
                Offset(w * 0.72f, h * 0.065f),
                Offset(w * 0.81f, h * 0.105f),
                Offset(w * 0.91f, h * 0.075f),
                Offset(w * 0.86f, h * 0.145f),
            )
            moveTo(pts[0].x, pts[0].y)
            for (i in 1 until pts.size) lineTo(pts[i].x, pts[i].y)
            for (pt in pts) {
                val s = w * 0.014f
                moveTo(pt.x - s, pt.y); lineTo(pt.x + s, pt.y)
                moveTo(pt.x, pt.y - s); lineTo(pt.x, pt.y + s)
            }
        }
        Holiday.NEW_YEAR -> {
            // Crisp starburst hairline rays at top-right + distant ring
            val origin = Offset(w * 0.86f, h * 0.095f)
            for (i in 0 until 10) {
                val rad = i * (2.0 * PI / 10.0)
                val inner = w * 0.022f
                val outer = if (i % 2 == 0) w * 0.11f else w * 0.065f
                moveTo(origin.x + (cos(rad) * inner).toFloat(), origin.y + (sin(rad) * inner).toFloat())
                lineTo(origin.x + (cos(rad) * outer).toFloat(), origin.y + (sin(rad) * outer).toFloat())
            }
            addOval(Rect(center = Offset(w * 0.18f, h * 0.15f), radius = w * 0.045f))
        }
        Holiday.TET -> {
            // Sweeping mai / dao branch silhouette sweeping from top-right corner
            moveTo(w * 1.02f, h * 0.045f)
            cubicTo(w * 0.89f, h * 0.09f, w * 0.79f, h * 0.065f, w * 0.65f, h * 0.135f)
            moveTo(w * 0.85f, h * 0.075f)
            quadraticTo(w * 0.80f, h * 0.115f, w * 0.75f, h * 0.145f)
            moveTo(w * 0.93f, h * 0.068f)
            quadraticTo(w * 0.90f, h * 0.105f, w * 0.88f, h * 0.13f)
            // Small blossom petals along twigs
            listOf(
                Offset(w * 0.71f, h * 0.112f),
                Offset(w * 0.65f, h * 0.135f),
                Offset(w * 0.755f, h * 0.144f),
                Offset(w * 0.88f, h * 0.128f),
                Offset(w * 0.82f, h * 0.088f),
            ).forEach { pt ->
                addOval(Rect(center = pt, radius = w * 0.012f))
            }
        }
        Holiday.VALENTINE -> {
            // Delicate nested heart outline in upper-right + soft bokeh ring in upper-left
            val hx = w * 0.84f
            val hy = h * 0.105f
            val hs = w * 0.055f
            moveTo(hx, hy + hs * 0.55f)
            cubicTo(hx - hs * 0.95f, hy - hs * 0.05f, hx - hs * 0.55f, hy - hs * 0.75f, hx, hy - hs * 0.2f)
            cubicTo(hx + hs * 0.55f, hy - hs * 0.75f, hx + hs * 0.95f, hy - hs * 0.05f, hx, hy + hs * 0.55f)
            addOval(Rect(center = Offset(w * 0.16f, h * 0.14f), radius = w * 0.06f))
            addOval(Rect(center = Offset(w * 0.22f, h * 0.165f), radius = w * 0.032f))
        }
        Holiday.MID_AUTUMN -> {
            // Crescent moon silhouette at top-right + flowing cloud wisps
            val cx = w * 0.85f
            val cy = h * 0.095f
            val r = w * 0.062f
            arcTo(Rect(center = Offset(cx, cy), radius = r), -55f, 240f, true)
            moveTo(w * 0.68f, h * 0.165f)
            quadraticTo(w * 0.79f, h * 0.15f, w * 0.92f, h * 0.165f)
            moveTo(w * 0.75f, h * 0.19f)
            quadraticTo(w * 0.85f, h * 0.18f, w * 0.98f, h * 0.19f)
        }
        Holiday.HALLOWEEN -> {
            // Minimalist corner cobweb at top-left (0, 0) + subtle crescent moon on right
            val webSize = w * 0.30f
            val anglesDeg = floatArrayOf(12f, 34f, 58f, 80f)
            for (deg in anglesDeg) {
                val rad = Math.toRadians(deg.toDouble())
                moveTo(0f, 0f)
                lineTo((cos(rad) * webSize).toFloat(), (sin(rad) * webSize).toFloat())
            }
            for (ring in floatArrayOf(0.42f, 0.72f, 1.0f)) {
                val rr = webSize * ring
                for (i in 0 until anglesDeg.lastIndex) {
                    val a1 = Math.toRadians(anglesDeg[i].toDouble())
                    val a2 = Math.toRadians(anglesDeg[i + 1].toDouble())
                    val mid = Math.toRadians(((anglesDeg[i] + anglesDeg[i + 1]) * 0.5f).toDouble())
                    moveTo((cos(a1) * rr).toFloat(), (sin(a1) * rr).toFloat())
                    quadraticTo(
                        (cos(mid) * rr * 0.84f).toFloat(),
                        (sin(mid) * rr * 0.84f).toFloat(),
                        (cos(a2) * rr).toFloat(),
                        (sin(a2) * rr).toFloat(),
                    )
                }
            }
        }
        Holiday.NONE -> Unit
    }
}

internal fun Holiday.backdropResId(): Int? = when (this) {
    Holiday.CHRISTMAS -> R.drawable.holiday_bg_christmas
    Holiday.TET -> R.drawable.holiday_bg_tet
    Holiday.NEW_YEAR -> R.drawable.holiday_bg_newyear
    Holiday.VALENTINE -> R.drawable.holiday_bg_valentine
    Holiday.HALLOWEEN -> R.drawable.holiday_bg_halloween
    Holiday.MID_AUTUMN -> R.drawable.holiday_bg_midautumn
    Holiday.NONE -> null
}

internal fun Holiday.canopyResId(): Int? = when (this) {
    Holiday.CHRISTMAS -> R.drawable.holiday_canopy_christmas
    Holiday.TET -> R.drawable.holiday_canopy_tet
    Holiday.NEW_YEAR -> R.drawable.holiday_canopy_newyear
    Holiday.VALENTINE -> R.drawable.holiday_canopy_valentine
    Holiday.HALLOWEEN -> R.drawable.holiday_canopy_halloween
    Holiday.MID_AUTUMN -> R.drawable.holiday_canopy_midautumn
    Holiday.NONE -> null
}

private fun Holiday.heroColorGrade(): Color = when (this) {
    Holiday.CHRISTMAS -> Color(0xFF161009)
    Holiday.TET -> Color(0xFF2B0B06)
    Holiday.NEW_YEAR -> Color(0xFF161106)
    Holiday.VALENTINE -> Color(0xFF2B0A18)
    Holiday.HALLOWEEN -> Color(0xFF150A22)
    Holiday.MID_AUTUMN -> Color(0xFF0A1126)
    Holiday.NONE -> Color.Transparent
}

private data class CanopyLight(
    val xFrac: Float,
    val yFrac: Float,
    val sizeDp: Float,
    val speed: Float,
    val phase: Float,
)

private fun buildCanopyLights(holiday: Holiday): List<CanopyLight> {
    val rng = Random(holiday.ordinal * 4999 + 131)
    return List(14) { idx ->
        val x = (idx + 0.35f + rng.nextFloat() * 0.3f) / 14f
        val edgeDepth = abs(x - 0.5f) * 2f
        val maxY = 0.28f + edgeDepth * edgeDepth * 0.44f
        val y = 0.06f + rng.nextFloat() * maxY
        CanopyLight(
            xFrac = x.coerceIn(0.04f, 0.96f),
            yFrac = y.coerceIn(0.06f, 0.76f),
            sizeDp = 6.5f + rng.nextFloat() * 6.5f,
            speed = 1.5f + rng.nextFloat() * 2.2f,
            phase = rng.nextFloat() * (2f * PI.toFloat()),
        )
    }
}

/**
 * Refined Mochy-style living top-border seasonal canopy pinned cleanly behind the Home header
 * & glass source pills, fading gracefully on scroll so sticky glass chrome stays spotless.
 */
@Composable
fun HolidayTopCanopy(
    modifier: Modifier = Modifier,
    scrollProgress: () -> Float = { 0f },
    animate: Boolean = true,
) {
    val activeHoliday by HolidayEngine.effectiveHoliday.collectAsState()
    val backdropEnabled by HolidayEngine.backdropEnabled.collectAsState()
    val intensity by HolidayEngine.intensity.collectAsState()
    if (activeHoliday == Holiday.NONE || !backdropEnabled) return
    val canopyRes = activeHoliday.canopyResId() ?: return
    val sprites = rememberHolidaySprites(activeHoliday)
    val lights = remember(activeHoliday) { buildCanopyLights(activeHoliday) }
    val phase = if (animate) rememberHolidayCharmPhase(activeHoliday) else null

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(225.dp)
            .graphicsLayer {
                val sc = scrollProgress().coerceIn(0f, 1f)
                val t = phase?.value ?: 0f
                val swayScale = if (animate) 1.035f + sin(t * 0.68f) * 0.012f else 1.02f
                scaleX = swayScale
                scaleY = swayScale
                transformOrigin = TransformOrigin(0.5f, 0f)
                translationX = if (animate) sin(t * 0.52f) * 3.dp.toPx() else 0f
                translationY = -sc * 38.dp.toPx()
                alpha = (1f - sc * 0.88f).coerceIn(0f, 1f)
            },
    ) {
        Image(
            painter = painterResource(canopyRes),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alignment = Alignment.TopCenter,
            alpha = intensity.canopyAlpha,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.0f to Color.Black,
                            0.50f to Color.Black,
                            0.82f to Color(0x66000000),
                            1.0f to Color.Transparent,
                        ),
                        blendMode = BlendMode.DstIn,
                    )
                },
        )
        // Subtle status-bar readability scrim so white clock/logo/chips remain crisp on OLED
        Spacer(
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp)
                .align(Alignment.TopCenter)
                .drawWithCache {
                    val scrim = Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.42f),
                        0.65f to Color.Black.copy(alpha = 0.14f),
                        1.0f to Color.Transparent,
                    )
                    onDrawBehind { drawRect(scrim) }
                },
        )
        if (animate && sprites != null && phase != null) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val t = phase.value
                val w = size.width
                val h = size.height
                val dpPx = density
                val baseBoost = intensity.canopyAlpha
                for (light in lights) {
                    val pulse = 0.22f + 0.78f * (0.5f + 0.5f * sin(t * light.speed + light.phase))
                    val dia = light.sizeDp * dpPx * (0.80f + 0.30f * pulse)
                    drawCenteredSprite(
                        bitmap = sprites.spark,
                        cx = w * light.xFrac,
                        cy = h * light.yFrac,
                        diameter = dia,
                        alpha = ((0.24f + 0.56f * pulse) * baseBoost).coerceIn(0f, 0.85f),
                    )
                }
            }
        }
    }
}

/**
 * Clean, understated seasonal color harmony inside HeroCarousel (under HeroScrims) that keeps
 * Mochy's full-bleed album artwork razor-sharp in the center with zero duplicate canopy stacking.
 */
@Composable
fun HeroHolidayAtmosphere(modifier: Modifier = Modifier) {
    val activeHoliday by HolidayEngine.effectiveHoliday.collectAsState()
    val backdropEnabled by HolidayEngine.backdropEnabled.collectAsState()
    val intensity by HolidayEngine.intensity.collectAsState()
    if (activeHoliday == Holiday.NONE || !backdropEnabled) return
    val bgRes = activeHoliday.backdropResId() ?: return
    val grade = remember(activeHoliday) { activeHoliday.heroColorGrade() }

    Box(modifier = modifier.fillMaxSize()) {
        // Whisper-light seasonal color-grade wash over Hero artwork
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .background(grade.copy(alpha = (intensity.heroTintAlpha * 0.48f).coerceIn(0.06f, 0.16f))),
        )
        // Edge-only scenic nuance keeping center cover portrait & title completely unobstructed
        Image(
            painter = painterResource(bgRes),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alpha = intensity.heroTintAlpha,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.0f to Color(0xCC000000),
                            0.24f to Color(0x55000000),
                            0.52f to Color(0x14000000),
                            0.84f to Color(0x22000000),
                            1.0f to Color.Transparent,
                        ),
                        blendMode = BlendMode.DstIn,
                    )
                },
        )
    }
}

/**
 * Delicate falling snow / seasonal particles + subtle frosted top-rim trim living directly inside
 * the floating glass bottom dock and collapsed capsule (Mochy OLED glass style, zero touch impact).
 */
@Composable
fun HolidayDockOverlay(
    modifier: Modifier = Modifier,
    obscured: () -> Boolean = { false },
) {
    val activeHoliday by HolidayEngine.effectiveHoliday.collectAsState()
    val intensity by HolidayEngine.intensity.collectAsState()
    if (activeHoliday == Holiday.NONE) return

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val windowInfo = LocalWindowInfo.current
    val sprites = rememberHolidaySprites(activeHoliday)
    val timeSec = remember(activeHoliday) { mutableFloatStateOf(0f) }

    LaunchedEffect(activeHoliday, lifecycleOwner, windowInfo) {
        if (isReducedMotionEnabled(context)) return@LaunchedEffect
        snapshotFlow {
            windowInfo.isWindowFocused &&
                !obscured() &&
                lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        }.collectLatest { running ->
            if (!running) return@collectLatest
            var lastNs = -1L
            var lastEmitNs = 0L
            val stepNs = 32_000_000L // ~30fps smooth dock snowfall without burning battery
            while (isActive) {
                withFrameNanos { now ->
                    if (lastNs >= 0L && now - lastEmitNs >= stepNs) {
                        val dt = ((now - lastNs) / 1_000_000_000f).coerceIn(0f, 0.05f)
                        timeSec.floatValue = (timeSec.floatValue + dt) % 628.3185f
                        lastEmitNs = now
                    }
                    if (lastNs < 0L) lastEmitNs = now
                    lastNs = now
                }
            }
        }
    }

    // Deterministic dock flake tracks (0 allocations per frame)
    val flakes = remember(activeHoliday) {
        val rng = Random(activeHoliday.ordinal * 3571 + 19)
        List(12) { idx ->
            CanopyLight(
                xFrac = ((idx + 0.25f + rng.nextFloat() * 0.5f) / 12f).coerceIn(0.05f, 0.95f),
                yFrac = rng.nextFloat(), // starting vertical offset phase
                sizeDp = 5.5f + rng.nextFloat() * 7.5f,
                speed = 0.22f + rng.nextFloat() * 0.26f, // cycles per second across dock height
                phase = rng.nextFloat() * (2f * PI.toFloat()),
            )
        }
    }
    val rimPath = remember { Path() }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .damageBoundary(),
    ) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        val t = timeSec.floatValue
        val dpPx = density
        val boost = intensity.canopyAlpha

        // 1. Subtle frosted seasonal crest along the top inner edge of the glass dock pill
        val rimColor = when (activeHoliday) {
            Holiday.CHRISTMAS -> Color(0xFFEFF8FF)
            Holiday.TET -> Color(0xFFFFD54F)
            Holiday.NEW_YEAR -> Color(0xFFFFF59D)
            Holiday.VALENTINE -> Color(0xFFFDA4AF)
            Holiday.MID_AUTUMN -> Color(0xFFFFCA28)
            Holiday.HALLOWEEN -> Color(0xFFC084FC)
            Holiday.NONE -> Color.Transparent
        }
        val rimDepth = (if (activeHoliday == Holiday.CHRISTMAS) 8.5f else 6.0f) * dpPx
        rimPath.reset()
        rimPath.moveTo(0f, 0f)
        rimPath.lineTo(w, 0f)
        rimPath.lineTo(w, rimDepth * 0.45f)
        // Gentle organic snowdrift / shimmer wave across top edge of dock
        val segments = 6
        val segW = w / segments
        for (i in segments - 1 downTo 0) {
            val xRight = (i + 1) * segW
            val xLeft = i * segW
            val xMid = (xLeft + xRight) * 0.5f
            val mound = rimDepth * (0.42f + 0.55f * ((i * 37 + activeHoliday.ordinal * 13) % 5) / 4f)
            rimPath.quadraticTo(xMid, mound, xLeft, rimDepth * 0.40f)
        }
        rimPath.close()
        drawPath(
            path = rimPath,
            brush = Brush.verticalGradient(
                0.0f to rimColor.copy(alpha = (0.34f * boost).coerceIn(0.10f, 0.36f)),
                0.65f to rimColor.copy(alpha = (0.12f * boost).coerceIn(0.04f, 0.14f)),
                1.0f to Color.Transparent,
                startY = 0f,
                endY = rimDepth * 1.1f,
            ),
        )
        // Soft top-edge highlight hairline
        drawLine(
            color = rimColor.copy(alpha = (0.42f * boost).coerceIn(0.14f, 0.45f)),
            start = Offset(w * 0.08f, 0.8f * dpPx),
            end = Offset(w * 0.92f, 0.8f * dpPx),
            strokeWidth = 1.15f * dpPx,
            cap = StrokeCap.Round,
        )

        // 2. Live mini falling/drifting snowflakes & seasonal particles inside the dock glass
        val count = (flakes.size * intensity.particleScale).roundToInt().coerceIn(5, flakes.size)
        val goesUp = activeHoliday == Holiday.VALENTINE || activeHoliday == Holiday.MID_AUTUMN
        for (i in 0 until count) {
            val f = flakes[i]
            val prog = (f.yFrac + t * f.speed) % 1f
            val y = if (goesUp) h * (1.08f - prog * 1.16f) else h * (-0.08f + prog * 1.16f)
            val sway = sin(t * 1.9f + f.phase) * 7f * dpPx
            val x = (w * f.xFrac + sway).coerceIn(4f, w - 4f)
            // Soft entry/exit fade near top & bottom of the dock pill
            val edgeAlpha = (sin(prog * PI.toFloat()).coerceIn(0f, 1f) * 0.88f * boost).coerceIn(0f, 0.92f)
            if (edgeAlpha <= 0.02f) continue

            val dia = f.sizeDp * dpPx
            if (sprites != null) {
                val bmp = when (i % 3) {
                    0 -> sprites.hero
                    1 -> sprites.secondary
                    else -> sprites.spark
                }
                val spin = if (activeHoliday == Holiday.CHRISTMAS || activeHoliday == Holiday.TET) (t * 28f + i * 47f) % 360f else 0f
                drawCenteredSprite(bmp, x, y, dia, edgeAlpha, angleDeg = spin)
            } else {
                drawCircle(color = rimColor.copy(alpha = edgeAlpha), radius = dia * 0.28f, center = Offset(x, y))
            }
        }
    }
}

/**
 * Ultra-light behind-UI seasonal backdrop rendered with cached shaders & subtle corner motifs
 * (0 FPS idle overhead, pure Mochy OLED black aesthetic safe inside `glassRoot`).
 */
@Composable
fun HolidayBackgroundLayer(
    modifier: Modifier = Modifier,
    isDark: Boolean = true,
) {
    val activeHoliday by HolidayEngine.effectiveHoliday.collectAsState()
    val backdropEnabled by HolidayEngine.backdropEnabled.collectAsState()
    if (activeHoliday == Holiday.NONE || !backdropEnabled) return

    val palette = remember(activeHoliday, isDark) { activeHoliday.backdropPalette(isDark) }

    Box(modifier = modifier.fillMaxSize()) {
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                val w = size.width
                val h = size.height
                if (w <= 0f || h <= 0f) {
                    onDrawBehind {}
                } else {
                    val minDim = min(w, h)
                    val r1 = minDim * 0.90f
                    val r2 = minDim * 0.76f
                    val r3 = minDim * 0.68f

                    val brush1 = Brush.radialGradient(
                        colorStops = arrayOf(
                            0.0f to palette.primaryGlow,
                            0.55f to palette.primaryGlow.copy(alpha = 0.34f),
                            1.0f to Color.Transparent,
                        ),
                        center = Offset.Zero,
                        radius = r1,
                    )
                    val brush2 = Brush.radialGradient(
                        colorStops = arrayOf(
                            0.0f to palette.secondaryGlow,
                            0.58f to palette.secondaryGlow.copy(alpha = 0.30f),
                            1.0f to Color.Transparent,
                        ),
                        center = Offset.Zero,
                        radius = r2,
                    )
                    val brush3 = Brush.radialGradient(
                        colorStops = arrayOf(
                            0.0f to palette.accentGlow,
                            0.55f to palette.accentGlow.copy(alpha = 0.28f),
                            1.0f to Color.Transparent,
                        ),
                        center = Offset.Zero,
                        radius = r3,
                    )

                    val c1 = Offset(w * 0.88f, h * 0.08f)
                    val c2 = Offset(w * 0.10f, h * 0.22f)
                    val c3 = Offset(w * 0.50f, h * 0.96f)

                    // Deterministic corner bokeh specks anchored off center so track text stays spotless
                    val rng = Random(activeHoliday.ordinal * 7919 + 37)
                    val bokeh = Array(10) { idx ->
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
                        val rad = (3.dp.toPx() + rng.nextFloat() * 14.dp.toPx())
                        val col = when (idx % 3) {
                            0 -> palette.primaryGlow
                            1 -> palette.secondaryGlow
                            else -> palette.motifStroke
                        }
                        BokehSpot(bx, by, rad, col, alpha = 0.045f + rng.nextFloat() * 0.065f)
                    }

                    val motifPath = buildHolidayMotifPath(activeHoliday, w, h)
                    val motifStroke = Stroke(width = 1.25.dp.toPx(), cap = StrokeCap.Round)
                    val motifColor = palette.motifStroke.copy(alpha = palette.motifAlpha)

                    onDrawBehind {
                        translate(c1.x, c1.y) {
                            drawCircle(brush = brush1, radius = r1, center = Offset.Zero, alpha = palette.primaryAlpha)
                        }
                        translate(c2.x, c2.y) {
                            drawCircle(brush = brush2, radius = r2, center = Offset.Zero, alpha = palette.secondaryAlpha)
                        }
                        translate(c3.x, c3.y) {
                            drawCircle(brush = brush3, radius = r3, center = Offset.Zero, alpha = palette.accentAlpha)
                        }
                        for (spot in bokeh) {
                            drawCircle(
                                color = spot.color,
                                radius = spot.radius,
                                center = Offset(spot.x, spot.y),
                                alpha = spot.alpha,
                            )
                        }
                        if (!motifPath.isEmpty) {
                            drawPath(path = motifPath, color = motifColor, style = motifStroke)
                        }
                    }
                }
            },
        )
    }
}

@Composable
private fun rememberHolidayCharmPhase(holiday: Holiday): State<Float> {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val windowInfo = LocalWindowInfo.current
    val obscured = LocalAppContentObscured.current
    val timeSec = remember(holiday) { mutableFloatStateOf(0f) }

    LaunchedEffect(holiday, lifecycleOwner, windowInfo) {
        if (holiday == Holiday.NONE || isReducedMotionEnabled(context)) return@LaunchedEffect
        snapshotFlow {
            windowInfo.isWindowFocused &&
                !obscured.value &&
                lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        }.collectLatest { active ->
            if (!active) return@collectLatest
            var lastNs = -1L
            var lastEmitNs = 0L
            val stepNs = 32_000_000L // ~30fps silky charm sway with minimal GPU draw wakeups
            while (isActive) {
                withFrameNanos { now ->
                    if (lastNs >= 0L && now - lastEmitNs >= stepNs) {
                        val dt = ((now - lastNs) / 1_000_000_000f).coerceIn(0f, 0.05f)
                        timeSec.floatValue = (timeSec.floatValue + dt) % 628.3185f
                        lastEmitNs = now
                    }
                    if (lastNs < 0L) lastEmitNs = now
                    lastNs = now
                }
            }
        }
    }
    return timeSec
}

private fun charmTapBounce(tapAtMs: Long): Float {
    if (tapAtMs == 0L) return 1f
    val elapsed = SystemClock.uptimeMillis() - tapAtMs
    if (elapsed !in 0L..260L) return 1f
    val p = elapsed / 260f
    return 1f + 0.24f * sin(p * PI.toFloat())
}

/**
 * Rich behind-logo seasonal charm layer placed inside the Mochy logo Box before `ic_mochy_mark`.
 */
@Composable
fun BoxScope.HolidayLogoBackCharm() {
    val holiday by HolidayEngine.effectiveHoliday.collectAsState()
    if (holiday == Holiday.NONE) return
    val phase = rememberHolidayCharmPhase(holiday)
    val tapAt by HolidayEngine.logoPulseAtMs.collectAsState()

    when (holiday) {
        Holiday.MID_AUTUMN -> Image(
            painter = painterResource(R.drawable.ic_charm_midautumn_moon),
            contentDescription = null,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .size(22.dp)
                .offset(x = 9.dp, y = (-6).dp)
                .graphicsLayer {
                    val t = phase.value
                    val pulse = 0.97f + 0.05f * sin(t * 1.9f)
                    val s = pulse * charmTapBounce(tapAt)
                    scaleX = s
                    scaleY = s
                    alpha = 0.84f + 0.16f * sin(t * 1.9f)
                },
        )
        Holiday.VALENTINE -> Spacer(
            modifier = Modifier
                .align(Alignment.Center)
                .size(46.dp)
                .graphicsLayer {
                    val t = phase.value
                    val s = 0.92f + 0.14f * abs(sin(t * 2.6f))
                    scaleX = s
                    scaleY = s
                    alpha = 0.58f + 0.42f * abs(sin(t * 2.6f))
                }
                .drawWithCache {
                    val glow = Brush.radialGradient(
                        0.0f to Color(0x66F43F5E),
                        1.0f to Color.Transparent,
                    )
                    onDrawBehind { drawCircle(brush = glow) }
                },
        )
        else -> Unit
    }
}

/**
 * Rich animated foreground charms attached cleanly around `ic_mochy_mark` (matching Santa hat + holly,
 * hoa mai + red lantern, New Year party hat, Valentine bow + heart, witch hat, or star lantern).
 */
@Composable
fun BoxScope.HolidayLogoFrontCharm() {
    val holiday by HolidayEngine.effectiveHoliday.collectAsState()
    if (holiday == Holiday.NONE) return
    val phase = rememberHolidayCharmPhase(holiday)
    val tapAt by HolidayEngine.logoPulseAtMs.collectAsState()

    when (holiday) {
        Holiday.CHRISTMAS -> {
            Image(
                painter = painterResource(R.drawable.ic_charm_christmas_hat),
                contentDescription = null,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(31.dp, 25.dp)
                    .offset(x = 6.dp, y = (-12).dp)
                    .graphicsLayer {
                        val t = phase.value
                        val pop = charmTapBounce(tapAt)
                        transformOrigin = TransformOrigin(0.30f, 0.85f)
                        rotationZ = 10f + sin(t * 2.1f) * 3.2f
                        translationY = -abs(sin(t * 2.1f)) * 1.2.dp.toPx()
                        scaleX = pop
                        scaleY = pop
                    },
            )
            Image(
                painter = painterResource(R.drawable.ic_charm_christmas_holly),
                contentDescription = null,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .size(18.dp)
                    .offset(x = (-7).dp, y = 4.dp)
                    .graphicsLayer {
                        val t = phase.value
                        rotationZ = cos(t * 1.8f) * 3.0f
                    },
            )
        }
        Holiday.TET -> {
            Image(
                painter = painterResource(R.drawable.ic_charm_tet_mai),
                contentDescription = null,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .size(36.dp)
                    .offset(x = (-7).dp, y = (-8).dp)
                    .graphicsLayer {
                        val t = phase.value
                        val pop = charmTapBounce(tapAt)
                        transformOrigin = TransformOrigin(0.15f, 0.35f)
                        rotationZ = sin(t * 1.6f) * 2.8f
                        scaleX = pop
                        scaleY = pop
                    },
            )
            Image(
                painter = painterResource(R.drawable.ic_charm_tet_lantern),
                contentDescription = null,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(17.dp, 22.dp)
                    .offset(x = 7.dp, y = 8.dp)
                    .graphicsLayer {
                        val t = phase.value
                        transformOrigin = TransformOrigin(0.5f, 0.05f)
                        rotationZ = sin(t * 2.4f) * 7.5f
                    },
            )
        }
        Holiday.NEW_YEAR -> {
            Image(
                painter = painterResource(R.drawable.ic_charm_newyear_hat),
                contentDescription = null,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(25.dp, 27.dp)
                    .offset(x = 6.dp, y = (-14).dp)
                    .graphicsLayer {
                        val t = phase.value
                        val pop = charmTapBounce(tapAt)
                        transformOrigin = TransformOrigin(0.45f, 0.88f)
                        rotationZ = 16f + sin(t * 2.8f) * 4.2f
                        translationY = -abs(sin(t * 2.8f)) * 1.5.dp.toPx()
                        scaleX = pop
                        scaleY = pop
                    },
            )
            Canvas(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(12.dp)
                    .offset(x = 6.dp, y = (-3).dp)
                    .graphicsLayer {
                        val t = phase.value
                        val tw = 0.72f + 0.38f * abs(sin(t * 3.4f))
                        scaleX = tw
                        scaleY = tw
                        rotationZ = t * 42f
                        alpha = 0.45f + 0.55f * abs(sin(t * 3.4f))
                    },
            ) {
                val r = size.minDimension * 0.45f
                val cx = size.width * 0.5f
                val cy = size.height * 0.5f
                drawLine(Color(0xFFFDE047), Offset(cx, cy - r), Offset(cx, cy + r), 2.2f, StrokeCap.Round)
                drawLine(Color(0xFFFDE047), Offset(cx - r, cy), Offset(cx + r, cy), 2.2f, StrokeCap.Round)
            }
        }
        Holiday.VALENTINE -> {
            Image(
                painter = painterResource(R.drawable.ic_charm_valentine_bow),
                contentDescription = null,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(25.dp, 21.dp)
                    .offset(x = 7.dp, y = (-9).dp)
                    .graphicsLayer {
                        val t = phase.value
                        val pop = charmTapBounce(tapAt)
                        transformOrigin = TransformOrigin(0.5f, 0.55f)
                        rotationZ = 16f + sin(t * 2.2f) * 3.2f
                        scaleX = pop
                        scaleY = pop
                    },
            )
            Image(
                painter = painterResource(R.drawable.ic_charm_valentine_heart),
                contentDescription = null,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(14.dp)
                    .offset(x = 12.dp, y = 2.dp)
                    .graphicsLayer {
                        val t = phase.value
                        val beat = (1.0f + 0.18f * abs(sin(t * 3.1f))) * charmTapBounce(tapAt)
                        scaleX = beat
                        scaleY = beat
                        translationY = -sin(t * 3.1f) * 1.8.dp.toPx()
                    },
            )
        }
        Holiday.HALLOWEEN -> {
            Image(
                painter = painterResource(R.drawable.ic_charm_halloween_hat),
                contentDescription = null,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(32.dp, 24.dp)
                    .offset(x = 5.dp, y = (-12).dp)
                    .graphicsLayer {
                        val t = phase.value
                        val pop = charmTapBounce(tapAt)
                        transformOrigin = TransformOrigin(0.45f, 0.85f)
                        rotationZ = 10f + cos(t * 1.7f) * 3.8f
                        translationY = sin(t * 2.0f) * 1.8.dp.toPx()
                        scaleX = pop
                        scaleY = pop
                    },
            )
        }
        Holiday.MID_AUTUMN -> {
            Image(
                painter = painterResource(R.drawable.ic_charm_midautumn_star),
                contentDescription = null,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .size(19.dp, 26.dp)
                    .offset(x = (-10).dp, y = 16.dp)
                    .graphicsLayer {
                        val t = phase.value
                        val pop = charmTapBounce(tapAt)
                        transformOrigin = TransformOrigin(0.5f, 0.05f)
                        rotationZ = sin(t * 2.2f) * 6.5f
                        scaleX = pop
                        scaleY = pop
                    },
            )
        }
        Holiday.NONE -> Unit
    }
}

@Composable
fun HolidayLogoCharm(modifier: Modifier = Modifier) {
    // Legacy helper kept for API compatibility; delegates to HolidayLogoFrontCharm when needed.
    Box(modifier = modifier) {
        HolidayLogoFrontCharm()
    }
}

// --------------------------------------------------------------------------------------------
// Holiday Preview BottomSheet ("/holiday", "mochy://holiday", VersionCard long-press)
// --------------------------------------------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class)
fun showHolidaySecretSheet(popup: PopupSheetState) {
    popup.show {
        val context = LocalContext.current
        val mode by HolidayEngine.mode.collectAsState()
        val effective by HolidayEngine.effectiveHoliday.collectAsState()
        val backdropOn by HolidayEngine.backdropEnabled.collectAsState()
        val intensity by HolidayEngine.intensity.collectAsState()
        val autoToday = remember { HolidayResolver.detectByDate() }
        val vi = remember { Locale.getDefault().language.equals("vi", ignoreCase = true) }

        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column {
                    Text(
                        text = if (vi) "Secret Ngày Lễ" else "Holiday Secrets",
                        color = Color.White,
                        fontFamily = InterFontFamily,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = if (vi) {
                            "Hôm nay: ${autoToday.localizedName(true)}" +
                                if (effective != Holiday.NONE) " · Đang bật ${effective.localizedName(true)}" else ""
                        } else {
                            "Today: ${autoToday.localizedName(false)}" +
                                if (effective != Holiday.NONE) " · Active: ${effective.localizedName(false)}" else ""
                        },
                        color = Color.White.copy(alpha = 0.62f),
                        fontFamily = InterFontFamily,
                        fontSize = 12.5.sp,
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.12f))
                        .clickable { popup.dismiss() }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = if (vi) "Đóng" else "Done",
                        color = Color.White,
                        fontFamily = InterFontFamily,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            // Live 60fps VectorDrawable + PathMeasure particle preview stage
            HolidaySecretPreviewStage(
                holiday = effective,
                vi = vi,
                modifier = Modifier.fillMaxWidth(),
            )

            // Mode selector: Auto | Off | Force
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                val modes = listOf(
                    Triple(if (vi) "Tự động" else "Auto", mode is HolidayMode.Auto) {
                        HolidayEngine.setMode(context, HolidayMode.Auto)
                    },
                    Triple(if (vi) "Tắt" else "Off", mode is HolidayMode.Off) {
                        HolidayEngine.setMode(context, HolidayMode.Off)
                    },
                    Triple(if (vi) "Ép chạy" else "Force", mode is HolidayMode.Force) {
                        val target = (mode as? HolidayMode.Force)?.holiday
                            ?: effective.takeIf { it != Holiday.NONE }
                            ?: Holiday.CHRISTMAS
                        HolidayEngine.setMode(context, HolidayMode.Force(target))
                        HolidayEngine.fireBurst(target, count = 36, showToast = true)
                    },
                )
                modes.forEach { (label, selected, onClick) ->
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) Color.White else MenuRowSurface)
                            .clickable(onClick = onClick),
                    ) {
                        Text(
                            text = label,
                            color = if (selected) Color.Black else Color.White.copy(alpha = 0.85f),
                            fontFamily = InterFontFamily,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            // Background aura toggle
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MenuRowSurface)
                    .clickable { HolidayEngine.setBackdropEnabled(context, !backdropOn) }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (vi) "Hiệu ứng nền mùa lễ" else "Seasonal Background Aura",
                        color = Color.White,
                        fontFamily = InterFontFamily,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = if (vi) "Ánh sáng & họa tiết mờ phía sau giao diện" else "Subtle glow & corner motif behind UI",
                        color = Color.White.copy(alpha = 0.56f),
                        fontFamily = InterFontFamily,
                        fontSize = 11.5.sp,
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (backdropOn) Color.White else Color.White.copy(alpha = 0.14f))
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = if (backdropOn) (if (vi) "Đang bật" else "On") else (if (vi) "Đang tắt" else "Off"),
                        color = if (backdropOn) Color.Black else Color.White.copy(alpha = 0.8f),
                        fontFamily = InterFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            // Intensity selector: Subtle | Balanced | Festive (Mochy-style segmented pill row)
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                HolidayIntensity.entries.forEach { level ->
                    val selected = intensity == level
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .height(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) Color.White.copy(alpha = 0.18f) else MenuRowSurface)
                            .border(
                                width = if (selected) 1.dp else 0.5.dp,
                                color = if (selected) Color.White.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.10f),
                                shape = RoundedCornerShape(10.dp),
                            )
                            .clickable { HolidayEngine.setIntensity(context, level) },
                    ) {
                        Text(
                            text = level.label(vi),
                            color = if (selected) Color.White else Color.White.copy(alpha = 0.68f),
                            fontFamily = InterFontFamily,
                            fontSize = 12.5.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        )
                    }
                }
            }

            // 6 quick holiday chips
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Holiday.selectable.forEach { holiday ->
                    val isSelected = (mode as? HolidayMode.Force)?.holiday == holiday ||
                        (mode is HolidayMode.Auto && effective == holiday)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (isSelected) holiday.accentColor.copy(alpha = 0.22f) else MenuRowSurface)
                            .border(
                                width = if (isSelected) 1.dp else 0.6.dp,
                                color = if (isSelected) holiday.accentColor else Color.White.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(14.dp),
                            )
                            .clickable {
                                HolidayEngine.setMode(context, HolidayMode.Force(holiday))
                                HolidayEngine.fireBurst(holiday, count = 36, showToast = true)
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(holiday.accentColor),
                        )
                        Column {
                            Text(
                                text = holiday.localizedName(vi),
                                color = Color.White,
                                fontFamily = InterFontFamily,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = holiday.dateHint,
                                color = Color.White.copy(alpha = 0.56f),
                                fontFamily = InterFontFamily,
                                fontSize = 10.5.sp,
                            )
                        }
                    }
                }
            }

            // Actions: Fire Burst + Reset Auto
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .clickable {
                            val target = effective.takeIf { it != Holiday.NONE } ?: Holiday.selectable.random()
                            HolidayEngine.fireBurst(
                                holiday = target,
                                count = 42,
                                temporarySec = if (HolidayResolver.resolve(mode) == Holiday.NONE) 6L else 0L,
                                showToast = true,
                            )
                        },
                ) {
                    Text(
                        text = if (vi) "Bắn Burst" else "Fire Burst",
                        color = Color.Black,
                        fontFamily = InterFontFamily,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(CircleShape)
                        .background(MenuRowSurface)
                        .clickable {
                            HolidayEngine.setMode(context, HolidayMode.Auto)
                        },
                ) {
                    Text(
                        text = if (vi) "Về Tự động" else "Reset Auto",
                        color = Color.White,
                        fontFamily = InterFontFamily,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            Text(
                text = if (vi) {
                    "Mẹo ẩn: chạm logo Mochy 7 lần · gõ từ khoá lễ (noel, tet, trung thu, halloween, valentine, secret) · bấm tim 5 lần liên tiếp."
                } else {
                    "Secret triggers: tap Mochy logo 7x · search holiday keywords (noel, tet, valentine, halloween, secret) · tap Like 5x fast."
                },
                color = Color.White.copy(alpha = 0.50f),
                fontFamily = InterFontFamily,
                fontSize = 11.5.sp,
                lineHeight = 16.sp,
            )
        }
    }
}
