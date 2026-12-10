package io.github.dante3750.twominds.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Settings > Reduce animations: entrances and confetti are skipped. */
val LocalReduceMotion = staticCompositionLocalOf { false }

/** Cards fade and slide up one after another when a screen opens. */
fun Modifier.appear(index: Int = 0): Modifier = composed {
    if (LocalReduceMotion.current) return@composed Modifier
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(40L * index.coerceAtMost(10)); a.animateTo(1f, tween(380, easing = FastOutSlowInEasing)) }
    graphicsLayer { alpha = a.value; translationY = (1f - a.value) * 36f }
}

/** Soft coloured light behind a page, so screens aren't flat. */
@Composable
fun AmbientGlow(c1: Color, c2: Color, strength: Float = 0.16f) {
    Canvas(Modifier.fillMaxSize()) {
        val r = size.width * 0.9f
        drawCircle(Brush.radialGradient(listOf(c1.copy(alpha = strength), Color.Transparent), center = Offset(size.width * 0.05f, -r * 0.15f), radius = r), r, Offset(size.width * 0.05f, -r * 0.15f))
        drawCircle(Brush.radialGradient(listOf(c2.copy(alpha = strength * 0.85f), Color.Transparent), center = Offset(size.width * 1.0f, r * 0.35f), radius = r * 0.85f), r * 0.85f, Offset(size.width * 1.0f, r * 0.35f))
    }
}

private class Bit(val x: Float, val vx: Float, val vy: Float, val spin: Float, val w: Float, val h: Float, val color: Color, val delay: Float)

/** A burst of confetti that falls once over the whole screen. */
@Composable
fun Confetti(play: Boolean, colors: List<Color> = BRAND + Color.White) {
    if (!play || LocalReduceMotion.current) return
    val bits = remember {
        val rnd = Random(7)
        List(140) {
            val ang = Math.toRadians(-90.0 + rnd.nextDouble(-70.0, 70.0))
            val speed = rnd.nextDouble(0.55, 1.25).toFloat()
            Bit(rnd.nextFloat(), (cos(ang) * speed).toFloat() * 0.45f, (sin(ang) * speed).toFloat(), rnd.nextFloat() * 720f - 360f,
                rnd.nextFloat() * 8f + 6f, rnd.nextFloat() * 6f + 4f, colors[rnd.nextInt(colors.size)], rnd.nextFloat() * 0.25f)
        }
    }
    val t = remember { Animatable(0f) }
    LaunchedEffect(Unit) { t.animateTo(1f, tween(3200, easing = LinearEasing)) }
    if (t.value >= 1f) return
    Canvas(Modifier.fillMaxSize()) {
        val g = 2.6f                                       // gravity, in screen heights per (animation time)^2
        bits.forEach { b ->
            val k = ((t.value - b.delay) / (1f - b.delay)).coerceIn(0f, 1f)
            if (k <= 0f) return@forEach
            val x = size.width * (b.x + b.vx * k)
            val y = size.height * (0.62f + b.vy * k * 1.1f + g * k * k * 0.5f)
            if (y > size.height + 20f) return@forEach
            val fade = if (k > 0.85f) (1f - k) / 0.15f else 1f
            rotate(b.spin * k * 3f, Offset(x, y)) {
                drawRect(b.color.copy(alpha = fade), Offset(x - b.w / 2, y - b.h / 2), Size(b.w * density / 2.2f, b.h * density / 2.2f))
            }
        }
    }
}
