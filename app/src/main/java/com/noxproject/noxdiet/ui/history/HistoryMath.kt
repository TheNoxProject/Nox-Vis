package com.noxproject.noxdiet.ui.history

import com.noxproject.noxdiet.data.db.DaySummary
import com.noxproject.noxdiet.data.db.WeightLog
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

data class TrendPoint(val date: LocalDate, val kg: Float)

/** Pure calculations behind the History screen. */
object HistoryMath {

    /** Weights oldest first. Rows with an unreadable date are skipped. */
    fun points(weights: List<WeightLog>): List<TrendPoint> =
        weights.mapNotNull { w -> runCatching { TrendPoint(LocalDate.parse(w.dateString), w.weightKg) }.getOrNull() }
            .sortedBy { it.date }

    /**
     * For each reading, the mean of every reading in the [windowDays] days up to and including it.
     * A 7 day window smooths daily noise; a 30 day window shows the real direction.
     */
    fun movingAverage(points: List<TrendPoint>, windowDays: Int): List<TrendPoint> =
        points.map { p ->
            val from = p.date.minusDays((windowDays - 1).toLong())
            val inWindow = points.filter { !it.date.isBefore(from) && !it.date.isAfter(p.date) }
            TrendPoint(p.date, inWindow.map { it.kg }.average().toFloat())
        }

    /** Average water on days where any was logged, or 0 if none were. */
    fun waterAverageMl(days: List<DaySummary>): Int {
        val logged = days.filter { it.waterMl > 0 }
        return if (logged.isEmpty()) 0 else logged.map { it.waterMl }.average().roundToInt()
    }

    /** The days from [endDate] back [count] days (inclusive of the end date). */
    fun lastDays(days: List<DaySummary>, endDate: LocalDate, count: Int): List<DaySummary> {
        val from = endDate.minusDays((count - 1).toLong())
        return days.filter {
            val d = runCatching { LocalDate.parse(it.dateString) }.getOrNull()
            d != null && !d.isBefore(from) && !d.isAfter(endDate)
        }
    }

    /** The Monday that starts the week of [date], as the key for the cached weekly insight. */
    fun weekKey(date: LocalDate): String = date.with(DayOfWeek.MONDAY).toString()

    /** Whole days between two dates, for placing points on the chart's x axis. */
    fun daysBetween(a: LocalDate, b: LocalDate): Int = ChronoUnit.DAYS.between(a, b).toInt()
}
