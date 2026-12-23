package io.github.dante3750.twominds.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.graphics.ImageBitmap
import io.github.dante3750.twominds.R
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
val CARD_W: Dp @Composable get() = if (io.github.dante3750.twominds.LocalApp.current.bigCards) 76.dp else 64.dp

val CARD_BACKS = listOf("blue", "red", "ink", "green", "purple")
private fun backRes(b: String) = when (b) { "red" -> R.drawable.card_back_red; "ink" -> R.drawable.card_back_ink; "green" -> R.drawable.card_back_green; "purple" -> R.drawable.card_back_purple; else -> R.drawable.card_back }

/** just the back art, for the picker in Settings */
@Composable
fun CardBackImage(b: String, w: Dp) {
    Image(ImageBitmap.imageResource(backRes(b)), null, Modifier.width(w).height(w * CARD_RATIO).clip(RoundedCornerShape(w * 0.065f)), contentScale = ContentScale.FillBounds, filterQuality = FilterQuality.High)
}
val CARD_RED = Color(0xFFC8102E)
val CARD_BLACK = Color(0xFF16181D)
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

// the card art: a classic public-domain deck (Byron Knoll's "Vector Playing Cards"), drawn to WebP in res/drawable-nodpi
private val FACES: Map<String, Int> = mapOf(
    "2S" to R.drawable.card_2s,
    "2H" to R.drawable.card_2h,
    "2D" to R.drawable.card_2d,
    "2C" to R.drawable.card_2c,
    "3S" to R.drawable.card_3s,
    "3H" to R.drawable.card_3h,
    "3D" to R.drawable.card_3d,
    "3C" to R.drawable.card_3c,
    "4S" to R.drawable.card_4s,
    "4H" to R.drawable.card_4h,
    "4D" to R.drawable.card_4d,
    "4C" to R.drawable.card_4c,
    "5S" to R.drawable.card_5s,
    "5H" to R.drawable.card_5h,
    "5D" to R.drawable.card_5d,
    "5C" to R.drawable.card_5c,
    "6S" to R.drawable.card_6s,
    "6H" to R.drawable.card_6h,
    "6D" to R.drawable.card_6d,
    "6C" to R.drawable.card_6c,
    "7S" to R.drawable.card_7s,
    "7H" to R.drawable.card_7h,
    "7D" to R.drawable.card_7d,
    "7C" to R.drawable.card_7c,
    "8S" to R.drawable.card_8s,
    "8H" to R.drawable.card_8h,
    "8D" to R.drawable.card_8d,
    "8C" to R.drawable.card_8c,
    "9S" to R.drawable.card_9s,
    "9H" to R.drawable.card_9h,
    "9D" to R.drawable.card_9d,
    "9C" to R.drawable.card_9c,
    "TS" to R.drawable.card_10s,
    "TH" to R.drawable.card_10h,
    "TD" to R.drawable.card_10d,
    "TC" to R.drawable.card_10c,
    "JS" to R.drawable.card_js,
    "JH" to R.drawable.card_jh,
    "JD" to R.drawable.card_jd,
    "JC" to R.drawable.card_jc,
    "QS" to R.drawable.card_qs,
    "QH" to R.drawable.card_qh,
    "QD" to R.drawable.card_qd,
    "QC" to R.drawable.card_qc,
    "KS" to R.drawable.card_ks,
    "KH" to R.drawable.card_kh,
    "KD" to R.drawable.card_kd,
    "KC" to R.drawable.card_kc,
    "AS" to R.drawable.card_as,
    "AH" to R.drawable.card_ah,
    "AD" to R.drawable.card_ad,
    "AC" to R.drawable.card_ac,
    "XJ" to R.drawable.card_joker,
)
/** real cards are 2.5 x 3.5 in; the art is 240 x 350 */
const val CARD_RATIO = 1.457f

/**
 * A playing card. Every card in the app uses this, at one size (CARD_W) unless a grid needs smaller.
 * Classic faces (the index in the top-left is what you read when cards overlap), a red-and-gold back,
 * a flip when it turns face up. selected = gold edge; glow = can play it; dim = can't play it now.
 */
@Composable
fun PlayingCard(c: String?, w: Dp = CARD_W, up: Boolean = true, selected: Boolean = false, glow: Boolean = false, dim: Boolean = false, onClick: (() -> Unit)? = null) {
    val h = w * CARD_RATIO
    val shape = RoundedCornerShape(w * 0.065f)
    val face = up && c != null
    val flip = remember { Animatable(if (face) 0f else 180f) }
    LaunchedEffect(face) { flip.animateTo(if (face) 0f else 180f, tween(340)) }
    val showFace = flip.value < 90f
    var m = Modifier.width(w).height(h)
        .graphicsLayer { rotationY = flip.value; cameraDistance = 12f * density }
        .shadow(if (selected) 8.dp else 2.dp, shape)
    if (onClick != null) m = m.press(label = c?.let { cardLabel(it) } ?: "card", onClick = onClick)
    Box(m.clip(shape).background(Color.White)) {
        val back = backRes(io.github.dante3750.twominds.LocalApp.current.cardBack)
        val res = if (showFace && c != null) FACES[c] ?: back else back
        Image(ImageBitmap.imageResource(res), null, Modifier.fillMaxSize().graphicsLayer { if (!showFace) rotationY = 180f }, contentScale = ContentScale.FillBounds, filterQuality = FilterQuality.High)
        if (selected || glow) Box(Modifier.fillMaxSize().border(if (selected) 3.dp else 2.dp, if (selected) BLUE else BLUE.copy(alpha = 0.55f), shape))
        if (dim) Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.45f)))
    }
}

fun cardLabel(c: String) = if (c == "XJ") "Joker" else when (c[0]) { 'T' -> "10"; else -> c[0].toString() } + when (c.last()) { 'S' -> " of spades"; 'H' -> " of hearts"; 'D' -> " of diamonds"; else -> " of clubs" }
