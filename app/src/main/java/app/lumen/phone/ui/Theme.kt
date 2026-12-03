package app.lumen.phone.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.lumen.phone.R

/* Lumen-Design (Farben und Schrift wie im Lumen Launcher): flache Farbplatten und Tintenschwarz. */

internal object Slab {
    val Black = Color(0xFF111111)
    val Night = Color(0xFF161616)
    val Cream = Color(0xFFF3EEE3)
    val Orange = Color(0xFFFF6A2B)
    val Lavender = Color(0xFFC9B8FF)
    val Lime = Color(0xFFE1FF52)
    val Sky = Color(0xFF86D3FF)
}

/** Archivo Black, SIL Open Font License (Text unter assets/licenses). */
private val Heavy = FontFamily(Font(R.font.archivo_black))

internal object Type {
    val Headline = TextStyle(fontFamily = Heavy, fontSize = 36.sp, lineHeight = 40.sp, letterSpacing = (-1.4).sp)
    val Key = TextStyle(fontFamily = Heavy, fontSize = 32.sp, lineHeight = 34.sp)
    val Title = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 19.sp, letterSpacing = (-0.3).sp)
    val Body = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 15.sp, lineHeight = 20.sp)
    val Bold = Body.copy(fontWeight = FontWeight.Bold)
    val Small = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp)
    val Label = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 1.3.sp)
}
