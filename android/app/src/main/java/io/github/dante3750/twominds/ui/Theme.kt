package io.github.dante3750.twominds.ui

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import io.github.dante3750.twominds.R

// The four looks from the web game. Match screens always use the topic colour on a deep base.
data class Palette(
    val id: String, val name: String, val dark: Boolean,
    val bg: Color, val bg2: Color, val s1: Color, val s2: Color, val s3: Color, val ink: Color, val ink2: Color, val muted: Color,
    val line: Color, val line2: Color, val p1: Color, val p2: Color, val gold: Color, val goldInk: Color, val goldText: Color,
    val good: Color, val bad: Color, val scrim: Color,
)

fun hex(s: String): Color = try { Color(android.graphics.Color.parseColor(s)) } catch (_: Exception) { Color(0xFFFF6B5A) }

// One accent colour on neutral greys, like X / Instagram. Everything "highlighted" uses the accent.
const val ACCENT_HEX = "#1D9BF0"
private val ACCENT = Color(0xFF1D9BF0)
private fun dark(id: String, name: String, bg: Long, s1: Long, s2: Long, s3: Long, ink: Long, ink2: Long, muted: Long) =
    Palette(id, name, true, Color(bg), Color(s1), Color(s1), Color(s2), Color(s3), Color(ink), Color(ink2), Color(muted),
        Color(ink).copy(alpha = 0.10f), Color(ink).copy(alpha = 0.16f), ACCENT, ACCENT, ACCENT, Color.White, ACCENT,
        Color(0xFF00BA7C), Color(0xFFF4212E), Color(0xB3000000))

val THEMES = listOf(
    dark("black", "Black", 0xFF000000, 0xFF16181C, 0xFF202327, 0xFF2F3336, 0xFFE7E9EA, 0xFFC4C8CC, 0xFF71767B),
    dark("dim", "Dim", 0xFF15202B, 0xFF1E2732, 0xFF273340, 0xFF38444D, 0xFFF7F9F9, 0xFFC9D1D9, 0xFF8B98A5),
    Palette("light", "Light", false, Color(0xFFFFFFFF), Color(0xFFF7F9F9), Color(0xFFFFFFFF), Color(0xFFF7F9F9), Color(0xFFEFF3F4), Color(0xFF0F1419), Color(0xFF3B4550), Color(0xFF536471),
        Color(0x140F1419), Color(0x240F1419), ACCENT, ACCENT, ACCENT, Color.White, ACCENT, Color(0xFF00BA7C), Color(0xFFF4212E), Color(0x660F1419)),
)

val LocalPalette = staticCompositionLocalOf { THEMES[0] }

val TILE_INK = Color.White            // text on the accent colour
val PAPER = Color(0xFFFFFFFF)
val PAPER_INK = Color(0xFF0F1419)
val RIGHT = Color(0xFF00BA7C)
val WRONG = Color(0xFFF4212E)
val DEEP = Color(0xFF000000)

val Lexend = FontFamily(Font(R.font.lexend_regular, FontWeight.Normal), Font(R.font.lexend_medium, FontWeight.Medium), Font(R.font.lexend_bold, FontWeight.Bold))
val Display = FontFamily(Font(R.font.lexend_bold, FontWeight.Normal))   // clean bold numbers, no novelty font

fun mix(a: Color, b: Color, t: Float) = lerp(a, b, t)
