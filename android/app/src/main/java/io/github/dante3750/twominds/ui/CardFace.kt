package io.github.dante3750.twominds.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** One size for every card in the app, so hands, piles and tables all match. */
val CARD_W = 60.dp
val CARD_RED = Color(0xFFC8102E)
val CARD_BLACK = Color(0xFF16181D)
private val FACE_TOP = Color(0xFFFFFFFF)
private val FACE_BOTTOM = Color(0xFFF3F1EC)
private val EDGE = Color(0xFFCFCBC2)
private val SELECT = Color(0xFFF5B800)
private val GOLD = Color(0xFFD4A63A)

// ============================================================ suits drawn as shapes (no fonts or emoji, so they look the same on every phone)
fun DrawScope.suit(s: Char, center: Offset, size: Float, color: Color) {
    val h = size / 2
    val p = Path()
    when (s) {
        'H' -> {
            p.moveTo(center.x, center.y + h * 0.95f)
            p.cubicTo(center.x - h * 1.25f, center.y + h * 0.05f, center.x - h * 0.95f, center.y - h * 1.05f, center.x, center.y - h * 0.38f)
            p.cubicTo(center.x + h * 0.95f, center.y - h * 1.05f, center.x + h * 1.25f, center.y + h * 0.05f, center.x, center.y + h * 0.95f)
            p.close(); drawPath(p, color)
        }
        'D' -> {
            p.moveTo(center.x, center.y - h)
            p.quadraticBezierTo(center.x + h * 0.32f, center.y - h * 0.32f, center.x + h * 0.78f, center.y)
            p.quadraticBezierTo(center.x + h * 0.32f, center.y + h * 0.32f, center.x, center.y + h)
            p.quadraticBezierTo(center.x - h * 0.32f, center.y + h * 0.32f, center.x - h * 0.78f, center.y)
            p.quadraticBezierTo(center.x - h * 0.32f, center.y - h * 0.32f, center.x, center.y - h)
            p.close(); drawPath(p, color)
        }
        'S' -> {
            p.moveTo(center.x, center.y - h)
            p.cubicTo(center.x + h * 1.2f, center.y - h * 0.1f, center.x + h * 0.95f, center.y + h * 0.85f, center.x + h * 0.06f, center.y + h * 0.32f)
            p.lineTo(center.x - h * 0.06f, center.y + h * 0.32f)
            p.cubicTo(center.x - h * 0.95f, center.y + h * 0.85f, center.x - h * 1.2f, center.y - h * 0.1f, center.x, center.y - h)
            p.close(); drawPath(p, color)
            stem(center, h, color)
        }
        else -> {
            val r = h * 0.42f
            drawCircle(color, r, Offset(center.x, center.y - h * 0.48f))
            drawCircle(color, r, Offset(center.x - h * 0.46f, center.y + h * 0.14f))
            drawCircle(color, r, Offset(center.x + h * 0.46f, center.y + h * 0.14f))
            drawCircle(color, r * 0.6f, Offset(center.x, center.y))
            stem(center, h, color)
        }
    }
}
private fun DrawScope.stem(c: Offset, h: Float, color: Color) {
    val p = Path()
    p.moveTo(c.x - h * 0.07f, c.y + h * 0.2f)
    p.quadraticBezierTo(c.x - h * 0.1f, c.y + h * 0.75f, c.x - h * 0.42f, c.y + h)
    p.lineTo(c.x + h * 0.42f, c.y + h)
    p.quadraticBezierTo(c.x + h * 0.1f, c.y + h * 0.75f, c.x + h * 0.07f, c.y + h * 0.2f)
    p.close(); drawPath(p, color)
}

/** a small suit symbol for chips and labels */
@androidx.compose.runtime.Composable
fun SuitIcon(s: Char, size: Dp = 14.dp, color: Color? = null) {
    val c = color ?: if (s == 'H' || s == 'D') CARD_RED else CARD_BLACK
    Canvas(Modifier.size(size)) { suit(s, center, this.size.minDimension, c) }
}

