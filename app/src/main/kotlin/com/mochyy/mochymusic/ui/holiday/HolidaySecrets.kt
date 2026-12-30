// HolidaySecrets.kt — Lightweight, battery-friendly holiday Easter eggs & cached snow caps for Mochy Music.

package com.mochyy.mochymusic.ui.holiday

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.constants.HolidayBackdropDisabledKey
import com.mochyy.mochymusic.constants.HolidayCalendarSyncKey
import com.mochyy.mochymusic.constants.HolidayDisabledKey
import com.mochyy.mochymusic.constants.HolidayIntensityKey
import com.mochyy.mochymusic.ui.component.HapticCue
import com.mochyy.mochymusic.ui.component.LocalMochyHaptics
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
        dateHint = "01/12 – 06/01",
        badgeText = "Noel",
        viGreeting = "Mochy chúc bạn Giáng sinh ấm áp",
        enGreeting = "Mochy wishes you a cozy Christmas",
        maxParticles = 18,
        accentColor = Color(0xFFB3E5FC),
        palette = listOf(Color(0xFFFFFFFF), Color(0xFFE0F7FA), Color(0xFFB3E5FC)),
    ),
    NEW_YEAR(
        viName = "Tết Dương lịch",
        enName = "New Year",
        dateHint = "30/12 – 02/01",
        badgeText = "Happy New Year",
        viGreeting = "Chúc mừng năm mới — Đón Tết Dương lịch cùng Mochy!",
        enGreeting = "Happy New Year from Mochy!",
        maxParticles = 18,
        accentColor = Color(0xFFFFD700),
        palette = listOf(Color(0xFFFFD700), Color(0xFFFF4081), Color(0xFF00E5FF), Color(0xFFFFFFFF)),
    ),
    TET(
        viName = "Tết Nguyên Đán",
        enName = "Lunar New Year",
        dateHint = "20/01 – 12/02",
        badgeText = "Lì xì",
        viGreeting = "Chúc mừng năm mới — Nghe nhạc phát tài!",
        enGreeting = "Happy Lunar New Year — Good fortune ahead!",
        maxParticles = 96,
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
    fun supportsTapSparks(): Boolean = this == TET || this == NEW_YEAR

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
    SUBTLE("Nhẹ", "Subtle", canopyAlpha = 0.50f, heroTintAlpha = 0.16f, particleScale = 0.54f),
    BALANCED("Vừa", "Balanced", canopyAlpha = 0.78f, heroTintAlpha = 0.24f, particleScale = 0.80f),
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

        // 1. Solar New Year / Đêm giao thừa & Tết Dương lịch: Dec 30 – Jan 2 (takes priority over winter Noel)
        if ((month == 12 && day in 30..31) || (month == 1 && day in 1..2)) {
            return Holiday.NEW_YEAR
        }
        // 2. Noel (Christmas season): Dec 1 – Dec 29 and Jan 3 – Jan 6
        if (month == 12 || (month == 1 && day in 3..6)) {
            return Holiday.CHRISTMAS
        }
        // 3. Tết Nguyên Đán: 17 days before Mùng 1 through 6 days after (for 2027: Jan 20 – Feb 12)
        for (yearOffset in -1..1) {
            val tet = TetDates[today.year + yearOffset] ?: continue
            val start = tet.minusDays(17)
            val end = tet.plusDays(6)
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

    fun resolve(
        mode: HolidayMode,
        today: LocalDate = LocalDate.now(),
        calendarHoliday: Holiday? = null,
    ): Holiday = when (mode) {
        HolidayMode.Off -> Holiday.NONE
        is HolidayMode.Force -> mode.holiday
        HolidayMode.Auto -> calendarHoliday?.takeIf { it != Holiday.NONE } ?: detectByDate(today)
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

    private val _calendarSyncEnabled = MutableStateFlow(false)
    val calendarSyncEnabled: StateFlow<Boolean> = _calendarSyncEnabled.asStateFlow()

    private val _calendarSnapshot = MutableStateFlow<CalendarHolidaySnapshot?>(null)
    val calendarSnapshot: StateFlow<CalendarHolidaySnapshot?> = _calendarSnapshot.asStateFlow()

    val effectiveHoliday: StateFlow<Holiday> = combine(
        _mode,
        _temporaryHoliday,
        _calendarSyncEnabled,
        _calendarSnapshot,
    ) { mode, temp, calSync, calSnap ->
        val calHoliday = if (calSync) calSnap?.activeHoliday else null
        val resolved = HolidayResolver.resolve(mode, calendarHoliday = calHoliday)
        if (resolved != Holiday.NONE) resolved else temp
    }.stateIn(scope, SharingStarted.Eagerly, HolidayResolver.detectByDate())

    internal val bursts = MutableSharedFlow<HolidayBurstEvent>(extraBufferCapacity = 8)
    internal val tapSparks = MutableSharedFlow<Offset>(extraBufferCapacity = 16)

    fun fireTapSpark(position: Offset) {
        if (!effectiveHoliday.value.supportsTapSparks()) return
        tapSparks.tryEmit(position)
    }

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
            val calSync = prefs?.get(HolidayCalendarSyncKey) == true
            if (disabled && _mode.value == HolidayMode.Auto) {
                _mode.value = HolidayMode.Off
            }
            _backdropEnabled.value = !backdropDisabled
            _intensity.value = HolidayIntensity.fromOrdinal(intensityRaw)
            _calendarSyncEnabled.value = calSync
            if (calSync && GoogleCalendarHolidaySync.hasCalendarPermission(appContext)) {
                _calendarSnapshot.value = GoogleCalendarHolidaySync.queryDeviceCalendar(appContext)
            }
        }
    }

    fun setCalendarSyncEnabled(context: Context, enabled: Boolean) {
        val appContext = context.applicationContext
        _calendarSyncEnabled.value = enabled
        scope.launch(Dispatchers.IO) {
            runCatching {
                appContext.dataStore.edit { prefs ->
                    prefs[HolidayCalendarSyncKey] = enabled
                }
            }
            if (enabled && GoogleCalendarHolidaySync.hasCalendarPermission(appContext)) {
                _calendarSnapshot.value = GoogleCalendarHolidaySync.queryDeviceCalendar(appContext)
            } else if (!enabled) {
                _calendarSnapshot.value = null
            }
        }
    }

    fun refreshCalendar(context: Context) {
        val appContext = context.applicationContext
        scope.launch(Dispatchers.IO) {
            if (_calendarSyncEnabled.value && GoogleCalendarHolidaySync.hasCalendarPermission(appContext)) {
                _calendarSnapshot.value = GoogleCalendarHolidaySync.queryDeviceCalendar(appContext)
            }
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
internal fun rememberHolidayPowerSave(): Boolean {
    val context = LocalContext.current
    val power = remember(context) { context.getSystemService(Context.POWER_SERVICE) as? PowerManager }
    val state = remember(power) { mutableStateOf(power?.isPowerSaveMode == true) }
    DisposableEffect(context, power) {
        if (power == null) return@DisposableEffect onDispose { }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                state.value = power.isPowerSaveMode
            }
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }
    return state.value
}

@Composable
internal fun isSeasonalPausedBySystem(): Boolean {
    val context = LocalContext.current
    val powerSave = rememberHolidayPowerSave()
    val reducedMotion = remember(context) { isReducedMotionEnabled(context) }
    return powerSave || reducedMotion || !com.mochyy.mochymusic.ui.utils.AppMotion.enabled
}

@Composable
fun HolidayOverlay(
    modifier: Modifier = Modifier,
    playerProgress: () -> Float = { 0f },
) {
    if (isSeasonalPausedBySystem()) return
    HolidayVectorOverlayContent(
        modifier = modifier,
        playerProgress = playerProgress,
    )
}

/**
 * Passive root-level empty-space tap observer (PointerEventPass.Final, never steals touches).
 * Interactive buttons, tabs, songs, and scrolling consume gestures in Main pass, so only genuine
 * empty-space taps trigger a delicate mini firework burst during Tet / New Year.
 */
fun Modifier.holidayTapSparks(): Modifier = pointerInput(Unit) {
    val touchSlopSq = (viewConfiguration.touchSlop * 1.25f).let { it * it }
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Final)
        val start = down.position
        var movedFar = false
        var consumed = down.isConsumed
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Final)
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (change.isConsumed) consumed = true
            val dx = change.position.x - start.x
            val dy = change.position.y - start.y
            if (dx * dx + dy * dy > touchSlopSq) movedFar = true
            if (!change.pressed) {
                if (!movedFar && !consumed) {
                    HolidayEngine.fireTapSpark(change.position)
                }
                break
            }
        }
    }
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


