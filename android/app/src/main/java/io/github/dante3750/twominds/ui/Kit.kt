package io.github.dante3750.twominds.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import io.github.dante3750.twominds.data.*
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.animation.core.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import io.github.dante3750.twominds.data.initial
import io.github.dante3750.twominds.data.levelOf

val pal @Composable get() = LocalPalette.current

// ---------------------------------------------------------------- icons
private val iconCache = HashMap<String, ImageVector>()
private fun vectorFor(name: String, stroke: Float): ImageVector = iconCache.getOrPut("$name/$stroke") {
    val parts = ICON_PATHS[name] ?: ICON_PATHS.getValue("star")
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        parts.forEach { (d, filled) ->
            addPath(addPathNodes(d), fill = if (filled) SolidColor(Color.Black) else null,
                stroke = if (filled) null else SolidColor(Color.Black), strokeLineWidth = stroke, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        }
    }.build()
}

@Composable
fun Icon(name: String, size: Dp = 22.dp, color: Color = pal.ink, stroke: Float = 1.9f) {
    Image(rememberVectorPainter(vectorFor(name, stroke)), contentDescription = null, modifier = Modifier.size(size), colorFilter = ColorFilter.tint(color))
}

// ---------------------------------------------------------------- text
@Composable
fun Txt(
    text: String, modifier: Modifier = Modifier, size: TextUnit = 15.sp, weight: FontWeight = FontWeight.Normal, color: Color = pal.ink,
    align: TextAlign? = null, lines: Int = Int.MAX_VALUE, display: Boolean = false, spacing: TextUnit = TextUnit.Unspecified, lineHeight: TextUnit = TextUnit.Unspecified,
    raw: Boolean = false, family: androidx.compose.ui.text.font.FontFamily? = null,
) {
    androidx.compose.foundation.text.BasicText(
        if (raw) text else tr(text), modifier,
        style = TextStyle(fontFamily = family ?: if (display) Display else Lexend, fontWeight = weight, fontSize = size, color = color,
            textAlign = align ?: TextAlign.Unspecified, letterSpacing = spacing, lineHeight = lineHeight),
        maxLines = lines, overflow = TextOverflow.Ellipsis,
    )
}
/** Fraunces text (titles, questions, big numbers) */
@Composable
fun SerifTxt(text: String, modifier: Modifier = Modifier, size: TextUnit = 20.sp, color: Color = pal.ink, align: TextAlign? = null, lines: Int = Int.MAX_VALUE,
             lineHeight: TextUnit = TextUnit.Unspecified, raw: Boolean = false, heavy: Boolean = false) {
    // small accent labels ("Quick match", "Did you know?") start with a capital, like every other label in the app
    androidx.compose.foundation.text.BasicText((if (raw) text else tr(text)).replaceFirstChar { it.uppercase() }, modifier,
        style = TextStyle(fontFamily = Inter, fontWeight = if (heavy) FontWeight.ExtraBold else FontWeight.Bold, fontSize = size * 0.92f, color = color,
            textAlign = align ?: TextAlign.Unspecified, lineHeight = if (lineHeight == TextUnit.Unspecified) lineHeight else lineHeight * 0.92f, letterSpacing = (-0.3).sp),
        maxLines = lines, overflow = TextOverflow.Ellipsis)
}
/** Small emphasised label (was handwriting): Inter semibold, a touch smaller */
@Composable
fun HandTxt(text: String, modifier: Modifier = Modifier, size: TextUnit = 19.sp, color: Color = pal.ink2, align: TextAlign? = null, raw: Boolean = false) {
    androidx.compose.foundation.text.BasicText((if (raw) text else tr(text)).replaceFirstChar { it.uppercase() }, modifier,
        style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = size * 0.7f, color = color, textAlign = align ?: TextAlign.Unspecified), maxLines = 2, overflow = TextOverflow.Ellipsis)
}
@Composable fun H1(text: String, modifier: Modifier = Modifier, align: TextAlign? = null) = SerifTxt(text, modifier, 30.sp, align = align, lines = 2, heavy = true, lineHeight = 34.sp)
@Composable fun H2(text: String, modifier: Modifier = Modifier, align: TextAlign? = null) = SerifTxt(text, modifier, 21.sp, align = align, lines = 2, lineHeight = 26.sp)
@Composable fun Small(text: String, modifier: Modifier = Modifier, align: TextAlign? = null, color: Color = pal.muted, lines: Int = Int.MAX_VALUE) = Txt(text, modifier, 13.sp, color = color, align = align, lineHeight = 19.sp, lines = lines)
/** Section labels are handwritten notes, like headings scribbled in a notebook margin */
@Composable fun Label(text: String, modifier: Modifier = Modifier) = Txt(text, modifier, 17.sp, FontWeight.ExtraBold, pal.ink, spacing = (-0.2).sp)

