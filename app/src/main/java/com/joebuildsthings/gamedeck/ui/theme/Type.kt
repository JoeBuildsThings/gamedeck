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

// The condensed cut of the same family: upright for game titles, slanted for numbers.
val Title = FontFamily(Font(R.font.title_bold, FontWeight.Bold))
val Digits = FontFamily(Font(R.font.digits_semibold, FontWeight.SemiBold), Font(R.font.digits_bold, FontWeight.Bold))

/** The type scale for words. Numbers use [NumStyle]. */
@Immutable
data class GameDeckType(
    val hero: TextStyle = TextStyle(fontFamily = Title, fontWeight = FontWeight.Bold, fontSize = 40.sp, lineHeight = 42.sp),
    val title: TextStyle = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 24.sp),
    val button: TextStyle = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.SemiBold, fontSize = 19.sp, lineHeight = 24.sp),
    val row: TextStyle = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 20.sp),
    val label: TextStyle = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 18.sp),
    val small: TextStyle = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 15.sp),
    val log: TextStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 15.sp)
)

object NumStyle {
    val Huge = TextStyle(fontFamily = Digits, fontWeight = FontWeight.Bold, fontSize = 52.sp, lineHeight = 52.sp)
    val Large = TextStyle(fontFamily = Digits, fontWeight = FontWeight.SemiBold, fontSize = 28.sp, lineHeight = 32.sp)
    val Medium = TextStyle(fontFamily = Digits, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 22.sp)
}
