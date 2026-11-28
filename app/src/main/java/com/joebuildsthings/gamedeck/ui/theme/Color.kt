package com.joebuildsthings.gamedeck.ui.theme

import androidx.compose.ui.graphics.Color

// Carbon neutral ramp, tinted toward blue. Contrast checked against Carbon900 and Carbon800.
val Carbon900 = Color(0xFF0B0E13) // app background
val Carbon800 = Color(0xFF12161D) // panels
val Carbon700 = Color(0xFF1A1F28) // tracks, pressed, inactive controls
val Carbon600 = Color(0xFF262D39) // hairlines

val TextHigh = Color(0xFFE8EDF4) // primary text
val TextMid = Color(0xFFA3AEBD) // secondary text
val TextLow = Color(0xFF7A8597) // tertiary text, still 4.5:1 on panels

// One accent. Signature is the brand blue for marks and bars, BlueText for text on dark,
// BlueFill for filled controls that carry white text.
val Signature = Color(0xFF1F7BFF)
val BlueText = Color(0xFF3D8BFF)
val BlueFill = Color(0xFF1766E0)
val BlueTint = Color(0xFF13284A)

// Status only. Never decorative.
val Ok = Color(0xFF41D49A)
val Warn = Color(0xFFF5B83D)
val Danger = Color(0xFFFF5A67)