/** Thin ink outline used by cards, fields and avatars */
val OUTLINE = 1.dp
/** Depth of the "lip" under pressable things (buttons, answers) */
val LIP = 0.dp

// ---------------------------------------------------------------- press feedback
@Composable
fun Modifier.press(enabled: Boolean = true, sound: Boolean = true, label: String? = null, onClick: () -> Unit): Modifier {
    val src = remember { MutableInteractionSource() }
    val down by src.collectIsPressedAsState()
    val s by animateFloatAsState(if (down) 0.96f else 1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy), label = "press")
    return this.scale(s).then(if (label != null) Modifier.semantics { contentDescription = tr(label) } else Modifier)
        .clickable(src, indication = null, enabled = enabled) { if (sound) Sfx.play("tap"); onClick() }
}

// ---------------------------------------------------------------- building blocks
/**
 * A chunky notebook button: ink outline with a solid "lip" underneath; pressing pushes it down onto the lip.
 * kinds: cta (tomato), plain (paper), ghost (no outline), danger (red text), green (WhatsApp)
 */
@Composable
fun Btn(
    title: String, modifier: Modifier = Modifier, sub: String? = null, kind: String = "plain", icon: String? = null, color: Color? = null,
    busy: Boolean = false, enabled: Boolean = true, height: Dp = 0.dp, onClick: () -> Unit,
) {
    val p = pal
    // primary = solid ink pill (black on light, white on dark); plain = hairline pill; ghost = text only
    val bg = when (kind) { "cta" -> color ?: p.ink; "green" -> Color(0xFF25D366); "ghost" -> Color.Transparent; else -> color ?: Color.Transparent }
    val fg = when (kind) { "cta" -> if (color == null) p.bg else TILE_INK; "green" -> Color.White; "danger" -> p.bad; else -> p.ink }
    val shape = RoundedCornerShape(999.dp)
    val lip = if (kind == "ghost") 0.dp else LIP
    PressBox(modifier.alpha(if (enabled) 1f else 0.5f), title, enabled && !busy, lip, shape, if (kind == "ghost") Color.Transparent else p.outline, onClick) {
        Row(
            Modifier.heightIn(min = if (height > 0.dp) height else if (kind == "cta") 50.dp else 46.dp).clip(shape).background(bg)
                .then(if (kind == "ghost" || kind == "cta" || kind == "green" || color != null) Modifier else Modifier.border(OUTLINE, p.line2, shape)).padding(horizontal = 18.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
        ) {
            if (busy) CircularProgressIndicator(Modifier.size(22.dp), color = fg, strokeWidth = 2.5.dp)
            else {
                if (icon != null) { Icon(icon, 19.dp, fg, 2.2f); Spacer(Modifier.width(10.dp)) }
                Column(horizontalAlignment = if (sub != null) Alignment.Start else Alignment.CenterHorizontally) {
                    // long translations wrap to two smaller lines instead of being cut off
                    val long = tr(title).length > 16
                    Txt(title, size = if (long) 13.5.sp else 15.sp, weight = FontWeight.Bold, color = fg, lines = 2, align = TextAlign.Center,
                        lineHeight = if (long) 17.sp else TextUnit.Unspecified)
                    if (sub != null) Txt(sub, size = 12.sp, color = fg.copy(alpha = 0.72f), lines = 1)
                }
            }
        }
    }
}

/**
 * The pressable shell behind buttons and answer tiles: a solid lip under the content, and the content sinks onto it while pressed.
 * The content takes the box's width when the box is given one (fillMaxWidth / weight), otherwise it wraps.
 */
@Composable
fun PressBox(modifier: Modifier, label: String?, enabled: Boolean, lip: Dp, shape: androidx.compose.ui.graphics.Shape, lipColor: Color,
             onClick: () -> Unit, content: @Composable () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val down by src.collectIsPressedAsState()
    val reduce = LocalReduceMotion.current
    val sc by animateFloatAsState(if (down && enabled && !reduce) 0.97f else 1f, tween(90), label = "press")
    Box(modifier.then(if (label != null) Modifier.semantics { contentDescription = tr(label) } else Modifier)
        .clickable(src, indication = null, enabled = enabled) { Sfx.play("tap"); Sfx.buzz("light"); onClick() }.scale(sc).alpha(if (down && enabled) 0.85f else 1f),
        propagateMinConstraints = true) {
        content()
    }
}

@Composable
fun CardBox(modifier: Modifier = Modifier, border: Color? = null, pad: Dp = 16.dp, content: @Composable ColumnScope.() -> Unit) {
    val p = pal; val shape = RoundedCornerShape(16.dp)
    Column(modifier.fillMaxWidth().clip(shape).background(p.s1).border(OUTLINE, border ?: p.line2, shape).padding(pad), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
}

private val FRAMES = mapOf(
    "bronze" to listOf(0xFFF1B48A, 0xFF9A5A32), "silver" to listOf(0xFFFFFFFF, 0xFF8F9BB3), "gold" to listOf(0xFFFFF2B0, 0xFFE0A400),
    "plat" to listOf(0xFFBFF7F0, 0xFF5FD3C6), "diamond" to listOf(0xFFFF7AA2, 0xFF38D6FF), "flame" to listOf(0xFFFFD166, 0xFFFF2E63),
    "heart" to listOf(0xFFF91880, 0xFFFF8FC7), "snow" to listOf(0xFFE8F6FF, 0xFF1D9BF0),
    // league frames: the best league you ever reached (Sapphire and up glow, Obsidian shimmers)
    "l0" to listOf(0xFFB7C0C7, 0xFF6B7780), "l1" to listOf(0xFFF5EBDD, 0xFFBFA78A), "l2" to listOf(0xFF34D399, 0xFF047857),
    "l3" to listOf(0xFF60A5FA, 0xFF1D4ED8), "l4" to listOf(0xFFFB7185, 0xFFBE123C), "l5" to listOf(0xFFC4B5FD, 0xFF6D28D9),
    "l6" to listOf(0xFF6B7280, 0xFF0F1419, 0xFFFFD54F),
)
/** every frame id that exists, for the picker */
val FRAME_IDS get() = FRAMES.keys

@Composable
fun Avatar(name: String, color: String, size: Dp = 44.dp, frame: String? = null, ring: Boolean = true) {
    val c = hex(color)
    // frames: season tiers and specials by id, or "b:<badge>" in that badge's colours (legendary ones shimmer)
    val badge = frame?.takeIf { it.startsWith("b:") }?.let { id -> BADGES.firstOrNull { it.id == id.removePrefix("b:") } }
    val fr = badge?.let { listOf(it.colors.first, it.colors.second, it.colors.first) } ?: frame?.let { FRAMES[it] }
    val pad = if (fr != null) maxOf(3.dp, size * (if (badge != null) 0.09f else 0.07f)) else 0.dp
    val lg = frame?.takeIf { it.matches(Regex("l[0-6]")) }?.drop(1)?.toInt() ?: -1
    val shimmer = badge?.rarity == "legendary" || lg == 6
    val spin = if (shimmer) {
        val t = rememberInfiniteTransition(label = "shimmer")
        t.animateFloat(0f, 360f, infiniteRepeatable(tween(2600, easing = LinearEasing)), label = "spin").value
    } else 0f
    Box(Modifier.size(size + pad * 2), contentAlignment = Alignment.Center) {
        if (fr != null) Canvas(Modifier.matchParentSize()) {
            val r = (this.size.minDimension - pad.toPx()) / 2
            if (lg >= 3) drawCircle(Color(fr[1]).copy(alpha = 0.28f), radius = r + pad.toPx() * 0.5f)   // a soft glow for the top leagues
            if (shimmer) rotate(spin) {
                drawCircle(Brush.sweepGradient(listOf(Color(fr[0]), Color.White, Color(fr[1]), Color(0xFFFFD54F), Color(fr[0]))), radius = r, style = Stroke(pad.toPx()))
            } else drawCircle(Brush.linearGradient(fr.map { Color(it) }), radius = r, style = Stroke(pad.toPx()))
        }
        val lightBg = (c.red * 0.299f + c.green * 0.587f + c.blue * 0.114f) > 0.62f
        Box(Modifier.size(size).clip(CircleShape).background(c),
            contentAlignment = Alignment.Center) {
            Txt(initial(name), size = (size.value * 0.42f).sp, color = if (lightBg) PAPER_INK else Color.White, weight = FontWeight.Bold)
        }
    }
}

/** someone's avatar with their best badge on the corner, the same everywhere in the app */
@Composable
fun CardAvatar(c: Card, size: Dp = 44.dp) {
    Box {
        Avatar(c.name, c.color, size, c.frame)
        val b = c.best?.let { id -> BADGES.firstOrNull { it.id == id } }
        if (b != null && size >= 30.dp) Box(Modifier.align(Alignment.BottomEnd).offset(x = size * 0.08f, y = size * 0.06f)) {
            Emblem(rarityEmblem(b.rarity, Color(b.colors.first), Color(b.colors.second)), size * 0.5f, null)
        }
        // a live daily streak of 3+ days shows as a little flame with the count
        if (c.streak >= 3 && size >= 30.dp) Row(Modifier.align(Alignment.TopEnd).offset(x = size * 0.12f, y = -size * 0.06f).clip(RoundedCornerShape(50))
            .background(Color(0xFFFF7A1A)).padding(horizontal = 4.dp, vertical = 1.dp), verticalAlignment = Alignment.CenterVertically) {
            Txt("🔥" + c.streak, size = (size.value * 0.2f).coerceIn(9f, 12f).sp, weight = FontWeight.Bold, color = Color.White, raw = true)
        }
    }
}

/** the little league emblem that sits next to a name */
@Composable
fun LeagueTag(tier: Int, size: Dp = 18.dp) = Emblem(leagueEmblem(tier), size, null)

// avatar with the level progress drawn around it
@Composable
fun LevelAvatar(name: String, color: String, xp: Int, size: Dp = 56.dp, frame: String? = null) {
    val p = pal; val L = levelOf(xp / 3)
    val prog by animateFloatAsState(L.pct, tween(900), label = "lv")
    Box(Modifier.size(size + 12.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val w = 3.dp.toPx(); val inset = w / 2 + 1
            drawArc(p.line2, 0f, 360f, false, Offset(inset, inset), Size(this.size.width - inset * 2, this.size.height - inset * 2), style = Stroke(w))
            drawArc(p.gold, -90f, 360f * prog, false, Offset(inset, inset), Size(this.size.width - inset * 2, this.size.height - inset * 2), style = Stroke(w, cap = StrokeCap.Round))
        }
        Avatar(name, color, size, frame, ring = false)
        Box(Modifier.align(Alignment.BottomEnd).heightIn(min = 22.dp).widthIn(min = 22.dp).clip(RoundedCornerShape(11.dp)).background(p.gold)
            .border(2.dp, p.bg, RoundedCornerShape(11.dp)).padding(horizontal = 6.dp, vertical = 1.dp), contentAlignment = Alignment.Center) {
            Txt("${L.lv}", size = 11.sp, color = p.goldInk, weight = FontWeight.Bold)
        }
    }
}

@Composable
fun Bar(pct: Float, color: Color? = null, height: Dp = 8.dp, track: Color = pal.line2) {
    val v by animateFloatAsState(pct.coerceIn(0f, 1f), tween(900), label = "bar")
    val p = pal
    Box(Modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(height)).background(p.s3)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(v).clip(RoundedCornerShape(height)).background(color ?: p.gold))
    }
}

