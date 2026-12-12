package io.github.dante3750.twominds.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.dante3750.twominds.LocalApp
import androidx.compose.ui.platform.LocalContext
import io.github.dante3750.twominds.data.*
import io.github.dante3750.twominds.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.hypot
import kotlin.math.roundToInt

private fun strokeJson(st: Stroke) = JSONObject().put("c", st.color).put("w", st.width).put("p", JSONArray(st.pts))
private fun strokeOf(o: JSONObject): Stroke { val p = o.optJSONArray("p"); return Stroke(o.optString("c", "#0F1419"), o.optInt("w", 10), if (p == null) emptyList() else (0 until p.length()).map { p.optInt(it) }) }

/**
 * Live Draw & Guess: both of you in one room. The drawer's lines go to the other phone over a Realtime channel as they're
 * drawn (and are saved to the server about once a second, as a fallback). The guesser sends guesses like chat messages.
 */
@Composable
fun LiveDrawScreen(id: String) {
    val s = LocalApp.current; val p = pal; val scope = rememberCoroutineScope()
    var room by remember { mutableStateOf<Room?>(null) }
    val strokes = remember { mutableStateListOf<Stroke>() }       // drawer: mine · guesser: what has arrived
    val cur = remember { mutableStateListOf<Int>() }               // drawer: the line under my finger
    var liveLine by remember { mutableStateOf<Stroke?>(null) }     // guesser: the line being drawn right now
    var liveRound by remember { mutableIntStateOf(-1) }            // the round realtime lines arrived in (then the saved copy isn't needed)
    var shownRound by remember { mutableIntStateOf(-1) }
    var dirty by remember { mutableStateOf(false) }
    var deadline by remember { mutableStateOf(0L) }
    val roundNow by rememberUpdatedState(room?.round ?: 0)
    val iDrawNow by rememberUpdatedState(room?.iDraw == true)

    var pokeN by remember { mutableIntStateOf(0) }     // the other phone changed something (a guess, a new round): fetch now
    val chan = remember(id) {
        LiveChannel(s.api, "draw-$id") { ev, b ->
            if (ev == "poke") { pokeN++; return@LiveChannel }
            if (!iDrawNow && b.optInt("r") == roundNow) when (ev) {
                "set" -> { val a = b.optJSONArray("s") ?: JSONArray(); strokes.clear(); strokes.addAll((0 until a.length()).map { strokeOf(a.getJSONObject(it)) }); liveLine = null; liveRound = roundNow }
                "cur" -> { liveLine = strokeOf(b); liveRound = roundNow }
            }
        }
    }
    DisposableEffect(id) { chan.open(); onDispose { chan.close() } }

    fun show(r: Room) {
        if (r.round != shownRound) { shownRound = r.round; strokes.clear(); cur.clear(); liveLine = null; dirty = false }
        if (r.leftMs != null) deadline = System.currentTimeMillis() + r.leftMs
        // no live lines this round (socket down or blocked): use the copy saved on the server
        if (!r.iDraw && r.strokes != null && liveRound != r.round) { strokes.clear(); strokes.addAll(r.strokes); liveLine = null }
        room = r
    }
    LaunchedEffect(pokeN) { if (pokeN > 0) try { show(s.game.roomState(id)) } catch (_: Exception) { } }
    LaunchedEffect(id) {
        while (isActive) {
            try { show(s.game.roomState(id)) } catch (e: Exception) { if (room == null) s.toast(s.errorText(e)) }
            if (room?.state == "over") break
            delay(1000)
        }
    }
    // the drawer saves the whole drawing about once a second
    LaunchedEffect(id) {
        while (isActive) {
            delay(1000)
            val r = room
            if (dirty && r != null && r.iDraw && r.state == "drawing") { dirty = false; try { s.game.roomStrokes(id, strokes.toList()) } catch (_: Exception) { dirty = true } }
        }
    }
    var secs by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (isActive) { secs = (((deadline - System.currentTimeMillis()).coerceAtLeast(0) + 999) / 1000).toInt(); delay(250) } }

    val r = room ?: run { Page { TopBar("Draw live"); Skeleton() }; return }
    fun sendAll() { chan.send("set", JSONObject().put("r", r.round).put("s", JSONArray().apply { strokes.forEach { put(strokeJson(it)) } })); dirty = true }

    Page(scroll = false) {
        TopBar(when (r.state) { "lobby" -> "Draw live"; "pick" -> if (r.iDraw) "Pick a word" else "Get ready"; "drawing" -> if (r.iDraw) tr("Draw: {0}").replace("{0}", r.word ?: "") else "Guess it!"; else -> "Draw live" },
            tr("You {0} · {1} {2}").replace("{0}", "${r.mePts}").replace("{1}", r.friend.name).replace("{2}", "${r.friendPts}"),
            right = {
                if (r.state != "over") IconBtn("close", "Leave") { s.launch { s.game.roomLeave(id) }; s.back() }
                if (r.state == "drawing") Box(Modifier.clip(RoundedCornerShape(999.dp)).background(if (secs <= 10) p.bad else p.ink).padding(horizontal = 12.dp, vertical = 6.dp)) {
                    Txt("${secs}s", size = 15.sp, weight = FontWeight.Bold, color = if (secs <= 10) Color.White else p.bg, raw = true)
                }
            })
        when (r.state) {
            "lobby" -> Column(Modifier.fillMaxWidth().padding(top = 40.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Avatar(r.friend.name, r.friend.color, 88.dp, r.friend.frame)
                H2(tr("Waiting for {0} to join…").replace("{0}", r.friend.name), align = TextAlign.Center)
                Small("We sent them an invite. Keep this open.", align = TextAlign.Center)
                Btn("Cancel", Modifier.fillMaxWidth()) { s.launch { s.game.roomLeave(id) }; s.back() }
            }
            "pick" -> if (r.iDraw) PickWords(id) { show(it); chan.send("poke", JSONObject()) }
                else Column(Modifier.fillMaxWidth().padding(top = 40.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Avatar(r.friend.name, r.friend.color, 72.dp, r.friend.frame)
                    H2(tr("{0} is picking a word…").replace("{0}", r.friend.name), align = TextAlign.Center)
                    Small("Get ready to guess. Type as many guesses as you like.", align = TextAlign.Center)
                }
            "over" -> { Empty("pen", "This room is closed", tr("{0} left, or the game ended.").replace("{0}", r.friend.name)); Btn("Back", Modifier.fillMaxWidth()) { s.back() } }
            else -> {
                // the board
                val shape = RoundedCornerShape(16.dp)
                var ink by remember { mutableStateOf(INKS[0]) }; var width by remember { mutableIntStateOf(WIDTHS[1]) }
                val inkU by rememberUpdatedState(ink); val widthU by rememberUpdatedState(width)
                val canDraw = r.iDraw && r.state == "drawing"
                var lastSent by remember { mutableStateOf(0L) }
                Box(Modifier.weight(1f, fill = false).aspectRatio(1f, matchHeightConstraintsFirst = true).align(Alignment.CenterHorizontally)
                    .clip(shape).background(BOARD).border(OUTLINE, p.line2, shape).testTag("board")) {
                    Canvas(Modifier.fillMaxSize()
                        .then(if (!canDraw) Modifier else Modifier.pointerInput(r.round) {
                            detectTapGestures { o -> val x = (o.x / size.width * 1000).roundToInt(); val y = (o.y / size.height * 1000).roundToInt()
                                strokes.add(Stroke(inkU, widthU, listOf(x, y, x, y))); sendAll() }
                        }.pointerInput(r.round) {
                            fun add(o: Offset) {
                                val x = (o.x / size.width * 1000).roundToInt().coerceIn(0, 1000); val y = (o.y / size.height * 1000).roundToInt().coerceIn(0, 1000)
                                if (cur.size >= 2 && hypot((x - cur[cur.size - 2]).toFloat(), (y - cur[cur.size - 1]).toFloat()) < 4f) return
                                cur.add(x); cur.add(y)
                                val now = System.currentTimeMillis()
                                if (now - lastSent > 50) { lastSent = now; chan.send("cur", strokeJson(Stroke(inkU, widthU, cur.toList())).put("r", roundNow)) }
                            }
                            detectDragGestures(onDragStart = { o -> cur.clear(); add(o) }, onDrag = { ch, _ -> ch.consume(); add(ch.position) },
                                onDragEnd = { if (cur.size >= 2) strokes.add(Stroke(inkU, widthU, cur.toList())); cur.clear(); sendAll() }, onDragCancel = { cur.clear() })
                        })) {
                        paint(strokes)
                        if (cur.size >= 2) paint(listOf(Stroke(ink, width, cur.toList())))
                        liveLine?.let { if (!r.iDraw) paint(listOf(it)) }
                    }
                    if (r.iDraw && r.state == "drawing" && strokes.isEmpty() && cur.isEmpty()) HandTxt("draw here", Modifier.align(Alignment.Center), 24.sp, p.muted)
                    if (!r.iDraw && strokes.isEmpty() && liveLine == null && r.state == "drawing") HandTxt(tr("{0} is drawing…").replace("{0}", r.friend.name), Modifier.align(Alignment.Center), 22.sp, p.muted, raw = true)
                }
                if (canDraw) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        INKS.forEach { h ->
                            val on = h == ink
                            Box(Modifier.size(if (on) 30.dp else 24.dp).press(label = if (h == INKS.last()) "Eraser" else "Colour") { ink = h }.clip(CircleShape).background(col(h))
                                .border(if (on) 2.dp else OUTLINE, if (on) p.ink else p.line2, CircleShape), contentAlignment = Alignment.Center) {
                                if (h == INKS.last()) Icon("close", 12.dp, p.muted)
                            }
                        }
                        WIDTHS.forEachIndexed { i, wd ->
                            Box(Modifier.size(30.dp).press(label = listOf("Thin pen", "Medium pen", "Thick pen")[i]) { width = wd }.clip(CircleShape).background(if (wd == width) p.s3 else Color.Transparent),
                                contentAlignment = Alignment.Center) { Box(Modifier.size((5 + i * 5).dp).clip(CircleShape).background(p.ink)) }
                        }
                        IconBtn("undo", "Undo") { if (strokes.isNotEmpty()) { strokes.removeAt(strokes.size - 1); sendAll() } }
                    }
                }
                // the word: blanks while guessing, the answer once it's over
                if (!r.iDraw && r.state == "drawing") Txt((if (r.hint.size == r.size) r.hint.map { it.ifEmpty { "_" } } else List(r.size) { "_" }).joinToString(" "), Modifier.fillMaxWidth(), 22.sp, FontWeight.Bold, p.ink, align = TextAlign.Center, raw = true, spacing = 2.sp)
                if (r.state == "reveal") RevealCard(r, if (r.iDraw) strokes.toList() else (r.strokes ?: strokes.toList())) { s.launch { show(s.game.roomNext(id)); chan.send("poke", JSONObject()) } }
                else Chat(r, Modifier.weight(1f, fill = false))
                if (!r.iDraw && r.state == "drawing") GuessBox { text -> scope.launch { try { show(s.game.roomGuess(id, text)); chan.send("poke", JSONObject()) } catch (e: Exception) { s.toast(s.errorText(e)) } } }
            }
        }
    }
}