// where the pips go on number cards (x, y in 0..1 of the middle area); bottom-half pips are drawn upside down
private val PIPS: Map<Int, List<Pair<Float, Float>>> = mapOf(
    2 to listOf(.5f to 0f, .5f to 1f),
    3 to listOf(.5f to 0f, .5f to .5f, .5f to 1f),
    4 to listOf(0f to 0f, 1f to 0f, 0f to 1f, 1f to 1f),
    5 to listOf(0f to 0f, 1f to 0f, .5f to .5f, 0f to 1f, 1f to 1f),
    6 to listOf(0f to 0f, 1f to 0f, 0f to .5f, 1f to .5f, 0f to 1f, 1f to 1f),
    7 to listOf(0f to 0f, 1f to 0f, .5f to .25f, 0f to .5f, 1f to .5f, 0f to 1f, 1f to 1f),
    8 to listOf(0f to 0f, 1f to 0f, .5f to .25f, 0f to .5f, 1f to .5f, .5f to .75f, 0f to 1f, 1f to 1f),
    9 to listOf(0f to 0f, 1f to 0f, 0f to .333f, 1f to .333f, .5f to .5f, 0f to .667f, 1f to .667f, 0f to 1f, 1f to 1f),
    10 to listOf(0f to 0f, 1f to 0f, .5f to .167f, 0f to .333f, 1f to .333f, 0f to .667f, 1f to .667f, .5f to .833f, 0f to 1f, 1f to 1f),
)

/**
 * A playing card. Every card in the app uses this, at one size (CARD_W) unless a grid needs smaller.
 * Face: rank and suit in the top-left corner (what you read when cards overlap), real pip layouts for 2-10,
 * framed court cards, a big ace. Back: deep red with a gold frame and lattice.
 * selected = lifted with a gold edge; dim = can't be played now (a soft grey veil, still readable).
 */
@Composable
fun PlayingCard(c: String?, w: Dp = CARD_W, up: Boolean = true, selected: Boolean = false, glow: Boolean = false, dim: Boolean = false, onClick: (() -> Unit)? = null) {
    val h = w * 1.4f
    val shape = RoundedCornerShape(w * 0.09f)
    // turning over: when a card goes from face-down to face-up it flips
    val flip = remember { Animatable(if (up && c != null) 0f else 180f) }
    LaunchedEffect(up && c != null) { flip.animateTo(if (up && c != null) 0f else 180f, tween(320)) }
    val showFace = flip.value < 90f
    var m = Modifier.width(w).height(h)
        .graphicsLayer { rotationY = flip.value; cameraDistance = 12f * density }
        .shadow(if (selected) 10.dp else if (glow) 5.dp else 2.dp, shape, ambientColor = Color.Black, spotColor = if (glow) Color(0xFF0E9F6E) else Color.Black)
    if (onClick != null) m = m.press(label = c?.let { cardLabel(it) } ?: "card", onClick = onClick)
    Box(m.clip(shape)) {
        if (!showFace || c == null) {
            Box(Modifier.fillMaxSize().graphicsLayer { rotationY = 180f }) { CardBack() }
        } else {
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(FACE_TOP, FACE_BOTTOM)))) { CardFace(c, w) }
        }
        // edges, selection, and the "can't play this now" veil
        Box(Modifier.fillMaxSize().border(if (selected) 2.5.dp else if (glow) 2.dp else 1.dp, if (selected) SELECT else if (glow) Color(0xFF22C55E) else EDGE, shape))
        if (dim) Box(Modifier.fillMaxSize().background(Color(0xFF0F172A).copy(alpha = 0.32f)))
    }
}

fun cardLabel(c: String) = if (c == "XJ") "Joker" else when (c[0]) { 'T' -> "10"; else -> c[0].toString() } + when (c.last()) { 'S' -> " of spades"; 'H' -> " of hearts"; 'D' -> " of diamonds"; else -> " of clubs" }

