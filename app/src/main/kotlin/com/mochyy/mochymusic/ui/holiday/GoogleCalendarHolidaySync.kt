// GoogleCalendarHolidaySync.kt — Optional local sync with Android's CalendarProvider (Google Calendar app)
// to auto-detect Vietnamese & international holidays (Đêm giao thừa, Tết Dương lịch, Tết Nguyên Đán, Noel, etc.)

package com.mochyy.mochymusic.ui.holiday

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

@Immutable
data class CalendarHolidayEvent(
    val title: String,
    val holiday: Holiday,
    val date: LocalDate,
    val calendarName: String = "",
)

@Immutable
data class CalendarHolidaySnapshot(
    val activeHoliday: Holiday?,
    val activeEventTitle: String?,
    val upcomingEvents: List<CalendarHolidayEvent>,
    val syncedAtMs: Long,
)

/**
 * Pure Kotlin parser & resolver for Google Calendar holiday events (zero Android deps for fast unit tests).
 */
object GoogleCalendarHolidaySync {

    private val HolidayPriority: Map<Holiday, Int> = mapOf(
        Holiday.TET to 6,
        Holiday.NEW_YEAR to 5,
        Holiday.CHRISTMAS to 4,
        Holiday.VALENTINE to 3,
        Holiday.MID_AUTUMN to 2,
        Holiday.HALLOWEEN to 1,
    )

    private val TetCalendarPhrases = listOf(
        "tet nguyen dan",
        "tet am lich",
        "giao thua am lich",
        "dem giao thua am",
        "mung 1 tet",
        "mung 2 tet",
        "mung 3 tet",
        "mung 4 tet",
        "mung 5 tet",
        "nghi tet am",
        "lunar new year",
        "vietnamese new year",
        "tet holiday",
        "spring festival",
        "chinese new year",
    )

    private val NewYearCalendarPhrases = listOf(
        "dem giao thua",
        "tet duong lich",
        "ngay dau nam moi",
        "chuc mung nam moi",
        "nam moi",
        "giao thua",
        "new year's eve",
        "new years eve",
        "new year's day",
        "new years day",
        "new year",
    )

    private val ChristmasCalendarPhrases = listOf(
        "giang sinh",
        "le giang sinh",
        "dem giang sinh",
        "noel",
        "christmas",
    )

    private val ValentineCalendarPhrases = listOf(
        "valentine",
        "le tinh nhan",
        "ngay tinh nhan",
    )

    private val MidAutumnCalendarPhrases = listOf(
        "trung thu",
        "tet trung thu",
        "mid-autumn",
        "mid autumn",
    )

    private val HalloweenCalendarPhrases = listOf(
        "halloween",
    )

    private fun containsPhrase(normalized: String, phrase: String): Boolean {
        if (normalized == phrase) return true
        val escaped = Regex.escape(phrase)
        return Regex("(^|[^a-z0-9])$escaped($|[^a-z0-9])").containsMatchIn(normalized)
    }

    /**
     * Maps a Google Calendar event title (Vietnamese or English) to a Mochy [Holiday], or null if unrelated.
     */
    fun matchCalendarEventTitle(rawTitle: String): Holiday? {
        val norm = HolidayResolver.normalizeKeyword(rawTitle)
        if (norm.isBlank()) return null

        // Check Lunar New Year (Tet) BEFORE Solar New Year so "Tết Nguyên Đán" / "Lunar New Year" never maps to NEW_YEAR
        if (TetCalendarPhrases.any { containsPhrase(norm, it) }) return Holiday.TET
        if (NewYearCalendarPhrases.any { containsPhrase(norm, it) }) return Holiday.NEW_YEAR
        if (ChristmasCalendarPhrases.any { containsPhrase(norm, it) }) return Holiday.CHRISTMAS
        if (ValentineCalendarPhrases.any { containsPhrase(norm, it) }) return Holiday.VALENTINE
        if (MidAutumnCalendarPhrases.any { containsPhrase(norm, it) }) return Holiday.MID_AUTUMN
        if (HalloweenCalendarPhrases.any { containsPhrase(norm, it) }) return Holiday.HALLOWEEN
        return null
    }

