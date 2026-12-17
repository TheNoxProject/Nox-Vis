package com.noxproject.noxdiet.data.backup

import java.util.Locale

/** One line of the CSV export. Nutrient values are already multiplied by the entry multiplier. */
data class CsvRow(
    val date: String,
    val time: String,
    val name: String,
    val portion: String,
    val multiplier: Double,
    val kcal: Double,
    val protein: Double,
    val carbs: Double,
    val fat: Double,
    val fiber: Double,
    val iron: Double,
    val calcium: Double,
    val sodium: Double,
    val sugar: Double,
    val source: String,
    val confidence: String,
    val category: String
)

/** Builds spreadsheet-friendly CSV text. Pure Kotlin, so it is easy to test. */
object CsvWriter {
    const val HEADER =
        "date,time,name,portion,multiplier,kcal,protein_g,carbs_g,fat_g,fiber_g," +
            "iron_mg,calcium_mg,sodium_mg,sugar_g,source,confidence,category"

    /** Quotes a field when it contains a comma, quote or line break, and doubles inner quotes. */
    fun escape(value: String): String {
        val flat = value.replace("\r\n", " ").replace('\n', ' ').replace('\r', ' ')
        return if (flat.any { it == ',' || it == '"' }) "\"" + flat.replace("\"", "\"\"") + "\"" else flat
    }

    private fun number(value: Double): String = String.format(Locale.US, "%.1f", value)

    fun toCsv(rows: List<CsvRow>): String = buildString {
        append(HEADER).append('\n')
        for (r in rows) {
            append(
                listOf(
                    escape(r.date), escape(r.time), escape(r.name), escape(r.portion),
                    String.format(Locale.US, "%.2f", r.multiplier),
                    number(r.kcal), number(r.protein), number(r.carbs), number(r.fat), number(r.fiber),
                    number(r.iron), number(r.calcium), number(r.sodium), number(r.sugar),
                    escape(r.source), escape(r.confidence), escape(r.category)
                ).joinToString(",")
            ).append('\n')
        }
    }
}
