package io.github.dante3750.twominds.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * A league or badge emblem drawn in code: a metal-rimmed shield (or hexagon) with a coloured face, a shine,
 * and, for the rarer ones, wings, stars, a crown and a glow. Higher = flashier, so it's worth showing off.
 */
data class EmblemStyle(
    val face: List<Color>,                 // the inside, top to bottom
    val rim: List<Color>,                  // the metal edge
    val shape: String = "shield",          // shield · hex
    val wings: Int = 0,                    // 0 none · 1 small · 2 big
    val stars: Int = 0,
    val crown: Boolean = false,
    val glow: Color? = null,
)

private val BRONZE = listOf(Color(0xFFF3C29B), Color(0xFF9A5A32), Color(0xFFE0A47A))
private val SILVER = listOf(Color(0xFFFFFFFF), Color(0xFF8F9BB3), Color(0xFFE3E8F0))
private val GOLD = listOf(Color(0xFFFFF4B8), Color(0xFFC98A00), Color(0xFFFFD54F))
private val PLAT = listOf(Color(0xFFE0FFFB), Color(0xFF3FB5A8), Color(0xFFBFF7F0))
private val DIAMOND = listOf(Color(0xFFFFE3F1), Color(0xFF7C8CFF), Color(0xFF9EF0FF))
private val OBSIDIAN = listOf(Color(0xFFFFE9A8), Color(0xFF8A6A00), Color(0xFFFFD54F))

/** the weekly leagues, Pebble (0) up to Obsidian (6) */
fun leagueEmblem(tier: Int): EmblemStyle = when (tier) {
    0 -> EmblemStyle(listOf(Color(0xFFB7C0C7), Color(0xFF6B7780)), SILVER, "hex")
    1 -> EmblemStyle(listOf(Color(0xFFF5EBDD), Color(0xFFBFA78A)), SILVER, "hex", stars = 1)
    2 -> EmblemStyle(listOf(Color(0xFF34D399), Color(0xFF047857)), BRONZE, stars = 2)
    3 -> EmblemStyle(listOf(Color(0xFF60A5FA), Color(0xFF1E40AF)), SILVER, wings = 1, stars = 2)
    4 -> EmblemStyle(listOf(Color(0xFFFB7185), Color(0xFF9F1239)), GOLD, wings = 1, stars = 3)
    5 -> EmblemStyle(listOf(Color(0xFFC4B5FD), Color(0xFF5B21B6)), GOLD, wings = 2, stars = 3, glow = Color(0xFF8B5CF6))
    else -> EmblemStyle(listOf(Color(0xFF3F3F46), Color(0xFF09090B)), OBSIDIAN, wings = 2, stars = 3, crown = true, glow = Color(0xFFFFC53D))
}

/** the monthly season tiers */
fun seasonEmblem(id: String): EmblemStyle = when (id) {
    "silver" -> EmblemStyle(listOf(Color(0xFFE2E8F0), Color(0xFF64748B)), SILVER, stars = 1)
    "gold" -> EmblemStyle(listOf(Color(0xFFFDE68A), Color(0xFFB45309)), GOLD, wings = 1, stars = 2)
    "plat" -> EmblemStyle(listOf(Color(0xFF99F6E4), Color(0xFF0F766E)), PLAT, wings = 1, stars = 3, glow = Color(0xFF2DD4BF))
    "diamond" -> EmblemStyle(listOf(Color(0xFFC7D2FE), Color(0xFF4338CA)), DIAMOND, wings = 2, stars = 3, crown = true, glow = Color(0xFF818CF8))
    else -> EmblemStyle(listOf(Color(0xFFF4B183), Color(0xFF8C4A22)), BRONZE)
}

/** badge rarity: common · rare · epic · legendary */
fun rarityEmblem(rarity: String, a: Color, z: Color): EmblemStyle = when (rarity) {
    "legendary" -> EmblemStyle(listOf(a, z), GOLD, wings = 2, stars = 3, crown = true, glow = a)
    "epic" -> EmblemStyle(listOf(a, z), GOLD, wings = 1, stars = 2)
    "rare" -> EmblemStyle(listOf(a, z), SILVER, stars = 1)
    else -> EmblemStyle(listOf(a, z), BRONZE, "hex")
}
fun rarityColor(rarity: String) = when (rarity) { "legendary" -> Color(0xFFF59E0B); "epic" -> Color(0xFF8B5CF6); "rare" -> Color(0xFF3B82F6); else -> Color(0xFF9A6A45) }

