package com.noxproject.noxdiet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QueryNormalizerTest {

    @Test
    fun digitsAndHindiWordsShareOneKey() {
        val a = QueryNormalizer.parse("2 roti")
        val b = QueryNormalizer.parse("do roti")
        val c = QueryNormalizer.parse("2roti")
        assertEquals("roti", a.key)
        assertEquals(a.key, b.key)
        assertEquals(a.key, c.key)
        assertEquals(2.0, a.quantity, 0.0)
        assertEquals(2.0, b.quantity, 0.0)
        assertEquals(2.0, c.quantity, 0.0)
    }

    @Test
    fun unitStaysInKeyButNotInCoreKey() {
        val q = QueryNormalizer.parse("Dal Tadka 1 katori")
        assertEquals("dal katori tadka", q.key)
        assertEquals("dal tadka", q.coreKey)
        assertEquals("katori", q.unit)
        assertEquals(1.0, q.quantity, 0.0)
        assertEquals("dal tadka", q.foodName)
    }

    @Test
    fun wordOrderDoesNotMatter() {
        assertEquals(QueryNormalizer.parse("tadka dal 1 katori").key, QueryNormalizer.parse("dal tadka 1 katori").key)
    }

    @Test
    fun mutthiPhrase() {
        val q = QueryNormalizer.parse("ek mutthi soaked chana")
        assertEquals(1.0, q.quantity, 0.0)
        assertEquals("mutthi", q.unit)
        assertEquals("chana soaked", q.coreKey)
    }

    @Test
    fun fractionsAndHalfWords() {
        assertEquals(0.5, QueryNormalizer.parse("1/2 katori dal").quantity, 0.0)
        assertEquals(0.5, QueryNormalizer.parse("aadha katori dal").quantity, 0.0)
        assertEquals(1.5, QueryNormalizer.parse("dedh roti").quantity, 0.0)
        assertEquals(2.5, QueryNormalizer.parse("dhai roti").quantity, 0.0)
    }

    @Test
    fun thodaSaMeansAHalfAndSaIsDropped() {
        val q = QueryNormalizer.parse("thoda sa dal")
        assertEquals(0.5, q.quantity, 0.0)
        assertEquals("dal", q.key)
    }

    @Test
    fun noQuantityDefaultsToOne() {
        val q = QueryNormalizer.parse("masala dosa")
        assertEquals(1.0, q.quantity, 0.0)
        assertNull(q.unit)
        assertEquals("dosa masala", q.key)
    }

    @Test
    fun pluralsAreFolded() {
        assertEquals(QueryNormalizer.parse("2 rotis").key, QueryNormalizer.parse("2 roti").key)
        assertEquals("glass", QueryNormalizer.parse("2 glasses milk").unit)
    }

    @Test
    fun gramsAreRecognisedAsUnit() {
        val q = QueryNormalizer.parse("100g paneer")
        assertEquals(100.0, q.quantity, 0.0)
        assertEquals("g", q.unit)
        assertEquals("paneer", q.coreKey)
    }

    @Test
    fun devanagariInput() {
        val q = QueryNormalizer.parse("\u0926\u094B \u0930\u094B\u091F\u0940")
        assertEquals(2.0, q.quantity, 0.0)
        assertEquals("\u0930\u094B\u091F\u0940", q.key)
        val digits = QueryNormalizer.parse("\u0968 roti")
        assertEquals(2.0, digits.quantity, 0.0)
    }

    @Test
    fun punctuationAndFillersAreIgnored() {
        assertEquals(QueryNormalizer.parse("a bowl of dal!").key, QueryNormalizer.parse("1 katori dal").key)
        assertEquals("", QueryNormalizer.parse("  ...  ").key)
    }
}
