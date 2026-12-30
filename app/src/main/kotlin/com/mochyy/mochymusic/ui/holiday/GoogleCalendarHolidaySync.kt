// GoogleCalendarHolidaySync.kt — Silent background sync with Google Calendar's official Vietnam Holidays
// public ICS feed (cached locally 24h, zero permissions, zero login, zero UI settings).

package com.mochyy.mochymusic.ui.holiday

import android.content.Context
import androidx.compose.runtime.Immutable
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

@Immutable
data class CalendarHolidayEvent(
    val title: String,
    val holiday: Holiday,
    val date: LocalDate,
    val calendarName: String = "Google Calendar",
)

@Immutable
data class CalendarHolidaySnapshot(
    val activeHoliday: Holiday?,
    val activeEventTitle: String?,
    val upcomingEvents: List<CalendarHolidayEvent>,
    val syncedAtMs: Long,
)

/**
 * Pure Kotlin Google Calendar ICS parser & holiday resolver (zero Android deps for fast unit tests).
 */
object GoogleCalendarHolidaySync {

    /** Official public Google Calendar ICS for "Ngày lễ ở Việt Nam" (Holidays in Vietnam). */
    const val VietnamHolidaysIcsUrl =
        "https://calendar.google.com/calendar/ical/vi.vietnamese%23holiday%40group.v.calendar.google.com/public/basic.ics"

    private const val CacheFileName = "google_calendar_vn_holidays.ics"
    private const val CacheMaxAgeMs = 24L * 60L * 60L * 1000L
    private const val MaxIcsBytes = 256 * 1024

    private val IcsDateFmt: DateTimeFormatter = DateTimeFormatter.BASIC_ISO_DATE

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
        "tet dem giao thua",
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
        "noen",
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
     * Explicitly ignores compensatory workdays like "Ngày làm việc (Tết Nguyên Đán)".
     */
    fun matchCalendarEventTitle(rawTitle: String): Holiday? {
        val norm = HolidayResolver.normalizeKeyword(rawTitle)
        if (norm.isBlank()) return null

        // Never treat compensatory working days ("Ngày làm việc (Tết Nguyên Đán)") as holidays
        if (norm.startsWith("ngay lam viec") || norm.startsWith("working day")) return null

        // Google Calendar Vietnam labels the day before Lunar NYE simply as "Tết"
        if (norm == "tet" || TetCalendarPhrases.any { containsPhrase(norm, it) }) return Holiday.TET
        if (NewYearCalendarPhrases.any { containsPhrase(norm, it) }) return Holiday.NEW_YEAR
        if (ChristmasCalendarPhrases.any { containsPhrase(norm, it) }) return Holiday.CHRISTMAS
        if (ValentineCalendarPhrases.any { containsPhrase(norm, it) }) return Holiday.VALENTINE
        if (MidAutumnCalendarPhrases.any { containsPhrase(norm, it) }) return Holiday.MID_AUTUMN
        if (HalloweenCalendarPhrases.any { containsPhrase(norm, it) }) return Holiday.HALLOWEEN
        return null
    }

