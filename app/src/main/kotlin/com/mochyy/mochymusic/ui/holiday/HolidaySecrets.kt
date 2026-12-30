// HolidaySecrets.kt — Lightweight, battery-friendly holiday Easter eggs & cached snow caps for Mochy Music.

package com.mochyy.mochymusic.ui.holiday

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.constants.HolidayBackdropDisabledKey
import com.mochyy.mochymusic.constants.HolidayDisabledKey
import com.mochyy.mochymusic.constants.HolidayIntensityKey
import com.mochyy.mochymusic.ui.component.HapticCue
import com.mochyy.mochymusic.ui.component.MochyHaptics
import com.mochyy.mochymusic.ui.component.TopToaster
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
        maxParticles = 18,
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
        maxParticles = 14,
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
        maxParticles = 22,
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
        maxParticles = 14,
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
        maxParticles = 10,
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
        maxParticles = 10,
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
// Full-Screen Vector Particle Overlay Entry
// --------------------------------------------------------------------------------------------

internal fun isReducedMotionEnabled(context: Context): Boolean = runCatching {
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
}.getOrDefault(false)

@Composable
fun HolidayOverlay(
    modifier: Modifier = Modifier,
    playerProgress: () -> Float = { 0f },
) {
    HolidayVectorOverlayContent(
        modifier = modifier,
        playerProgress = playerProgress,
    )
}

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
        primaryGlow = Color(0xFFD92626),
        secondaryGlow = Color(0xFFF5B700),
        accentGlow = Color(0xFFC81D25),
        motifStroke = Color(0xFFFFD54F),
        primaryAlpha = 0.20f,
        secondaryAlpha = 0.17f,
        accentAlpha = 0.11f,
        motifAlpha = 0.11f,
    ) else HolidayBackdropPalette(
        primaryGlow = Color(0xFFE55B65),
        secondaryGlow = Color(0xFFEAB308),
        accentGlow = Color(0xFFDC4C46),
        motifStroke = Color(0xFF9E2A2B),
        primaryAlpha = 0.13f,
        secondaryAlpha = 0.11f,
        accentAlpha = 0.07f,
        motifAlpha = 0.08f,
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
            // Subtle golden festive shimmer wisps complementing the baked Hoa Mai / Hoa Dao canopy & glowing red lanterns
            moveTo(w * 0.02f, h * 0.072f)
            cubicTo(w * 0.16f, h * 0.092f, w * 0.26f, h * 0.074f, w * 0.39f, h * 0.126f)
            moveTo(w * 0.98f, h * 0.064f)
            cubicTo(w * 0.86f, h * 0.094f, w * 0.76f, h * 0.074f, w * 0.64f, h * 0.130f)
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


private data class DockFlake(
    val xFrac: Float,
    val yFrac: Float,
    val sizeDp: Float,
    val speed: Float,
    val phase: Float,
)

private fun buildSnowDriftPath(
    path: Path,
    startX: Float,
    endX: Float,
    lobeW: Float,
    lobes: Int,
    maxDepth: Float,
    yOffset: Float,
    depthScale: Float,
    seed: Int,
) {
    path.reset()
    path.moveTo(startX, yOffset)
    path.lineTo(endX, yOffset)
    path.quadraticTo(
        endX - lobeW * 0.15f,
        yOffset + maxDepth * 0.48f * depthScale,
        endX - lobeW * 0.38f,
        yOffset + maxDepth * 0.42f * depthScale,
    )
    for (i in lobes - 1 downTo 0) {
        val xRight = startX + (i + 1) * lobeW
        val xLeft = startX + i * lobeW
        val xMid = (xLeft + xRight) * 0.5f
        val hSeed = ((i * 29 + seed * 17 + 7) % 7) / 6f
        val dip = maxDepth * (0.58f + 0.52f * hSeed) * depthScale
        val valley = maxDepth * (0.34f + 0.22f * (((i + seed) * 13) % 4) / 3f) * depthScale
        if (i == 0) {
            path.quadraticTo(xMid, yOffset + dip, startX, yOffset + maxDepth * 0.30f * depthScale)
        } else {
            path.quadraticTo(xMid, yOffset + dip, xLeft, yOffset + valley)
        }
    }
    path.close()
}

/**
 * Zero-allocation cached 3D snow-cap / seasonal frost clinging along the top edge of glass chrome.
 * Paths & gradient Brushes are built once inside drawWithCache and reused across all frames.
 */
private fun Modifier.holidaySnowCap(
    holiday: Holiday,
    compact: Boolean,
    seed: Int,
    alphaProvider: () -> Float,
): Modifier = drawWithCache {
    val w = size.width
    val h = size.height
    if (w <= 2f || h <= 2f || holiday == Holiday.NONE) {
        onDrawBehind {}
    } else {
        val dpPx = density
        when (holiday) {
            Holiday.CHRISTMAS -> {
                val baseDepth = (if (compact) 4.4f else 7.4f) * dpPx
                val maxDepth = baseDepth.coerceAtMost(h * (if (compact) 0.34f else 0.24f))
                val startX = w * (if (compact) 0.04f else 0.015f)
                val endX = w * (if (compact) 0.96f else 0.985f)
                val span = (endX - startX).coerceAtLeast(1f)
                val lobes = if (compact) 4 else 8
                val lobeW = span / lobes

                val shadowPath = Path()
                val fillPath = Path()
                buildSnowDriftPath(shadowPath, startX, endX, lobeW, lobes, maxDepth, 1.6f * dpPx, 1.06f, seed)
                buildSnowDriftPath(fillPath, startX, endX, lobeW, lobes, maxDepth, 0f, 1.0f, seed)

                val snowBrush = Brush.verticalGradient(
                    0.0f to Color(0xFAFFFFFF),
                    0.58f to Color(0xF5F2F8FF),
                    1.0f to Color(0xEBCDE4FA),
                    startY = 0f,
                    endY = maxDepth * 1.15f,
                )
                val crestStart = Offset(startX + span * 0.08f, 0.9f * dpPx)
                val crestEnd = Offset(endX - span * 0.08f, 0.9f * dpPx)
                val crestStroke = 1.1f * dpPx
                val sparks = if (!compact) {
                    Array(4) { s ->
                        Offset(
                            startX + span * (0.14f + s * 0.24f),
                            maxDepth * (0.28f + (s % 2) * 0.16f),
                        )
                    }
                } else emptyArray()
                val sparkR = 1.15f * dpPx

                onDrawBehind {
                    val a = alphaProvider().coerceIn(0f, 1f)
                    if (a <= 0.01f) return@onDrawBehind
                    drawPath(path = shadowPath, color = Color.Black, alpha = 0.44f * a)
                    drawPath(path = fillPath, brush = snowBrush, alpha = a)
                    drawLine(
                        color = Color.White,
                        start = crestStart,
                        end = crestEnd,
                        strokeWidth = crestStroke,
                        cap = StrokeCap.Round,
                        alpha = 0.95f * a,
                    )
                    for (pt in sparks) {
                        drawCircle(color = Color.White, radius = sparkR, center = pt, alpha = 0.95f * a)
                    }
                }
            }
            Holiday.TET -> {
                val depth = (if (compact) 4.2f else 6.8f) * dpPx
                val wash = Brush.verticalGradient(
                    0.0f to Color(0x88FDE047),
                    0.46f to Color(0x3AF472B6),
                    0.82f to Color(0x18DC2626),
                    1.0f to Color.Transparent,
                    startY = 0f,
                    endY = depth,
                )
                val crestStart = Offset(w * 0.06f, 0.9f * dpPx)
                val crestEnd = Offset(w * 0.94f, 0.9f * dpPx)
                val crestStroke = 1.15f * dpPx
                val bloomCount = if (compact) 2 else 5
                val bloomCenters = Array(bloomCount) { i ->
                    val frac = if (bloomCount == 1) 0.5f else 0.11f + i * (0.78f / (bloomCount - 1))
                    Offset(w * frac, (2.2f + (i % 2) * 1.4f) * dpPx)
                }
                val bloomR = (if (compact) 2.2f else 3.0f) * dpPx
                val petalR = bloomR * 0.52f
                val petalDist = bloomR * 0.58f
                val sparkCount = if (compact) 2 else 6
                val sparks = Array(sparkCount) { i ->
                    Offset(
                        w * (0.07f + ((i * 37 + seed * 13) % 86) / 100f),
                        (1.2f + (i % 3) * 1.2f) * dpPx,
                    )
                }
                val sparkR = 1.05f * dpPx

                onDrawBehind {
                    val a = alphaProvider().coerceIn(0f, 1f)
                    if (a <= 0.01f) return@onDrawBehind
                    drawRect(brush = wash, size = Size(w, depth), alpha = a)
                    drawLine(
                        color = Color(0xFFFFF59D),
                        start = crestStart,
                        end = crestEnd,
                        strokeWidth = crestStroke,
                        cap = StrokeCap.Round,
                        alpha = 0.74f * a,
                    )
                    // Miniature 5-petal golden Hoa Mai & pink Hoa Dao blooms perched softly along the glass rim
                    for (i in bloomCenters.indices) {
                        val center = bloomCenters[i]
                        val isMai = (i + seed) % 2 == 0
                        val petalColor = if (isMai) Color(0xFFFDE047) else Color(0xFFF9A8D4)
                        val coreColor = if (isMai) Color(0xFFEA580C) else Color(0xFFDB2777)
                        for (k in 0 until 5) {
                            val rad = (k * 72.0 - 90.0) * PI / 180.0
                            drawCircle(
                                color = petalColor,
                                radius = petalR,
                                center = Offset(
                                    center.x + (cos(rad) * petalDist).toFloat(),
                                    center.y + (sin(rad) * petalDist).toFloat(),
                                ),
                                alpha = 0.90f * a,
                            )
                        }
                        drawCircle(color = coreColor, radius = bloomR * 0.34f, center = center, alpha = 0.95f * a)
                    }
                    // Warm golden sparkle motes
                    for (sp in sparks) {
                        drawCircle(color = Color(0xFFFFFBEB), radius = sparkR, center = sp, alpha = 0.85f * a)
                    }
                }
            }
            Holiday.NEW_YEAR -> {
                val depth = (if (compact) 3.2f else 4.8f) * dpPx
                val wash = Brush.verticalGradient(
                    0.0f to Color(0x7AFFF59D),
                    1.0f to Color.Transparent,
                    startY = 0f,
                    endY = depth,
                )
                val lineStart = Offset(w * 0.08f, 0.8f * dpPx)
                val lineEnd = Offset(w * 0.92f, 0.8f * dpPx)
                val lineStroke = 1.2f * dpPx
                onDrawBehind {
                    val a = alphaProvider().coerceIn(0f, 1f)
                    if (a <= 0.01f) return@onDrawBehind
                    drawRect(brush = wash, size = Size(w, depth), alpha = a)
                    drawLine(
                        color = Color(0xFFFFD54F),
                        start = lineStart,
                        end = lineEnd,
                        strokeWidth = lineStroke,
                        cap = StrokeCap.Round,
                        alpha = 0.78f * a,
                    )
                }
            }
            Holiday.VALENTINE -> {
                val depth = (if (compact) 3.6f else 5.4f) * dpPx
                val wash = Brush.verticalGradient(
                    0.0f to Color(0x75FBCFE8),
                    0.6f to Color(0x2EF43F5E),
                    1.0f to Color.Transparent,
                    startY = 0f,
                    endY = depth,
                )
                onDrawBehind {
                    val a = alphaProvider().coerceIn(0f, 1f)
                    if (a <= 0.01f) return@onDrawBehind
                    drawRect(brush = wash, size = Size(w, depth), alpha = a)
                }
            }
            Holiday.MID_AUTUMN -> {
                val depth = (if (compact) 3.4f else 5.2f) * dpPx
                val wash = Brush.verticalGradient(
                    0.0f to Color(0x75FEF3C7),
                    0.6f to Color(0x29F59E0B),
                    1.0f to Color.Transparent,
                    startY = 0f,
                    endY = depth,
                )
                onDrawBehind {
                    val a = alphaProvider().coerceIn(0f, 1f)
                    if (a <= 0.01f) return@onDrawBehind
                    drawRect(brush = wash, size = Size(w, depth), alpha = a)
                }
            }
            Holiday.HALLOWEEN -> {
                val depth = (if (compact) 3.4f else 5.2f) * dpPx
                val wash = Brush.verticalGradient(
                    0.0f to Color(0x5CD8B4FE),
                    0.6f to Color(0x297C3AED),
                    1.0f to Color.Transparent,
                    startY = 0f,
                    endY = depth,
                )
                onDrawBehind {
                    val a = alphaProvider().coerceIn(0f, 1f)
                    if (a <= 0.01f) return@onDrawBehind
                    drawRect(brush = wash, size = Size(w, depth), alpha = a)
                }
            }
            Holiday.NONE -> onDrawBehind {}
        }
    }
}

/**
 * Static zero-FPS cached sculpted snow-cap / seasonal rim mounted on glass pills, chips, avatars, or MiniPlayer.
 */
@Composable
fun HolidayPillSnowCap(
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    seed: Int = 0,
    alphaProvider: () -> Float = { 1f },
) {
    val activeHoliday by HolidayEngine.effectiveHoliday.collectAsState()
    if (activeHoliday == Holiday.NONE) return
    val currentAlpha by rememberUpdatedState(alphaProvider)
    Spacer(
        modifier = modifier
            .fillMaxSize()
            .holidaySnowCap(
                holiday = activeHoliday,
                compact = compact,
                seed = seed,
                alphaProvider = { currentAlpha() },
            ),
    )
}

/**
 * Sculpted snowy cap (cached static layer) + ultra-light ~20fps mini snowflakes reusing pre-tinted
 * sprites from HolidayVectorAtlasCache (0 ColorFilter allocs, 0 RenderNode copy, isolated graphicsLayer).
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
    val currentObscured by rememberUpdatedState(obscured)
    val atlas = rememberHolidayVectorAtlas(activeHoliday)
    val timeSec = remember(activeHoliday) { mutableFloatStateOf(0f) }

    LaunchedEffect(activeHoliday, lifecycleOwner, windowInfo) {
        if (isReducedMotionEnabled(context)) return@LaunchedEffect
        snapshotFlow {
            windowInfo.isWindowFocused &&
                !currentObscured() &&
                lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        }.collectLatest { running ->
            if (!running) return@collectLatest
            var lastNs = -1L
            var lastEmitNs = 0L
            val stepNs = 48_000_000L // ~20fps ultra-light dock snowfall
            while (isActive) {
                withFrameNanos { now ->
                    if (lastNs >= 0L && now - lastEmitNs >= stepNs) {
                        val dt = ((now - lastNs) / 1_000_000_000f).coerceIn(0f, 0.08f)
                        timeSec.floatValue = (timeSec.floatValue + dt) % 628.3185f
                        lastEmitNs = now
                    }
                    if (lastNs < 0L) lastEmitNs = now
                    lastNs = now
                }
            }
        }
    }

    val flakes = remember(activeHoliday) {
        val rng = Random(activeHoliday.ordinal * 3571 + 19)
        List(7) { idx ->
            DockFlake(
                xFrac = ((idx + 0.25f + rng.nextFloat() * 0.5f) / 7f).coerceIn(0.06f, 0.94f),
                yFrac = rng.nextFloat(),
                sizeDp = 7.0f + rng.nextFloat() * 6.5f,
                speed = 0.20f + rng.nextFloat() * 0.22f,
                phase = rng.nextFloat() * (2f * PI.toFloat()),
            )
        }
    }
    val capAlpha = (intensity.canopyAlpha * 1.15f).coerceIn(0.75f, 1f)

    Box(modifier = modifier.fillMaxSize()) {
        // 1. Ultra-light ~20fps pre-tinted dock flakes on isolated hardware layer (no ColorFilter / matrix churn)
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(),
        ) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas
            val t = timeSec.floatValue
            val dpPx = density
            val count = (flakes.size * intensity.particleScale).roundToInt().coerceIn(4, flakes.size)
            val goesUp = activeHoliday == Holiday.VALENTINE || activeHoliday == Holiday.MID_AUTUMN
            val icons = atlas?.icons

            for (i in 0 until count) {
                val f = flakes[i]
                val prog = (f.yFrac + t * f.speed) % 1f
                val y = if (goesUp) h * (1.08f - prog * 1.16f) else h * (-0.08f + prog * 1.16f)
                val sway = sin(t * 1.7f + f.phase) * 6f * dpPx
                val x = (w * f.xFrac + sway).coerceIn(4f, w - 4f)
                val edgeAlpha = (sin(prog * PI.toFloat()).coerceIn(0f, 1f) * 0.90f).coerceIn(0f, 0.94f)
                if (edgeAlpha <= 0.02f) continue

                val px = (f.sizeDp * dpPx).roundToInt().coerceAtLeast(4)
                val half = px / 2
                if (icons != null && icons.isNotEmpty()) {
                    val ambientIconCount = if (activeHoliday == Holiday.TET && icons.size > 5) 5 else icons.size
                    val sprite = icons[i % ambientIconCount]
                    drawImage(
                        image = sprite,
                        dstOffset = IntOffset(x.roundToInt() - half, y.roundToInt() - half),
                        dstSize = IntSize(px, px),
                        alpha = edgeAlpha,
                    )
                } else {
                    drawCircle(color = Color.White.copy(alpha = edgeAlpha), radius = px * 0.24f, center = Offset(x, y))
                }
            }
        }

        // 2. Cached static 3D snow cap along the dock top rim (0 path/brush allocations during snowfall)
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .holidaySnowCap(
                    holiday = activeHoliday,
                    compact = false,
                    seed = 3,
                    alphaProvider = { capAlpha },
                ),
        )
    }
}

/**
 * Ultra-light behind-UI seasonal backdrop rendered from a single pre-baked 180x360 ImageBitmap
 * (0 FPS idle overhead, >95% less GPU fill inside glassRoot than 3 full-screen radial shaders).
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
    val backdropBmp = rememberHolidayBackdropBitmap(activeHoliday, isDark)

    Spacer(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val w = size.width
                val h = size.height
                if (w <= 0f || h <= 0f) {
                    onDrawBehind {}
                } else {
                    val dstSize = IntSize(w.roundToInt().coerceAtLeast(1), h.roundToInt().coerceAtLeast(1))
                    val motifPath = buildHolidayMotifPath(activeHoliday, w, h)
                    val motifStroke = Stroke(width = 1.25.dp.toPx(), cap = StrokeCap.Round)
                    val motifColor = palette.motifStroke.copy(alpha = palette.motifAlpha)
                    onDrawBehind {
                        backdropBmp?.let { bmp ->
                            drawImage(image = bmp, dstSize = dstSize)
                        }
                        if (!motifPath.isEmpty) {
                            drawPath(path = motifPath, color = motifColor, style = motifStroke)
                        }
                    }
                }
            },
    )
}

/**
 * One-shot spring bounce for logo charms on tap (0 FPS when idle so MainActivity.glassRoot
 * NEVER re-records the full screen or re-blurs FrostedChromeGlass while resting/scrolling).
 */
@Composable
private fun rememberCharmTapScale(tapAtMs: Long): State<Float> {
    val scale = remember { Animatable(1f) }
    LaunchedEffect(tapAtMs) {
        if (tapAtMs == 0L) return@LaunchedEffect
        scale.snapTo(1.24f)
        scale.animateTo(1f, animationSpec = spring(dampingRatio = 0.52f, stiffness = Spring.StiffnessMedium))
    }
    return scale.asState()
}

/**
 * Rich behind-logo seasonal charm layer placed inside the Mochy logo Box before `ic_mochy_mark`.
 * 0 FPS idle overhead so glassRoot stays completely static until user scrolls.
 */
@Composable
fun BoxScope.HolidayLogoBackCharm(
    visible: () -> Boolean = { true },
) {
    val holiday by HolidayEngine.effectiveHoliday.collectAsState()
    if (holiday != Holiday.MID_AUTUMN && holiday != Holiday.VALENTINE) return
    val tapAt by HolidayEngine.logoPulseAtMs.collectAsState()
    val tapScale = rememberCharmTapScale(tapAt)

    when (holiday) {
        Holiday.MID_AUTUMN -> Image(
            painter = painterResource(R.drawable.ic_charm_midautumn_moon),
            contentDescription = null,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .size(22.dp)
                .offset(x = 9.dp, y = (-6).dp)
                .graphicsLayer {
                    val s = tapScale.value
                    scaleX = s
                    scaleY = s
                    alpha = if (visible()) 0.95f else 0f
                },
        )
        Holiday.VALENTINE -> Spacer(
            modifier = Modifier
                .align(Alignment.Center)
                .size(46.dp)
                .graphicsLayer {
                    val s = tapScale.value
                    scaleX = s
                    scaleY = s
                    alpha = if (visible()) 0.78f else 0f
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
 * Rich foreground charms attached cleanly around `ic_mochy_mark` (Santa hat + holly, hoa mai +
 * red lantern, New Year party hat, Valentine bow + heart, witch hat, or star lantern).
 * 0 FPS idle (animates strictly on tap) so MainActivity.glassRoot never thrashes live blur!
 */
@Composable
fun BoxScope.HolidayLogoFrontCharm(
    visible: () -> Boolean = { true },
) {
    val holiday by HolidayEngine.effectiveHoliday.collectAsState()
    if (holiday == Holiday.NONE) return
    val tapAt by HolidayEngine.logoPulseAtMs.collectAsState()
    val tapScale = rememberCharmTapScale(tapAt)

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
                        val pop = tapScale.value
                        transformOrigin = TransformOrigin(0.30f, 0.85f)
                        rotationZ = 10f
                        scaleX = pop
                        scaleY = pop
                        alpha = if (visible()) 1f else 0f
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
                        alpha = if (visible()) 1f else 0f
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
                        val pop = tapScale.value
                        transformOrigin = TransformOrigin(0.15f, 0.35f)
                        scaleX = pop
                        scaleY = pop
                        alpha = if (visible()) 1f else 0f
                    },
            )
            Image(
                painter = painterResource(R.drawable.ic_charm_tet_lantern),
                contentDescription = null,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(19.dp, 25.dp)
                    .offset(x = 8.dp, y = 9.dp)
                    .graphicsLayer {
                        val pop = tapScale.value
                        transformOrigin = TransformOrigin(0.5f, 0.1f)
                        scaleX = pop
                        scaleY = pop
                        alpha = if (visible()) 1f else 0f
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
                        val pop = tapScale.value
                        transformOrigin = TransformOrigin(0.45f, 0.88f)
                        rotationZ = 16f
                        scaleX = pop
                        scaleY = pop
                        alpha = if (visible()) 1f else 0f
                    },
            )
            Canvas(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(12.dp)
                    .offset(x = 6.dp, y = (-3).dp)
                    .graphicsLayer {
                        alpha = if (visible()) 0.92f else 0f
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
                        val pop = tapScale.value
                        transformOrigin = TransformOrigin(0.5f, 0.55f)
                        rotationZ = 16f
                        scaleX = pop
                        scaleY = pop
                        alpha = if (visible()) 1f else 0f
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
                        val pop = tapScale.value
                        scaleX = pop
                        scaleY = pop
                        alpha = if (visible()) 1f else 0f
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
                        val pop = tapScale.value
                        transformOrigin = TransformOrigin(0.45f, 0.85f)
                        rotationZ = 10f
                        scaleX = pop
                        scaleY = pop
                        alpha = if (visible()) 1f else 0f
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
                        val pop = tapScale.value
                        transformOrigin = TransformOrigin(0.5f, 0.05f)
                        scaleX = pop
                        scaleY = pop
                        alpha = if (visible()) 1f else 0f
                    },
            )
        }
        Holiday.NONE -> Unit
    }
}
