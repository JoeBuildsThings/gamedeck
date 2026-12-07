package com.joebuildsthings.gamedeck.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.joebuildsthings.gamedeck.R

// Barlow Semi Condensed for words: compact like instrument labels, readable at small sizes.
val Barlow = FontFamily(
    Font(R.font.barlow_regular, FontWeight.Normal),
    Font(R.font.barlow_medium, FontWeight.Medium),
    Font(R.font.barlow_semibold, FontWeight.SemiBold)
)

// JetBrains Mono for numbers: every digit has the same width, so live values never jitter.
val Mono = FontFamily(Font(R.font.jetbrains_mono_medium, FontWeight.Medium))

/** The type scale for words. Numbers use [NumStyle]. */
@Immutable
data class GameDeckType(
    val titleLarge: TextStyle = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.SemiBold, fontSize = 24.sp, lineHeight = 30.sp),
    val titleMedium: TextStyle = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 24.sp),
    val bodyLarge: TextStyle = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.Normal, fontSize = 17.sp, lineHeight = 24.sp),
    val bodyMedium: TextStyle = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 20.sp),
    val labelLarge: TextStyle = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 20.sp),
    val labelMedium: TextStyle = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 18.sp),
    val labelSmall: TextStyle = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp)
)

object NumStyle {
    val Large = TextStyle(fontFamily = Mono, fontWeight = FontWeight.Medium, fontSize = 30.sp, lineHeight = 34.sp)
    val Medium = TextStyle(fontFamily = Mono, fontWeight = FontWeight.Medium, fontSize = 20.sp, lineHeight = 24.sp)
    val Small = TextStyle(fontFamily = Mono, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 18.sp)
}
