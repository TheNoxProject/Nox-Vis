package com.noxproject.noxdiet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class DayClockTest {
    private val kolkata = ZoneId.of("Asia/Kolkata")
    private val newYork = ZoneId.of("America/New_York")

    private fun at(zone: ZoneId, y: Int, m: Int, d: Int, h: Int, min: Int = 0) =
        ZonedDateTime.of(y, m, d, h, min, 0, 0, zone).toInstant()

    @Test
    fun lateNightLogBelongsToPreviousDay() {
        val date = DayClock.logicalDate(at(kolkata, 2026, 12, 18, 2, 30), 4, kolkata)
        assertEquals(LocalDate.of(2026, 12, 17), date)
    }

    @Test
    fun exactlyAtDayStartBelongsToNewDay() {
        val date = DayClock.logicalDate(at(kolkata, 2026, 12, 18, 4, 0), 4, kolkata)
        assertEquals(LocalDate.of(2026, 12, 18), date)
    }

    @Test
    fun dayStartZeroMatchesCalendarDate() {
        val date = DayClock.logicalDate(at(kolkata, 2026, 12, 18, 0, 5), 0, kolkata)
        assertEquals(LocalDate.of(2026, 12, 18), date)
    }

    @Test
    fun dateStringIsIso() {
        assertEquals("2026-12-17", DayClock.logicalDateString(at(kolkata, 2026, 12, 18, 2, 30), 4, kolkata))
    }

    @Test
    fun hourIsClamped() {
        assertEquals(11, DayClock.clampHour(40))
        assertEquals(0, DayClock.clampHour(-3))
    }

    @Test
    fun nextRolloverBeforeAndAfterDayStart() {
        val beforeStart = DayClock.nextRollover(at(kolkata, 2026, 12, 18, 2, 30), 4, kolkata)
        assertEquals(at(kolkata, 2026, 12, 18, 4, 0), beforeStart)
        val afterStart = DayClock.nextRollover(at(kolkata, 2026, 12, 18, 5, 0), 4, kolkata)
        assertEquals(at(kolkata, 2026, 12, 19, 4, 0), afterStart)
    }

    @Test
    fun springForwardGapMovesRolloverToNextValidTime() {
        // 2026-03-08 02:00 does not exist in New York; clocks jump to 03:00.
        val now = at(newYork, 2026, 3, 7, 23, 0)
        val rollover = DayClock.nextRollover(now, 2, newYork)
        assertEquals(at(newYork, 2026, 3, 8, 3, 0), rollover)
        assertTrue(rollover.isAfter(now))
    }

    @Test
    fun logicalDateAroundSpringForward() {
        assertEquals(LocalDate.of(2026, 3, 7), DayClock.logicalDate(at(newYork, 2026, 3, 8, 1, 30), 2, newYork))
        assertEquals(LocalDate.of(2026, 3, 8), DayClock.logicalDate(at(newYork, 2026, 3, 8, 3, 30), 2, newYork))
    }

    @Test
    fun sameInstantCanBeADifferentDayInAnotherZone() {
        // 08:00 on 18 Dec in Kolkata is 21:30 on 17 Dec UTC and 16:30 on 17 Dec in New York.
        val instant = at(kolkata, 2026, 12, 18, 8, 0)
        assertEquals(LocalDate.of(2026, 12, 18), DayClock.logicalDate(instant, 4, kolkata))
        assertEquals(LocalDate.of(2026, 12, 17), DayClock.logicalDate(instant, 4, newYork))
    }
}