@Composable
fun Chip(label: String, icon: String? = null, iconColor: Color? = null, active: Boolean = false, onClick: (() -> Unit)? = null) {
    val p = pal; val shape = RoundedCornerShape(999.dp)
    Row(Modifier.then(if (onClick != null) Modifier.press(label = label, onClick = onClick) else Modifier).heightIn(min = 34.dp).clip(shape)
        .background(if (active) p.ink else p.s1).border(OUTLINE, if (active) p.ink else p.line2, shape).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (icon != null) Icon(icon, 15.dp, if (active) p.bg else iconColor ?: p.ink2, 2.2f)
        Txt(label, size = 12.5.sp, weight = FontWeight.Medium, color = if (active) p.bg else p.ink2, lines = 1)
    }
}

@Composable
fun Empty(icon: String, title: String, text: String) {
    val p = pal; val shape = RoundedCornerShape(22.dp)
    Column(Modifier.fillMaxWidth().padding(vertical = 28.dp, horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(icon, 32.dp, p.muted); Txt(title, size = 20.sp, weight = FontWeight.ExtraBold, align = TextAlign.Center, spacing = (-0.3).sp); Small(text, align = TextAlign.Center)
    }
}

/** swipe left or right on a tabbed screen to move between tabs */
fun Modifier.swipeTabs(at: Int, count: Int, onPick: (Int) -> Unit): Modifier = this.pointerInput(at, count) {
    var dx = 0f
    detectHorizontalDragGestures(onDragStart = { dx = 0f }, onDragEnd = {
        if (dx < -120f && at < count - 1) onPick(at + 1) else if (dx > 120f && at > 0) onPick(at - 1)
    }) { _, d -> dx += d }
}

/** X-style underline tabs for splitting one screen into a few calm sections */
@Composable
fun Tabs(names: List<String>, at: Int, onPick: (Int) -> Unit) {
    val p = pal
    Row(Modifier.fillMaxWidth().drawBehind { drawRect(p.line, Offset(0f, size.height - 1.dp.toPx()), Size(size.width, 1.dp.toPx())) }) {
        names.forEachIndexed { i, n ->
            Column(Modifier.weight(1f).press(label = n) { onPick(i) }.heightIn(min = 46.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                Txt(n, size = 14.5.sp, weight = if (i == at) FontWeight.Bold else FontWeight.Medium, color = if (i == at) p.ink else p.muted, lines = 1)
                Spacer(Modifier.height(10.dp))
                Box(Modifier.width(44.dp).height(3.dp).clip(RoundedCornerShape(2.dp)).background(if (i == at) p.p1 else Color.Transparent))
            }
        }
    }
}

@Composable
fun SectionHead(title: String, action: String? = null, onAction: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Label(title, Modifier.weight(1f))
        if (action != null) Txt(action, Modifier.press(label = action, onClick = onAction).padding(vertical = 4.dp), 14.sp, FontWeight.SemiBold, pal.goldText)
    }
}

@Composable
fun Field(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier, keyboard: KeyboardType = KeyboardType.Text,
          big: Boolean = false, onDone: (() -> Unit)? = null, tag: String? = null, password: Boolean = false, multi: Boolean = false, keepFocus: Boolean = false) {
    val p = pal; var focus by remember { mutableStateOf(false) }; val shape = RoundedCornerShape(14.dp)
    val fm = LocalFocusManager.current
    val done = { if (!keepFocus) fm.clearFocus(); onDone?.invoke(); Unit }
    BasicTextField(value, onChange,
        modifier.fillMaxWidth().clip(shape).background(p.s2).border(OUTLINE, if (focus) p.gold else p.s2, shape).padding(horizontal = 14.dp, vertical = 13.dp)
            .onFocusChanged { focus = it.isFocused }.then(if (tag != null) Modifier.semantics { contentDescription = tag } else Modifier),
        singleLine = !multi, minLines = if (multi) 4 else 1, maxLines = if (multi) 8 else 1, cursorBrush = SolidColor(p.gold),
        visualTransformation = if (password) androidx.compose.ui.text.input.PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        textStyle = TextStyle(fontFamily = if (big) Display else Lexend, fontWeight = FontWeight.Medium, fontSize = if (big) 26.sp else 16.sp, color = p.ink,
            textAlign = if (big) TextAlign.Center else TextAlign.Start, letterSpacing = if (big) 10.sp else TextUnit.Unspecified),
        keyboardOptions = KeyboardOptions(keyboardType = keyboard, imeAction = if (multi) ImeAction.Default else if (onDone != null) ImeAction.Go else ImeAction.Done,
            capitalization = if (multi) androidx.compose.ui.text.input.KeyboardCapitalization.Sentences else androidx.compose.ui.text.input.KeyboardCapitalization.None),
        keyboardActions = KeyboardActions(onDone = { done() }, onGo = { done() }, onSend = { done() }),
        decorationBox = { inner -> Box { if (value.isEmpty()) Txt(tr(placeholder), size = if (big) 18.sp else 16.sp, color = p.muted, align = if (big) TextAlign.Center else null, modifier = Modifier.fillMaxWidth()); inner() } })
}


@Composable
fun IconBtn(icon: String, label: String, badge: Boolean = false, onClick: () -> Unit) {
    val p = pal; val shape = CircleShape
    Box(Modifier.size(44.dp).press(label = label, onClick = onClick).clip(shape), contentAlignment = Alignment.Center) {
        Icon(icon, color = p.ink)
        if (badge) Box(Modifier.align(Alignment.TopEnd).padding(8.dp).size(9.dp).clip(CircleShape).background(p.bad))
    }
}

@Composable
fun Pill(text: String, icon: String? = null, color: Color, onDark: Boolean = false) {
    val shape = RoundedCornerShape(999.dp)
    Row(Modifier.clip(shape).background(if (onDark) color else color.copy(alpha = 0.12f)).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (icon != null) Icon(icon, 15.dp, if (onDark) Color.White else color)
        Txt(text, size = 12.5.sp, weight = FontWeight.Medium, color = if (onDark) Color.White else pal.ink, lines = 1)
    }
}

/** A scrolling page that respects the status bar, navigation bar and keyboard. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun Page(tabs: Boolean = false, scroll: Boolean = true, onRefresh: (suspend () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    if (onRefresh != null) {
        // pull down to refresh, like every feed app
        var refreshing by remember { mutableStateOf(false) }
        val scope = rememberCoroutineScope()
        androidx.compose.material3.pulltorefresh.PullToRefreshBox(refreshing, onRefresh = {
            refreshing = true; scope.launch { try { onRefresh() } catch (_: Exception) { }; refreshing = false }
        }, Modifier.fillMaxSize()) { PageBody(tabs, scroll, content) }
    } else PageBody(tabs, scroll, content)
}

@Composable
private fun PageBody(tabs: Boolean, scroll: Boolean, content: @Composable ColumnScope.() -> Unit) {
    val p = pal
    Box(Modifier.fillMaxSize().background(p.bg)) {
        Column(
            Modifier.fillMaxSize().then(if (scroll) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.ime))
                .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = if (tabs) 96.dp else 24.dp)
                .widthIn(max = 560.dp).align(Alignment.TopCenter),
            verticalArrangement = Arrangement.spacedBy(16.dp), content = content,
        )
    }
}
val ZeroBorder = BorderStroke(0.dp, Color.Transparent)

/** Grey placeholder shapes while something loads (instead of "Loading…"), gently pulsing */
@Composable
fun Skeleton(rows: Int = 3, height: Dp = 64.dp) {
    val p = pal
    val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "sk")
    val a by t.animateFloat(0.45f, 0.9f, androidx.compose.animation.core.infiniteRepeatable(tween(800), androidx.compose.animation.core.RepeatMode.Reverse), label = "a")
    Column(Modifier.fillMaxWidth().semantics { contentDescription = tr("Loading…") }, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        repeat(rows) {
            Row(Modifier.fillMaxWidth().height(height).alpha(a), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(height * 0.62f).clip(CircleShape).background(p.s3))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.fillMaxWidth(0.55f).height(12.dp).clip(RoundedCornerShape(6.dp)).background(p.s3))
                    Box(Modifier.fillMaxWidth(0.8f).height(10.dp).clip(RoundedCornerShape(5.dp)).background(p.s3))
                }
            }
        }
    }
}

