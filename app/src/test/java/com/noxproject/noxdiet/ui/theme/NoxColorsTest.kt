package com.noxproject.noxdiet.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test

/** Guards the palette and the credit colors from drifting. */
class NoxColorsTest {

    @Test
    fun background_isPureAmoledBlack() {
        assertEquals(Color(0xFF000000), NoxColors.Background)
    }

    @Test
    fun creditLine_usesSpecifiedColors() {
        assertEquals(Color(0xFF7D858F), NoxColors.CreditLabel)
        assertEquals(Color(0xFFFFFFFF), NoxColors.CreditName)
    }

    @Test
    fun macroColors_matchSpec() {
        assertEquals(Color(0xFFD99B3B), NoxColors.Energy)
        assertEquals(Color(0xFF5E9E74), NoxColors.Protein)
        assertEquals(Color(0xFF538E96), NoxColors.Carbs)
        assertEquals(Color(0xFFC8705C), NoxColors.Fat)
        assertEquals(Color(0xFF8B845C), NoxColors.Fiber)
    }
}