@Composable
private fun PickWords(id: String, picked: (Room) -> Unit) {
    val s = LocalApp.current
    var offer by remember { mutableStateOf<List<DrawWord>?>(null) }
    LaunchedEffect(id) { try { offer = s.game.roomOffer(id) } catch (e: Exception) { s.toast(s.errorText(e)) } }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Small("You have 80 seconds. The faster they guess, the more you both score.")
        val o = offer
        if (o == null) Skeleton()
        else o.forEach { w ->
            Btn(w.word, Modifier.fillMaxWidth().testTag("word${w.level}"), sub = tr(listOf("easy", "medium", "hard")[(w.level - 1).coerceIn(0, 2)]), kind = if (w.level == 2) "cta" else "plain") {
                s.launch { picked(s.game.roomPick(id, w.id)) }
            }
        }
    }
}

@Composable
private fun RevealCard(r: Room, drawing: List<Stroke>, next: () -> Unit) {
    val p = pal; val s = LocalApp.current; val ctx = LocalContext.current
    CardBox(border = if (r.solvedMs != null) p.good else null) {
        val secs = ((r.solvedMs ?: 0) + 999) / 1000
        Txt(when {
            r.solvedMs == null -> tr("Time's up!")
            r.iDraw -> tr("{0} got it in {1}s!").replace("{0}", r.friend.name).replace("{1}", "$secs")
            else -> tr("You got it in {1}s!").replace("{1}", "$secs")
        }, size = 15.sp, weight = FontWeight.SemiBold, color = if (r.solvedMs != null) p.good else p.muted, raw = true)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Txt(r.word ?: "", Modifier.weight(1f), size = 28.sp, weight = FontWeight.ExtraBold, raw = true, spacing = (-0.5).sp)
            if (drawing.isNotEmpty()) IconBtn("download", "Save drawing") { if (SaveDrawing.save(ctx, drawing, r.word)) s.toast("Saved to your photos") }
        }
        Btn(if (r.iDraw) tr("Next: {0} draws").replace("{0}", r.friend.name) else "Next: your turn to draw", Modifier.fillMaxWidth(), kind = "cta", onClick = next)
    }
}

