package com.noxproject.noxdiet.data.backup

import org.junit.Assert.assertEquals
import org.junit.Test

class CsvWriterTest {

    @Test
    fun escapeQuotesFieldsWithCommasAndQuotes() {
        assertEquals("plain", CsvWriter.escape("plain"))
        assertEquals("\"a,b\"", CsvWriter.escape("a,b"))
        assertEquals("\"say \"\"hi\"\"\"", CsvWriter.escape("say \"hi\""))
    }

    @Test
    fun escapeFlattensLineBreaks() {
        assertEquals("one two", CsvWriter.escape("one\ntwo"))
    }

    @Test
    fun headerAndRow() {
        val row = CsvRow(
            date = "2026-12-17", time = "13:05", name = "Dal tadka, small", portion = "1 katori",
            multiplier = 0.5, kcal = 75.0, protein = 2.5, carbs = 6.0, fat = 1.75, fiber = 1.5,
            iron = 0.0, calcium = 0.0, sodium = 0.0, sugar = 0.0,
            source = "ai", confidence = "high", category = ""
        )
        val lines = CsvWriter.toCsv(listOf(row)).trimEnd().split("\n")
        assertEquals(CsvWriter.HEADER, lines[0])
        assertEquals(
            "2026-12-17,13:05,\"Dal tadka, small\",1 katori,0.50,75.0,2.5,6.0,1.8,1.5,0.0,0.0,0.0,0.0,ai,high,",
            lines[1]
        )
        assertEquals(2, lines.size)
    }
}