@Composable
private fun CardFace(c: String, w: Dp) {
    if (c == "XJ") { JokerFace(w); return }
    val s = c.last(); val r = c[0]
    val ink = if (s == 'H' || s == 'D') CARD_RED else CARD_BLACK
    val rank = if (r == 'T') "10" else r.toString()
    val scale = w.value / 60f
    // corner index (top-left), the part you see when cards overlap in a hand
    Column(Modifier.padding(start = (4 * scale).dp, top = (3 * scale).dp).width((16 * scale).dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Txt(rank, size = ((if (rank == "10") 15 else 17) * scale).sp, weight = FontWeight.Black, color = ink, raw = true, lines = 1,
            spacing = (if (rank == "10") (-1.2 * scale) else 0.0).sp, family = FontFamily.Serif)
        SuitIcon(s, (12 * scale).dp, ink)
    }
    // the middle
    Canvas(Modifier.fillMaxSize()) {
        val W = size.width; val H = size.height
        val n = when (r) { 'A' -> 1; 'T' -> 10; 'J', 'Q', 'K' -> 0; else -> r.digitToInt() }
        when {
            n == 1 -> suit(s, Offset(W * 0.56f, H * 0.56f), W * (if (s == 'S') 0.56f else 0.48f), ink)
            n >= 2 -> {
                // the pip area sits right of the corner index so overlapping hands stay readable
                val left = W * 0.40f; val right = W * 0.80f; val top = H * 0.17f; val bottom = H * 0.86f
                val pip = W * (if (n >= 9) 0.17f else 0.2f)
                PIPS[n]?.forEach { (x, y) ->
                    val at = Offset(left + (right - left) * x, top + (bottom - top) * y)
                    if (y > 0.5f) rotate(180f, at) { suit(s, at, pip, ink) } else suit(s, at, pip, ink)
                }
            }
            else -> court(r, s, ink, W, H)
        }
    }
}

/** J, Q, K: a framed panel in the card's colours with a crown, the letter and the suit */
private fun DrawScope.court(r: Char, s: Char, ink: Color, W: Float, H: Float) {
    val l = W * 0.30f; val t = H * 0.12f; val pw = W * 0.62f; val ph = H * 0.8f
    val tint = when (r) { 'K' -> Color(0xFFFFF1C9); 'Q' -> Color(0xFFFDE2E7); else -> Color(0xFFE3ECFF) }
    drawRoundRect(tint, Offset(l, t), Size(pw, ph), CornerRadius(W * 0.06f))
    drawRoundRect(GOLD, Offset(l, t), Size(pw, ph), CornerRadius(W * 0.06f), style = Stroke(W * 0.025f))
    drawRoundRect(ink.copy(alpha = 0.55f), Offset(l + W * 0.04f, t + W * 0.04f), Size(pw - W * 0.08f, ph - W * 0.08f), CornerRadius(W * 0.04f), style = Stroke(W * 0.01f))
    // a crown (K, Q) or a feathered cap (J)
    val cx = l + pw / 2; val cy = t + ph * 0.28f; val cw = pw * 0.56f
    val p = Path()
    if (r == 'J') {
        p.moveTo(cx - cw / 2, cy + cw * 0.22f); p.quadraticBezierTo(cx - cw * 0.1f, cy - cw * 0.45f, cx + cw / 2, cy - cw * 0.05f)
        p.quadraticBezierTo(cx + cw * 0.2f, cy + cw * 0.05f, cx + cw / 2, cy + cw * 0.22f); p.close()
    } else {
        p.moveTo(cx - cw / 2, cy + cw * 0.25f); p.lineTo(cx - cw / 2, cy - cw * 0.2f); p.lineTo(cx - cw / 4, cy + cw * 0.02f)
        p.lineTo(cx, cy - cw * 0.32f); p.lineTo(cx + cw / 4, cy + cw * 0.02f); p.lineTo(cx + cw / 2, cy - cw * 0.2f); p.lineTo(cx + cw / 2, cy + cw * 0.25f); p.close()
    }
    drawPath(p, GOLD); drawPath(p, ink.copy(alpha = 0.7f), style = Stroke(W * 0.012f))
    if (r != 'J') listOf(-0.5f, 0f, 0.5f).forEach { k -> drawCircle(if (r == 'K') CARD_RED else Color(0xFF2563EB), W * 0.022f, Offset(cx + cw * k, cy - cw * (if (k == 0f) 0.34f else 0.22f))) }
    // the suit under the crown, big
    suit(s, Offset(cx, t + ph * 0.66f), pw * 0.5f, ink)
}

@Composable
private fun JokerFace(w: Dp) {
    val scale = w.value / 60f
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            val W = size.width; val H = size.height
            // a jester's hat
            val cx = W * 0.55f; val cy = H * 0.52f; val hw = W * 0.5f
            listOf(Color(0xFFC8102E) to -1f, Color(0xFF2563EB) to 0f, Color(0xFF16A34A) to 1f).forEach { (col, k) ->
                val p = Path(); p.moveTo(cx - hw * 0.35f, cy + hw * 0.3f); p.quadraticBezierTo(cx + k * hw * 0.25f, cy - hw * 0.1f, cx + k * hw * 0.55f, cy - hw * 0.55f)
                p.lineTo(cx + hw * 0.35f, cy + hw * 0.3f); p.close(); drawPath(p, col)
                drawCircle(GOLD, W * 0.04f, Offset(cx + k * hw * 0.55f, cy - hw * 0.55f))
            }
            drawRoundRect(GOLD, Offset(cx - hw * 0.4f, cy + hw * 0.28f), Size(hw * 0.8f, hw * 0.14f), CornerRadius(W * 0.03f))
        }
        Column(Modifier.padding(start = (4 * scale).dp, top = (3 * scale).dp), horizontalAlignment = Alignment.CenterHorizontally) {
            "JOKER".forEach { ch -> Txt(ch.toString(), size = (9 * scale).sp, weight = FontWeight.Black, color = CARD_RED, raw = true, lines = 1) }
        }
    }
}