    /**
     * Parses RFC 5545 Google Calendar ICS text into matching [CalendarHolidayEvent] entries around [today].
     */
    fun parseGoogleCalendarIcs(
        icsText: String,
        today: LocalDate = LocalDate.now(),
    ): List<CalendarHolidayEvent> {
        if (icsText.isBlank()) return emptyList()
        val windowStart = today.minusDays(10)
        val windowEnd = today.plusDays(45)

        // Unfold RFC 5545 continuation lines (CRLF or LF followed by single space/tab)
        val unfolded = icsText
            .replace("\r\n ", "")
            .replace("\r\n\t", "")
            .replace("\n ", "")
            .replace("\n\t", "")

        val results = ArrayList<CalendarHolidayEvent>()
        var inEvent = false
        var eventDate: LocalDate? = null
        var eventSummary: String? = null

        for (rawLine in unfolded.lineSequence()) {
            val line = rawLine.trimEnd('\r')
            when {
                line == "BEGIN:VEVENT" -> {
                    inEvent = true
                    eventDate = null
                    eventSummary = null
                }
                line == "END:VEVENT" -> {
                    if (inEvent && eventDate != null && eventSummary != null) {
                        val date = eventDate!!
                        if (!date.isBefore(windowStart) && !date.isAfter(windowEnd)) {
                            val holiday = matchCalendarEventTitle(eventSummary!!)
                            if (holiday != null) {
                                results += CalendarHolidayEvent(
                                    title = eventSummary!!,
                                    holiday = holiday,
                                    date = date,
                                )
                            }
                        }
                    }
                    inEvent = false
                }
                inEvent && line.startsWith("DTSTART") -> {
                    val colon = line.indexOf(':')
                    if (colon > 0 && colon + 9 <= line.length) {
                        val ymd = line.substring(colon + 1, colon + 9)
                        eventDate = runCatching { LocalDate.parse(ymd, IcsDateFmt) }.getOrNull()
                    }
                }
                inEvent && line.startsWith("SUMMARY") -> {
                    val colon = line.indexOf(':')
                    if (colon > 0) {
                        eventSummary = line.substring(colon + 1)
                            .replace("\\,", ",")
                            .replace("\\;", ";")
                            .replace("\\\\", "\\")
                            .trim()
                    }
                }
            }
        }
        return results
    }

    /**
     * Resolves the active holiday and upcoming holiday list from synced Google Calendar events.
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

        // 2. Otherwise check seasonal lead-in / carry-over windows anchored on Google Calendar's real dates
        val windowMatch = todayMatch ?: deduped
            .mapNotNull { ev ->
                val daysUntil = ChronoUnit.DAYS.between(today, ev.date)
                val active = when (ev.holiday) {
                    // Solar New Year / Đêm giao thừa: activate Dec 30 – Jan 2 around Dec 31 / Jan 1
                    Holiday.NEW_YEAR -> daysUntil in -1L..2L
                    // Lunar New Year (Tết Nguyên Đán): activate 17 days before through 6 days after
                    Holiday.TET -> daysUntil in -6L..17L
                    // Noel: activate across December before New Year's Eve (up to 24 days before Dec 25, through Dec 29)
                    Holiday.CHRISTMAS -> daysUntil in -4L..24L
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

    /**
     * Silently syncs with Google Calendar's official Vietnam Holidays public ICS feed (cached 24h in cacheDir).
     * Never requires permissions, login, or UI interaction; returns null cleanly if offline with no cache.
     */
    fun syncSilently(
        context: Context,
        today: LocalDate = LocalDate.now(),
    ): CalendarHolidaySnapshot? {
        val cacheFile = File(context.cacheDir, CacheFileName)
        val nowMs = System.currentTimeMillis()
        val cacheFresh = cacheFile.exists() && cacheFile.length() > 0L && (nowMs - cacheFile.lastModified()) < CacheMaxAgeMs

        val icsText = if (cacheFresh) {
            runCatching { cacheFile.readText(Charsets.UTF_8) }.getOrNull()
        } else {
            val fetched = fetchPublicIcs()
            if (fetched != null) {
                runCatching { cacheFile.writeText(fetched, Charsets.UTF_8) }
                fetched
            } else {
                // Offline fallback to stale cache if present
                runCatching { if (cacheFile.exists()) cacheFile.readText(Charsets.UTF_8) else null }.getOrNull()
            }
        } ?: return null

        val events = parseGoogleCalendarIcs(icsText, today = today)
        if (events.isEmpty()) return null
        return resolveSnapshotFromEvents(events, today = today, syncedAtMs = nowMs)
    }

    private fun fetchPublicIcs(): String? = runCatching {
        val conn = (URL(VietnamHolidaysIcsUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 5_000
            readTimeout = 6_000
            setRequestProperty("User-Agent", "MochyMusic/1.10")
        }
        try {
            if (conn.responseCode !in 200..299) return@runCatching null
            conn.inputStream.use { input ->
                val buf = ByteArray(8192)
                val out = java.io.ByteArrayOutputStream()
                var total = 0
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    total += n
                    if (total > MaxIcsBytes) return@runCatching null
                    out.write(buf, 0, n)
                }
                out.toString(Charsets.UTF_8.name())
            }
        } finally {
            conn.disconnect()
        }
    }.getOrNull()
}
