package io.github.dante3750.twominds.screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.dante3750.twominds.LocalApp
import io.github.dante3750.twominds.Route
import io.github.dante3750.twominds.data.*
import io.github.dante3750.twominds.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private data class Opp(val name: String, val color: String, val frame: String?, val lv: Int, val id: String?, val kind: String)

/**
 * One match, any mode. The server serves each round (starting its clock), scores every answer and tells us
 * where the right answer and the other side's pick are on screen.
 */
@Composable
fun PlayScreen(match: Match) {
    val s = LocalApp.current; val me = s.me; val t = s.topic(match.topic); val color = hex(t.color); val T = match.timeMs
    val live = match.mode == "live" || match.mode == "quick"
    val oppPlayer = match.players.firstOrNull { it.card.id != me && (match.mode != "challenge" || it.card.id == match.host) }
    val opp = when {
        match.bot?.replay == true -> Opp(match.bot.name, match.bot.color ?: "#9aa3d1", match.bot.frame, overallLevel(match.bot.xp).lv, null, "replay")
        match.bot != null -> Opp(match.bot.name, "#9aa3d1", null, match.bot.lv, null, "bot")
        oppPlayer != null && (match.mode != "challenge" || match.host != me) -> Opp(oppPlayer.card.name, oppPlayer.card.color, oppPlayer.card.frame, overallLevel(oppPlayer.card.xp).lv, oppPlayer.card.id, if (match.mode == "challenge") "ghost" else "player")
        else -> Opp(if (match.mode == "daily") "Everyone" else "Anyone", "#8b92bf", null, 0, null, "none")
    }
    val myName = s.profile?.card?.name ?: "You"; val myColor = s.profile?.card?.color ?: "#ff6b5a"; val myFrame = s.profile?.card?.frame
    val myLv = overallLevel(s.profile?.card?.xp ?: 0).lv

    var phase by remember { mutableStateOf("intro") }          // intro, question, reveal, finishing
    var round by remember { mutableIntStateOf(0) }
    var q by remember { mutableStateOf<Round?>(null) }
    var pick by remember { mutableStateOf<Int?>(null) }
    var ans by remember { mutableStateOf<Answer?>(null) }
    var myScore by remember { mutableIntStateOf(0) }
    var oppScore by remember { mutableIntStateOf(0) }
    val log = remember { mutableStateListOf<Pair<Int, Int?>>() }
    var left by remember { mutableIntStateOf(T) }
    var started by remember { mutableLongStateOf(0L) }
    var showOptions by remember { mutableStateOf(false) }
    var oppAnswered by remember { mutableStateOf(false) }
    var rec by remember { mutableStateOf("") }
    var quitArm by remember { mutableStateOf(false) }
    var answering by remember { mutableStateOf(false) }
    var gain by remember { mutableIntStateOf(0) }; var gainKey by remember { mutableIntStateOf(0) }
    var inRow by remember { mutableIntStateOf(0) }
    var fiftyUsed by remember { mutableStateOf(false) }          // one 50-50 per match
    var hidden by remember { mutableStateOf(emptySet<Int>()) }   // the two answers it hid this round
    var fact by remember { mutableStateOf<String?>(null) }        // "did you know", after answering
    // emoji reactions with a real opponent: theirs float up on their side, mine on mine
    val canReact = live && opp.kind == "player"
    var floatEmoji by remember { mutableStateOf<Pair<String, Boolean>?>(null) }   // emoji, mine?
    var floatKey by remember { mutableIntStateOf(0) }
    LaunchedEffect(match.id, canReact) {
        if (!canReact) return@LaunchedEffect
        var after = 0L
        while (isActive) {
            try { s.game.reactions(match.id, after).forEach { (id, e) -> after = maxOf(after, id); floatEmoji = e to false; floatKey++; Sfx.buzz("light") } } catch (_: Exception) { }
            delay(1500)
        }
    }
    val scope = rememberCoroutineScope()

    // leaving: back once warns, twice quits (the server counts unanswered rounds as no answer)
    var lastBack by remember { mutableLongStateOf(0L) }
    fun quit() { s.backGuard = null; s.launch { s.game.leave(match.id) }; s.resetTo(Route.Home) }
    DisposableEffect(Unit) {
        s.backGuard = { if (System.currentTimeMillis() - lastBack < 2500) quit() else { lastBack = System.currentTimeMillis(); s.toast("Press back again to quit") }; true }
        onDispose { s.backGuard = null }
    }
    LaunchedEffect(Unit) { if (opp.id != null) try { val (w, l, d) = s.game.h2h(opp.id); rec = if (w + l + d == 0) "First match" else if (w > l) "You lead $w–$l" else if (l > w) "${opp.name} leads $l–$w" else "Level at $w–$l" } catch (_: Exception) { } }

    suspend fun loadRound(r: Int) {
        pick = null; ans = null; oppAnswered = false; answering = false; showOptions = false; started = 0L; hidden = emptySet(); fact = null
        var data: Round? = null
        repeat(3) { if (data == null) try { data = s.game.round(match.id, r) } catch (e: Exception) { if (it == 2) s.toast(s.errorText(e)) else delay(800) } }
        val d = data ?: return
        q = d; round = r; left = T; phase = "question"
        delay(1100)                                    // a moment to read before the options and the clock
        showOptions = true; started = System.currentTimeMillis()
    }

    fun finish() = scope.launch {
        phase = "finishing"
        try { s.game.finish(match.id) } catch (_: Exception) { }
        s.backGuard = null
        s.replace(Route.Results(match.id))
    }

    fun reveal(a: Answer) {
        ans = a; phase = "reveal"
        val right = a.you.option == a.right
        Sfx.play(if (right) "right" else "wrong"); Sfx.buzz(if (right) "success" else "error")
        myScore = a.total; oppScore += a.opp?.points ?: 0
        if (right && a.you.points > 0) { gain = a.you.points; gainKey++; inRow++ } else inRow = 0
        log.add(a.you.points to a.opp?.points)
        scope.launch {
            // a fact about the question, when we have one, gets a little longer on screen
            val t0 = System.currentTimeMillis()
            val f = try { s.game.fact(match.id, round) } catch (_: Exception) { null }
            fact = f
            delay(maxOf(0L, (if (f != null) 3800L else 1900L) - (System.currentTimeMillis() - t0)))
            if (round >= ROUNDS - 1) finish() else loadRound(round + 1)
        }
    }

    fun submit(option: Int) {
        if (answering || started == 0L) return
        answering = true
        val ms = minOf(T.toLong(), System.currentTimeMillis() - started).toInt(); started = 0L
        pick = option; if (option >= 0) Sfx.buzz()
        val r = round
        scope.launch {
            var a: Answer? = null
            repeat(3) { if (a == null) try { a = s.game.answer(match.id, r, option, ms) } catch (e: Exception) { if (it == 2) s.toast(s.errorText(e)) else delay(600) } }
            var res = a ?: return@launch
            if (live && res.opp == null) {
                // the other phone hasn't answered yet: they still have the rest of their own clock
                val until = System.currentTimeMillis() + maxOf(2000, T - ms + 6000)
                var o: Pick? = null
                while (o == null && System.currentTimeMillis() < until && isActive) { try { o = s.game.roundResult(match.id, r) } catch (_: Exception) { }; if (o == null) delay(700) }
                res = res.copy(opp = o ?: Pick(-1, T, 0))
            }
            reveal(res)
        }
    }

    // intro, then round 1
    LaunchedEffect(Unit) { Sfx.play("vs"); Sfx.buzz("medium"); delay(2300); loadRound(0) }
    // clock + time-out
    LaunchedEffect(phase, round, started) {
        if (phase != "question" || started == 0L) return@LaunchedEffect
        var lastSec = -1
        while (isActive && started != 0L) {
            val l = maxOf(0, T - (System.currentTimeMillis() - started).toInt()); left = l
            val sec = (l + 999) / 1000
            if (sec != lastSec) { if (sec in 1..3) Sfx.play("tick"); lastSec = sec }
            if (q?.ghostMs != null && T - l >= q!!.ghostMs!!) oppAnswered = true
            if (l <= 0) { submit(-1); break }
            delay(80)
        }
    }
    // live: watch for the other player answering this round (for the "answered" tag)
    LaunchedEffect(round, phase) {
        if (!live || phase != "question") return@LaunchedEffect
        val r = round
        while (isActive && !oppAnswered && phase == "question" && round == r) { delay(1200); try { if (s.game.oppAnswered(match.id, r)) oppAnswered = true } catch (_: Exception) { } }
    }

    if (phase == "intro") { VsIntro(match, opp, rec, t.name, t.icon, color, myName, myColor, myFrame, myLv); return }

    val p = pal
    Box(Modifier.fillMaxSize()) {
        GameBackground(color)
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars).padding(horizontal = 20.dp, vertical = 8.dp).widthIn(max = 560.dp).align(Alignment.TopCenter)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.press(label = "Quit") { if (quitArm) quit() else { quitArm = true; scope.launch { delay(2500); quitArm = false } } }
                    .clip(RoundedCornerShape(10.dp)).background(if (quitArm) p.bad else Color.Transparent).padding(horizontal = 10.dp, vertical = 8.dp)) {
                    Txt(if (quitArm) "Tap again to quit" else "Quit", size = 13.sp, weight = FontWeight.Medium, color = if (quitArm) Color.White else p.ink2)
                }
                Spacer(Modifier.weight(1f))
                // sound on/off without leaving the match
                IconBtn(if (s.sound) "sound" else "soundoff", if (s.sound) "Sound off" else "Sound on") { s.sound = !s.sound; s.saveSettings() }
                Pill(t.name, t.icon, color)
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Side(myName, myColor, myFrame, myLv, myScore, false, myScore > oppScore && opp.kind != "none", "", Modifier.weight(1f))
                TimerRing(left, T, phase == "question" && showOptions)
                Side(opp.name, opp.color, opp.frame, opp.lv, if (opp.kind == "none") null else oppScore, true, oppScore > myScore,
                    when { opp.kind == "none" -> if (match.mode == "daily") "same for all" else "plays your link"; oppAnswered && phase == "question" -> "answered"; else -> "" }, Modifier.weight(1f))
            }
            Column(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (round == ROUNDS - 1) Txt("BONUS ROUND · ×2", size = 11.5.sp, weight = FontWeight.Bold, color = p.goldText, spacing = 1.2.sp)
                    else Txt("ROUND ${round + 1} OF $ROUNDS", size = 11.5.sp, weight = FontWeight.Bold, color = p.muted, spacing = 1.6.sp)
                    if (inRow >= 2) Row(Modifier.clip(RoundedCornerShape(999.dp)).background(p.gold).padding(horizontal = 8.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon("flame", 12.dp, p.goldInk, 2.4f); Txt("$inRow in a row", size = 11.sp, weight = FontWeight.Bold, color = p.goldInk)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(ROUNDS) { i ->
                        val l = log.getOrNull(i)
                        val c = when {
                            l == null -> if (i == round) p.ink else Color.Transparent
                            l.second == null -> if (l.first > 0) p.good else p.bad
                            l.first > l.second!! -> p.good; l.first < l.second!! -> p.bad; else -> p.muted
                        }
                        Box(Modifier.size(8.dp).clip(CircleShape).background(if (c == Color.Transparent) p.line2 else c))
                    }
                }
            }
            val qa by animateFloatAsState(if (q != null && phase != "intro") 1f else 0f, tween(350), label = "q")
            Column(Modifier.weight(1f).fillMaxWidth().alpha(qa), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                val long = (q?.q?.length ?: 0) > 110
                val qs by animateFloatAsState(if (q != null && phase == "question") 1f else 0.96f, spring(dampingRatio = 0.6f), label = "qs")
                Box(Modifier.fillMaxWidth().graphicsLayer { scaleX = qs; scaleY = qs }) {
                    Box(Modifier.fillMaxWidth().padding(top = 10.dp).padding(horizontal = 4.dp, vertical = 20.dp), contentAlignment = Alignment.Center) {
                        SerifTxt(q?.q ?: "", raw = true, size = if (long) 21.sp else 25.sp, align = TextAlign.Center, lineHeight = if (long) 28.sp else 33.sp)
                    }
                    if (q?.isNew == true) HandTxt("new this week!", Modifier.align(Alignment.TopCenter), 18.sp, p.goldText)
                }
                // the 50-50: once a match, while the clock runs
                if (!fiftyUsed && phase == "question" && showOptions && pick == null) {
                    val sh = RoundedCornerShape(999.dp)
                    Row(Modifier.padding(top = 12.dp).press(label = "50-50") {
                        fiftyUsed = true; val r = round
                        scope.launch { try { val h = s.game.fifty(match.id, r); if (round == r) { hidden = h.toSet(); Sfx.play("tap") } } catch (e: Exception) { s.toast(s.errorText(e)) } }
                    }.clip(sh).border(OUTLINE, p.line2, sh).padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Txt("50:50", size = 14.sp, weight = FontWeight.Bold, raw = true); Txt("once a match", size = 13.sp, color = p.muted)
                    }
                    val tips = remember { s.app.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE) }
                    val shown = remember { tips.getInt("fifty_tip", 0) }
                    if (shown < 3) {
                        LaunchedEffect(Unit) { tips.edit().putInt("fifty_tip", shown + 1).apply() }
                        Small("Tip: 50:50 hides two wrong answers. You get one per match.", Modifier.padding(top = 6.dp), align = TextAlign.Center)
                    }
                }
                // keep this one to look at again later
                if (phase == "reveal" && ans != null && q != null) {
                    val qq = q!!; val right = qq.options.getOrNull(ans!!.right) ?: ""
                    var saved by remember(qq.q) { mutableStateOf(Saved.has(s.app, qq.q)) }
                    Box(Modifier.fillMaxWidth().padding(top = 10.dp), contentAlignment = Alignment.Center) { Row(Modifier.clip(RoundedCornerShape(50)).border(1.dp, p.line2, RoundedCornerShape(50))
                        .press(label = if (saved) "Saved" else "Save this question") { saved = Saved.toggle(s.app, qq.q, right, qq.topic); if (saved) s.toast("Saved to review later") }
                        .padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(if (saved) "starf" else "star", 15.dp, if (saved) p.gold else p.muted)
                        Txt(if (saved) "Saved" else "Save this question", size = 12.5.sp, weight = FontWeight.SemiBold, color = p.ink2)
                    } }
                }
                // did you know: after answering
                val fa by animateFloatAsState(if (fact != null && phase == "reveal") 1f else 0f, tween(250), label = "fact")
                if (fact != null && phase == "reveal") Row(Modifier.padding(top = 12.dp).alpha(fa).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.gold.copy(alpha = 0.10f)).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon("bulb", 18.dp, p.goldText, 2.2f)
                    Column { HandTxt("did you know?", size = 17.sp, color = p.goldText); Txt(fact ?: "", size = 13.5.sp, color = p.ink, raw = true, lineHeight = 19.sp) }
                }
            }
            val oa by animateFloatAsState(if (showOptions) 1f else 0f, tween(300), label = "o")
            Column(Modifier.fillMaxWidth().alpha(oa).graphicsLayer { translationY = (1 - oa) * 30f }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                (q?.options ?: emptyList()).forEachIndexed { i, o ->
                    val a = ans; val isRight = a != null && a.right == i; val isMine = pick == i; val wrongMine = a != null && isMine && !isRight
                    val oppHere = a?.opp?.option == i
                    val bg = when { isRight -> p.goodBg; wrongMine -> p.badBg; isMine -> p.s3; else -> p.s2 }
                    val dim = (a != null && !isRight && !isMine && !oppHere) || (a == null && i in hidden)
                    val shake by animateFloatAsState(if (wrongMine) 1f else 0f, keyframes { durationMillis = 400; 0f at 0; 1f at 80; -1f at 160; 1f at 240; -1f at 320; 0f at 400 }, label = "shake")
                    val pop by animateFloatAsState(if (isRight) 1f else 0f, spring(dampingRatio = 0.35f), label = "pop")
                    val shape = RoundedCornerShape(16.dp)
                    PressBox(Modifier.testTag("opt$i").fillMaxWidth().graphicsLayer { translationX = shake * 10f; scaleX = 1f + pop * 0.03f; scaleY = 1f + pop * 0.03f }.alpha(if (dim) 0.45f else 1f),
                        o, phase == "question" && pick == null && showOptions && i !in hidden, LIP, shape, p.outline, { submit(i) }) {
                        Box(Modifier.heightIn(min = 56.dp).clip(shape).background(bg).border(if (isRight) 1.5.dp else 0.dp, if (isRight) p.good else Color.Transparent, shape).padding(horizontal = 44.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center) {
                            Txt(o, raw = true, size = 16.5.sp, weight = FontWeight.Medium, color = p.ink, align = TextAlign.Center)
                            if (isRight) Box(Modifier.align(Alignment.CenterEnd).offset(x = if (oppHere) 0.dp else 30.dp)) { Icon("check", 22.dp, p.good, 3f) }
                            if (wrongMine) Box(Modifier.align(Alignment.CenterEnd).offset(x = 30.dp)) { Icon("close", 22.dp, p.bad, 3f) }
                            if (isMine) Box(Modifier.align(Alignment.CenterStart).offset(x = (-34).dp)) { Dot(myName, myColor) }
                            if (oppHere) Box(Modifier.align(Alignment.CenterEnd).offset(x = 34.dp)) { Dot(opp.name, opp.color) }
                        }
                    }
                }
            }
            if (canReact) Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                listOf("😂", "🔥", "😱", "👏", "😤", "❤️").forEach { e ->
                    Box(Modifier.size(42.dp).press(label = "React $e") {
                        floatEmoji = e to true; floatKey++
                        scope.launch { try { s.game.react(match.id, e) } catch (_: Exception) { } }
                    }.clip(CircleShape).background(p.s2), contentAlignment = Alignment.Center) { Txt(e, size = 20.sp, raw = true) }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        if (gainKey > 0) key(gainKey) { PointsPop(gain) }
        floatEmoji?.let { (e, mine) -> key(floatKey) { EmojiFloat(e, mine) } }
        if (phase == "finishing") Box(Modifier.fillMaxSize().background(p.bg.copy(alpha = 0.88f)), contentAlignment = Alignment.Center) {
            SerifTxt(if (live) "Waiting for the final score…" else "Adding up…", size = 24.sp, align = TextAlign.Center)
        }
    }
}