@Composable
private fun Chat(r: Room, modifier: Modifier) {
    val p = pal; val list = rememberLazyListState()
    LaunchedEffect(r.chat.size) { if (r.chat.isNotEmpty()) list.animateScrollToItem(r.chat.size - 1) }
    if (r.chat.isEmpty()) { Small(if (r.iDraw) tr("{0}'s guesses show up here").replace("{0}", r.friend.name) else "Type a guess below. Keep trying until you get it.", Modifier.fillMaxWidth(), align = TextAlign.Center); return }
    LazyColumn(modifier.fillMaxWidth().heightIn(max = 150.dp), state = list, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items(r.chat, key = { it.id }) { c ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = if (c.mine) Arrangement.End else Arrangement.Start) {
                val bg = when { c.right -> p.good; c.mine -> p.gold; else -> p.s3 }
                Box(Modifier.widthIn(max = 260.dp).clip(RoundedCornerShape(18.dp)).background(bg).padding(horizontal = 14.dp, vertical = 8.dp)) {
                    Txt(if (c.right) tr("✓ got it!") else c.body ?: "", size = 15.sp, color = if (c.right || c.mine) Color.White else p.ink, raw = true)
                }
            }
        }
    }
}

@Composable
private fun GuessBox(send: (String) -> Unit) {
    val p = pal; var text by remember { mutableStateOf("") }
    fun go() { val t = text.trim(); if (t.isNotEmpty()) { send(t); text = "" } }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Field(text, { if (it.length <= 60) text = it }, "Type your guess", Modifier.weight(1f), onDone = { go() }, tag = "guess", keepFocus = true)
        Box(Modifier.size(46.dp).press(label = "Send guess") { go() }.clip(CircleShape).background(if (text.isBlank()) p.s3 else p.gold), contentAlignment = Alignment.Center) {
            Icon("send", 20.dp, if (text.isBlank()) p.muted else Color.White, 2f)
        }
    }
}
