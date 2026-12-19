package com.noxproject.noxdiet.ai

import com.noxproject.noxdiet.data.db.DaySummary
import com.noxproject.noxdiet.data.prefs.ProviderType
import kotlin.math.abs
import kotlin.math.roundToInt

/** Numbers about the last week. Computed locally so the app can show them with no AI at all. */
data class WeeklyStats(
    val daysLogged: Int,
    val avgKcal: Int,
    val avgProtein: Int,
    val avgFiber: Int,
    val avgWaterMl: Int,
    val avgTargetKcal: Int,
    val avgTargetProtein: Int,
    /** Days within 10% of that day's calorie target. */
    val daysOnCalorieTarget: Int,
    /** Days with at least 90% of that day's protein target. */
    val daysProteinHit: Int,
    val weightChangeKg: Float?
) {
    companion object {
        /**
         * [days] are the days to summarise; a day with no logged food does not count as logged.
         * [weights] are (date, kg) pairs sorted oldest first; the change is last minus first.
         */
        fun compute(days: List<DaySummary>, weights: List<Pair<String, Float>> = emptyList()): WeeklyStats {
            val logged = days.filter { it.kcal > 0 }
            val n = logged.size
            fun avg(f: (DaySummary) -> Double) = if (n == 0) 0 else (logged.sumOf(f) / n).roundToInt()
            return WeeklyStats(
                daysLogged = n,
                avgKcal = avg { it.kcal },
                avgProtein = avg { it.protein },
                avgFiber = avg { it.fiber },
                avgWaterMl = avg { it.waterMl.toDouble() },
                avgTargetKcal = avg { it.targetKcal.toDouble() },
                avgTargetProtein = avg { it.targetProtein.toDouble() },
                daysOnCalorieTarget = logged.count { it.targetKcal > 0 && abs(it.kcal - it.targetKcal) <= it.targetKcal * 0.10 },
                daysProteinHit = logged.count { it.targetProtein > 0 && it.protein >= it.targetProtein * 0.90 },
                weightChangeKg = if (weights.size >= 2) weights.last().second - weights.first().second else null
            )
        }
    }
}

sealed interface InsightResult {
    /** Fewer than three logged days: a summary would be guesswork. */
    data object TooLittleData : InsightResult
    data class Ready(val text: String, val provider: ProviderType) : InsightResult
    data class Failed(val reason: FailureReason) : InsightResult
}

class WeeklyInsight(private val fallback: FallbackManager) {

    suspend fun generate(stats: WeeklyStats, question: String? = null): InsightResult {
        if (stats.daysLogged < MIN_DAYS) return InsightResult.TooLittleData
        val q = question?.trim()?.take(200)?.takeIf { it.isNotEmpty() }
        val system = if (q == null) SYSTEM else ASK_SYSTEM
        val user = if (q == null) describe(stats) else describe(stats) + "Question: " + q
        return when (val out = fallback.run(system, user, json = false, parse = ::cleanText)) {
            is AiOutcome.Success -> InsightResult.Ready(out.value, out.provider)
            is AiOutcome.Failure -> InsightResult.Failed(out.reason)
        }
    }

    companion object {
        const val MIN_DAYS = 3

        val SYSTEM = """
You are a calm, supportive nutrition coach inside Nox Vis, an app for people eating North Indian food.
Write 3 or 4 short sentences about the user's last week, in plain text.
Say one thing that went well, one thing to improve, and one small concrete suggestion using common Indian foods.
Use only the numbers provided. No medical advice, no shaming, no emojis, no bullet points.
""".trimIndent()

        val ASK_SYSTEM = """
You are a calm, supportive nutrition coach inside Nox Vis, an app for people eating North Indian food.
Answer the user's question in 2 or 3 short sentences, in plain text, using only the numbers provided.
If the numbers cannot answer it, say so. No medical advice, no shaming, no emojis, no bullet points.
""".trimIndent()

        fun describe(s: WeeklyStats): String = buildString {
            appendLine("Days logged: ${s.daysLogged} of 7")
            appendLine("Average calories: ${s.avgKcal} (target about ${s.avgTargetKcal})")
            appendLine("Days within 10% of the calorie target: ${s.daysOnCalorieTarget}")
            appendLine("Average protein: ${s.avgProtein} g (target about ${s.avgTargetProtein} g)")
            appendLine("Days that reached 90% of the protein target: ${s.daysProteinHit}")
            appendLine("Average fiber: ${s.avgFiber} g")
            appendLine("Average water: ${s.avgWaterMl} ml")
            s.weightChangeKg?.let { appendLine("Weight change over the period: ${"%+.1f".format(java.util.Locale.US, it)} kg") }
        }

        fun cleanText(raw: String): String {
            val text = raw.trim().removePrefix("```").removeSuffix("```").trim()
            if (text.length < 20) throw AiException(AiErrorKind.BAD_RESPONSE, "The insight was empty.")
            return text.take(1200)
        }
    }
}
