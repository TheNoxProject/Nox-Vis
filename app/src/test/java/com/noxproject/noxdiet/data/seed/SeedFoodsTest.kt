package com.noxproject.noxdiet.data.seed

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Validates the bundled assets/seed_foods.json (read straight from the source tree). */
class SeedFoodsTest {
    private val foods: List<SeedJson> by lazy {
        val file = listOf("src/main/assets/seed_foods.json", "app/src/main/assets/seed_foods.json")
            .map { File(it) }.first { it.exists() }
        SeedParser.parse(file.readText())
    }

    @Test
    fun hasEnoughFoods() {
        assertTrue("expected at least 140 foods but found ${foods.size}", foods.size >= 140)
    }

    @Test
    fun everyFoodHasSaneValues() {
        for (f in foods) {
            val label = f.names.first()
            assertTrue("$label has no names", f.names.isNotEmpty())
            assertTrue("$label portion", f.portion.isNotBlank())
            assertTrue("$label grams", f.grams > 0f)
            assertTrue("$label kcal", f.kcal in 0f..950f)
            assertTrue("$label macros", f.protein >= 0f && f.carbs >= 0f && f.fat >= 0f && f.fiber >= 0f)
            assertTrue("$label protein+carbs+fat over 100 g", f.protein + f.carbs + f.fat <= 105f)
            assertTrue("$label has no search key", SeedParser.coreKeys(f.names).isNotEmpty())
        }
    }

    @Test
    fun noTwoFoodsShareASearchKey() {
        val seen = HashMap<String, String>()
        for (f in foods) {
            for (key in SeedParser.coreKeys(f.names)) {
                val other = seen.put(key, f.names.first())
                assertTrue("key '$key' used by both '$other' and '${f.names.first()}'", other == null)
            }
        }
    }

    @Test
    fun commonPhrasesResolveToSeedKeys() {
        val keys = foods.flatMap { SeedParser.coreKeys(it.names) }.toSet()
        for (phrase in listOf("ek roti", "dal tadka 1 katori", "2 idli", "chai", "paneer", "boiled egg", "rice")) {
            val core = com.noxproject.noxdiet.core.QueryNormalizer.parse(phrase).coreKey
            assertTrue("'$phrase' (core '$core') missing from seed", core in keys)
        }
    }

    @Test
    fun searchKeysUsePipeDelimiters() {
        assertEquals("|roti|chapati|phulka|fulka|", SeedParser.searchKeys(listOf("roti", "chapati", "phulka", "fulka")))
    }
}