private const val DOCK_RIM_BUCKETS = 24
private const val DOCK_FALLING_COUNT = 16
private const val DOCK_SETTLED_COUNT = 30
private const val DOCK_SCATTER_COUNT = 42
private const val DOCK_SWIPE_RING_SIZE = 16

/**
 * Zero-allocation ring buffer bridging passive swipe gestures on a Dock / MiniPlayer container
 * to [HolidayDockOverlay] so users can physically brush away fallen petals or snow without
 * intercepting tab clicks or pill dragging.
 */
class HolidayDockBrushState {
    private val xs = FloatArray(DOCK_SWIPE_RING_SIZE)
    private val ys = FloatArray(DOCK_SWIPE_RING_SIZE)
    private val vxs = FloatArray(DOCK_SWIPE_RING_SIZE)
    private val vys = FloatArray(DOCK_SWIPE_RING_SIZE)
    private var writeSeq = 0
    private var readSeq = 0

    fun recordSwipe(xPx: Float, yPx: Float, vxPxPerSec: Float, vyPxPerSec: Float) {
        val slot = writeSeq and (DOCK_SWIPE_RING_SIZE - 1)
        xs[slot] = xPx
        ys[slot] = yPx
        vxs[slot] = vxPxPerSec
        vys[slot] = vyPxPerSec
        writeSeq++
        if (writeSeq - readSeq > DOCK_SWIPE_RING_SIZE) {
            readSeq = writeSeq - DOCK_SWIPE_RING_SIZE
        }
    }

    internal fun hasPending(): Boolean = readSeq != writeSeq

    internal fun drainSwipes(onSwipe: (x: Float, y: Float, vx: Float, vy: Float) -> Unit): Boolean {
        if (readSeq == writeSeq) return false
        while (readSeq != writeSeq) {
            val slot = readSeq and (DOCK_SWIPE_RING_SIZE - 1)
            readSeq++
            onSwipe(xs[slot], ys[slot], vxs[slot], vys[slot])
        }
        return true
    }
}

@Composable
fun rememberHolidayDockBrushState(): HolidayDockBrushState = remember { HolidayDockBrushState() }

/**
 * Passive [PointerEventPass.Initial] observer attached to a Dock / Capsule / MiniPlayer container.
 * Never consumes pointer changes so tab clicks, double-taps, and pill drags stay 100% intact.
 */
fun Modifier.holidayDockSwipeBrush(
    state: HolidayDockBrushState,
    xOffsetPx: Float = 0f,
    maxYPx: Float = Float.POSITIVE_INFINITY,
): Modifier =
    pointerInput(state, xOffsetPx, maxYPx) {
        awaitPointerEventScope {
            var prevX = Float.NaN
            var prevY = Float.NaN
            var prevMs = 0L
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val active = event.changes.firstOrNull { it.pressed }
                if (active == null) {
                    prevX = Float.NaN
                    prevY = Float.NaN
                    prevMs = 0L
                    continue
                }
                val pos = active.position
                if (pos.y > maxYPx) {
                    prevX = Float.NaN
                    prevY = Float.NaN
                    prevMs = 0L
                    continue
                }
                val localX = pos.x - xOffsetPx
                val nowMs = active.uptimeMillis
                if (!prevX.isNaN()) {
                    val dx = localX - prevX
                    val dy = pos.y - prevY
                    if (dx * dx + dy * dy >= 9f) {
                        val dtSec = ((nowMs - prevMs).coerceAtLeast(4L)) / 1000f
                        val vx = (dx / dtSec).coerceIn(-2400f, 2400f)
                        val vy = (dy / dtSec).coerceIn(-1600f, 1600f)
                        state.recordSwipe(localX, pos.y, vx, vy)
                        prevX = localX
                        prevY = pos.y
                        prevMs = nowMs
                    }
                } else {
                    prevX = localX
                    prevY = pos.y
                    prevMs = nowMs
                }
            }
        }
    }

private class DockFallingPiece {
    var xFrac = 0.5f
    var yDp = -8f
    var sizeDp = 10f
    var speedDp = 24f
    var swayAmpDp = 6f
    var swayFreq = 1.6f
    var phase = 0f
    var angle = 0f
    var spin = 30f
    var iconIndex = 0
    var willStick = true
}

private class DockSettledPiece {
    var active = false
    var xFrac = 0.5f
    var yDp = 5f
    var sizeDp = 11f
    var angle = 0f
    var iconIndex = 0
    var alpha = 1f
}

private class DockScatteredPiece {
    var active = false
    var x = 0f
    var y = 0f
    var vx = 0f
    var vy = 0f
    var sizePx = 20f
    var angle = 0f
    var spin = 0f
    var iconIndex = 0
    var life = 0f
    var maxLife = 0.75f
}

private fun pickDockSpriteIndex(holiday: Holiday, iconCount: Int, rng: Random): Int {
    if (iconCount <= 1) return 0
    return when (holiday) {
        Holiday.TET -> {
            // Path-drawn Hoa Mai (0), Hoa Dao (1), La Loc Non (2), single Mai petal (3), single Dao petal (4)
            val roll = rng.nextFloat()
            when {
                roll < 0.24f -> 0
                roll < 0.48f -> 1
                roll < 0.72f -> 2
                roll < 0.87f -> 3
                else -> 4
            }.coerceAtMost(iconCount - 1)
        }
        else -> rng.nextInt(iconCount)
    }
}

private fun resetDockFallingPiece(
    f: DockFallingPiece,
    holiday: Holiday,
    iconCount: Int,
    rng: Random,
    initialSpread: Boolean,
) {
    f.xFrac = (0.05f + rng.nextFloat() * 0.90f)
    f.yDp = if (initialSpread) (-8f + rng.nextFloat() * 64f) else (-6f - rng.nextFloat() * 14f)
    f.sizeDp = when (holiday) {
        Holiday.TET -> 8.5f + rng.nextFloat() * 6.5f
        Holiday.CHRISTMAS -> 7.5f + rng.nextFloat() * 6.0f
        else -> 8.0f + rng.nextFloat() * 6.0f
    }
    f.speedDp = 18f + rng.nextFloat() * 20f
    f.swayAmpDp = 4.5f + rng.nextFloat() * 7.5f
    f.swayFreq = 1.2f + rng.nextFloat() * 1.1f
    f.phase = rng.nextFloat() * (2f * PI.toFloat())
    f.angle = rng.nextFloat() * 360f
    f.spin = (-48f + rng.nextFloat() * 96f)
    f.iconIndex = pickDockSpriteIndex(holiday, iconCount, rng)
    f.willStick = rng.nextFloat() < 0.56f
}

private class DockAccumulationSim(holiday: Holiday) {
    val rimCoverage = FloatArray(DOCK_RIM_BUCKETS)
    val rimCooldown = FloatArray(DOCK_RIM_BUCKETS)
    val wipeSparkle = FloatArray(DOCK_RIM_BUCKETS)
    val falling = Array(DOCK_FALLING_COUNT) { DockFallingPiece() }
    val settled = Array(DOCK_SETTLED_COUNT) { DockSettledPiece() }
    val scattered = Array(DOCK_SCATTER_COUNT) { DockScatteredPiece() }
    val snowShadowPath = Path()
    val snowFillPath = Path()

