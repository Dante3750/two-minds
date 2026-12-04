package io.github.dante3750.twominds.ui

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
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

// One signature gradient (purple -> pink -> orange, like Instagram) on neutral greys.
// The gradient is for the big moments (main buttons, hero, logo, wins); everything else is calm.
const val ACCENT_HEX = "#EC4899"
private val ACCENT = Color(0xFFEC4899)
val BRAND = listOf(Color(0xFF8B5CF6), Color(0xFFEC4899), Color(0xFFF59E0B))
fun brand(angle: Boolean = true) = if (angle) Brush.linearGradient(BRAND) else Brush.horizontalGradient(BRAND)

private fun dark(id: String, name: String, bg: Long, s1: Long, s2: Long, s3: Long, ink: Long, ink2: Long, muted: Long) =
    Palette(id, name, true, Color(bg), Color(s1), Color(s1), Color(s2), Color(s3), Color(ink), Color(ink2), Color(muted),
        Color(ink).copy(alpha = 0.08f), Color(ink).copy(alpha = 0.14f), ACCENT, Color(0xFF8B5CF6), ACCENT, Color.White, Color(0xFFF472B6),
        Color(0xFF22C55E), Color(0xFFF43F5E), Color(0xB3000000))

val THEMES = listOf(
    dark("night", "Night", 0xFF0C0A12, 0xFF17141F, 0xFF221E2C, 0xFF2E2939, 0xFFF5F3FA, 0xFFD3CFDD, 0xFF8E889C),
    dark("dim", "Dim", 0xFF15131D, 0xFF201C2A, 0xFF2A2536, 0xFF373045, 0xFFF7F5FC, 0xFFD6D1E2, 0xFF978FA8),
    Palette("light", "Light", false, Color(0xFFFFFFFF), Color(0xFFF7F5FA), Color(0xFFFFFFFF), Color(0xFFF5F2F8), Color(0xFFECE7F2), Color(0xFF16121F), Color(0xFF3D3649), Color(0xFF6F6880),
        Color(0x1416121F), Color(0x2416121F), ACCENT, Color(0xFF8B5CF6), ACCENT, Color.White, Color(0xFFDB2777), Color(0xFF16A34A), Color(0xFFE11D48), Color(0x6616121F)),
)

/** A big emoji for every topic: lively without a colour per topic. */
val TOPIC_EMOJI = mapOf(
    "gk" to "💡", "brain" to "🧩", "history" to "🏛️", "science" to "🔬", "space" to "🚀", "animals" to "🐾", "tech" to "💻",
    "bollywood" to "🎬", "hollywood" to "🍿", "music" to "🎵", "love" to "💘", "geography" to "🌍", "capitals" to "🏙️", "india" to "🇮🇳",
    "food" to "🍜", "cricket" to "🏏", "sports" to "⚽", "gaming" to "🎮", "emoji" to "😄", "flags" to "🚩", "mythology" to "🔱",
    "books" to "📚", "tv" to "📺", "art" to "🎨", "news" to "📰", "mixed" to "🎲", "daily" to "☀️",
)

val LocalPalette = staticCompositionLocalOf { THEMES[0] }

val TILE_INK = Color.White            // text on the accent colour
val PAPER = Color(0xFFFFFFFF)
val PAPER_INK = Color(0xFF0F1419)
val RIGHT = Color(0xFF22C55E)
val WRONG = Color(0xFFF43F5E)
val DEEP = Color(0xFF0C0A12)

val Lexend = FontFamily(Font(R.font.lexend_regular, FontWeight.Normal), Font(R.font.lexend_medium, FontWeight.Medium), Font(R.font.lexend_bold, FontWeight.Bold))
val Display = FontFamily(Font(R.font.lexend_bold, FontWeight.Normal))   // clean bold numbers

fun mix(a: Color, b: Color, t: Float) = lerp(a, b, t)
