package com.noxproject.noxdiet.ui

import com.noxproject.noxdiet.ai.EditAction
import com.noxproject.noxdiet.ai.ResolveFailure
import com.noxproject.noxdiet.ai.SegmentResult
import com.noxproject.noxdiet.data.db.FoodEntry
import com.noxproject.noxdiet.ui.common.Formatting
import com.noxproject.noxdiet.ui.common.LogSummarizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FormattingTest {
    private fun entry(id: Long, name: String, kcal: Int, mult: Float) = FoodEntry(
        id = id, timestamp = 0, dayLogId = 1, rawInput = name, name = name, portion = "1 piece",
        calories = kcal, protein = 1f, carbs = 1f, fat = 1f, fiber = 1f, multiplier = mult
    )

    @Test fun numbersFormatForReading() {
        assertEquals("1,420", Formatting.kcal(1420))
        assertEquals("86", Formatting.grams(86.4f))
        assertEquals("6.5", Formatting.grams(6.5f))
        assertEquals("0", Formatting.grams(0f))
        assertEquals("\u00D71", Formatting.multiplier(1f))
        assertEquals("\u00D70.5", Formatting.multiplier(0.5f))
        assertEquals("\u00D71.25", Formatting.multiplier(1.25f))
    }

    @Test fun beforeAfterShowsBothCalorieValues() {
        val entries = listOf(entry(1, "Roti", 85, 2f), entry(2, "Chai", 90, 1f))
        assertEquals(
            "Roti: \u00D72 \u2192 \u00D73 (170 \u2192 255 kcal)",
            Formatting.beforeAfter(EditAction.SetMultiplier(1, "Roti", 3f), entries)
        )
        assertEquals("Chai: remove (90 kcal)", Formatting.beforeAfter(EditAction.Delete(2, "Chai"), entries))
        assertEquals("Add: 1 katori dal", Formatting.beforeAfter(EditAction.Add("1 katori dal"), entries))
    }

    @Test fun summaryForQueuedFoods() {
        val s = LogSummarizer.summarize(listOf(SegmentResult.Queued("chai"), SegmentResult.Queued("roti")))
        assertEquals(2, s.queued)
        assertTrue(s.message!!.contains("2 foods"))
        assertTrue(s.needsManual.isEmpty())
    }

    @Test fun summaryWithoutKeyExplainsOfflineLimits() {
        val s = LogSummarizer.summarize(listOf(SegmentResult.Failed("paneer bhurji", ResolveFailure.NO_PROVIDER)))
        assertEquals(listOf("paneer bhurji"), s.needsManual)
        assertTrue(s.message!!.contains("No AI key"))
    }

    @Test fun summaryWhenAllProvidersFail() {
        val s = LogSummarizer.summarize(listOf(SegmentResult.Failed("kheer", ResolveFailure.ALL_FAILED)))
        assertEquals(listOf("kheer"), s.needsManual)
        assertTrue(s.message!!.contains("kheer"))
    }

    @Test fun successfulLogHasNoMessage() {
        val s = LogSummarizer.summarize(listOf(SegmentResult.Found("roti", listOf(entry(0, "Roti", 85, 1f)), "seed", null)))
        assertEquals(1, s.added)
        assertNull(s.message)
    }

    @Test fun unreadableInputSuggestsAnExample() {
        val s = LogSummarizer.summarize(listOf(SegmentResult.Failed("2", ResolveFailure.UNREADABLE)))
        assertTrue(s.message!!.contains("2 roti"))
        assertTrue(s.needsManual.isEmpty())
    }
}
