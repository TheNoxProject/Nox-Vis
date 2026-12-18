package com.noxproject.noxdiet.ui.common

import com.noxproject.noxdiet.ai.EditAction
import com.noxproject.noxdiet.ai.ResolveFailure
import com.noxproject.noxdiet.ai.SegmentResult
import com.noxproject.noxdiet.data.db.FoodEntry
import com.noxproject.noxdiet.data.db.effectiveCalories
import java.util.Locale
import kotlin.math.roundToInt

/** Plain functions for turning numbers and AI results into the words the screens show. */
object Formatting {

    /** 1420 becomes "1,420". */
    fun kcal(value: Int): String = String.format(Locale.US, "%,d", value)

    /** Whole grams for big values, one decimal for small ones: 86, 6.5. */
    fun grams(value: Float): String =
        if (value >= 10f || value == 0f) value.roundToInt().toString() else String.format(Locale.US, "%.1f", value)

    /** 1 becomes "×1", 0.5 becomes "×0.5", 1.25 becomes "×1.25". */
    fun multiplier(value: Float): String {
        val rounded = (value * 100).roundToInt() / 100f
        val text = if (rounded == rounded.toLong().toFloat()) rounded.toLong().toString() else rounded.toString()
        return "\u00D7$text"
    }

    /** One "Before to After" line for the voice-edit confirmation sheet. */
    fun beforeAfter(action: EditAction, entries: List<FoodEntry>): String = when (action) {
        is EditAction.SetMultiplier -> {
            val entry = entries.firstOrNull { it.id == action.entryId }
            if (entry == null) {
                action.summary
            } else {
                val after = (entry.calories * action.multiplier).roundToInt()
                "${entry.name}: ${multiplier(entry.multiplier)} \u2192 ${multiplier(action.multiplier)} " +
                    "(${kcal(entry.effectiveCalories())} \u2192 ${kcal(after)} kcal)"
            }
        }
        is EditAction.Delete -> {
            val entry = entries.firstOrNull { it.id == action.entryId }
            if (entry == null) action.summary else "${entry.name}: remove (${kcal(entry.effectiveCalories())} kcal)"
        }
        is EditAction.Add -> "Add: ${action.phrase}"
    }
}

/** What happened after the user logged a sentence, boiled down for one snackbar message. */
data class LogSummary(
    val added: Int,
    val queued: Int,
    /** Phrases the AI could not estimate; the user can add them by hand. */
    val needsManual: List<String>,
    val message: String?
)

object LogSummarizer {
    fun summarize(results: List<SegmentResult>): LogSummary {
        var added = 0
        var queued = 0
        val manual = mutableListOf<String>()
        var noProvider = false
        var unreadable = false
        for (r in results) {
            when (r) {
                is SegmentResult.Found -> added += r.drafts.size
                is SegmentResult.Queued -> queued++
                is SegmentResult.Failed -> when (r.reason) {
                    ResolveFailure.NO_PROVIDER -> { noProvider = true; manual += r.text }
                    ResolveFailure.ALL_FAILED -> manual += r.text
                    ResolveFailure.UNREADABLE -> unreadable = true
                }
            }
        }
        val message = when {
            queued > 0 && manual.isEmpty() ->
                "No connection. ${if (queued == 1) "1 food is" else "$queued foods are"} saved and will be added automatically."
            noProvider ->
                "No AI key is set up, so only common foods work offline. Add a key in Settings, or enter it by hand."
            manual.isNotEmpty() -> "Couldn't estimate ${manual.first()}. You can enter it by hand."
            unreadable && added == 0 -> "Couldn't read that. Try something like \"2 roti\" or \"1 katori dal\"."
            else -> null
        }
        return LogSummary(added, queued, manual, message)
    }
}
