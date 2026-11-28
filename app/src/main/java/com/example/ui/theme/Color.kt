package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Editorial Swiss Brutalist & Tactile Hardware Palette
val ObsidianBg = Color(0xFF0A0B0D)       // Chassis Black
val CarbonSurface = Color(0xFF121417)    // Anodized Graphite Panel
val CarbonElevated = Color(0xFF1B1E23)   // Tactile Keycap / Switch Surface
val CarbonBorder = Color(0xFF2C313A)     // Exposed Swiss 1.dp Hairline
val RecessedBay = Color(0xFF060708)      // Deep LCD / CRT Terminal Readout Bay
val SwissRuleLight = Color(0xFFE6E4DD)   // High-Contrast Technical Rule

val SignalOrange = Color(0xFFFF4F00)     // International Signal Orange (Primary Action / Dial Accent)
val SignalOrangeDim = Color(0xFF3D1605)
val PhosphorGreen = Color(0xFF00E676)    // Hardware LED Online Green
val PhosphorGreenDim = Color(0xFF072E1A)
val AmberLed = Color(0xFFFFB300)         // Warning / High Load LED
val AmberLedDim = Color(0xFF382700)
val CrimsonLed = Color(0xFFFF2A2A)       // Cutoff / Fault LED
val CrimsonLedDim = Color(0xFF3B0909)
val TechnicalCyan = Color(0xFF38BDF8)    // Spec Readout & Terminal Path

// Semantic aliases kept so all existing modules compile cleanly while adopting the new system
val CyanPrimary = SignalOrange
val CyanContainer = SignalOrangeDim
val EmeraldOnline = PhosphorGreen
val EmeraldContainer = PhosphorGreenDim
val AmberWarning = AmberLed
val AmberContainer = AmberLedDim
val CrimsonError = CrimsonLed
val CrimsonContainer = CrimsonLedDim
val VioletRuntime = TechnicalCyan

val TextPrimary = Color(0xFFF2F0E8)      // Crisp Technical Paper Off-White
val TextSecondary = Color(0xFF949BA6)    // Muted Steel Spec Label
val TextMuted = Color(0xFF5C6370)        // Inactive Engraving
