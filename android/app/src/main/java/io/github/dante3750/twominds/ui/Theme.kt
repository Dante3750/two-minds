package io.github.dante3750.twominds.ui

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import io.github.dante3750.twominds.R

// "Notebook" look: warm paper and ink, chunky outlined buttons, one colour for you (tomato) and one for them (ultramarine).
// No gradients or glows anywhere. Paper is the light look, Ink the dark one.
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

val TOMATO = Color(0xFFE4572E)        // you, and the main buttons
val ULTRA = Color(0xFF2F4BC9)         // them
const val ACCENT_HEX = "#E4572E"
// kept for older call sites: a "gradient" of one colour is just the accent
val BRAND = listOf(TOMATO, TOMATO)
fun brand(angle: Boolean = true): Brush = Brush.linearGradient(BRAND)

val THEMES = listOf(
    Palette("paper", "Paper", false,
        bg = Color(0xFFF4EEE1), bg2 = Color(0xFFEFE7D6), s1 = Color(0xFFFFFCF5), s2 = Color(0xFFF8F2E6), s3 = Color(0xFFEDE3CF),
        ink = Color(0xFF1D1B16), ink2 = Color(0xFF3A362D), muted = Color(0xFF6B6457),
        line = Color(0x241D1B16), line2 = Color(0x3D1D1B16), p1 = TOMATO, p2 = ULTRA,
        gold = TOMATO, goldInk = Color.White, goldText = Color(0xFFB8401C),
        good = Color(0xFF2E8B57), bad = Color(0xFFCF3043), scrim = Color(0x661D1B16),
        goodBg = Color(0xFFCDEBB4), badBg = Color(0xFFF6C9C9)),
    Palette("ink", "Ink", true,
        bg = Color(0xFF1B1A17), bg2 = Color(0xFF211F1B), s1 = Color(0xFF27251F), s2 = Color(0xFF302D26), s3 = Color(0xFF3B372F),
        ink = Color(0xFFF2ECDF), ink2 = Color(0xFFD8D0BF), muted = Color(0xFFA59D8C),
        line = Color(0x24F2ECDF), line2 = Color(0x40F2ECDF), p1 = Color(0xFFF0643C), p2 = Color(0xFF8299FF),
        gold = Color(0xFFF0643C), goldInk = Color(0xFF1B1A17), goldText = Color(0xFFFF8F68),
        good = Color(0xFF5DC98C), bad = Color(0xFFFF6B7D), scrim = Color(0xB3000000),
        outline = Color(0xD9F2ECDF), goodBg = Color(0xFF2D4A33), badBg = Color(0xFF4D2A2E)),
)
/** Older saved looks map onto the new ones. */
fun themeFor(id: String) = THEMES.firstOrNull { it.id == id } ?: if (id == "light") THEMES[0] else if (id == "night" || id == "dim") THEMES[1] else THEMES[0]

/** A big emoji for every topic: lively without a colour per topic. */
val TOPIC_EMOJI = mapOf(
    "gk" to "💡", "brain" to "🧩", "history" to "🏛️", "science" to "🔬", "space" to "🚀", "animals" to "🐾", "tech" to "💻",
    "bollywood" to "🎬", "hollywood" to "🍿", "music" to "🎵", "love" to "💘", "geography" to "🌍", "capitals" to "🏙️", "india" to "🇮🇳",
    "food" to "🍜", "cricket" to "🏏", "sports" to "⚽", "gaming" to "🎮", "emoji" to "😄", "flags" to "🚩", "mythology" to "🔱",
    "books" to "📚", "tv" to "📺", "art" to "🎨", "news" to "📰", "mixed" to "🎲", "daily" to "☀️",
)

val LocalPalette = staticCompositionLocalOf { THEMES[0] }

val TILE_INK = Color.White            // text on the accent colour
val PAPER = Color(0xFFFFFCF5)
val PAPER_INK = Color(0xFF1D1B16)
val RIGHT = Color(0xFF2E8B57)
val WRONG = Color(0xFFCF3043)
val DEEP = Color(0xFF1D1B16)

val Lexend = FontFamily(Font(R.font.lexend_regular, FontWeight.Normal), Font(R.font.lexend_medium, FontWeight.Medium), Font(R.font.lexend_bold, FontWeight.Bold))
/** Fraunces: a warm, soft serif for big numbers, titles and questions */
val Display = FontFamily(Font(R.font.fraunces_black, FontWeight.Normal), Font(R.font.fraunces_black, FontWeight.Bold))
val Serif = FontFamily(Font(R.font.fraunces_semibold, FontWeight.Normal), Font(R.font.fraunces_semibold, FontWeight.Medium), Font(R.font.fraunces_black, FontWeight.Bold))
/** Caveat: handwriting for little notes in the margin (section labels, "+19", "your turn") */
val Hand = FontFamily(Font(R.font.caveat_bold, FontWeight.Normal))

fun mix(a: Color, b: Color, t: Float) = lerp(a, b, t)