@Composable
private fun Side(name: String, color: String, frame: String?, lv: Int, score: Int?, right: Boolean, lead: Boolean, state: String, modifier: Modifier) {
    val p = pal
    val pop = remember { Animatable(1f) }
    LaunchedEffect(score) { if (score != null && score > 0) { pop.snapTo(1.25f); pop.animateTo(1f, spring(dampingRatio = 0.4f)) } }
    Row(modifier, horizontalArrangement = if (right) Arrangement.End else Arrangement.Start, verticalAlignment = Alignment.CenterVertically) {
        @Composable fun av() = Box(contentAlignment = Alignment.BottomCenter) {
            Avatar(name, color, 48.dp, frame, ring = false)
            if (lv > 0) Box(Modifier.offset(y = 6.dp).clip(RoundedCornerShape(9.dp)).background(p.ink).border(1.5.dp, p.bg, RoundedCornerShape(9.dp)).padding(horizontal = 5.dp, vertical = 1.dp)) {
                Txt("$lv", size = 10.sp, color = p.bg, weight = FontWeight.Bold)
            }
        }
        @Composable fun txt() = Column(Modifier.padding(horizontal = 8.dp), horizontalAlignment = if (right) Alignment.End else Alignment.Start) {
            Txt(name, size = 12.5.sp, weight = FontWeight.Medium, color = p.ink2, lines = 1, raw = true)
            Txt(score?.toString() ?: "–", Modifier.scale(pop.value), size = 30.sp, color = if (lead) (if (right) p.p2 else p.p1) else p.ink, display = true)
            if (state.isNotEmpty()) HandTxt(state, size = 16.sp, color = p.muted)
        }
        if (right) { Box(Modifier.weight(1f, false)) { txt() }; av() } else { av(); Box(Modifier.weight(1f, false)) { txt() } }
    }
}

