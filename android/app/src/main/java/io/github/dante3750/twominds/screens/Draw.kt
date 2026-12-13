package io.github.dante3750.twominds.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke as PenStroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.dante3750.twominds.LocalApp
import io.github.dante3750.twominds.Route
import io.github.dante3750.twominds.data.*
import io.github.dante3750.twominds.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.math.roundToInt

/** the board is always paper-white, so a drawing looks the same on both phones whatever their theme */
internal val BOARD = Color(0xFFFFFFFF)
internal val INKS = listOf("#0F1419", "#F4212E", "#1D9BF0", "#00BA7C", "#FFD400", "#8B5A2B", "#F91880", "#FFFFFF")
internal val WIDTHS = listOf(7, 16, 34)

internal fun col(h: String) = Color(android.graphics.Color.parseColor(h))

/** draws strokes, the last one cut at `upTo` points in total (for the replay) */
internal fun DrawScope.paint(strokes: List<Stroke>, upTo: Int = Int.MAX_VALUE) {
    val k = size.width / 1000f
    var left = upTo
    for (st in strokes) {
        if (left <= 0) break
        val n = minOf(st.pts.size / 2, left); left -= n
        val c = col(st.color); val w = st.width * k
        if (n == 1 || (n == 2 && st.pts[0] == st.pts[2] && st.pts[1] == st.pts[3])) { drawCircle(c, w / 2, Offset(st.pts[0] * k, st.pts[1] * k)); continue }
        val path = Path().apply {
            moveTo(st.pts[0] * k, st.pts[1] * k)
            for (i in 1 until n) lineTo(st.pts[i * 2] * k, st.pts[i * 2 + 1] * k)
        }
        drawPath(path, c, style = PenStroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

private fun statusOf(c: DrawCard) = when {
    c.myTurn && c.state == "pick" -> "Your turn to draw"
    c.myTurn -> "Guess {0}'s drawing"
    c.state == "pick" -> "Waiting for {0} to draw"
    else -> "Waiting for {0} to guess"
}

// ---------------------------------------------------------------------------------------------- the list
@Composable
fun DrawHomeScreen() {
    val s = LocalApp.current; val p = pal
    var games by remember { mutableStateOf<List<DrawCard>?>(null) }
    var friends by remember { mutableStateOf<List<Friend>>(emptyList()) }
    LaunchedEffect(Unit) {
        while (isActive) {
            try { games = s.game.drawList(); friends = s.game.friends().filter { it.accepted } } catch (_: Exception) { if (games == null) games = emptyList() }
            delay(6000)
        }
    }
    var invites by remember { mutableStateOf<List<RoomInvite>>(emptyList()) }
    LaunchedEffect(Unit) { while (isActive) { invites = try { s.game.roomInvites() } catch (_: Exception) { invites }; delay(4000) } }
    Page(onRefresh = { games = s.game.drawList(); invites = s.game.roomInvites() }) {
        TopBar("Draw & Guess", "Draw it, they guess it, each in your own language")
        GameRules("draw")
        invites.filter { "room:${it.id}" !in s.inboxHidden }.forEach { inv ->
            CardBox(pad = 12.dp, border = p.gold) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CardAvatar(inv.from, 40.dp)
                    Column(Modifier.weight(1f)) { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) { Txt(inv.from.name, Modifier.weight(1f, fill = false), weight = FontWeight.Bold, lines = 1); LeagueTag(inv.from.league) }; Small("wants to draw live now", color = p.goldText) }
                    Btn("Join", kind = "cta", height = 40.dp) { s.roomInvite = null; s.launch { val r = s.game.roomJoin(inv.id); s.go(Route.LiveDraw(r.id)) } }
                    IconBtn("close", "Decline") {
                        val k = "room:${inv.id}"; s.inboxHidden.add(k)
                        s.withUndo(tr("Invite declined"), onUndo = { s.inboxHidden.remove(k) }) { s.game.roomDecline(inv.id); invites = s.game.roomInvites(); s.inboxHidden.remove(k) }
                    }
                }
            }
        }
        val list = games
        when {
            list == null -> Skeleton()
            list.isEmpty() -> Empty("pen", "Nothing drawn yet", "Pick a friend below. You draw one of three words, they guess it from the tiles. Get it right and you swap.")
            else -> list.filter { "draw:${it.id}" !in s.inboxHidden }.forEach { c ->
                CardBox(pad = 12.dp, border = if (c.myTurn) p.gold else null) {
                    Row(Modifier.press(label = c.friend.name) { s.go(Route.DrawGame(c.id)) }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CardAvatar(c.friend, 40.dp)
                        Column(Modifier.weight(1f)) {
                            Txt(c.friend.name, weight = FontWeight.Bold, lines = 1)
                            Small(tr(statusOf(c)).replace("{0}", c.friend.name), lines = 1, color = if (c.myTurn) p.goldText else p.muted)
                        }
                        if (c.streak > 0) Row(verticalAlignment = Alignment.CenterVertically) { Icon("flame", 16.dp, p.bad); Txt("${c.streak}", weight = FontWeight.Bold, raw = true) }
                        // remove the game (for both of you), with Undo
                        IconBtn("close", "Remove game") {
                            val k = "draw:${c.id}"; s.inboxHidden.add(k)
                            s.withUndo(tr("Game with {0} removed").replace("{0}", c.friend.name), onUndo = { s.inboxHidden.remove(k) }) {
                                s.game.drawEnd(c.id); games = s.game.drawList(); s.refreshInbox(); s.inboxHidden.remove(k)
                            }
                        }
                    }
                    Btn("Draw live now", Modifier.fillMaxWidth(), icon = "zap", height = 40.dp) { s.launch { val r = s.game.roomInvite(c.friend.id); s.go(Route.LiveDraw(r.id)) } }
                }
            }
        }
        val playing = list.orEmpty().map { it.friend.id }.toSet()
        val fresh = friends.filter { it.card.id !in playing }
        if (fresh.isNotEmpty()) {
            SectionHead("Start with a friend")
            fresh.forEach { f ->
                CardBox(pad = 12.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CardAvatar(f.card, 36.dp)
                        Txt(f.card.name, Modifier.weight(1f), weight = FontWeight.Bold, lines = 1)
                        Btn("Live", icon = "zap", height = 40.dp) { s.launch { val r = s.game.roomInvite(f.card.id); s.go(Route.LiveDraw(r.id)) } }
                        Btn("Draw", kind = "cta", icon = "pen", height = 40.dp) { s.launch { val c = s.game.drawOpen(f.card.id); s.go(Route.DrawGame(c.id)) } }
                    }
                }
            }
        } else if (friends.isEmpty() && list != null) Small("Draw & Guess is for friends. Add someone on the Friends tab first.")
        PackPicker()
    }
}

