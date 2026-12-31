package com.mochyy.mochymusic.ui.holiday

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class HolidayResolverTest {

    @Test fun `detects Noel and Solar New Year Dec 30 to Jan 2 cleanly`() {
        assertEquals(Holiday.NONE, HolidayResolver.detectByDate(LocalDate.of(2026, 11, 30)))
        assertEquals(Holiday.CHRISTMAS, HolidayResolver.detectByDate(LocalDate.of(2026, 12, 1)))
        assertEquals(Holiday.CHRISTMAS, HolidayResolver.detectByDate(LocalDate.of(2026, 12, 24)))
        assertEquals(Holiday.CHRISTMAS, HolidayResolver.detectByDate(LocalDate.of(2026, 12, 29)))
        // Dec 30 – Jan 2 switches to Solar New Year / Đêm giao thừa & Tết Dương lịch
        assertEquals(Holiday.NEW_YEAR, HolidayResolver.detectByDate(LocalDate.of(2026, 12, 30)))
        assertEquals(Holiday.NEW_YEAR, HolidayResolver.detectByDate(LocalDate.of(2026, 12, 31)))
        assertEquals(Holiday.NEW_YEAR, HolidayResolver.detectByDate(LocalDate.of(2027, 1, 1)))
        assertEquals(Holiday.NEW_YEAR, HolidayResolver.detectByDate(LocalDate.of(2027, 1, 2)))
        assertEquals(Holiday.CHRISTMAS, HolidayResolver.detectByDate(LocalDate.of(2027, 1, 3)))
        assertEquals(Holiday.CHRISTMAS, HolidayResolver.detectByDate(LocalDate.of(2027, 1, 6)))
        assertEquals(Holiday.NONE, HolidayResolver.detectByDate(LocalDate.of(2027, 1, 7)))
    }

    @Test fun `detects Lunar New Year Tet 2027 exact window Jan 20 to Feb 12`() {
        assertEquals(Holiday.NONE, HolidayResolver.detectByDate(LocalDate.of(2027, 1, 19)))
        assertEquals(Holiday.TET, HolidayResolver.detectByDate(LocalDate.of(2027, 1, 20)))
        assertEquals(Holiday.TET, HolidayResolver.detectByDate(LocalDate.of(2027, 2, 6)))
        assertEquals(Holiday.TET, HolidayResolver.detectByDate(LocalDate.of(2027, 2, 12)))
        assertEquals(Holiday.NONE, HolidayResolver.detectByDate(LocalDate.of(2027, 2, 13)))
        // Also covers 2026 and 2030 Tet windows
        assertEquals(Holiday.TET, HolidayResolver.detectByDate(LocalDate.of(2026, 2, 17)))
        assertEquals(Holiday.TET, HolidayResolver.detectByDate(LocalDate.of(2030, 2, 3)))
    }

    @Test fun `detects Valentine, Mid-Autumn, and Halloween`() {
        // In 2027, Tet ends on Feb 12 so Feb 14 cleanly resolves to Valentine
        assertEquals(Holiday.VALENTINE, HolidayResolver.detectByDate(LocalDate.of(2027, 2, 14)))
        assertEquals(Holiday.MID_AUTUMN, HolidayResolver.detectByDate(LocalDate.of(2026, 9, 25)))
        assertEquals(Holiday.MID_AUTUMN, HolidayResolver.detectByDate(LocalDate.of(2026, 9, 23)))
        assertEquals(Holiday.HALLOWEEN, HolidayResolver.detectByDate(LocalDate.of(2026, 10, 30)))
        assertEquals(Holiday.HALLOWEEN, HolidayResolver.detectByDate(LocalDate.of(2026, 10, 31)))
    }

    @Test fun `resolves Auto, Off, and Force modes`() {
        val xmas = LocalDate.of(2026, 12, 24)
        assertEquals(Holiday.CHRISTMAS, HolidayResolver.resolve(HolidayMode.Auto, xmas))
        assertEquals(Holiday.NONE, HolidayResolver.resolve(HolidayMode.Off, xmas))
        assertEquals(Holiday.TET, HolidayResolver.resolve(HolidayMode.Force(Holiday.TET), xmas))
    }

    @Test fun `matches secret search keywords without exposing any menu command`() {
        assertNull(HolidayResolver.matchSearchKeyword("/holiday"))
        assertNull(HolidayResolver.matchSearchKeyword("  mochy://holiday "))
        assertEquals(SearchHolidayTrigger.Burst(Holiday.CHRISTMAS), HolidayResolver.matchSearchKeyword("Giáng Sinh an lành"))
        assertEquals(SearchHolidayTrigger.Burst(Holiday.TET), HolidayResolver.matchSearchKeyword("Nhạc Tết lì xì"))
        assertEquals(SearchHolidayTrigger.Burst(Holiday.MID_AUTUMN), HolidayResolver.matchSearchKeyword("Đèn lồng Trung Thu"))
        assertEquals(SearchHolidayTrigger.Burst(Holiday.VALENTINE), HolidayResolver.matchSearchKeyword("Valentine 14/2"))
        assertEquals(SearchHolidayTrigger.Burst(Holiday.HALLOWEEN), HolidayResolver.matchSearchKeyword("Halloween"))
        assertEquals(SearchHolidayTrigger.BurstRandom, HolidayResolver.matchSearchKeyword("mochy magic"))
        // Should not false-trigger on substrings inside unrelated English words
        assertNull(HolidayResolver.matchSearchKeyword("better days"))
        assertNull(HolidayResolver.matchSearchKeyword("boogeyman"))
    }

    @Test fun `backdrop palettes stay non-glaring across dark and light modes`() {
        for (holiday in Holiday.selectable) {
            for (dark in listOf(true, false)) {
                val p = holiday.backdropPalette(dark)
                assertTrue("${holiday.name} dark=$dark primaryAlpha", p.primaryAlpha in 0.05f..0.24f)
                assertTrue("${holiday.name} dark=$dark secondaryAlpha", p.secondaryAlpha in 0.04f..0.20f)
                assertTrue("${holiday.name} dark=$dark accentAlpha", p.accentAlpha in 0.02f..0.16f)
                assertTrue("${holiday.name} dark=$dark motifAlpha", p.motifAlpha in 0.04f..0.20f)
            }
        }
        assertEquals(HolidayIntensity.BALANCED, HolidayIntensity.fromOrdinal(null))
        assertEquals(HolidayIntensity.BALANCED, HolidayIntensity.fromOrdinal(99))
        assertEquals(HolidayIntensity.SUBTLE, HolidayIntensity.fromOrdinal(0))
        assertEquals(HolidayIntensity.FESTIVE, HolidayIntensity.fromOrdinal(2))
    }

    @Test fun `maps tintable vector drawables and PathMeasure firework rays for every holiday`() {
        for (holiday in Holiday.selectable) {
            val resIds = holiday.vectorDrawableResIds()
            assertTrue("${holiday.name} should expose at least 2 vector drawables", resIds.size >= 2)
        }
        assertEquals(6, Holiday.TET.vectorDrawableResIds().size)
        assertEquals(96, Holiday.TET.maxParticles)
        assertTrue(Holiday.TET.usesFullColorSprites())
        assertTrue(!Holiday.CHRISTMAS.usesFullColorSprites())
        assertTrue(Holiday.TET.supportsTapSparks())
        assertTrue(Holiday.NEW_YEAR.supportsTapSparks())
        assertTrue(!Holiday.NONE.supportsTapSparks())
        assertTrue(Holiday.TET.atmosphereDrawableRes() != 0)
        assertEquals(0, Holiday.NONE.atmosphereDrawableRes())
        assertEquals(0, Holiday.NONE.vectorDrawableResIds().size)
        assertEquals(4, HolidayFireworkPaths.patterns.size)
        for ((idx, rays) in HolidayFireworkPaths.patterns.withIndex()) {
            assertTrue("Firework pattern $idx should have rays", rays.size >= 16)
            for (r in rays) {
                assertTrue(r.sx.isFinite() && r.sy.isFinite() && r.qx.isFinite() && r.qy.isFinite() && r.ex.isFinite() && r.ey.isFinite())
            }
        }
    }

    @Test fun `dock brush state queues and drains swipe impulses without overflow`() {
        val state = HolidayDockBrushState()
        assertTrue(!state.hasPending())
        repeat(20) { i ->
            state.recordSwipe(i * 10f, 12f, 400f, -20f)
        }
        assertTrue(state.hasPending())
        val xs = mutableListOf<Float>()
        val drained = state.drainSwipes { x, _, _, _ -> xs.add(x) }
        assertTrue(drained)
        assertTrue(!state.hasPending())
        // Ring buffer keeps the latest 16 impulses (indices 4..19)
        assertEquals(16, xs.size)
        assertEquals(40f, xs.first(), 0.001f)
        assertEquals(190f, xs.last(), 0.001f)
    }

    @Test fun `matches Google Calendar Vietnamese and English holiday titles accurately`() {
        assertEquals(Holiday.NEW_YEAR, GoogleCalendarHolidaySync.matchCalendarEventTitle("Đêm giao thừa"))
        assertEquals(Holiday.NEW_YEAR, GoogleCalendarHolidaySync.matchCalendarEventTitle("Tết dương lịch"))
        assertEquals(Holiday.NEW_YEAR, GoogleCalendarHolidaySync.matchCalendarEventTitle("ngày nghỉ Tết dương lịch"))
        assertEquals(Holiday.NEW_YEAR, GoogleCalendarHolidaySync.matchCalendarEventTitle("New Year's Day"))
        assertEquals(Holiday.TET, GoogleCalendarHolidaySync.matchCalendarEventTitle("Tết"))
        assertEquals(Holiday.TET, GoogleCalendarHolidaySync.matchCalendarEventTitle("Tết đêm giao thừa"))
        assertEquals(Holiday.TET, GoogleCalendarHolidaySync.matchCalendarEventTitle("Tết Nguyên Đán"))
        assertEquals(Holiday.TET, GoogleCalendarHolidaySync.matchCalendarEventTitle("Mùng 1 Tết"))
        assertEquals(Holiday.TET, GoogleCalendarHolidaySync.matchCalendarEventTitle("Lunar New Year"))
        assertEquals(Holiday.CHRISTMAS, GoogleCalendarHolidaySync.matchCalendarEventTitle("Giáng sinh/Nôen"))
        assertEquals(Holiday.CHRISTMAS, GoogleCalendarHolidaySync.matchCalendarEventTitle("Đêm Giáng sinh"))
        assertEquals(Holiday.VALENTINE, GoogleCalendarHolidaySync.matchCalendarEventTitle("Ngày Lễ Tình Nhân (Valentine)"))
        assertEquals(Holiday.MID_AUTUMN, GoogleCalendarHolidaySync.matchCalendarEventTitle("Tết Trung Thu"))
        assertEquals(Holiday.HALLOWEEN, GoogleCalendarHolidaySync.matchCalendarEventTitle("Halloween"))
        // Compensatory working days & unrelated titles must never trigger holiday effects
        assertNull(GoogleCalendarHolidaySync.matchCalendarEventTitle("Ngày làm việc (Tết Nguyên Đán)"))
        assertNull(GoogleCalendarHolidaySync.matchCalendarEventTitle("Họp nhóm dự án"))
    }

    @Test fun `parses official Google Calendar Vietnam ICS feed and activates New Year on Dec 30`() {
        val sampleIcs = """
            BEGIN:VCALENDAR
            BEGIN:VEVENT
            DTSTART;VALUE=DATE:20261225
            SUMMARY:Giáng sinh/Nôen
            END:VEVENT
            BEGIN:VEVENT
            DTSTART;VALUE=DATE:20261231
            SUMMARY:Đêm giao thừa
            END:VEVENT
            BEGIN:VEVENT
            DTSTART;VALUE=DATE:20270101
            SUMMARY:Tết dương lịch
            END:VEVENT
            BEGIN:VEVENT
            DTSTART;VALUE=DATE:20270205
            SUMMARY:Tết đêm giao thừa
            END:VEVENT
            BEGIN:VEVENT
            DTSTART;VALUE=DATE:20270206
            SUMMARY:Tết Nguyên Đán
            END:VEVENT
            BEGIN:VEVENT
            DTSTART;VALUE=DATE:20270214
            SUMMARY:Ngày làm việc (Tết Nguyên Đán)
            END:VEVENT
            END:VCALENDAR
        """.trimIndent()
        val today = LocalDate.of(2026, 12, 30)
        val events = GoogleCalendarHolidaySync.parseGoogleCalendarIcs(sampleIcs, today = today)
        assertEquals(5, events.size)
        val snap = GoogleCalendarHolidaySync.resolveSnapshotFromEvents(events, today = today)
        assertEquals(Holiday.NEW_YEAR, snap.activeHoliday)
        assertEquals(Holiday.NEW_YEAR, HolidayResolver.resolve(HolidayMode.Auto, today = today, calendarHoliday = snap.activeHoliday))

        // On Jan 20, 2027 (17 days before Tet), Google Calendar Tet events activate Holiday.TET
        val tetLeadDay = LocalDate.of(2027, 1, 20)
        val tetEvents = GoogleCalendarHolidaySync.parseGoogleCalendarIcs(sampleIcs, today = tetLeadDay)
        val tetSnap = GoogleCalendarHolidaySync.resolveSnapshotFromEvents(tetEvents, today = tetLeadDay)
        assertEquals(Holiday.TET, tetSnap.activeHoliday)
    }

    @Test fun `realistic firework engine launches rising shell to apex and detonates all pyro styles cleanly`() {
        val engine = RealisticFireworkEngine(kotlin.random.Random(42))
        engine.launchSkyShell(
            width = 1080f,
            height = 2400f,
            dpPx = 3f,
            targetX = 540f,
            targetY = 420f,
            style = PyroShellStyle.KAMURO_WILLOW,
        )
        assertEquals(1, engine.activeShellCount())
        assertEquals(0, engine.activeSparkCount())

        // Step forward until the rising shell reaches apex and detonates
        var detonated = false
        repeat(120) {
            engine.step(dt = 0.016f, width = 1080f, height = 2400f, dpPx = 3f, ambientActive = true)
            if (engine.activeShellCount() == 0 && engine.activeSparkCount() > 40) {
                detonated = true
            }
        }
        assertTrue("Rising shell should detonate into 3D sparks near apex", detonated)

        // All 4 pyrotechnic shell styles must emit finite sparks with trailing history
        for (style in PyroShellStyle.entries) {
            engine.clearAll()
            engine.detonateShell(cx = 540f, cy = 480f, dpPx = 3f, style = style)
            assertTrue("${style.name} should emit sparks", engine.activeSparkCount() >= 30)
            repeat(5) {
                engine.step(dt = 0.02f, width = 1080f, height = 2400f, dpPx = 3f, ambientActive = false)
            }
            for (p in engine.sparks) {
                if (p.active) {
                    assertTrue(p.x.isFinite() && p.y.isFinite() && p.vx.isFinite() && p.vy.isFinite())
                    assertTrue(p.trailCount >= 2)
                }
            }
        }

        // Tap mini-burst burns out cleanly to zero active effects
        engine.clearAll()
        engine.spawnTapBurst(androidx.compose.ui.geometry.Offset(300f, 500f), dpPx = 3f, forTet = false)
        assertTrue(engine.hasActiveEffects())
        repeat(120) {
            engine.step(dt = 0.025f, width = 1080f, height = 2400f, dpPx = 3f, ambientActive = false)
        }
        assertTrue("Tap burst should finish burning out cleanly", !engine.hasActiveEffects())
    }
}