@Composable
private fun CardBack() {
    Canvas(Modifier.fillMaxSize()) {
        val W = size.width; val H = size.height
        drawRect(Brush.linearGradient(listOf(Color(0xFF9F1239), Color(0xFF6B0F2A)), Offset.Zero, Offset(W, H)))
        val inset = W * 0.07f
        drawRoundRect(GOLD, Offset(inset, inset), Size(W - inset * 2, H - inset * 2), CornerRadius(W * 0.05f), style = Stroke(W * 0.02f))
        // lattice
        translate(inset, inset) {
            val iw = W - inset * 2; val ih = H - inset * 2; val step = iw / 5
            var x = -ih
            while (x < iw + ih) {
                drawLine(Color.White.copy(alpha = 0.10f), Offset(x, 0f), Offset(x + ih, ih), strokeWidth = W * 0.012f)
                drawLine(Color.White.copy(alpha = 0.10f), Offset(x, ih), Offset(x + ih, 0f), strokeWidth = W * 0.012f)
                x += step
            }
        }
        // the emblem
        val c = Offset(W / 2, H / 2)
        drawCircle(Color(0xFF6B0F2A), W * 0.2f, c); drawCircle(GOLD, W * 0.2f, c, style = Stroke(W * 0.02f))
        suit('S', Offset(c.x - W * 0.07f, c.y - W * 0.05f), W * 0.12f, GOLD); suit('H', Offset(c.x + W * 0.07f, c.y - W * 0.05f), W * 0.12f, GOLD)
        suit('C', Offset(c.x - W * 0.07f, c.y + W * 0.08f), W * 0.12f, GOLD); suit('D', Offset(c.x + W * 0.07f, c.y + W * 0.08f), W * 0.12f, GOLD)
    }
}