@Composable
fun Emblem(st: EmblemStyle, size: Dp, icon: String? = null, locked: Boolean = false) {
    val grey = listOf(Color(0xFFD1D5DB), Color(0xFF9CA3AF))
    val face = if (locked) grey else st.face
    val rim = if (locked) listOf(Color(0xFFE5E7EB), Color(0xFF9CA3AF), Color(0xFFD1D5DB)) else st.rim
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = this.size.width; val h = this.size.height
            // the badge body sits in the middle 62%, leaving room for wings, crown and stars
            val bw = w * 0.62f; val bh = h * 0.66f; val left = (w - bw) / 2; val top = h * 0.14f
            if (!locked && st.glow != null) drawCircle(Brush.radialGradient(listOf(st.glow.copy(alpha = 0.45f), Color.Transparent), Offset(w / 2, top + bh / 2), w * 0.55f), w * 0.55f, Offset(w / 2, top + bh / 2))
            if (st.wings > 0) wings(left, top, bw, bh, st.wings, rim, locked)
            val outer = body(st.shape, left, top, bw, bh)
            drawPath(outer, Brush.linearGradient(rim, Offset(left, top), Offset(left + bw, top + bh)))
            val inset = bw * 0.09f
            val inner = body(st.shape, left + inset, top + inset, bw - inset * 2, bh - inset * 2.1f)
            drawPath(inner, Brush.verticalGradient(face, top, top + bh))
            // shine across the top
            clipPath(inner) { drawOval(Color.White.copy(alpha = 0.28f), Offset(left - bw * 0.1f, top - bh * 0.25f), Size(bw * 1.2f, bh * 0.6f)) }
            drawPath(inner, Color.Black.copy(alpha = 0.18f), style = Stroke(w * 0.012f))
            if (st.crown && !locked) crown(w / 2, top - h * 0.005f, bw * 0.55f, h * 0.13f)
            if (st.stars > 0) {
                val r = w * 0.055f; val y = top + bh + r * 1.25f; val gap = r * 2.3f
                repeat(st.stars) { i -> star(w / 2 + (i - (st.stars - 1) / 2f) * gap, y, r, if (locked) Color(0xFFD1D5DB) else Color(0xFFFFC53D)) }
            }
        }
        if (icon != null) Box(Modifier.padding(bottom = size * 0.06f)) {
            Icon(icon, size * 0.26f, if (locked) Color.White.copy(alpha = 0.9f) else Color.White, 2.4f)
        }
    }
}

private fun body(shape: String, x: Float, y: Float, w: Float, h: Float) = Path().apply {
    if (shape == "hex") {
        moveTo(x + w / 2, y); lineTo(x + w, y + h * 0.25f); lineTo(x + w, y + h * 0.75f); lineTo(x + w / 2, y + h)
        lineTo(x, y + h * 0.75f); lineTo(x, y + h * 0.25f); close()
    } else {
        moveTo(x + w / 2, y); lineTo(x + w, y + h * 0.13f)
        cubicTo(x + w, y + h * 0.55f, x + w * 0.8f, y + h * 0.82f, x + w / 2, y + h)
        cubicTo(x + w * 0.2f, y + h * 0.82f, x, y + h * 0.55f, x, y + h * 0.13f); close()
    }
}

private fun DrawScope.wings(left: Float, top: Float, bw: Float, bh: Float, size: Int, rim: List<Color>, locked: Boolean) {
    val span = bw * (if (size == 2) 0.55f else 0.38f)
    for (side in listOf(-1f, 1f)) {
        val x0 = if (side < 0) left + bw * 0.12f else left + bw * 0.88f
        val p = Path().apply {
            moveTo(x0, top + bh * 0.22f)
            // three feathers fanning out and down
            for (k in 0..2) {
                val fy = top + bh * (0.12f + k * 0.2f); val fx = x0 + side * span * (1f - k * 0.18f)
                lineTo(fx, fy); lineTo(x0 + side * span * (0.55f - k * 0.1f), fy + bh * 0.14f)
            }
            lineTo(x0, top + bh * 0.72f); close()
        }
        drawPath(p, Brush.linearGradient(rim, Offset(x0, top), Offset(x0 + side * span, top + bh * 0.7f)), alpha = if (locked) 0.6f else 1f)
        drawPath(p, Color.Black.copy(alpha = 0.15f), style = Stroke(bw * 0.02f))
    }
}

private fun DrawScope.crown(cx: Float, base: Float, w: Float, h: Float) {
    val p = Path().apply {
        moveTo(cx - w / 2, base); lineTo(cx - w / 2, base - h * 0.55f); lineTo(cx - w / 4, base - h * 0.25f); lineTo(cx, base - h)
        lineTo(cx + w / 4, base - h * 0.25f); lineTo(cx + w / 2, base - h * 0.55f); lineTo(cx + w / 2, base); close()
    }
    drawPath(p, Brush.verticalGradient(listOf(Color(0xFFFFF1A8), Color(0xFFE0A400)), base - h, base))
    drawPath(p, Color(0xFF8A6A00), style = Stroke(w * 0.04f))
}

private fun DrawScope.star(cx: Float, cy: Float, r: Float, c: Color) {
    val p = Path().apply {
        for (i in 0 until 10) {
            val a = Math.PI / 5 * i - Math.PI / 2; val rr = if (i % 2 == 0) r else r * 0.45f
            val x = cx + (rr * Math.cos(a)).toFloat(); val y = cy + (rr * Math.sin(a)).toFloat()
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }
    drawPath(p, c); drawPath(p, Color.Black.copy(alpha = 0.2f), style = Stroke(r * 0.12f))
}
