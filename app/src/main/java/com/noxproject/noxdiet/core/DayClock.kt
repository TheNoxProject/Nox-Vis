package com.noxproject.noxdiet.core

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * The single source of truth for "which day does this moment belong to".
 *
 * A logical day starts at [dayStartHour] local time instead of midnight, so a snack at 1:30 AM
 * still counts toward the day that started the previous morning. The app, the widget and the
 * rollover scheduler all call this object, so they can never disagree.
 *
 * It uses wall-clock hours, so daylight saving shifts and time zone changes are handled by
 * java.time rather than by manual arithmetic.
 */
object DayClock {
    const val MIN_START_HOUR = 0
    const val MAX_START_HOUR = 11

    fun clampHour(hour: Int): Int = hour.coerceIn(MIN_START_HOUR, MAX_START_HOUR)

    /** The logical date that [instant] falls on. */
    fun logicalDate(
        instant: Instant,
        dayStartHour: Int,
        zone: ZoneId = ZoneId.systemDefault()
    ): LocalDate {
        val local = instant.atZone(zone)
        val calendarDate = local.toLocalDate()
        return if (local.hour < clampHour(dayStartHour)) calendarDate.minusDays(1) else calendarDate
    }

    /** Same as [logicalDate], formatted as ISO yyyy-MM-dd, which is what the database stores. */
    fun logicalDateString(
        instant: Instant,
        dayStartHour: Int,
        zone: ZoneId = ZoneId.systemDefault()
    ): String = logicalDate(instant, dayStartHour, zone).toString()

    /**
     * The instant at which logical day [date] begins. If that wall-clock time does not exist
     * (a daylight saving gap), java.time moves it forward to the next valid moment.
     */
    fun startOfLogicalDay(
        date: LocalDate,
        dayStartHour: Int,
        zone: ZoneId = ZoneId.systemDefault()
    ): Instant = date.atTime(clampHour(dayStartHour), 0).atZone(zone).toInstant()

    /** The next moment the logical date changes after [now]. Used to schedule widget refreshes. */
    fun nextRollover(
        now: Instant,
        dayStartHour: Int,
        zone: ZoneId = ZoneId.systemDefault()
    ): Instant = startOfLogicalDay(logicalDate(now, dayStartHour, zone).plusDays(1), dayStartHour, zone)
}
