package com.noxproject.noxdiet.ui

import com.noxproject.noxdiet.data.db.DaySummary
import com.noxproject.noxdiet.data.db.WeightLog
import com.noxproject.noxdiet.ui.history.HistoryMath
import com.noxproject.noxdiet.ui.history.TrendPoint
import com.noxproject.noxdiet.ui.home.PhotoEncoder
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class HistoryMathTest {
    private fun day(date: String, water: Int) = DaySummary(date, 2000, 120, water, "", 1800.0, 90.0, 200.0, 60.0, 20.0)

    @Test fun pointsAreSortedAndBadDatesSkipped() {
        val points = HistoryMath.points(
            listOf(WeightLog(1, "2026-12-03", 79f), WeightLog(2, "oops", 1f), WeightLog(3, "2026-12-01", 80f))
        )
        assertEquals(listOf(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 3)), points.map { it.date })
    }

    @Test fun movingAverageUsesOnlyTheWindow() {
        val p = listOf(
            TrendPoint(LocalDate.of(2026, 12, 1), 80f),
            TrendPoint(LocalDate.of(2026, 12, 2), 79f),
            TrendPoint(LocalDate.of(2026, 12, 10), 78f)
        )
        val ma = HistoryMath.movingAverage(p, 7)
        assertEquals(80f, ma[0].kg, 0.001f)
        assertEquals(79.5f, ma[1].kg, 0.001f)
        assertEquals(78f, ma[2].kg, 0.001f) // the first two readings are more than 7 days old
        assertEquals(79f, HistoryMath.movingAverage(p, 30)[2].kg, 0.001f)
    }

    @Test fun waterAverageIgnoresDaysWithNoWater() {
        assertEquals(2000, HistoryMath.waterAverageMl(listOf(day("2026-12-01", 1500), day("2026-12-02", 2500), day("2026-12-03", 0))))
        assertEquals(0, HistoryMath.waterAverageMl(listOf(day("2026-12-01", 0))))
    }

    @Test fun lastDaysIncludesBothEnds() {
        val days = (1..10).map { day("2026-12-%02d".format(it), 1000) }
        val last = HistoryMath.lastDays(days, LocalDate.of(2026, 12, 10), 7)
        assertEquals(7, last.size)
        assertEquals("2026-12-04", last.first().dateString)
    }

    @Test fun weekKeyIsTheMonday() {
        assertEquals("2026-12-14", HistoryMath.weekKey(LocalDate.of(2026, 12, 18)))
        assertEquals("2026-12-14", HistoryMath.weekKey(LocalDate.of(2026, 12, 14)))
        assertEquals("2026-12-14", HistoryMath.weekKey(LocalDate.of(2026, 12, 20)))
    }

    @Test fun photoSampleSizeKeepsEnoughDetail() {
        assertEquals(1, PhotoEncoder.sampleSizeFor(800, 600))
        assertEquals(1, PhotoEncoder.sampleSizeFor(1500, 1000))
        assertEquals(2, PhotoEncoder.sampleSizeFor(2048, 1536))
        assertEquals(4, PhotoEncoder.sampleSizeFor(4000, 3000))
    }
}
