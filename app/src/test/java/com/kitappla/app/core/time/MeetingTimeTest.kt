package com.kitappla.app.core.time

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.TimeZone

/** Sunucu `Instant.parse` yalnızca `…Z` biçimini kabul eder; kullanıcı ise İstanbul saatini görür/seçer. */
class MeetingTimeTest {
    private val istanbul = TimeZone.getTimeZone("Europe/Istanbul")

    @Test
    fun localSelectionIsSentAsUtcInstant() {
        val day = MeetingTime.split(MeetingTime.parse("2026-10-15T00:00:00Z")!!, TimeZone.getTimeZone("UTC")).first
        val at = MeetingTime.combine(day, hour = 14, minute = 30, zone = istanbul)
        assertEquals("2026-10-15T11:30:00Z", MeetingTime.toIso(at))
    }

    @Test
    fun serverInstantIsShownInLocalTime() {
        assertEquals("15 Eki 2026, 14:30", MeetingTime.display("2026-10-15T11:30:00Z", istanbul))
        assertEquals("15 Eki 2026, 14:30", MeetingTime.display("2026-10-15T11:30:00.123456Z", istanbul))
    }

    @Test
    fun splitRoundTripsThroughThePickers() {
        val at = MeetingTime.parse("2026-10-15T21:45:00Z")!!   // İstanbul'da 16 Ekim 00:45
        val (day, hour, minute) = MeetingTime.split(at, istanbul)
        assertEquals(0, hour)
        assertEquals(45, minute)
        assertEquals("16 Ekim 2026", MeetingTime.displayDate(day))
        assertEquals("2026-10-15T21:45:00Z", MeetingTime.toIso(MeetingTime.combine(day, hour, minute, istanbul)))
    }

    @Test
    fun unparsableValuesDoNotCrash() {
        assertNull(MeetingTime.parse("15.10.2026 14:30"))
        assertNull(MeetingTime.parse(null))
        assertEquals("yarın öğlen", MeetingTime.display("yarın öğlen", istanbul))
        assertNull(MeetingTime.display("", istanbul))
    }

    @Test
    fun stampShowsLocalClockForTodayAndDateOtherwise() {
        val now = MeetingTime.parse("2026-10-15T18:00:00Z")!!   // İstanbul 21:00
        // Kesirli saniyeli sunucu damgası (Instant.toString) yerel saate çevrilir
        assertEquals("14:30", MeetingTime.stamp("2026-10-15T11:30:00.123456Z", now, istanbul))
        assertEquals("14 Eki, 09:05", MeetingTime.stamp("2026-10-14T06:05:00Z", now, istanbul))
        assertEquals("31 Ara 2025, 23:59", MeetingTime.stamp("2025-12-31T20:59:00Z", now, istanbul))
        // UTC'de önceki gün ama İstanbul'da aynı gün
        assertEquals("01:15", MeetingTime.stamp("2026-10-14T22:15:00Z", now, istanbul))
        assertEquals("10 dakika önce", MeetingTime.stamp("10 dakika önce", now, istanbul))
        assertNull(MeetingTime.stamp(null, now, istanbul))
    }

    @Test
    fun dayUsesLocalCalendarDay() {
        assertEquals("16 Eki 2026", MeetingTime.day("2026-10-15T21:45:00Z", istanbul))
    }
}