    /**
     * Resolves the active holiday and upcoming holiday countdown from synced Google Calendar events.
     */
    fun resolveSnapshotFromEvents(
        events: List<CalendarHolidayEvent>,
        today: LocalDate = LocalDate.now(),
        syncedAtMs: Long = System.currentTimeMillis(),
    ): CalendarHolidaySnapshot {
        val deduped = events
            .distinctBy { it.holiday to it.date }
            .sortedWith(compareBy<CalendarHolidayEvent> { it.date }.thenByDescending { HolidayPriority[it.holiday] ?: 0 })

        // 1. Exact event occurring today wins immediately
        val todayMatch = deduped
            .filter { it.date == today }
            .maxByOrNull { HolidayPriority[it.holiday] ?: 0 }

        // 2. Otherwise check seasonal lead-in / carry-over windows anchored on Google Calendar's real holiday dates
        val windowMatch = todayMatch ?: deduped
            .mapNotNull { ev ->
                val daysUntil = ChronoUnit.DAYS.between(today, ev.date)
                val active = when (ev.holiday) {
                    // Activate New Year's Eve / New Year fireworks 1–2 days ahead (e.g. Dec 30 seeing Dec 31/Jan 1) through Jan 2
                    Holiday.NEW_YEAR -> daysUntil in -1L..2L
                    // Activate Tet 17 days before through 6 days after the Google Calendar Tet event
                    Holiday.TET -> daysUntil in -6L..17L
                    // Activate Christmas during lead-in (up to 7 days before) through 2 days after
                    Holiday.CHRISTMAS -> daysUntil in -2L..7L
                    Holiday.MID_AUTUMN -> daysUntil in -1L..2L
                    Holiday.VALENTINE -> daysUntil == 0L
                    Holiday.HALLOWEEN -> daysUntil in 0L..1L
                    Holiday.NONE -> false
                }
                if (active) ev else null
            }
            .maxByOrNull { HolidayPriority[it.holiday] ?: 0 }

        val upcoming = deduped
            .filter { !it.date.isBefore(today) }
            .distinctBy { it.title to it.date }
            .take(3)

        return CalendarHolidaySnapshot(
            activeHoliday = windowMatch?.holiday,
            activeEventTitle = windowMatch?.title,
            upcomingEvents = upcoming,
            syncedAtMs = syncedAtMs,
        )
    }

    fun hasCalendarPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    /**
     * Reads holiday events directly from Android's CalendarProvider (which mirrors the Google Calendar app
     * including "Ngày lễ ở Việt Nam" / "Holidays in Vietnam" and personal Google calendars).
     */
    fun queryDeviceCalendar(
        context: Context,
        today: LocalDate = LocalDate.now(),
    ): CalendarHolidaySnapshot? {
        if (!hasCalendarPermission(context)) return null
        val zone = ZoneId.systemDefault()
        val rangeStartMs = today.minusDays(8).atStartOfDay(zone).toInstant().toEpochMilli()
        val rangeEndMs = today.plusDays(46).atStartOfDay(zone).toInstant().toEpochMilli()

        val uriBuilder = CalendarContract.Instances.CONTENT_URI.buildUpon()
        ContentUris.appendId(uriBuilder, rangeStartMs)
        ContentUris.appendId(uriBuilder, rangeEndMs)

        val projection = arrayOf(
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.ALL_DAY,
            CalendarContract.Instances.CALENDAR_DISPLAY_NAME,
        )

        val found = ArrayList<CalendarHolidayEvent>()
        val ok = runCatching {
            context.contentResolver.query(
                uriBuilder.build(),
                projection,
                "${CalendarContract.Instances.VISIBLE} = 1",
                null,
                "${CalendarContract.Instances.BEGIN} ASC",
            )?.use { cursor ->
                val titleIdx = cursor.getColumnIndex(CalendarContract.Instances.TITLE)
                val beginIdx = cursor.getColumnIndex(CalendarContract.Instances.BEGIN)
                val allDayIdx = cursor.getColumnIndex(CalendarContract.Instances.ALL_DAY)
                val calNameIdx = cursor.getColumnIndex(CalendarContract.Instances.CALENDAR_DISPLAY_NAME)
                if (titleIdx < 0 || beginIdx < 0) return@use
                while (cursor.moveToNext()) {
                    val title = cursor.getString(titleIdx)?.trim().orEmpty()
                    if (title.isEmpty()) continue
                    val holiday = matchCalendarEventTitle(title) ?: continue
                    val beginMs = cursor.getLong(beginIdx)
                    val isAllDay = allDayIdx >= 0 && cursor.getInt(allDayIdx) == 1
                    // Google Calendar stores all-day holiday events at UTC midnight; decode in UTC to avoid timezone day shift
                    val date = Instant.ofEpochMilli(beginMs)
                        .atZone(if (isAllDay) ZoneOffset.UTC else zone)
                        .toLocalDate()
                    val calName = if (calNameIdx >= 0) cursor.getString(calNameIdx).orEmpty() else ""
                    found += CalendarHolidayEvent(
                        title = title,
                        holiday = holiday,
                        date = date,
                        calendarName = calName,
                    )
                }
            }
        }.isSuccess
        if (!ok) return null
        return resolveSnapshotFromEvents(found, today = today)
    }

    private val ShortDateFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM")

    fun formatUpcomingSummary(
        snapshot: CalendarHolidaySnapshot?,
        today: LocalDate = LocalDate.now(),
        vi: Boolean = true,
    ): String? {
        val next = snapshot?.upcomingEvents?.take(2).orEmpty()
        if (next.isEmpty()) return null
        return next.joinToString(" · ") { ev ->
            val days = ChronoUnit.DAYS.between(today, ev.date)
            val dateStr = ev.date.format(ShortDateFmt)
            val rel = when (days) {
                0L -> if (vi) "hôm nay" else "today"
                1L -> if (vi) "ngày mai" else "tomorrow"
                else -> if (vi) "còn $days ngày" else "in ${days}d"
            }
            "${ev.title} ($dateStr, $rel)"
        }
    }
}
