package com.noxproject.noxdiet.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/** One complete set of colors. Every theme is muted; nothing neon, nothing harsh. */
data class NoxPalette(
    val id: String,
    val name: String,
    val isLight: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceRaised: Color,
    val border: Color,
    val energy: Color, val energyDeep: Color,
    val protein: Color, val proteinDeep: Color,
    val carbs: Color, val carbsDeep: Color,
    val fat: Color, val fatDeep: Color,
    val fiber: Color, val fiberDeep: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val creditLabel: Color,
    val creditName: Color
)

object NoxThemes {
    /** The original pure AMOLED black look. */
    val Midnight = NoxPalette(
        "midnight", "Midnight", false,
        Color(0xFF000000), Color(0xFF0F1113), Color(0xFF15171A), Color(0xFF222529),
        Color(0xFFD99B3B), Color(0xFFC58B35), Color(0xFF5E9E74), Color(0xFF4B855F),
        Color(0xFF538E96), Color(0xFF42757B), Color(0xFFC8705C), Color(0xFFA85A48),
        Color(0xFF8B845C), Color(0xFF726C47),
        Color(0xFFE2E5E9), Color(0xFF8E959E), Color(0xFF7D858F), Color(0xFFFFFFFF)
    )
    val Graphite = NoxPalette(
        "graphite", "Graphite", false,
        Color(0xFF111315), Color(0xFF1A1D20), Color(0xFF212529), Color(0xFF30353A),
        Color(0xFFD9A046), Color(0xFFC58F3B), Color(0xFF66A67C), Color(0xFF529066),
        Color(0xFF5A99A1), Color(0xFF487F86), Color(0xFFCC7762), Color(0xFFAD6150),
        Color(0xFF948D63), Color(0xFF7A744F),
        Color(0xFFE4E7EB), Color(0xFF99A0A9), Color(0xFF858D97), Color(0xFFFFFFFF)
    )
    val Forest = NoxPalette(
        "forest", "Forest", false,
        Color(0xFF070B09), Color(0xFF0E1511), Color(0xFF141D18), Color(0xFF223028),
        Color(0xFFD2A044), Color(0xFFBC8E3C), Color(0xFF6FAE82), Color(0xFF5A9870),
        Color(0xFF5B9A9B), Color(0xFF498083), Color(0xFFC77A63), Color(0xFFA9654F),
        Color(0xFF9A9461), Color(0xFF807B4E),
        Color(0xFFDDE6E0), Color(0xFF8FA096), Color(0xFF7F9087), Color(0xFFFFFFFF)
    )
    val Dusk = NoxPalette(
        "dusk", "Dusk", false,
        Color(0xFF0B0A12), Color(0xFF14131D), Color(0xFF1B1A27), Color(0xFF2B2A3B),
        Color(0xFFD9A04A), Color(0xFFC48F40), Color(0xFF68A883), Color(0xFF55926D),
        Color(0xFF6A9BB0), Color(0xFF55849A), Color(0xFFC77D6E), Color(0xFFA9685A),
        Color(0xFF9C9468), Color(0xFF827B55),
        Color(0xFFE3E2EC), Color(0xFF9694A8), Color(0xFF858398), Color(0xFFFFFFFF)
    )
    val Paper = NoxPalette(
        "paper", "Paper", true,
        Color(0xFFF6F2EA), Color(0xFFEFE9DE), Color(0xFFFBF8F2), Color(0xFFDDD5C6),
        Color(0xFF9A6410), Color(0xFFB27A1C), Color(0xFF3E7A55), Color(0xFF4F906A),
        Color(0xFF2F727A), Color(0xFF428790), Color(0xFFB0553F), Color(0xFFC46B55),
        Color(0xFF6F6A3C), Color(0xFF85804F),
        Color(0xFF26231E), Color(0xFF6E685D), Color(0xFF69635A), Color(0xFF111111)
    )
    val Mist = NoxPalette(
        "mist", "Mist", true,
        Color(0xFFEEF1F4), Color(0xFFE5E9ED), Color(0xFFF8FAFB), Color(0xFFD3D9DF),
        Color(0xFF9A6410), Color(0xFFB27A1C), Color(0xFF38785A), Color(0xFF4A8E6E),
        Color(0xFF2D6F85), Color(0xFF40849A), Color(0xFFAD5642), Color(0xFFC26C58),
        Color(0xFF6C6A40), Color(0xFF828055),
        Color(0xFF1F2429), Color(0xFF5F6872), Color(0xFF626B75), Color(0xFF111111)
    )
    val Sand = NoxPalette(
        "sand", "Sand", true,
        Color(0xFFF1E8D8), Color(0xFFE8DDC9), Color(0xFFF8F1E4), Color(0xFFD6C9B0),
        Color(0xFF935F10), Color(0xFFAD7620), Color(0xFF3F7752), Color(0xFF528C68),
        Color(0xFF2E6C73), Color(0xFF418189), Color(0xFFA9503B), Color(0xFFBF6650),
        Color(0xFF68643A), Color(0xFF7F7B4C),
        Color(0xFF2A241A), Color(0xFF6D6452), Color(0xFF665E4D), Color(0xFF111111)
    )

    val all: List<NoxPalette> = listOf(Midnight, Graphite, Forest, Dusk, Paper, Mist, Sand)

    fun byId(id: String?): NoxPalette = all.firstOrNull { it.id == id } ?: Midnight
}

/**
 * The colors the app is drawn with. Each property reads the active palette from Compose state,
 * so switching theme repaints every screen without changing any call site.
 */
object NoxColors {
    var palette by mutableStateOf(NoxThemes.Midnight)

    val Background get() = palette.background
    val Surface get() = palette.surface
    val SurfaceRaised get() = palette.surfaceRaised
    val Border get() = palette.border

    val Energy get() = palette.energy
    val EnergyDeep get() = palette.energyDeep
    val Protein get() = palette.protein
    val ProteinDeep get() = palette.proteinDeep
    val Carbs get() = palette.carbs
    val CarbsDeep get() = palette.carbsDeep
    val Fat get() = palette.fat
    val FatDeep get() = palette.fatDeep
    val Fiber get() = palette.fiber
    val FiberDeep get() = palette.fiberDeep

    val TextPrimary get() = palette.textPrimary
    val TextSecondary get() = palette.textSecondary

    /** "Developed by" */
    val CreditLabel get() = palette.creditLabel
    /** "Priyam Rai": white on dark themes, near-black on light themes so it stays readable. */
    val CreditName get() = palette.creditName
}
