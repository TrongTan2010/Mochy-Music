// HolidaySecrets.kt — Lightweight, battery-friendly pure-Canvas holiday Easter eggs for Mochy Music.

package com.mochyy.mochymusic.ui.holiday

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.constants.HolidayDisabledKey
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
            val disabled = runCatching { appContext.dataStore.data.first()[HolidayDisabledKey] == true }.getOrDefault(false)
            if (disabled && _mode.value == HolidayMode.Auto) {
                _mode.value = HolidayMode.Off
            }
        }
    }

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

private const val MAX_POOL_SIZE = 48

private class HolidayParticle {
    var active = false
    var isBurst = false
    var kind = 0 // holiday ordinal
    var variant = 0 // e.g., petal vs dot, bat vs firefly, firework spark vs confetti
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

private fun isReducedMotionEnabled(context: Context): Boolean = runCatching {
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
}.getOrDefault(false)

@Composable
fun HolidayOverlay(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val activeHoliday by HolidayEngine.effectiveHoliday.collectAsState()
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
        p.color = holiday.palette[Random.nextInt(holiday.palette.size)]
        p.phase = Random.nextFloat() * (2f * PI.toFloat())
        p.angle = Random.nextFloat() * 360f
        p.life = 0f
        p.maxLife = 999f

        when (holiday) {
            Holiday.CHRISTMAS -> {
                p.size = (3.5f + Random.nextFloat() * 5.5f) * dpPx
                p.x = Random.nextFloat() * width
                p.y = if (initialSpread) Random.nextFloat() * height else -p.size * 2f
                p.vx = (-12f + Random.nextFloat() * 24f) * dpPx
                p.vy = (28f + Random.nextFloat() * 44f) * dpPx
                p.spin = (-35f + Random.nextFloat() * 70f)
                p.alpha = 0.45f + Random.nextFloat() * 0.45f
            }
            Holiday.NEW_YEAR -> {
                // Confetti drifting gently from top + periodic fireworks handled by bursts
                p.size = (4.5f + Random.nextFloat() * 4.5f) * dpPx
                p.x = Random.nextFloat() * width
                p.y = if (initialSpread) Random.nextFloat() * height else -p.size * 2f
                p.vx = (-20f + Random.nextFloat() * 40f) * dpPx
                p.vy = (48f + Random.nextFloat() * 62f) * dpPx
                p.spin = -160f + Random.nextFloat() * 320f
                p.alpha = 0.6f + Random.nextFloat() * 0.35f
            }
            Holiday.TET -> {
                // Mai / Dao blossom petals drifting diagonally from top-right
                p.size = (5f + Random.nextFloat() * 5f) * dpPx
                p.x = if (initialSpread) Random.nextFloat() * width else width * (0.15f + Random.nextFloat() * 1.05f)
                p.y = if (initialSpread) Random.nextFloat() * height else -p.size * 2f
                p.vx = (-48f - Random.nextFloat() * 42f) * dpPx
                p.vy = (42f + Random.nextFloat() * 48f) * dpPx
                p.spin = -110f + Random.nextFloat() * 220f
                p.alpha = 0.58f + Random.nextFloat() * 0.34f
            }
            Holiday.VALENTINE -> {
                // Hearts floating upward from bottom
                p.size = (6.5f + Random.nextFloat() * 6f) * dpPx
                p.x = Random.nextFloat() * width
                p.y = if (initialSpread) Random.nextFloat() * height else height + p.size * 2f
                p.vx = (-10f + Random.nextFloat() * 20f) * dpPx
                p.vy = -(34f + Random.nextFloat() * 40f) * dpPx
                p.spin = 0f
                p.alpha = 0.45f + Random.nextFloat() * 0.42f
            }
            Holiday.MID_AUTUMN -> {
                // Lanterns & warm stars rising slowly
                p.size = (7f + Random.nextFloat() * 6.5f) * dpPx
                p.x = Random.nextFloat() * width
                p.y = if (initialSpread) Random.nextFloat() * height else height + p.size * 3f
                p.vx = (-8f + Random.nextFloat() * 16f) * dpPx
                p.vy = -(22f + Random.nextFloat() * 28f) * dpPx
                p.spin = 0f
                p.alpha = 0.48f + Random.nextFloat() * 0.40f
            }
            Holiday.HALLOWEEN -> {
                val fromLeft = Random.nextBoolean()
                p.size = (8f + Random.nextFloat() * 6f) * dpPx
                p.x = if (initialSpread) Random.nextFloat() * width else if (fromLeft) -p.size * 2f else width + p.size * 2f
                p.y = height * (0.08f + Random.nextFloat() * 0.72f)
                val speed = (68f + Random.nextFloat() * 65f) * dpPx
                p.vx = if (fromLeft) speed else -speed
                p.vy = (-18f + Random.nextFloat() * 36f) * dpPx
                p.spin = 0f
                p.alpha = 0.55f + Random.nextFloat() * 0.35f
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

    LaunchedEffect(activeHoliday, lifecycleOwner, windowInfo) {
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
            var ambientInitializedFor = -1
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

                    if (activeHoliday != Holiday.NONE && ambientInitializedFor != activeHoliday.ordinal) {
                        ambientInitializedFor = activeHoliday.ordinal
                        val cap = activeHoliday.maxParticles.coerceAtMost(MAX_POOL_SIZE)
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
            drawHolidayParticle(p, effectiveAlpha, timeSec, reusablePath)
        }
    }
}

private fun DrawScope.drawHolidayParticle(
    p: HolidayParticle,
    alpha: Float,
    timeSec: Float,
    path: Path,
) {
    val c = p.color.copy(alpha = alpha)
    when (p.kind) {
        Holiday.CHRISTMAS.ordinal -> {
            if (p.variant == 0) {
                drawCircle(color = c.copy(alpha = alpha * 0.25f), radius = p.size * 1.35f, center = Offset(p.x, p.y))
                drawCircle(color = c, radius = p.size * 0.55f, center = Offset(p.x, p.y))
            } else {
                // 3 intersecting 60-degree crystal lines
                val r = p.size
                rotate(degrees = p.angle, pivot = Offset(p.x, p.y)) {
                    val stroke = (r * 0.22f).coerceAtLeast(1.2f)
                    for (arm in 0 until 3) {
                        val rad = (arm * 60.0) * PI / 180.0
                        val dx = (cos(rad) * r).toFloat()
                        val dy = (sin(rad) * r).toFloat()
                        drawLine(
                            color = c,
                            start = Offset(p.x - dx, p.y - dy),
                            end = Offset(p.x + dx, p.y + dy),
                            strokeWidth = stroke,
                            cap = StrokeCap.Round,
                        )
                    }
                }
            }
        }
        Holiday.NEW_YEAR.ordinal -> {
            if (p.isBurst && p.variant <= 1) {
                val tailX = p.x - p.vx * 0.045f
                val tailY = p.y - p.vy * 0.045f
                drawCircle(color = c.copy(alpha = alpha * 0.28f), radius = p.size * 0.9f, center = Offset(p.x, p.y))
                drawLine(
                    color = c,
                    start = Offset(tailX, tailY),
                    end = Offset(p.x, p.y),
                    strokeWidth = (p.size * 0.36f).coerceAtLeast(2f),
                    cap = StrokeCap.Round,
                )
            } else {
                rotate(degrees = p.angle, pivot = Offset(p.x, p.y)) {
                    drawRect(
                        color = c,
                        topLeft = Offset(p.x - p.size * 0.55f, p.y - p.size * 0.3f),
                        size = Size(p.size * 1.1f, p.size * 0.6f),
                    )
                }
            }
        }
        Holiday.TET.ordinal -> {
            rotate(degrees = p.angle, pivot = Offset(p.x, p.y)) {
                if (p.variant == 3) {
                    // Lucky red confetti dot
                    drawCircle(color = c, radius = p.size * 0.42f, center = Offset(p.x, p.y))
                } else {
                    // Apricot / Peach petal
                    drawOval(
                        color = c,
                        topLeft = Offset(p.x - p.size * 0.65f, p.y - p.size * 0.38f),
                        size = Size(p.size * 1.3f, p.size * 0.76f),
                    )
                    drawCircle(
                        color = Color(0xFFFFF8E1).copy(alpha = alpha * 0.7f),
                        radius = p.size * 0.14f,
                        center = Offset(p.x, p.y),
                    )
                }
            }
        }
        Holiday.VALENTINE.ordinal -> {
            val pulse = 1f + sin(timeSec * 3.2f + p.phase) * 0.12f
            val r = p.size * pulse
            path.reset()
            path.moveTo(p.x, p.y + r * 0.75f)
            path.cubicTo(p.x - r * 1.25f, p.y - r * 0.05f, p.x - r * 0.65f, p.y - r * 1.05f, p.x, p.y - r * 0.35f)
            path.cubicTo(p.x + r * 0.65f, p.y - r * 1.05f, p.x + r * 1.25f, p.y - r * 0.05f, p.x, p.y + r * 0.75f)
            path.close()
            drawPath(path = path, color = c)
        }
        Holiday.MID_AUTUMN.ordinal -> {
            val twinkle = (0.65f + 0.35f * sin(timeSec * 2.5f + p.phase)).coerceIn(0.3f, 1f)
            val lanternAlpha = (alpha * twinkle).coerceIn(0f, 1f)
            if (p.variant == 0) {
                drawCircle(color = c.copy(alpha = lanternAlpha * 0.35f), radius = p.size * 0.9f, center = Offset(p.x, p.y))
                drawCircle(color = c.copy(alpha = lanternAlpha), radius = p.size * 0.35f, center = Offset(p.x, p.y))
            } else {
                val w = p.size * 1.05f
                val h = p.size * 1.35f
                drawCircle(
                    color = c.copy(alpha = lanternAlpha * 0.22f),
                    radius = p.size * 1.4f,
                    center = Offset(p.x, p.y),
                )
                drawRoundRect(
                    color = c.copy(alpha = lanternAlpha),
                    topLeft = Offset(p.x - w / 2f, p.y - h / 2f),
                    size = Size(w, h),
                    cornerRadius = CornerRadius(w * 0.32f, w * 0.32f),
                )
                // Two subtle lantern tassels
                val yBot = p.y + h / 2f
                drawLine(
                    color = Color(0xFFD32F2F).copy(alpha = lanternAlpha * 0.85f),
                    start = Offset(p.x - w * 0.16f, yBot),
                    end = Offset(p.x - w * 0.18f, yBot + p.size * 0.45f),
                    strokeWidth = 1.4f,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = Color(0xFFD32F2F).copy(alpha = lanternAlpha * 0.85f),
                    start = Offset(p.x + w * 0.16f, yBot),
                    end = Offset(p.x + w * 0.18f, yBot + p.size * 0.45f),
                    strokeWidth = 1.4f,
                    cap = StrokeCap.Round,
                )
            }
        }
        Holiday.HALLOWEEN.ordinal -> {
            if (p.variant == 0) {
                // Spooky orange/violet firefly
                val glow = (0.55f + 0.45f * sin(timeSec * 4.5f + p.phase)).coerceIn(0.25f, 1f)
                drawCircle(color = c.copy(alpha = alpha * glow * 0.32f), radius = p.size * 1.15f, center = Offset(p.x, p.y))
                drawCircle(color = c.copy(alpha = alpha * glow), radius = p.size * 0.4f, center = Offset(p.x, p.y))
            } else {
                // Flapping 5-point bat silhouette using scaleY oscillation
                val flap = 0.45f + 0.55f * abs(sin(timeSec * 9f + p.phase))
                val r = p.size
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
                    drawPath(path = path, color = Color(0xFF1A1622).copy(alpha = alpha * 0.92f))
                    drawPath(path = path, color = c.copy(alpha = alpha * 0.45f))
                }
            }
        }
    }
}

// --------------------------------------------------------------------------------------------
// Subtle Micro-Decorations (Home Logo Santa Hat / Moon / Li Xi Dot / Bat / Sparkle)
// --------------------------------------------------------------------------------------------

@Composable
fun HolidayLogoCharm(modifier: Modifier = Modifier) {
    val holiday by HolidayEngine.effectiveHoliday.collectAsState()
    if (holiday == Holiday.NONE) return
    val path = remember { Path() }
    Canvas(modifier = modifier.size(16.dp)) {
        when (holiday) {
            Holiday.CHRISTMAS -> {
                // Tiny tilted red & white Santa hat on top-right of logo
                path.reset()
                path.moveTo(size.width * 0.15f, size.height * 0.72f)
                path.lineTo(size.width * 0.58f, size.height * 0.10f)
                path.lineTo(size.width * 0.90f, size.height * 0.68f)
                path.close()
                drawPath(path = path, color = Color(0xFFE53935))
                drawRoundRect(
                    color = Color.White,
                    topLeft = Offset(size.width * 0.08f, size.height * 0.64f),
                    size = Size(size.width * 0.86f, size.height * 0.24f),
                    cornerRadius = CornerRadius(4f, 4f),
                )
                drawCircle(
                    color = Color.White,
                    radius = size.width * 0.14f,
                    center = Offset(size.width * 0.58f, size.height * 0.12f),
                )
            }
            Holiday.NEW_YEAR -> {
                // 4-point gold firework sparkle
                val cx = size.width * 0.5f
                val cy = size.height * 0.5f
                drawCircle(color = Color(0xFFFFD700).copy(alpha = 0.28f), radius = size.width * 0.45f, center = Offset(cx, cy))
                drawLine(Color(0xFFFFD700), Offset(cx, cy - size.height * 0.4f), Offset(cx, cy + size.height * 0.4f), 2.2f, StrokeCap.Round)
                drawLine(Color(0xFFFFD700), Offset(cx - size.width * 0.4f, cy), Offset(cx + size.width * 0.4f, cy), 2.2f, StrokeCap.Round)
            }
            Holiday.TET -> {
                // Red Lì Xì lucky dot with gold center
                drawCircle(color = Color(0xFFD32F2F), radius = size.minDimension * 0.36f, center = Offset(size.width * 0.5f, size.height * 0.5f))
                drawCircle(color = Color(0xFFFFD54F), radius = size.minDimension * 0.14f, center = Offset(size.width * 0.5f, size.height * 0.5f))
            }
            Holiday.VALENTINE -> {
                val r = size.minDimension * 0.34f
                val cx = size.width * 0.5f
                val cy = size.height * 0.52f
                path.reset()
                path.moveTo(cx, cy + r * 0.75f)
                path.cubicTo(cx - r * 1.25f, cy - r * 0.05f, cx - r * 0.65f, cy - r * 1.05f, cx, cy - r * 0.35f)
                path.cubicTo(cx + r * 0.65f, cy - r * 1.05f, cx + r * 1.25f, cy - r * 0.05f, cx, cy + r * 0.75f)
                path.close()
                drawPath(path = path, color = Color(0xFFFF2D55))
            }
            Holiday.MID_AUTUMN -> {
                // Warm crescent moon
                val cx = size.width * 0.48f
                val cy = size.height * 0.5f
                drawCircle(color = Color(0xFFFFCA28), radius = size.minDimension * 0.36f, center = Offset(cx, cy))
                drawCircle(color = Color.Black, radius = size.minDimension * 0.30f, center = Offset(cx + size.minDimension * 0.18f, cy - size.minDimension * 0.10f))
            }
            Holiday.HALLOWEEN -> {
                drawCircle(color = Color(0xFFFF6F00), radius = size.minDimension * 0.36f, center = Offset(size.width * 0.5f, size.height * 0.55f))
                drawRect(Color(0xFF43A047), Offset(size.width * 0.44f, size.height * 0.12f), Size(size.width * 0.12f, size.height * 0.18f))
            }
            Holiday.NONE -> Unit
        }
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