@Composable
private fun TimerRing(left: Int, total: Int, running: Boolean) {
    val p = pal
    val pct = if (running) left.toFloat() / total else if (left >= total) 1f else left.toFloat() / total
    val hurry = running && left <= 3000
    Box(Modifier.size(62.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val w = 4.dp.toPx(); val inset = w / 2 + 2.dp.toPx()
            val sz = Size(size.width - inset * 2, size.height - inset * 2)
            drawArc(p.s3, 0f, 360f, false, Offset(inset, inset), sz, style = Stroke(w))
            drawArc(if (hurry) p.bad else p.gold, -90f, 360f * pct, false, Offset(inset, inset), sz, style = Stroke(w, cap = StrokeCap.Round))
        }
        Txt("${(left + 999) / 1000}", size = 22.sp, color = if (hurry) p.bad else p.ink, weight = FontWeight.Bold)
    }
}

@Composable
private fun VsIntro(match: Match, opp: Opp, rec: String, topicName: String, topicIcon: String, color: Color, myName: String, myColor: String, myFrame: String?, myLv: Int) {
    val a = remember { Animatable(0f) }; val b = remember { Animatable(0f) }
    LaunchedEffect(Unit) { launch { a.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 300f)) }; delay(300); b.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 300f)) }
    val subOpp = when (opp.kind) {
        "bot" -> "Lv ${opp.lv} · ${listOf("Easy", "Normal", "Hard")[match.bot?.level ?: 1]} bot"
        "replay" -> "Lv ${opp.lv} · @${match.bot?.username ?: ""}"
        "none" -> if (match.mode == "daily") "Same 7 questions for all" else "Whoever opens your link"
        "ghost" -> "Lv ${opp.lv} · their score to beat"
        else -> "Lv ${opp.lv} · live now"
    }
    Box(Modifier.fillMaxSize()) {
        GameBackground(color)
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars)) {
            @Composable fun side(n: String, c: String, f: String?, sub: String, top: Boolean, m: Modifier) =
                Column(m.fillMaxWidth().graphicsLayer { alpha = a.value; translationY = (1 - a.value) * (if (top) -220f else 220f) }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Avatar(n, c, 96.dp, f); Spacer(Modifier.height(12.dp))
                    SerifTxt(n, size = 28.sp, heavy = true, lines = 1, raw = true); Txt(sub, size = 13.sp, color = pal.muted)
                }
            side(opp.name, opp.color, opp.frame, subOpp, true, Modifier.weight(1f))
            Column(Modifier.fillMaxWidth().scale(b.value), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(56.dp).clip(CircleShape).background(pal.ink), contentAlignment = Alignment.Center) {
                    SerifTxt("VS", size = 22.sp, heavy = true, color = pal.bg, raw = true)
                }
                Pill(topicName, topicIcon, color)
                if (rec.isNotEmpty()) HandTxt(rec, size = 19.sp, color = pal.ink2)
            }
            side(myName, myColor, myFrame, "Lv $myLv", false, Modifier.weight(1f))
        }
    }
}


