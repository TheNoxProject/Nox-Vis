package com.noxproject.noxdiet.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class FoodJsonParserTest {
    private val good = """{"items":[{"name":"Dal tadka","portion":"1 katori","calories":180,"protein":9,"carbs":22,"fat":6,"fiber":5,"confidence":"high"}]}"""

    private fun assertBad(text: String) {
        try {
            FoodJsonParser.parse(text)
            fail("expected BAD_RESPONSE for: $text")
        } catch (e: AiException) {
            assertEquals(AiErrorKind.BAD_RESPONSE, e.kind)
        }
    }

    @Test fun parsesPlainJson() {
        val item = FoodJsonParser.parse(good).single()
        assertEquals("Dal tadka", item.name)
        assertEquals(180, item.calories)
        assertEquals("high", item.confidence)
        assertEquals(0f, item.iron, 0f)
    }

    @Test fun stripsMarkdownFencesAndChatter() {
        val wrapped = "Sure! Here you go:\n```json\n$good\n```\nHope that helps."
        assertEquals(1, FoodJsonParser.parse(wrapped).size)
    }

    @Test fun acceptsBareArrayAndSingleObject() {
        val array = """[{"name":"Roti","portion":"1 roti","calories":100,"protein":3,"carbs":20,"fat":1,"fiber":2}]"""
        assertEquals("Roti", FoodJsonParser.parse(array).single().name)
        val single = """{"name":"Roti","calories":100,"protein":3,"carbs":20,"fat":1,"fiber":2}"""
        assertEquals("1 serving", FoodJsonParser.parse(single).single().portion)
    }

    @Test fun toleratesNumbersAsStrings() {
        val text = """{"items":[{"name":"Chai","portion":"1 cup","calories":"about 90 kcal","protein":"2.5","carbs":"12","fat":"3","fiber":"0"}]}"""
        val item = FoodJsonParser.parse(text).single()
        assertEquals(90, item.calories)
        assertEquals(2.5f, item.protein, 0.01f)
    }

    @Test fun computesCaloriesWhenMissing() {
        val text = """{"items":[{"name":"Egg","portion":"1 egg","protein":6,"carbs":0,"fat":5}]}"""
        assertEquals(69, FoodJsonParser.parse(text).single().calories)
    }

    @Test fun flagsInconsistentCaloriesAsLowConfidence() {
        val text = """{"items":[{"name":"Odd","portion":"1","calories":500,"protein":5,"carbs":10,"fat":2,"fiber":0,"confidence":"high"}]}"""
        assertEquals("low", FoodJsonParser.parse(text).single().confidence)
    }

    @Test fun unknownConfidenceBecomesMedium() {
        val text = """{"items":[{"name":"X","portion":"1","calories":100,"protein":5,"carbs":10,"fat":4,"confidence":"certain"}]}"""
        assertEquals("medium", FoodJsonParser.parse(text).single().confidence)
    }

    @Test fun rejectsUnusableAnswers() {
        assertBad("I cannot help with that.")
        assertBad("""{"items":[]}""")
        assertBad("""{"items":[{"name":"","calories":100,"protein":1,"carbs":1,"fat":1}]}""")
        assertBad("""{"items":[{"name":"X"}]}""")
        assertBad("""{"items":[{"name":"X","calories":-5,"protein":1,"carbs":1,"fat":1}]}""")
        assertBad("""{"items":[{"name":"X","calories":99999,"protein":1,"carbs":1,"fat":1}]}""")
        assertBad("""{"items":[{"name":"X","calories":100,"protein":5000,"carbs":1,"fat":1}]}""")
        assertBad("{\"items\": [ {\"name\": ")
    }

    @Test fun roundsToOneDecimal() {
        val text = """{"items":[{"name":"X","portion":"1","calories":100.4,"protein":5.678,"carbs":10,"fat":4}]}"""
        val item = FoodJsonParser.parse(text).single()
        assertEquals(100, item.calories)
        assertTrue(item.protein == 5.7f)
    }
}