    init {
        val rng = Random(holiday.ordinal * 4999 + 29)
        val iconCount = holiday.vectorDrawableResIds().size.coerceAtLeast(1)
        for (b in 0 until DOCK_RIM_BUCKETS) {
            rimCoverage[b] = 0.72f + rng.nextFloat() * 0.28f
        }
        for (f in falling) {
            resetDockFallingPiece(f, holiday, iconCount, rng, initialSpread = true)
        }
        // Pre-seed clinging petals, blossoms & spring leaves along the top rim so accumulation is rich & swipeable
        val initialSettled = if (holiday == Holiday.TET) 18 else 10
        for (i in 0 until initialSettled.coerceAtMost(DOCK_SETTLED_COUNT)) {
            val s = settled[i]
            s.active = true
            val lane = (i + 0.18f + rng.nextFloat() * 0.64f) / initialSettled.toFloat()
            s.xFrac = (0.04f + lane * 0.92f).coerceIn(0.04f, 0.96f)
            s.yDp = 2.8f + rng.nextFloat() * 8.2f
            s.sizeDp = if (holiday == Holiday.TET) 10.5f + rng.nextFloat() * 6.0f else 8.5f + rng.nextFloat() * 5.5f
            s.angle = -42f + rng.nextFloat() * 84f
            s.iconIndex = pickDockSpriteIndex(holiday, iconCount, rng)
            s.alpha = 1f
        }
    }

    fun spawnScatter(
        x: Float,
        y: Float,
        vx: Float,
        vy: Float,
        sizePx: Float,
        angle: Float,
        iconIndex: Int,
        dpPx: Float,
    ) {
        val slot = scattered.firstOrNull { !it.active } ?: scattered.maxByOrNull { it.life } ?: return
        slot.active = true
        slot.x = x
        slot.y = y
        slot.vx = vx * 0.42f + (-50f + Random.nextFloat() * 100f) * dpPx
        slot.vy = (-115f - Random.nextFloat() * 115f) * dpPx + vy * 0.18f
        slot.sizePx = sizePx
        slot.angle = angle
        slot.spin = (if (vx >= 0f) 1f else -1f) * (240f + Random.nextFloat() * 360f)
        slot.iconIndex = iconIndex
        slot.life = 0f
        slot.maxLife = 0.85f + Random.nextFloat() * 0.50f
    }

    fun hasActiveScatter(): Boolean {
        for (p in scattered) if (p.active) return true
        for (b in 0 until DOCK_RIM_BUCKETS) if (wipeSparkle[b] > 0.02f) return true
        return false
    }
}