/** A faint dot grid, like notebook paper */
fun Modifier.paperDots(color: Color): Modifier = this
@Suppress("unused") private fun Modifier.oldPaperDots(color: Color): Modifier = this.drawBehind {
    val step = 22.dp.toPx(); val r = 1.1.dp.toPx(); val c = color.copy(alpha = color.alpha * 0.9f)
    var y = step / 2
    while (y < size.height) { var x = step / 2; while (x < size.width) { drawCircle(c, r, Offset(x, y)); x += step }; y += step }
}

/** A dashed outline for empty states ("nothing here yet" boxes) */
fun Modifier.dashedBorder(color: Color, radius: Dp): Modifier = this.drawBehind {
    val w = 1.5.dp.toPx(); val r = radius.toPx()
    drawRoundRect(color, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), androidx.compose.ui.geometry.CornerRadius(r, r),
        style = Stroke(w, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(10.dp.toPx(), 7.dp.toPx()))))
}

/** something went wrong loading: say so plainly and offer to try again */
@Composable
fun ErrorBox(message: String, retry: () -> Unit) {
    val p = pal
    Column(Modifier.fillMaxWidth().padding(vertical = 28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(56.dp).clip(CircleShape).background(p.s2), contentAlignment = Alignment.Center) { Icon("wifi-off", 26.dp, p.muted) }
        Txt("Couldn't load this", size = 17.sp, weight = FontWeight.Bold)
        Small(message, align = TextAlign.Center)
        Btn("Try again", icon = "repeat", onClick = retry)
    }
}

/** nothing here yet: a friendly picture, a line, and the obvious next step */
@Composable
fun EmptyState(icon: String, title: String, sub: String? = null, action: String? = null, onAction: (() -> Unit)? = null) {
    val p = pal
    Column(Modifier.fillMaxWidth().padding(vertical = 28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(64.dp).clip(CircleShape).background(p.s2), contentAlignment = Alignment.Center) { Icon(icon, 28.dp, p.muted) }
        Txt(title, size = 17.sp, weight = FontWeight.Bold, align = TextAlign.Center)
        if (sub != null) Small(sub, align = TextAlign.Center)
        if (action != null && onAction != null) Btn(action, kind = "cta", onClick = onAction)
    }
}
