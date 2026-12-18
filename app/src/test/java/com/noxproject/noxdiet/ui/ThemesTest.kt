package com.noxproject.noxdiet.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.noxproject.noxdiet.ui.theme.NoxThemes
import com.noxproject.noxdiet.widget.WidgetData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemesTest {

    private fun contrast(a: Color, b: Color): Float {
        val hi = maxOf(a.luminance(), b.luminance())
        val lo = minOf(a.luminance(), b.luminance())
        return (hi + 0.05f) / (lo + 0.05f)
    }

    @Test
    fun idsAreUniqueAndBothKindsExist() {
        val ids = NoxThemes.all.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(NoxThemes.all.any { it.isLight })
        assertTrue(NoxThemes.all.any { !it.isLight })
    }

    @Test
    fun unknownThemeFallsBackToMidnight() {
        assertEquals("midnight", NoxThemes.byId("nope").id)
        assertEquals("midnight", NoxThemes.byId(null).id)
        assertEquals("paper", NoxThemes.byId("paper").id)
    }

    @Test
    fun everyThemeIsReadable() {
        for (p in NoxThemes.all) {
            assertTrue("${p.name} text", contrast(p.textPrimary, p.background) >= 7f)
            assertTrue("${p.name} secondary text", contrast(p.textSecondary, p.surfaceRaised) >= 4.5f)
            assertTrue("${p.name} credit label", contrast(p.creditLabel, p.background) >= 4.5f)
            assertTrue("${p.name} credit name", contrast(p.creditName, p.background) >= 7f)
            for (accent in listOf(p.energy, p.protein, p.carbs, p.fat, p.fiber)) {
                assertTrue("${p.name} accent", contrast(accent, p.surfaceRaised) >= 4f)
            }
        }
    }

    @Test
    fun widgetProgressStopsAtFull() {
        assertEquals(0.5f, WidgetData(1000, 2000, 0, 0, 0, 0, 0, 0).progress, 0.001f)
        assertEquals(1f, WidgetData(3000, 2000, 0, 0, 0, 0, 0, 0).progress, 0.001f)
        assertEquals(0f, WidgetData(500, 0, 0, 0, 0, 0, 0, 0).progress, 0.001f)
    }
}