/** which words you get to draw: everything, or one themed pack */
@Composable
private fun PackPicker() {
    val s = LocalApp.current; val ctx = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("draw", android.content.Context.MODE_PRIVATE) }
    var pack by remember { mutableStateOf(prefs.getString("pack", "") ?: "") }
    SectionHead("Words you draw")
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("" to "All words", "everyday" to "Everyday", "food" to "Food", "animals" to "Animals", "india" to "India", "fun" to "Fun stuff").forEach { (k, n) ->
            Chip(n, active = pack == k) {
                pack = k; prefs.edit().putString("pack", k).apply()
                s.launch { s.game.setDrawPack(k) }
            }
        }
    }
    Small("New word offers come from this pack.")
}

// ---------------------------------------------------------------------------------------------- one game
@Composable
fun DrawGameScreen(id: String) {
    val s = LocalApp.current
    var card by remember { mutableStateOf<DrawCard?>(null) }
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(id, tick) {
        while (isActive) {
            try { card = s.game.drawList().firstOrNull { it.id == id } ?: card } catch (_: Exception) { }
            if (card?.myTurn == true) break          // nothing to wait for while it's my move
            delay(5000)
        }
    }
    val c = card ?: run { Page { TopBar("Draw & Guess"); Skeleton() }; return }
    when {
        c.myTurn && c.iDraw -> DrawTurnView(c) { card = it; tick++ }
        c.myTurn -> GuessView(c) { card = it; tick++ }
        else -> WaitView(c)
    }
}

@Composable
private fun StreakLine(c: DrawCard) {
    val p = pal
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon("flame", 18.dp, if (c.streak > 0) p.bad else p.muted)
        Txt(tr("Streak {0}").replace("{0}", "${c.streak}"), weight = FontWeight.Bold, raw = true)
        Small(tr("best {0}").replace("{0}", "${c.best}"))
    }
}