@Composable
private fun EmojiFloat(emoji: String, mine: Boolean) {
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) { a.animateTo(1f, tween(1600, easing = LinearOutSlowInEasing)) }
    if (a.value >= 1f) return
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars).padding(top = 120.dp, start = 40.dp, end = 40.dp),
        contentAlignment = if (mine) Alignment.TopStart else Alignment.TopEnd) {
        Txt(emoji, Modifier.graphicsLayer { translationY = -140f * a.value; alpha = if (a.value < 0.6f) 1f else (1f - a.value) / 0.4f; scaleX = 0.6f + a.value; scaleY = 0.6f + a.value },
            size = 44.sp, raw = true)
    }
}

@Composable
private fun PointsPop(points: Int) {
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) { a.animateTo(1f, tween(1100, easing = LinearOutSlowInEasing)) }
    if (a.value >= 1f) return
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars).padding(start = 64.dp, top = 96.dp)) {
        HandTxt("+$points", Modifier.graphicsLayer { translationY = -90f * a.value; alpha = if (a.value < 0.7f) 1f else (1f - a.value) / 0.3f; scaleX = 0.8f + a.value * 0.5f; scaleY = 0.8f + a.value * 0.5f },
            size = 44.sp, color = pal.good, raw = true)
    }
}