private fun buildWipeableSnowDriftPath(
    path: Path,
    w: Float,
    maxDepth: Float,
    yOffset: Float,
    coverage: FloatArray,
    seed: Int,
) {
    path.reset()
    val buckets = coverage.size
    if (buckets <= 1 || w <= 2f) return
    val startX = w * 0.015f
    val endX = w * 0.985f
    val span = (endX - startX).coerceAtLeast(1f)
    val segW = span / buckets

    path.moveTo(startX, yOffset)
    path.lineTo(endX, yOffset)

    for (i in buckets - 1 downTo 0) {
        val cov = coverage[i].coerceIn(0f, 1f)
        val prevCov = coverage[(i - 1).coerceAtLeast(0)].coerceIn(0f, 1f)
        val xRight = startX + (i + 1) * segW
        val xLeft = startX + i * segW
        val xMid = (xLeft + xRight) * 0.5f
        val hSeed = ((i * 29 + seed * 17 + 7) % 7) / 6f
        val dip = maxDepth * (0.55f + 0.50f * hSeed) * cov
        val valley = maxDepth * (0.30f + 0.20f * (((i + seed) * 13) % 4) / 3f) * ((cov + prevCov) * 0.5f)
        if (i == 0) {
            path.quadraticTo(xMid, yOffset + dip, startX, yOffset + maxDepth * 0.22f * cov)
        } else {
            path.quadraticTo(xMid, yOffset + dip, xLeft, yOffset + valley)
        }
    }
    path.close()
}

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
                // Clean luxury Liquid Glass treatment: subtle warm amber-velvet tint + champagne-gold specular top rim
                // (avoids cluttering translucent glass pills/dock with busy flower dots)
                val depth = (if (compact) 3.4f else 5.0f) * dpPx
                val warmGlassTint = Brush.verticalGradient(
                    0.0f to Color(0x301A1109),
                    0.45f to Color(0x20FF9E44),
                    1.0f to Color.Transparent,
                    startY = 0f,
                    endY = depth,
                )
                val champagneRim = Brush.horizontalGradient(
                    0.0f to Color(0x66FFE8B6),
                    0.50f to Color(0x22FFFFFF),
                    1.0f to Color(0x44FF9E64),
                    startX = w * 0.04f,
                    endX = w * 0.96f,
                )
                val rimStart = Offset(w * 0.05f, 0.85f * dpPx)
                val rimEnd = Offset(w * 0.95f, 0.85f * dpPx)
                val rimStroke = (if (compact) 0.85f else 1.0f) * dpPx

                onDrawBehind {
                    val a = alphaProvider().coerceIn(0f, 1f)
                    if (a <= 0.01f) return@onDrawBehind
                    drawRect(brush = warmGlassTint, size = Size(w, depth), alpha = a)
                    drawLine(
                        brush = champagneRim,
                        start = rimStart,
                        end = rimEnd,
                        strokeWidth = rimStroke,
                        cap = StrokeCap.Round,
                        alpha = 0.92f * a,
                    )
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
    if (activeHoliday == Holiday.NONE || isSeasonalPausedBySystem()) return
    // Avoid double snow caps when Mochy's native interactive snow Pile (OverlayHost) is active during Noel
    if (activeHoliday == Holiday.CHRISTMAS && com.mochyy.mochymusic.ui.overlay.Overlay.stage != null) return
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
 * Interactive dock seasonal layer: holiday petals/snowflakes fall onto the Dock, physically cling
 * along its top rim, and can be brushed/swiped away with realistic directional scatter physics.
 * Isolated hardware graphicsLayer, adaptive 24fps calm / 60fps swipe pacing, zero per-frame GC.
 */
@Composable
fun HolidayDockOverlay(
    modifier: Modifier = Modifier,
    obscured: () -> Boolean = { false },
    brushState: HolidayDockBrushState? = null,
) {
    val activeHoliday by HolidayEngine.effectiveHoliday.collectAsState()
    val intensity by HolidayEngine.intensity.collectAsState()
    if (activeHoliday == Holiday.NONE || isSeasonalPausedBySystem()) return
    // Noel is owned by OverlayHost's native Pile + StackBodies; Tet is drawn cleanly unclipped on the outer rim via holidayTetRimFlora
    if (activeHoliday == Holiday.TET) return
    if (activeHoliday == Holiday.CHRISTMAS && com.mochyy.mochymusic.ui.overlay.Overlay.stage != null) return

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val windowInfo = LocalWindowInfo.current
    val density = LocalDensity.current
    val dpPx = with(density) { 1.dp.toPx() }
    val haptics = LocalMochyHaptics.current
    val currentHaptics by rememberUpdatedState(haptics)
    val currentObscured by rememberUpdatedState(obscured)
    val atlas = rememberHolidayVectorAtlas(activeHoliday)

    val sim = remember(activeHoliday) { DockAccumulationSim(activeHoliday) }
    val dockSize = remember { arrayOf(Size.Zero) }
    val frameTick = remember { mutableLongStateOf(0L) }
    val timeSec = remember(activeHoliday) { mutableFloatStateOf(0f) }

    LaunchedEffect(activeHoliday, intensity, brushState, lifecycleOwner, windowInfo) {
        val reducedMotion = isReducedMotionEnabled(context)
        val iconCount = activeHoliday.vectorDrawableResIds().size.coerceAtLeast(1)
        val rng = Random(activeHoliday.ordinal * 9137 + 11)
        val targetSettledCap = ((if (activeHoliday == Holiday.TET) 28 else 16) * intensity.particleScale)
            .roundToInt()
            .coerceIn(10, DOCK_SETTLED_COUNT)
        val activeFallingCount = (DOCK_FALLING_COUNT * intensity.particleScale)
            .roundToInt()
            .coerceIn(5, DOCK_FALLING_COUNT)

        snapshotFlow {
            windowInfo.isWindowFocused &&
                !currentObscured() &&
                lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        }.collectLatest { running ->
            if (!running) return@collectLatest
            var lastNs = -1L
            var lastEmitNs = 0L
            var lastHapticMs = 0L
            val calmStepNs = 40_000_000L // ~25fps calm drift
            val swipeStepNs = 15_500_000L // ~60fps crisp swipe scatter

            while (isActive) {
                withFrameNanos { now ->
                    val sz = dockSize[0]
                    val w = sz.width
                    val h = sz.height
                    val hasPendingSwipe = brushState?.hasPending() == true
                    val hasUrgent = hasPendingSwipe || sim.hasActiveScatter()
                    if (lastNs >= 0L && !hasUrgent && now - lastEmitNs < calmStepNs) {
                        return@withFrameNanos
                    }
                    if (lastNs >= 0L && hasUrgent && !hasPendingSwipe && now - lastEmitNs < swipeStepNs) {
                        return@withFrameNanos
                    }
                    val dt = if (lastNs < 0L) 0.032f else ((now - lastNs) / 1_000_000_000f).coerceIn(0.001f, 0.08f)
                    lastNs = now
                    lastEmitNs = now
                    if (w <= 4f || h <= 4f) return@withFrameNanos

                    timeSec.floatValue = (timeSec.floatValue + dt) % 628.3185f
                    val t = timeSec.floatValue

                    // 1. Drain any finger swipes across the Dock and brush away settled petals/snow
                    var swipedAnything = false
                    brushState?.drainSwipes { bx, _, vx, vy ->
                        val brushRadiusPx = 42f * dpPx
                        var wipedSnow = 0f
                        for (b in 0 until DOCK_RIM_BUCKETS) {
                            val bucketX = ((b + 0.5f) / DOCK_RIM_BUCKETS) * w
                            val dist = abs(bucketX - bx)
                            if (dist < brushRadiusPx) {
                                val falloff = 1f - (dist / brushRadiusPx)
                                val clearStrength = (falloff * falloff * 0.92f).coerceIn(0f, 1f)
                                val before = sim.rimCoverage[b]
                                val after = (before * (1f - clearStrength)).coerceAtLeast(0f)
                                wipedSnow += (before - after)
                                sim.rimCoverage[b] = after
                                sim.rimCooldown[b] = 1.25f
                                sim.wipeSparkle[b] = (sim.wipeSparkle[b] + falloff * 0.75f).coerceAtMost(1f)
                            }
                        }

                        var brushedSprites = 0
                        val hitRadiusPx = 46f * dpPx
                        for (s in sim.settled) {
                            if (!s.active) continue
                            val sx = s.xFrac * w
                            if (abs(sx - bx) <= hitRadiusPx) {
                                s.active = false
                                sim.spawnScatter(
                                    x = sx,
                                    y = (s.yDp * dpPx).coerceIn(2f, h - 4f),
                                    vx = vx,
                                    vy = vy,
                                    sizePx = s.sizeDp * dpPx,
                                    angle = s.angle,
                                    iconIndex = s.iconIndex,
                                    dpPx = dpPx,
                                )
                                brushedSprites++
                            }
                        }

                        // Even if swiping a bare snow drift section without big sprites, puff out mini flakes
                        if (brushedSprites == 0 && wipedSnow > 0.25f) {
                            val puffCount = if (wipedSnow > 0.7f) 3 else 2
                            repeat(puffCount) {
                                sim.spawnScatter(
                                    x = (bx + (-10f + rng.nextFloat() * 20f) * dpPx).coerceIn(6f, w - 6f),
                                    y = (4f + rng.nextFloat() * 6f) * dpPx,
                                    vx = vx,
                                    vy = vy,
                                    sizePx = (7.5f + rng.nextFloat() * 4.5f) * dpPx,
                                    angle = rng.nextFloat() * 360f,
                                    iconIndex = pickDockSpriteIndex(activeHoliday, iconCount, rng),
                                    dpPx = dpPx,
                                )
                            }
                        }

                        if (brushedSprites > 0 || wipedSnow > 0.24f) {
                            swipedAnything = true
                        }
                    }

                    if (swipedAnything) {
                        val nowMs = SystemClock.uptimeMillis()
                        if (nowMs - lastHapticMs >= 85L) {
                            lastHapticMs = nowMs
                            currentHaptics.play(HapticCue.TICK)
                        }
                    }

                    // 2. Update bucket cooldowns, wipe shimmer decay, and slow natural re-accumulation
                    for (b in 0 until DOCK_RIM_BUCKETS) {
                        if (sim.rimCooldown[b] > 0f) {
                            sim.rimCooldown[b] = (sim.rimCooldown[b] - dt).coerceAtLeast(0f)
                        } else if (!reducedMotion && sim.rimCoverage[b] < 1f) {
                            sim.rimCoverage[b] = (sim.rimCoverage[b] + 0.016f * dt).coerceAtMost(1f)
                        }
                        if (sim.wipeSparkle[b] > 0f) {
                            sim.wipeSparkle[b] = (sim.wipeSparkle[b] - dt * 2.8f).coerceAtLeast(0f)
                        }
                    }

                    // 3. Fade in newly stuck pieces & count active stuck count
                    var settledCount = 0
                    for (s in sim.settled) {
                        if (!s.active) continue
                        settledCount++
                        if (s.alpha < 1f) {
                            s.alpha = (s.alpha + dt * 4.0f).coerceAtMost(1f)
                        }
                    }

                    // 4. Advance falling pieces; let eligible pieces land and stick onto the Dock rim!
                    if (!reducedMotion) {
                        val hDp = h / dpPx
                        for (i in 0 until activeFallingCount) {
                            val f = sim.falling[i]
                            val prevY = f.yDp
                            f.yDp += f.speedDp * dt
                            f.angle += f.spin * dt

                            val swayDp = sin(t * f.swayFreq + f.phase) * f.swayAmpDp
                            val xPx = (f.xFrac * w + swayDp * dpPx).coerceIn(6f, w - 6f)
                            val landingTargetY = 3.2f + ((i * 37) % 10) * 0.72f
                            if (f.willStick && prevY < landingTargetY && f.yDp >= landingTargetY) {
                                val bucket = ((xPx / w) * DOCK_RIM_BUCKETS).toInt().coerceIn(0, DOCK_RIM_BUCKETS - 1)
                                if (sim.rimCooldown[bucket] <= 0f) {
                                    sim.rimCoverage[bucket] = (sim.rimCoverage[bucket] + 0.24f).coerceAtMost(1f)
                                    if (bucket > 0) sim.rimCoverage[bucket - 1] = (sim.rimCoverage[bucket - 1] + 0.10f).coerceAtMost(1f)
                                    if (bucket + 1 < DOCK_RIM_BUCKETS) sim.rimCoverage[bucket + 1] = (sim.rimCoverage[bucket + 1] + 0.10f).coerceAtMost(1f)
                                    if (settledCount < targetSettledCap) {
                                        val openSlot = sim.settled.firstOrNull { !it.active }
                                        if (openSlot != null) {
                                            openSlot.active = true
                                            openSlot.xFrac = (xPx / w).coerceIn(0.05f, 0.95f)
                                            openSlot.yDp = landingTargetY.coerceIn(2.6f, 11.2f)
                                            openSlot.sizeDp = (f.sizeDp * 1.05f).coerceIn(8.5f, 15.5f)
                                            openSlot.angle = (-38f + rng.nextFloat() * 76f)
                                            openSlot.iconIndex = f.iconIndex
                                            openSlot.alpha = 0.05f
                                            settledCount++
                                            resetDockFallingPiece(f, activeHoliday, iconCount, rng, initialSpread = false)
                                            continue
                                        }
                                    }
                                }
                            }

                            if (f.yDp > hDp + 14f) {
                                resetDockFallingPiece(f, activeHoliday, iconCount, rng, initialSpread = false)
                            }
                        }
                    }

                    // 5. Advance swiped-off scattered particles
                    for (p in sim.scattered) {
                        if (!p.active) continue
                        p.life += dt
                        if (p.life >= p.maxLife) {
                            p.active = false
                            continue
                        }
                        p.vy += 320f * dpPx * dt
                        p.vx *= (1f - 1.7f * dt).coerceAtLeast(0.75f)
                        p.x += p.vx * dt
                        p.y += p.vy * dt
                        p.angle += p.spin * dt
                    }

                    frameTick.longValue = now
                }
            }
        }
    }

    val capAlpha = (intensity.canopyAlpha * 1.15f).coerceIn(0.75f, 1f)
    val activeFallingCount = (DOCK_FALLING_COUNT * intensity.particleScale).roundToInt().coerceIn(5, DOCK_FALLING_COUNT)
    val christmasSnowBrush = remember(dpPx) {
        Brush.verticalGradient(
            0.0f to Color(0xFAFFFFFF),
            0.58f to Color(0xF5F2F8FF),
            1.0f to Color(0xEBCDE4FA),
            startY = 0f,
            endY = 8.8f * dpPx,
        )
    }

    Box(modifier = modifier.fillMaxSize()) {
        // 1. Subtle static glass rim reflection for non-Christmas holidays (Christmas uses dynamic wipeable snow cap below)
        if (activeHoliday != Holiday.CHRISTMAS) {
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

        // 2. Interactive Canvas: wipeable snow/frost rim + falling pieces + stuck clinging petals + brushed-off scatter
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(),
        ) {
            dockSize[0] = size
            val w = size.width
            val h = size.height
            if (w <= 2f || h <= 2f) return@Canvas
            @Suppress("UNUSED_VARIABLE")
            val tick = frameTick.longValue
            val t = timeSec.floatValue
            val icons = atlas?.icons

            // 2a. Dynamic wipeable snow cap (Christmas) or wipeable golden petal-dust shimmer rim (Tet & others)
            if (activeHoliday == Holiday.CHRISTMAS) {
                val maxDepth = (7.6f * dpPx).coerceAtMost(h * 0.25f)
                buildWipeableSnowDriftPath(sim.snowShadowPath, w, maxDepth * 1.08f, 1.5f * dpPx, sim.rimCoverage, seed = 3)
                buildWipeableSnowDriftPath(sim.snowFillPath, w, maxDepth, 0f, sim.rimCoverage, seed = 3)
                drawPath(path = sim.snowShadowPath, color = Color.Black, alpha = 0.42f * capAlpha)
                drawPath(
                    path = sim.snowFillPath,
                    brush = christmasSnowBrush,
                    alpha = capAlpha,
                )
            } else {
                // Soft wipeable frost/gold dust along top rim so swiping reveals an immediate clean glass trail
                val segW = w / DOCK_RIM_BUCKETS
                val rimAccent = when (activeHoliday) {
                    Holiday.TET -> Color(0xFFFFD54F)
                    Holiday.VALENTINE -> Color(0xFFFBCFE8)
                    Holiday.NEW_YEAR -> Color(0xFFFFE082)
                    Holiday.MID_AUTUMN -> Color(0xFFFFCC80)
                    else -> Color(0xFFD8B4FE)
                }
                for (b in 0 until DOCK_RIM_BUCKETS) {
                    val cov = sim.rimCoverage[b]
                    if (cov > 0.05f) {
                        val bx = (b + 0.5f) * segW
                        drawCircle(
                            color = rimAccent.copy(alpha = (0.20f * cov * capAlpha).coerceIn(0f, 0.28f)),
                            radius = (2.4f + cov * 2.2f) * dpPx,
                            center = Offset(bx, 2.2f * dpPx),
                        )
                    }
                    val sp = sim.wipeSparkle[b]
                    if (sp > 0.03f) {
                        val bx = (b + 0.5f) * segW
                        drawCircle(
                            color = Color.White.copy(alpha = (0.35f * sp).coerceIn(0f, 0.42f)),
                            radius = (3.5f + sp * 4.5f) * dpPx,
                            center = Offset(bx, 6f * dpPx),
                        )
                    }
                }
            }

            // 2b. Falling pieces drifting down onto the Dock
            for (i in 0 until activeFallingCount) {
                val f = sim.falling[i]
                val y = f.yDp * dpPx
                if (y < -16f * dpPx || y > h + 16f * dpPx) continue
                val sway = sin(t * f.swayFreq + f.phase) * f.swayAmpDp * dpPx
                val x = (f.xFrac * w + sway).coerceIn(4f, w - 4f)
                val bottomFade = if (y > h * 0.72f) (1f - (y - h * 0.72f) / (h * 0.32f)).coerceIn(0f, 1f) else 1f
                val alpha = (0.86f * bottomFade).coerceIn(0f, 0.92f)
                if (alpha <= 0.02f) continue

                val px = (f.sizeDp * dpPx).roundToInt().coerceAtLeast(6)
                val half = px / 2
                if (icons != null && icons.isNotEmpty()) {
                    val sprite = icons[f.iconIndex % icons.size]
                    withTransform({
                        translate(left = x, top = y)
                        rotate(degrees = f.angle, pivot = Offset.Zero)
                    }) {
                        drawImage(
                            image = sprite,
                            dstOffset = IntOffset(-half, -half),
                            dstSize = IntSize(px, px),
                            alpha = alpha,
                        )
                    }
                } else {
                    drawCircle(color = Color.White.copy(alpha = alpha), radius = px * 0.24f, center = Offset(x, y))
                }
            }

            // 2c. Settled pieces physically clinging along the top rim of the Dock (wipeable by swipe!)
            for (s in sim.settled) {
                if (!s.active || s.alpha <= 0.02f) continue
                val sx = (s.xFrac * w).coerceIn(6f, w - 6f)
                val sy = (s.yDp * dpPx).coerceIn(2f, h * 0.36f)
                val px = (s.sizeDp * dpPx).roundToInt().coerceAtLeast(7)
                val half = px / 2
                val a = (s.alpha * capAlpha).coerceIn(0f, 0.96f)

                // Soft radial contact shadow so perched petals/leaves visibly sit ON TOP of the glass (dark & light themes)
                val shadowR = px * 0.42f
                val shadowCenter = Offset(sx + 0.6f * dpPx, sy + 1.6f * dpPx)
                drawCircle(
                    brush = Brush.radialGradient(
                        0.0f to Color.Black.copy(alpha = 0.34f * a),
                        1.0f to Color.Transparent,
                        center = shadowCenter,
                        radius = shadowR,
                    ),
                    radius = shadowR,
                    center = shadowCenter,
                )
                if (icons != null && icons.isNotEmpty()) {
                    val sprite = icons[s.iconIndex % icons.size]
                    withTransform({
                        translate(left = sx, top = sy)
                        rotate(degrees = s.angle, pivot = Offset.Zero)
                    }) {
                        drawImage(
                            image = sprite,
                            dstOffset = IntOffset(-half, -half),
                            dstSize = IntSize(px, px),
                            alpha = a,
                        )
                    }
                } else {
                    drawCircle(color = Color.White.copy(alpha = a), radius = px * 0.28f, center = Offset(sx, sy))
                }
            }

            // 2d. Brushed-away scattered pieces flying off in swipe direction
            for (p in sim.scattered) {
                if (!p.active) continue
                val prog = (p.life / p.maxLife).coerceIn(0f, 1f)
                val alpha = (1f - prog * prog).coerceIn(0f, 1f)
                if (alpha <= 0.02f) continue
                val scale = (1f + prog * 0.22f)
                val px = (p.sizePx * scale).roundToInt().coerceAtLeast(6)
                val half = px / 2
                val flutterY = if (activeHoliday == Holiday.TET) 0.36f + 0.64f * abs(cos(p.life * 7.5f + p.x * 0.05f)) else 1f
                if (icons != null && icons.isNotEmpty()) {
                    val sprite = icons[p.iconIndex % icons.size]
                    withTransform({
                        translate(left = p.x, top = p.y)
                        rotate(degrees = p.angle, pivot = Offset.Zero)
                        if (flutterY != 1f) scale(scaleX = 1f, scaleY = flutterY, pivot = Offset.Zero)
                    }) {
                        drawImage(
                            image = sprite,
                            dstOffset = IntOffset(-half, -half),
                            dstSize = IntSize(px, px),
                            alpha = alpha,
                        )
                    }
                } else {
                    drawCircle(color = Color.White.copy(alpha = alpha), radius = px * 0.26f, center = Offset(p.x, p.y))
                }
            }
        }
    }
}

private const val TET_RIM_SETTLED_MAX = 20
private const val TET_RIM_SCATTER_MAX = 32
private const val TET_RIM_BUCKETS = 20

private class TetRimSettled {
    var active = false
    var xFrac = 0.5f
    var yOffsetDp = 0f
    var sizeDp = 12f
    var angle = 0f
    var swayPhase = 0f
    var iconIndex = 0
    var alpha = 1f
}

private class TetRimFlying {
    var active = false
    var x = 0f
    var y = 0f
    var vx = 0f
    var vy = 0f
    var sizePx = 24f
    var angle = 0f
    var spin = 0f
    var iconIndex = 0
    var life = 0f
    var maxLife = 1.0f
}

private class TetRimSim(seed: Int) {
    val pile = FloatArray(TET_RIM_BUCKETS)
    val cooldown = FloatArray(TET_RIM_BUCKETS)
    val settled = Array(TET_RIM_SETTLED_MAX) { TetRimSettled() }
    val flying = Array(TET_RIM_SCATTER_MAX) { TetRimFlying() }
    var regrowTimer = 0f

    init {
        val rng = Random(seed * 7331 + 19)
        for (b in 0 until TET_RIM_BUCKETS) {
            pile[b] = 0.65f + rng.nextFloat() * 0.35f
        }
        // Pre-seed sculpted Hoa Mai, Hoa Dao & La Loc Non perched gracefully along the top outer rim
        val initial = 14
        for (i in 0 until initial) {
            val s = settled[i]
            s.active = true
            val lane = (i + 0.15f + rng.nextFloat() * 0.70f) / initial.toFloat()
            s.xFrac = lane.coerceIn(0.02f, 0.98f)
            s.yOffsetDp = -2.2f + rng.nextFloat() * 4.0f
            s.sizeDp = 11.5f + rng.nextFloat() * 5.5f
            s.angle = -42f + rng.nextFloat() * 84f
            s.swayPhase = rng.nextFloat() * 6.283f
            s.iconIndex = pickDockSpriteIndex(Holiday.TET, 5, rng)
            s.alpha = 1f
        }
    }

    fun launch(x: Float, y: Float, vx: Float, vy: Float, sizePx: Float, angle: Float, iconIndex: Int, dpPx: Float) {
        val slot = flying.firstOrNull { !it.active } ?: flying.maxByOrNull { it.life } ?: return
        slot.active = true
        slot.x = x
        slot.y = y
        slot.vx = vx * 0.45f + (-65f + Random.nextFloat() * 130f) * dpPx
        slot.vy = (-185f - Random.nextFloat() * 155f) * dpPx + vy.coerceAtMost(0f) * 0.20f
        slot.sizePx = sizePx
        slot.angle = angle
        slot.spin = (if (vx >= 0f) 1f else -1f) * (240f + Random.nextFloat() * 380f)
        slot.iconIndex = iconIndex
        slot.life = 0f
        slot.maxLife = 0.95f + Random.nextFloat() * 0.55f
    }

    fun hasFlying(): Boolean {
        for (f in flying) if (f.active) return true
        return false
    }
}

/**
 * Unclipped top-rim Tet flora modifier: attach BEFORE `.clip(...)` on the Mini Player, Live Capsule,
 * and Bottom Navigation Bar so Path-drawn Hoa Mai, Hoa Dao & La Loc Non perch neatly along the outer
 * top edge (zero text obstruction, zero top clipping) and soar cleanly upward when brushed/swiped!
 * Costs zero when [HolidayEngine.effectiveHoliday] != [Holiday.TET].
 */
@Composable
fun Modifier.holidayTetRimFlora(
    brushState: HolidayDockBrushState,
    cornerDp: Dp = 24.dp,
    obscured: () -> Boolean = { false },
    seed: Int = 7,
    alphaProvider: () -> Float = { 1f },
): Modifier {
    val activeHoliday by HolidayEngine.effectiveHoliday.collectAsState()
    if (activeHoliday != Holiday.TET || isSeasonalPausedBySystem()) return this

    val intensity by HolidayEngine.intensity.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current
    val windowInfo = LocalWindowInfo.current
    val density = LocalDensity.current
    val dpPx = with(density) { 1.dp.toPx() }
    val haptics = LocalMochyHaptics.current
    val currentHaptics by rememberUpdatedState(haptics)
    val currentObscured by rememberUpdatedState(obscured)
    val currentAlpha by rememberUpdatedState(alphaProvider)
    val atlas = rememberHolidayVectorAtlas(Holiday.TET)

    val sim = remember(seed) { TetRimSim(seed) }
    val barWidth = remember { mutableFloatStateOf(0f) }
    val frameTick = remember { mutableLongStateOf(0L) }
    val clockSec = remember { mutableFloatStateOf(0f) }

    LaunchedEffect(sim, intensity, brushState, lifecycleOwner, windowInfo) {
        val rng = Random(seed * 9719 + 41)
        val targetSettled = when (intensity) {
            HolidayIntensity.SUBTLE -> 10
            HolidayIntensity.BALANCED -> 14
            HolidayIntensity.FESTIVE -> 18
        }.coerceAtMost(TET_RIM_SETTLED_MAX)

        snapshotFlow {
            windowInfo.isWindowFocused &&
                !currentObscured() &&
                lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        }.collectLatest { running ->
            if (!running) return@collectLatest
            var lastNs = -1L
            var lastEmitNs = 0L
            var lastHapticMs = 0L
            val calmStepNs = 42_000_000L // ~24fps gentle breeze sway
            val flightStepNs = 15_500_000L // ~60fps crisp upward lift

            while (isActive) {
                withFrameNanos { now ->
                    val w = barWidth.floatValue
                    val hasPending = brushState.hasPending()
                    val urgent = hasPending || sim.hasFlying()
                    if (lastNs >= 0L && !urgent && now - lastEmitNs < calmStepNs) return@withFrameNanos
                    if (lastNs >= 0L && urgent && !hasPending && now - lastEmitNs < flightStepNs) return@withFrameNanos
                    val dt = if (lastNs < 0L) 0.032f else ((now - lastNs) / 1_000_000_000f).coerceIn(0.001f, 0.08f)
                    lastNs = now
                    lastEmitNs = now
                    if (w <= 12f) return@withFrameNanos

                    clockSec.floatValue = (clockSec.floatValue + dt) % 628.3185f
                    val margin = (cornerDp.value * 0.48f * dpPx).coerceAtMost(w * 0.24f)
                    val span = (w - margin * 2f).coerceAtLeast(16f)

                    // 1. Drain passive swipes across the rim/bar and launch resting petals cleanly upward!
                    var brushed = false
                    brushState.drainSwipes { bx, _, vx, vy ->
                        val hitR = 52f * dpPx
                        for (b in 0 until TET_RIM_BUCKETS) {
                            val bucketX = margin + ((b + 0.5f) / TET_RIM_BUCKETS) * span
                            val dist = abs(bucketX - bx)
                            if (dist < hitR) {
                                val falloff = 1f - dist / hitR
                                sim.pile[b] = (sim.pile[b] * (1f - falloff * 0.85f)).coerceAtLeast(0f)
                                sim.cooldown[b] = 1.35f
                            }
                        }
                        var launched = 0
                        for (s in sim.settled) {
                            if (!s.active) continue
                            val sx = margin + s.xFrac * span
                            if (abs(sx - bx) <= hitR) {
                                s.active = false
                                sim.launch(
                                    x = sx,
                                    y = s.yOffsetDp * dpPx,
                                    vx = vx,
                                    vy = vy,
                                    sizePx = s.sizeDp * dpPx,
                                    angle = s.angle,
                                    iconIndex = s.iconIndex,
                                    dpPx = dpPx,
                                )
                                launched++
                            }
                        }
                        if (launched > 0) brushed = true
                    }
                    if (brushed) {
                        val nowMs = SystemClock.uptimeMillis()
                        if (nowMs - lastHapticMs >= 85L) {
                            lastHapticMs = nowMs
                            currentHaptics.play(HapticCue.TICK)
                        }
                    }

                    // 2. Cooldown decay, organic fade-in, and natural re-settling of fresh petals onto empty spots
                    for (b in 0 until TET_RIM_BUCKETS) {
                        if (sim.cooldown[b] > 0f) {
                            sim.cooldown[b] = (sim.cooldown[b] - dt).coerceAtLeast(0f)
                        } else if (sim.pile[b] < 1f) {
                            sim.pile[b] = (sim.pile[b] + 0.09f * dt).coerceAtMost(1f)
                        }
                    }
                    var activeCount = 0
                    for (s in sim.settled) {
                        if (!s.active) continue
                        activeCount++
                        if (s.alpha < 1f) s.alpha = (s.alpha + dt * 2.8f).coerceAtMost(1f)
                    }
                    sim.regrowTimer += dt
                    if (activeCount < targetSettled && sim.regrowTimer >= 0.42f) {
                        sim.regrowTimer = 0f
                        val slot = sim.settled.firstOrNull { !it.active }
                        if (slot != null) {
                            val candFrac = rng.nextFloat()
                            val bucket = (candFrac * TET_RIM_BUCKETS).toInt().coerceIn(0, TET_RIM_BUCKETS - 1)
                            if (sim.cooldown[bucket] <= 0f) {
                                slot.active = true
                                slot.xFrac = candFrac.coerceIn(0.02f, 0.98f)
                                slot.yOffsetDp = -2.2f + rng.nextFloat() * 4.0f
                                slot.sizeDp = 11.5f + rng.nextFloat() * 5.5f
                                slot.angle = -42f + rng.nextFloat() * 84f
                                slot.swayPhase = rng.nextFloat() * 6.283f
                                slot.iconIndex = pickDockSpriteIndex(Holiday.TET, 5, rng)
                                slot.alpha = 0.04f
                                sim.pile[bucket] = (sim.pile[bucket] + 0.35f).coerceAtMost(1f)
                            }
                        }
                    }

                    // 3. Advance launched unclipped flying petals soaring upward in an arc
                    val drag = (1f - 1.55f * dt).coerceAtLeast(0.76f)
                    for (f in sim.flying) {
                        if (!f.active) continue
                        f.life += dt
                        if (f.life >= f.maxLife) {
                            f.active = false
                            continue
                        }
                        f.vx *= drag
                        f.vy = f.vy * drag + 360f * dpPx * dt
                        f.x += f.vx * dt
                        f.y += f.vy * dt
                        f.angle += f.spin * dt
                    }

                    frameTick.longValue = now
                }
            }
        }
    }

    return this.drawWithContent {
        drawContent()
        barWidth.floatValue = size.width
        val w = size.width
        val masterAlpha = currentAlpha().coerceIn(0f, 1f)
        if (w <= 12f || masterAlpha <= 0.01f) return@drawWithContent
        @Suppress("UNUSED_VARIABLE")
        val tick = frameTick.longValue
        val t = clockSec.floatValue
        val icons = atlas?.icons ?: return@drawWithContent
        if (icons.isEmpty()) return@drawWithContent

        val margin = (cornerDp.value * 0.48f * dpPx).coerceAtMost(w * 0.24f)
        val span = (w - margin * 2f).coerceAtLeast(16f)

        // Subtle champagne-gold rim warmth only where petals are resting
        val segW = span / TET_RIM_BUCKETS
        for (b in 0 until TET_RIM_BUCKETS) {
            val cov = sim.pile[b]
            if (cov > 0.12f) {
                val bx = margin + (b + 0.5f) * segW
                drawCircle(
                    color = Color(0xFFFFD54F).copy(alpha = (0.16f * cov * masterAlpha).coerceIn(0f, 0.22f)),
                    radius = (2.2f + cov * 1.8f) * dpPx,
                    center = Offset(bx, 0.8f * dpPx),
                )
            }
        }

        // Settled Path-drawn Hoa Mai, Hoa Dao & La Loc Non perched neatly along the top OUTER rim
        for (s in sim.settled) {
            if (!s.active || s.alpha <= 0.02f) continue
            val sx = margin + s.xFrac * span
            val sy = s.yOffsetDp * dpPx
            val px = (s.sizeDp * dpPx).roundToInt().coerceAtLeast(10)
            val half = px / 2
            val a = (s.alpha * masterAlpha).coerceIn(0f, 0.98f)
            val breezeDeg = sin(t * 1.35f + s.swayPhase) * 3.8f

            // Grounded drop shadow directly beneath the perched flower/leaf so it reads cleanly on dark & light themes
            val shadowR = px * 0.44f
            val shadowCenter = Offset(sx + 0.5f * dpPx, sy + 2.0f * dpPx)
            drawCircle(
                brush = Brush.radialGradient(
                    0.0f to Color.Black.copy(alpha = 0.36f * a),
                    1.0f to Color.Transparent,
                    center = shadowCenter,
                    radius = shadowR,
                ),
                radius = shadowR,
                center = shadowCenter,
            )
            val sprite = icons[s.iconIndex % icons.size]
            withTransform({
                translate(left = sx, top = sy)
                rotate(degrees = s.angle + breezeDeg, pivot = Offset.Zero)
            }) {
                drawImage(
                    image = sprite,
                    dstOffset = IntOffset(-half, -half),
                    dstSize = IntSize(px, px),
                    alpha = a,
                )
            }
        }

        // Unclipped swiped-up blossoms & leaves soaring gracefully above the bar!
        for (f in sim.flying) {
            if (!f.active) continue
            val prog = (f.life / f.maxLife).coerceIn(0f, 1f)
            val a = ((1f - prog * prog) * masterAlpha).coerceIn(0f, 1f)
            if (a <= 0.02f) continue
            val scale = 1f + prog * 0.18f
            val px = (f.sizePx * scale).roundToInt().coerceAtLeast(10)
            val half = px / 2
            val flutterY = 0.38f + 0.62f * abs(cos(f.life * 7.8f + f.x * 0.04f))
            val sprite = icons[f.iconIndex % icons.size]
            withTransform({
                translate(left = f.x, top = f.y)
                rotate(degrees = f.angle, pivot = Offset.Zero)
                scale(scaleX = 1f, scaleY = flutterY, pivot = Offset.Zero)
            }) {
                drawImage(
                    image = sprite,
                    dstOffset = IntOffset(-half, -half),
                    dstSize = IntSize(px, px),
                    alpha = a,
                )
            }
        }
    }
}

private fun computeTopAnchoredCrop(
    bmpW: Int,
    bmpH: Int,
    dstW: Float,
    dstH: Float,
): Pair<IntOffset, IntSize> {
    val dstAspect = dstW / dstH.coerceAtLeast(1f)
    val srcAspect = bmpW.toFloat() / bmpH.toFloat().coerceAtLeast(1f)
    return if (dstAspect >= srcAspect) {
        val srcH = (bmpW / dstAspect).roundToInt().coerceIn(1, bmpH)
        IntOffset.Zero to IntSize(bmpW, srcH)
    } else {
        val srcW = (bmpH * dstAspect).roundToInt().coerceIn(1, bmpW)
        val srcX = ((bmpW - srcW) / 2).coerceAtLeast(0)
        IntOffset(srcX, 0) to IntSize(srcW, bmpH)
    }
}

/**
 * Behind-UI seasonal backdrop (0 FPS idle overhead inside glassRoot).
 * For Tet, renders the lush bespoke Vietnamese Tet Que Huong atmospheric artwork (golden Hoa Mai branches,
 * warm wooden eaves & glowing red lanterns fading cleanly to OLED black); other holidays use pre-baked gradients + motifs.
 */
@Composable
fun HolidayBackgroundLayer(
    modifier: Modifier = Modifier,
    isDark: Boolean = true,
) {
    val activeHoliday by HolidayEngine.effectiveHoliday.collectAsState()
    val backdropEnabled by HolidayEngine.backdropEnabled.collectAsState()
    val intensity by HolidayEngine.intensity.collectAsState()
    if (activeHoliday == Holiday.NONE || !backdropEnabled || isSeasonalPausedBySystem()) return

    val palette = remember(activeHoliday, isDark) { activeHoliday.backdropPalette(isDark) }
    val atmosphereBmp = rememberHolidayAtmosphereBitmap(activeHoliday)
    val backdropBmp = rememberHolidayBackdropBitmap(activeHoliday, isDark)

    Spacer(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val w = size.width
                val h = size.height
                if (w <= 0f || h <= 0f) {
                    onDrawBehind {}
                } else if (atmosphereBmp != null) {
                    val bmpW = atmosphereBmp.width
                    val bmpH = atmosphereBmp.height
                    val dstAspect = w / h.coerceAtLeast(1f)
                    val srcAspect = bmpW.toFloat() / bmpH.toFloat().coerceAtLeast(1f)
                    val (srcOffset, srcSize, dstSize) = if (dstAspect < srcAspect) {
                        // Tall portrait phone: match full width at top so neither Hoa Mai nor far-right red lantern gets cropped;
                        // image already fades cleanly to pure #000000 before its bottom edge.
                        val scaledH = (w * bmpH / bmpW.toFloat()).roundToInt().coerceAtLeast(1)
                        Triple(IntOffset.Zero, IntSize(bmpW, bmpH), IntSize(w.roundToInt().coerceAtLeast(1), scaledH))
                    } else {
                        val (off, sz) = computeTopAnchoredCrop(bmpW, bmpH, w, h)
                        Triple(off, sz, IntSize(w.roundToInt().coerceAtLeast(1), h.roundToInt().coerceAtLeast(1)))
                    }
                    val drawAlpha = if (isDark) {
                        when (intensity) {
                            HolidayIntensity.SUBTLE -> 0.62f
                            HolidayIntensity.BALANCED -> 0.82f
                            HolidayIntensity.FESTIVE -> 0.96f
                        }
                    } else {
                        when (intensity) {
                            HolidayIntensity.SUBTLE -> 0.16f
                            HolidayIntensity.BALANCED -> 0.24f
                            HolidayIntensity.FESTIVE -> 0.30f
                        }
                    }
                    val readabilityVeil = if (isDark) {
                        Brush.verticalGradient(
                            0.00f to Color.Black.copy(alpha = 0.28f),
                            0.09f to Color.Transparent,
                            0.38f to Color.Transparent,
                            0.62f to Color.Black.copy(alpha = 0.52f),
                            0.80f to Color.Black.copy(alpha = 0.92f),
                            0.90f to Color.Black,
                            startY = 0f,
                            endY = h,
                        )
                    } else {
                        Brush.verticalGradient(
                            0.00f to Color.White.copy(alpha = 0.14f),
                            0.24f to Color.Transparent,
                            0.68f to Color.White.copy(alpha = 0.92f),
                            startY = 0f,
                            endY = h,
                        )
                    }
                    onDrawBehind {
                        drawImage(
                            image = atmosphereBmp,
                            srcOffset = srcOffset,
                            srcSize = srcSize,
                            dstSize = dstSize,
                            alpha = drawAlpha,
                            filterQuality = FilterQuality.Medium,
                        )
                        drawRect(brush = readabilityVeil)
                    }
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
 * Seasonal atmosphere blended directly into the Home Hero banner (above HeroScrims, below HeroText)
 * so the rich Tet Que Huong canopy & lanterns remain vividly visible even when a full-bleed song cover is displayed.
 * Cached inside drawWithCache = 0 FPS idle overhead and zero per-frame allocations.
 */
@Composable
fun HolidayHeroBackdropOverlay(
    modifier: Modifier = Modifier,
) {
    val activeHoliday by HolidayEngine.effectiveHoliday.collectAsState()
    val backdropEnabled by HolidayEngine.backdropEnabled.collectAsState()
    val intensity by HolidayEngine.intensity.collectAsState()
    if (activeHoliday == Holiday.NONE || !backdropEnabled || isSeasonalPausedBySystem()) return

    val atmosphereBmp = rememberHolidayAtmosphereBitmap(activeHoliday)
    val palette = remember(activeHoliday) { activeHoliday.backdropPalette(isDark = true) }

    Spacer(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val w = size.width
                val h = size.height
                if (w <= 0f || h <= 0f) {
                    onDrawBehind {}
                } else if (activeHoliday == Holiday.TET && atmosphereBmp != null) {
                    val (srcOffset, srcSize) = computeTopAnchoredCrop(atmosphereBmp.width, atmosphereBmp.height, w, h)
                    val dstSize = IntSize(w.roundToInt().coerceAtLeast(1), h.roundToInt().coerceAtLeast(1))
                    val normalAlpha = when (intensity) {
                        HolidayIntensity.SUBTLE -> 0.44f
                        HolidayIntensity.BALANCED -> 0.60f
                        HolidayIntensity.FESTIVE -> 0.74f
                    }
                    val screenAlpha = when (intensity) {
                        HolidayIntensity.SUBTLE -> 0.36f
                        HolidayIntensity.BALANCED -> 0.50f
                        HolidayIntensity.FESTIVE -> 0.64f
                    }
                    val topBlend = Brush.verticalGradient(
                        0.00f to Color.Black.copy(alpha = 0.46f),
                        0.12f to Color.Transparent,
                        startY = 0f,
                        endY = h,
                    )
                    val bottomScrim = Brush.verticalGradient(
                        0.50f to Color.Transparent,
                        0.72f to Color(0xFF1A0406).copy(alpha = 0.64f),
                        0.91f to Color.Black.copy(alpha = 0.95f),
                        1.00f to Color.Black,
                        startY = 0f,
                        endY = h,
                    )
                    onDrawBehind {
                        // Normal pass establishes deep warm courtyard & lush Hoa Mai framing while letting cover art breathe
                        drawImage(
                            image = atmosphereBmp,
                            srcOffset = srcOffset,
                            srcSize = srcSize,
                            dstSize = dstSize,
                            alpha = normalAlpha,
                            filterQuality = FilterQuality.Medium,
                        )
                        // Screen pass lifts ONLY the bright backlit Hoa Mai blossoms, red silk lanterns & amber bokeh lights
                        drawImage(
                            image = atmosphereBmp,
                            srcOffset = srcOffset,
                            srcSize = srcSize,
                            dstSize = dstSize,
                            alpha = screenAlpha,
                            blendMode = BlendMode.Screen,
                            filterQuality = FilterQuality.Medium,
                        )
                        drawRect(brush = topBlend)
                        drawRect(brush = bottomScrim)
                    }
                } else {
                    val tintAlpha = intensity.heroTintAlpha
                    val topLeftGlow = Brush.radialGradient(
                        0.0f to palette.secondaryGlow.copy(alpha = (tintAlpha * 0.90f).coerceIn(0f, 0.38f)),
                        1.0f to Color.Transparent,
                        center = Offset(w * 0.14f, h * 0.18f),
                        radius = min(w, h) * 0.72f,
                    )
                    val topRightGlow = Brush.radialGradient(
                        0.0f to palette.primaryGlow.copy(alpha = (tintAlpha * 1.05f).coerceIn(0f, 0.42f)),
                        1.0f to Color.Transparent,
                        center = Offset(w * 0.86f, h * 0.16f),
                        radius = min(w, h) * 0.76f,
                    )
                    onDrawBehind {
                        drawRect(brush = topLeftGlow)
                        drawRect(brush = topRightGlow)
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
 * Signature delicate golden Hoa Mai blossom tucked neatly on the right edge of the Home Hero Play button
 * (matches Tet Que Huong aesthetic; rotates softly by 15 deg on tap with 0 FPS idle overhead).
 */
@Composable
fun BoxScope.HolidayHeroPlayCharm(
    tapCount: Int = 0,
) {
    val holiday by HolidayEngine.effectiveHoliday.collectAsState()
    if (holiday != Holiday.TET) return
    val rot = remember { Animatable(0f) }
    LaunchedEffect(tapCount) {
        if (tapCount <= 0) return@LaunchedEffect
        rot.animateTo(18f, animationSpec = spring(dampingRatio = 0.50f, stiffness = Spring.StiffnessMedium))
        rot.animateTo(0f, animationSpec = spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessLow))
    }
    Image(
        painter = painterResource(R.drawable.ic_holiday_tet_blossom_1),
        contentDescription = null,
        modifier = Modifier
            .align(Alignment.CenterEnd)
            .size(18.dp)
            .offset(x = 7.dp, y = 1.dp)
            .graphicsLayer {
                rotationZ = rot.value
            },
    )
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
