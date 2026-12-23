package io.github.dante3750.twominds.ui

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import io.github.dante3750.twominds.R

// Clean look, in the spirit of X / Threads / Instagram: flat white (or true black) surfaces, hairline dividers,
// one sans-serif (Inter), black-or-white pill buttons and a single blue accent. No textures, outlines or 3D.
data class Palette(
    val id: String, val name: String, val dark: Boolean,
    val bg: Color, val bg2: Color, val s1: Color, val s2: Color, val s3: Color, val ink: Color, val ink2: Color, val muted: Color,
    val line: Color, val line2: Color, val p1: Color, val p2: Color, val gold: Color, val goldInk: Color, val goldText: Color,
    val good: Color, val bad: Color, val scrim: Color,
    /** the ink outline around buttons, cards and avatars, and the "lip" under pressable things */
    val outline: Color = ink,
    /** pale fills for right / wrong answers */
    val goodBg: Color = good.copy(alpha = 0.28f), val badBg: Color = bad.copy(alpha = 0.22f),
)

fun hex(s: String): Color = try { Color(android.graphics.Color.parseColor(s)) } catch (_: Exception) { Color(0xFFE4572E) }

val BLUE = Color(0xFF1D9BF0)          // the one accent: links, progress, "your turn"
val TOMATO = Color(0xFFF4212E)        // you (score colour)
val ULTRA = Color(0xFF7856FF)         // them
const val ACCENT_HEX = "#1D9BF0"
val BRAND = listOf(BLUE, BLUE)
fun brand(angle: Boolean = true): Brush = Brush.linearGradient(BRAND)

val THEMES = listOf(
    Palette("light", "Light", false,
        bg = Color(0xFFFFFFFF), bg2 = Color(0xFFF7F9F9), s1 = Color(0xFFFFFFFF), s2 = Color(0xFFF7F9F9), s3 = Color(0xFFEFF3F4),
        ink = Color(0xFF0F1419), ink2 = Color(0xFF2F3336), muted = Color(0xFF536471),
        line = Color(0xFFEFF3F4), line2 = Color(0xFFE1E8ED), p1 = TOMATO, p2 = ULTRA,
        gold = BLUE, goldInk = Color.White, goldText = Color(0xFF1A8CD8),
        good = Color(0xFF00BA7C), bad = Color(0xFFF4212E), scrim = Color(0x66000000),
        outline = Color(0xFFE1E8ED), goodBg = Color(0xFFE3F7EF), badBg = Color(0xFFFDE7E9)),
    Palette("dark", "Dark", true,
        bg = Color(0xFF000000), bg2 = Color(0xFF080808), s1 = Color(0xFF000000), s2 = Color(0xFF16181C), s3 = Color(0xFF202327),
        ink = Color(0xFFE7E9EA), ink2 = Color(0xFFD6D9DB), muted = Color(0xFF71767B),
        line = Color(0xFF2F3336), line2 = Color(0xFF3E4144), p1 = Color(0xFFF91880), p2 = ULTRA,
        gold = BLUE, goldInk = Color.White, goldText = Color(0xFF1D9BF0),
        good = Color(0xFF00BA7C), bad = Color(0xFFF4212E), scrim = Color(0xB3000000),
        outline = Color(0xFF2F3336), goodBg = Color(0xFF0B2A1F), badBg = Color(0xFF2E0F12)),
    // strong edges and pure black/white text, for bright sunlight or low vision
    Palette("contrast", "High contrast", false,
        bg = Color(0xFFFFFFFF), bg2 = Color(0xFFFFFFFF), s1 = Color(0xFFFFFFFF), s2 = Color(0xFFF2F2F2), s3 = Color(0xFFE6E6E6),
        ink = Color(0xFF000000), ink2 = Color(0xFF000000), muted = Color(0xFF2B2B2B),
        line = Color(0xFF000000), line2 = Color(0xFF000000), p1 = Color(0xFFC8102E), p2 = Color(0xFF4B0082),
        gold = Color(0xFF0050A0), goldInk = Color.White, goldText = Color(0xFF0050A0),
        good = Color(0xFF006B3C), bad = Color(0xFFB00020), scrim = Color(0xCC000000),
        outline = Color(0xFF000000), goodBg = Color(0xFFCFEFDF), badBg = Color(0xFFF8D0D6)),
)

/** right = blue, wrong = orange: tells apart for red-green colour blindness */
fun safeColors(p: Palette) = p.copy(good = Color(0xFF0072B2), bad = Color(0xFFE69F00),
    goodBg = if (p.dark) Color(0xFF0A2838) else Color(0xFFD6EAF5), badBg = if (p.dark) Color(0xFF382A08) else Color(0xFFFBEBCC))
/** Older saved looks map onto the new ones. */
fun themeFor(id: String) = THEMES.firstOrNull { it.id == id } ?: if (id == "ink" || id == "night" || id == "dim") THEMES[1] else THEMES[0]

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
val RIGHT = Color(0xFF00BA7C)
val WRONG = Color(0xFFF4212E)
val DEEP = Color(0xFF0F1419)

/** Inter everywhere. The old family names stay so every screen picks it up. */
val Inter = FontFamily(Font(R.font.inter_regular, FontWeight.Normal), Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold), Font(R.font.inter_bold, FontWeight.Bold), Font(R.font.inter_extrabold, FontWeight.ExtraBold))
val Lexend = Inter
val Display = FontFamily(Font(R.font.inter_extrabold, FontWeight.Normal), Font(R.font.inter_extrabold, FontWeight.Bold))
val Serif = FontFamily(Font(R.font.inter_bold, FontWeight.Normal), Font(R.font.inter_bold, FontWeight.Medium), Font(R.font.inter_extrabold, FontWeight.Bold))
val Hand = FontFamily(Font(R.font.inter_semibold, FontWeight.Normal))

fun mix(a: Color, b: Color, t: Float) = lerp(a, b, t)
