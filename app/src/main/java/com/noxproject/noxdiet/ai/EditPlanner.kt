package com.noxproject.noxdiet.ai

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

/** An entry the user may be talking about, as shown to the AI. */
data class EditTarget(val id: Long, val name: String, val portion: String, val multiplier: Float, val calories: Int)

/** A change the AI proposes. Nothing is applied until the user confirms. */
sealed interface EditAction {
    /** Plain-English line for the confirmation sheet, built locally rather than by the AI. */
    val summary: String

    data class SetMultiplier(val entryId: Long, val entryName: String, val multiplier: Float) : EditAction {
        override val summary get() = "Change $entryName to \u00D7${formatAmount(multiplier)}"
    }

    data class Delete(val entryId: Long, val entryName: String) : EditAction {
        override val summary get() = "Remove $entryName"
    }

    /** A new phrase to resolve with FoodResolver and log. */
    data class Add(val phrase: String) : EditAction {
        override val summary get() = "Add $phrase"
    }
}

internal fun formatAmount(value: Float): String {
    val rounded = Math.round(value * 100) / 100f
    return if (rounded == rounded.toLong().toFloat()) rounded.toLong().toString() else rounded.toString()
}

/**
 * Voice-to-Edit: turns "make the dal half" or "ek roti hata do aur ek chai add karo" into a list of
 * changes to today's entries.
 */
class EditPlanner(private val fallback: FallbackManager) {

    suspend fun plan(instruction: String, entries: List<EditTarget>): AiOutcome<List<EditAction>> {
        val list = entries.joinToString("\n") {
            "id=${it.id} | ${it.name} | ${it.portion} | multiplier ${formatAmount(it.multiplier)} | ${it.calories} kcal"
        }
        val user = "Today's entries:\n$list\n\nInstruction: ${instruction.trim()}"
        return fallback.run(SYSTEM, user, parse = { parseActions(it, entries) })
    }

    companion object {
        private const val MAX_ACTIONS = 8

        val SYSTEM = """
You edit a food diary for a calorie tracker used in India. The user writes or speaks in English, Hindi or Hinglish.
Turn their instruction into edits of today's entries. Reply with a single JSON object and nothing else.
Schema: {"actions":[{"type":"set_multiplier","id":number,"multiplier":number},{"type":"delete","id":number},{"type":"add","text":string}]}
Rules:
- Each entry is listed as: id | name | portion | multiplier. The amount eaten is the portion times the multiplier.
- set_multiplier sets the new total amount in portions. If the portion is "1 medium roti", "make it 3 rotis" is multiplier 3. If the portion is "100 g", "150 grams" is multiplier 1.5. "Half" is 0.5.
- Use only ids from the list. Never invent ids.
- add is for foods the user wants to add. Put the food phrase in the user's own words, for example "1 katori dal".
- If the instruction is unclear or matches no entry, return {"actions":[]}.
""".trimIndent()

        fun parseActions(text: String, entries: List<EditTarget>): List<EditAction> {
            val element = FoodJsonParser.extractJson(text)
            val raw = when (element) {
                is JsonObject -> element["actions"] as? JsonArray
                is JsonArray -> element
                else -> null
            } ?: throw AiException(AiErrorKind.BAD_RESPONSE, "The answer has no actions list.")
            if (raw.size > MAX_ACTIONS) throw AiException(AiErrorKind.BAD_RESPONSE, "Too many actions.")

            val byId = entries.associateBy { it.id }
            val actions = raw.mapNotNull { item ->
                val obj = item as? JsonObject ?: return@mapNotNull null
                when ((obj["type"] as? JsonPrimitive)?.contentOrNull) {
                    "set_multiplier" -> {
                        val target = byId[idOf(obj)] ?: return@mapNotNull null
                        val value = (obj["multiplier"] as? JsonPrimitive)?.contentOrNull?.toFloatOrNull()
                            ?: return@mapNotNull null
                        EditAction.SetMultiplier(target.id, target.name, value.coerceIn(0.1f, 20f))
                    }
                    "delete" -> byId[idOf(obj)]?.let { EditAction.Delete(it.id, it.name) }
                    "add" -> {
                        val phrase = (obj["text"] as? JsonPrimitive)?.contentOrNull?.trim()?.take(100)
                        if (phrase.isNullOrEmpty()) null else EditAction.Add(phrase)
                    }
                    else -> null
                }
            }
            // The model returned actions but none pointed at a real entry: treat as a bad answer so it retries.
            if (raw.isNotEmpty() && actions.isEmpty()) {
                throw AiException(AiErrorKind.BAD_RESPONSE, "No action matched an entry.")
            }
            return actions
        }

        private fun idOf(obj: JsonObject): Long? {
            val p = obj["id"] as? JsonPrimitive ?: return null
            return p.longOrNull ?: p.contentOrNull?.toDoubleOrNull()?.toLong()
        }
    }
}
