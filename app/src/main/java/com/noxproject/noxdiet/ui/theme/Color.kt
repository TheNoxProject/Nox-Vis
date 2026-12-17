package com.noxproject.noxdiet.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Nox Diet palette. Every color in the app, the widget and the charts comes from here.
 * Muted and intentional: nothing neon, nothing harsh. Pure white is reserved for the
 * "Priyam Rai" credit name.
 */
object NoxColors {
    // Foundation
    val Background = Color(0xFF000000)      // Pure AMOLED black
    val Surface = Color(0xFF0F1113)         // Dark charcoal
    val SurfaceRaised = Color(0xFF15171A)   // Ebony cards
    val Border = Color(0xFF222529)          // Muted slate-dark borders and dividers

    // Energy (calories / kcal): warm muted amber
    val Energy = Color(0xFFD99B3B)
    val EnergyDeep = Color(0xFFC58B35)

    // Protein: sage / herbal green
    val Protein = Color(0xFF5E9E74)
    val ProteinDeep = Color(0xFF4B855F)

    // Carbs: slate teal
    val Carbs = Color(0xFF538E96)
    val CarbsDeep = Color(0xFF42757B)

    // Fats: terracotta / warm coral
    val Fat = Color(0xFFC8705C)
    val FatDeep = Color(0xFFA85A48)

    // Fiber: warm olive / wheat
    val Fiber = Color(0xFF8B845C)
    val FiberDeep = Color(0xFF726C47)

    // Text
    val TextPrimary = Color(0xFFE2E5E9)     // Off-white / soft silver
    val TextSecondary = Color(0xFF8E959E)   // Muted grey

    // Developer credit line
    val CreditLabel = Color(0xFF7D858F)     // "Developed by"
    val CreditName = Color(0xFFFFFFFF)      // "Priyam Rai"
}