@Composable
private fun WaitView(c: DrawCard) {
    val p = pal
    Page {
        TopBar("Draw & Guess", c.friend.name)
        CardBox {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CardAvatar(c.friend, 52.dp)
                Column(Modifier.weight(1f)) { SerifTxt(tr(statusOf(c)).replace("{0}", c.friend.name), size = 20.sp, raw = true); StreakLine(c) }
            }
            HandTxt("we'll tell you when it's your turn", color = p.muted)
        }
        c.last?.let { l ->
            CardBox(pad = 12.dp) {
                val text = when {
                    l.result == "solved" && l.byMe -> tr("{0} guessed your drawing: {1}")
                    l.result == "solved" -> tr("You guessed it: {1}")
                    l.result == "passed" && l.byMe -> tr("{0} gave up on your drawing: {1}")
                    l.result == "passed" -> tr("You gave up on: {1}")
                    else -> tr("That drawing was skipped")
                }.replace("{0}", c.friend.name).replace("{1}", l.word)
                Txt(text, raw = true)
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------- drawing
@Composable
private fun DrawTurnView(c: DrawCard, done: (DrawCard) -> Unit) {
    val s = LocalApp.current; val p = pal
    var offer by remember { mutableStateOf<List<DrawWord>?>(null) }
    var word by remember { mutableStateOf<DrawWord?>(null) }
    LaunchedEffect(c.id) { try { offer = s.game.drawOffer(c.id) } catch (e: Exception) { s.toast(s.errorText(e)) } }
    val w = word
    if (w == null) {
        Page {
            TopBar("Your turn to draw", c.friend.name)
            StreakLine(c)
            c.last?.takeIf { it.result == "solved" && !it.byMe }?.let { HandTxt(tr("You guessed {0}! Now you draw.").replace("{0}", it.word), raw = true, color = p.goldText) }
            SerifTxt("Pick a word", size = 22.sp)
            val o = offer
            if (o == null) Skeleton()
            else o.forEach { ow ->
                val pts = 10 * ow.level
                Btn(ow.word, Modifier.fillMaxWidth().testTag("word${ow.level}"), sub = tr(listOf("easy", "medium", "hard")[(ow.level - 1).coerceIn(0, 2)]) + " · +$pts XP",
                    kind = if (ow.level == 2) "cta" else "plain") { word = ow }
            }
            Small(tr("Only {0} sees your drawing. They guess it in their own language.").replace("{0}", c.friend.name))
        }
        return
    }
    val strokes = remember { mutableStateListOf<Stroke>() }
    val cur = remember { mutableStateListOf<Int>() }
    var ink by remember { mutableStateOf(INKS[0]) }
    var width by remember { mutableIntStateOf(WIDTHS[1]) }
    var sending by remember { mutableStateOf(false) }
    val inkNow by rememberUpdatedState(ink); val widthNow by rememberUpdatedState(width)
    Page(scroll = false) {
        TopBar(tr("Draw: {0}").replace("{0}", w.word), tr("for {0}").replace("{0}", c.friend.name))
        val shape = RoundedCornerShape(18.dp)
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(shape).background(BOARD).border(OUTLINE, p.line2, shape).testTag("board")) {
            Canvas(Modifier.fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures { o -> val x = (o.x / size.width * 1000).roundToInt(); val y = (o.y / size.height * 1000).roundToInt()
                        strokes.add(Stroke(inkNow, widthNow, listOf(x, y, x, y))) }
                }
                .pointerInput(Unit) {
                    fun add(o: Offset) {
                        val x = (o.x / size.width * 1000).roundToInt().coerceIn(0, 1000); val y = (o.y / size.height * 1000).roundToInt().coerceIn(0, 1000)
                        if (cur.size >= 2 && hypot((x - cur[cur.size - 2]).toFloat(), (y - cur[cur.size - 1]).toFloat()) < 4f) return
                        cur.add(x); cur.add(y)
                    }
                    detectDragGestures(
                        onDragStart = { o -> cur.clear(); add(o) },
                        onDrag = { ch, _ -> ch.consume(); add(ch.position) },
                        onDragEnd = { if (cur.size >= 2) strokes.add(Stroke(inkNow, widthNow, cur.toList())); cur.clear() },
                        onDragCancel = { cur.clear() },
                    )
                }) {
                paint(strokes)
                if (cur.size >= 2) paint(listOf(Stroke(ink, width, cur.toList())))
            }
            if (strokes.isEmpty() && cur.isEmpty()) HandTxt("draw here", Modifier.align(Alignment.Center), 24.sp, p.muted.copy(alpha = 0.6f))
        }
        // inks (the last one is the eraser) and pen sizes
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            INKS.forEach { h ->
                val on = h == ink
                Box(Modifier.size(if (on) 34.dp else 28.dp).press(label = if (h == INKS.last()) "Eraser" else "Colour") { ink = h }.clip(CircleShape).background(col(h))
                    .border(if (on) 3.dp else OUTLINE, p.outline, CircleShape), contentAlignment = Alignment.Center) {
                    if (h == INKS.last()) Icon("close", 14.dp, PAPER_INK)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            WIDTHS.forEachIndexed { i, wd ->
                val on = wd == width; val sh = RoundedCornerShape(12.dp)
                Box(Modifier.size(44.dp).press(label = listOf("Thin pen", "Medium pen", "Thick pen")[i]) { width = wd }.clip(sh).background(if (on) p.s2 else p.s1)
                    .border(if (on) 2.dp else OUTLINE, p.outline, sh), contentAlignment = Alignment.Center) {
                    Box(Modifier.size((6 + i * 7).dp).clip(CircleShape).background(col(ink).let { if (ink == INKS.last()) p.muted else it }))
                }
            }
            Spacer(Modifier.weight(1f))
            IconBtn("undo", "Undo") { if (strokes.isNotEmpty()) strokes.removeAt(strokes.size - 1) }
            Btn("Clear", kind = "ghost", height = 44.dp) { strokes.clear() }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Btn("Other word", Modifier.weight(1f)) { word = null; strokes.clear() }
            Btn(tr("Send to {0}").replace("{0}", c.friend.name), Modifier.weight(1.4f), kind = "cta", icon = "send", busy = sending, enabled = strokes.isNotEmpty()) {
                sending = true
                s.launch {
                    try { val r = s.game.drawSend(c.id, w.id, strokes.toList()); Sfx.play("badge"); s.toast(tr("Sent! {0} will guess it").replace("{0}", c.friend.name)); done(r) }
                    finally { sending = false }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------- guessing
@Composable
private fun GuessView(c: DrawCard, done: (DrawCard) -> Unit) {
    val s = LocalApp.current; val p = pal; val scope = rememberCoroutineScope(); val ctx = androidx.compose.ui.platform.LocalContext.current
    var turn by remember { mutableStateOf<DrawTurn?>(null) }
    LaunchedEffect(c.id) { try { turn = s.game.drawTurn(c.id) } catch (e: Exception) { s.toast(s.errorText(e)) } }
    val t = turn ?: run { Page { TopBar("Guess the drawing", c.friend.name); Skeleton() }; return }

    val total = remember(t.id) { t.strokes.sumOf { it.pts.size / 2 } }
    val progress = remember(t.id) { Animatable(0f) }
    var replays by remember { mutableIntStateOf(0) }
    val reduce = LocalReduceMotion.current
    LaunchedEffect(t.id, replays) {
        progress.snapTo(0f)
        val ms = if (reduce) 0 else (total * 14).coerceIn(1500, 9000)
        progress.animateTo(total.toFloat(), tween(ms, easing = LinearEasing))
    }
    var picked by remember(t.id) { mutableStateOf(listOf<Int>()) }
    var wrong by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var solved by remember { mutableStateOf<DrawGuess?>(null) }
    val shake by animateFloatAsState(if (wrong % 2 == 1) 1f else 0f, keyframes { durationMillis = 380; 0f at 0; 1f at 70; -1f at 150; 1f at 230; 0f at 380 }, label = "shake")

    fun submit(guess: String) {
        busy = true
        scope.launch {
            try {
                val r = s.game.drawGuess(c.id, guess)
                if (r.right) { solved = r; Sfx.play("win"); Sfx.buzz("medium") }
                else { Sfx.play("wrong"); Sfx.buzz("light"); wrong++; delay(450); picked = emptyList(); wrong++ }
            } catch (e: Exception) { s.toast(s.errorText(e)) } finally { busy = false }
        }
    }

    Page {
        TopBar("Guess the drawing", tr("by {0}").replace("{0}", t.from.name), right = { IconBtn("flag", "Report drawing") { s.sheet = { ReportSheet(c, done) } } })
        val shape = RoundedCornerShape(18.dp)
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(shape).background(BOARD).border(OUTLINE, p.line2, shape)) {
            Canvas(Modifier.fillMaxSize()) { paint(t.strokes, progress.value.toInt()) }
            Row(Modifier.align(Alignment.BottomEnd).padding(8.dp)) { IconBtn("repeat", "Watch again") { replays++ } }
        }
        val r = solved
        if (r != null) {
            CardBox(border = p.good) {
                HandTxt("you got it!", size = 24.sp, color = p.good)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SerifTxt(r.word ?: "", Modifier.weight(1f), size = 28.sp, raw = true, heavy = true)
                    IconBtn("download", "Save drawing") { if (SaveDrawing.save(ctx, t.strokes, r.word)) s.toast("Saved to your photos") }
                }
                Small(tr("+{0} XP for you and {1} · streak {2}").replace("{0}", "${r.xp}").replace("{1}", c.friend.name).replace("{2}", "${r.game?.streak ?: 0}"))
                Btn("Your turn to draw", Modifier.fillMaxWidth(), kind = "cta", icon = "pen") { r.game?.let(done) }
            }
            return@Page
        }
        // the answer slots: tap one to take that tile back
        Row(Modifier.fillMaxWidth().graphicsLayer { translationX = shake * 14.dp.toPx() }, horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
            repeat(t.size) { i ->
                val tile = picked.getOrNull(i); val sh = RoundedCornerShape(10.dp)
                Box(Modifier.widthIn(min = 34.dp).height(44.dp).press(enabled = tile != null && !busy, label = "Slot ${i + 1}") { picked = picked.filterIndexed { j, _ -> j != i } }
                    .clip(sh).background(if (tile != null) p.s1 else p.bg).then(if (tile != null) Modifier.border(OUTLINE, p.line2, sh) else Modifier.dashedBorder(p.muted, 10.dp))
                    .padding(horizontal = 6.dp), contentAlignment = Alignment.Center) {
                    if (tile != null) SerifTxt(t.tiles[tile], size = 20.sp, raw = true, heavy = true)
                }
            }
        }
        // the tiles
        t.tiles.indices.chunked(6).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
                row.forEach { i ->
                    val used = i in picked; val sh = RoundedCornerShape(12.dp)
                    PressBox(Modifier.weight(1f).testTag("tile$i"), t.tiles[i], !used && !busy && picked.size < t.size, LIP, sh, if (used) p.bg else p.outline, {
                        val next = picked + i; picked = next
                        if (next.size == t.size) submit(next.joinToString("") { t.tiles[it] })
                    }) {
                        Box(Modifier.height(48.dp).clip(sh).background(if (used) p.bg else p.s1).border(if (used) OUTLINE else 2.dp, if (used) p.line else p.outline, sh),
                            contentAlignment = Alignment.Center) {
                            if (!used) SerifTxt(t.tiles[i], size = 20.sp, raw = true, heavy = true)
                        }
                    }
                }
                repeat(6 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        if (t.tries > 0 || wrong > 0) Small(tr("Tries: {0}").replace("{0}", "${t.tries + wrong / 2}"), Modifier.fillMaxWidth(), align = androidx.compose.ui.text.style.TextAlign.Center)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Btn("Clear", Modifier.weight(1f), kind = "ghost") { picked = emptyList() }
            Btn("Give up", Modifier.weight(1f)) {
                s.launch { val (word, g) = s.game.drawPass(c.id); s.toast(tr("It was: {0}").replace("{0}", word)); done(g) }
            }
        }
        StreakLine(c)
    }
}

@Composable
private fun ReportSheet(c: DrawCard, done: (DrawCard) -> Unit) {
    val s = LocalApp.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        H2("Report this drawing?")
        Small("It goes to the Two Minds team, and you skip it without losing your streak.")
        Btn("Report", Modifier.fillMaxWidth(), kind = "danger") { s.sheet = null; s.launch { done(s.game.drawReport(c.id, false)); s.toast("Thanks, we'll take a look") } }
        Btn(tr("Report and block {0}").replace("{0}", c.friend.name), Modifier.fillMaxWidth(), kind = "danger") {
            s.sheet = null; s.launch { s.game.drawReport(c.id, true); s.toast("Thanks, we'll take a look"); s.back() }
        }
        Btn("Cancel", Modifier.fillMaxWidth(), kind = "ghost") { s.sheet = null }
    }
}
