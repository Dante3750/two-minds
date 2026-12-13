package io.github.dante3750.twominds.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import kotlinx.coroutines.launch
import org.json.JSONObject

val MATHS_COLOR = Color(0xFF7856FF)

/** Speed Maths: 60 seconds of sums, solo for a best score or as a duel where your friend gets the same sums */
@Composable
fun MathsHomeScreen() {
    val s = LocalApp.current; val p = pal
    var data by remember { mutableStateOf<JSONObject?>(null) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { data = try { s.game.mathList() } catch (e: Exception) { s.toast(s.errorText(e)); JSONObject() } }
    fun start(friend: Card?) {
        busy = true
        s.launch { try { val r = s.game.mathStart(friend?.id); if (friend != null) r.put("friend", JSONObject().put("name", friend.name)); s.go(Route.MathsRun(r)) } catch (e: Exception) { s.toast(s.errorText(e)) }; busy = false }
    }
    Page(onRefresh = { data = s.game.mathList() }) {
        TopBar("Speed Maths", "60 seconds. How many can you get right?")
        GameRules("maths")
        val d = data ?: run { Skeleton(); return@Page }
        CardBox {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(52.dp).clip(CircleShape).background(MATHS_COLOR.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) { Txt("÷", size = 26.sp, weight = FontWeight.Bold, color = MATHS_COLOR, raw = true) }
                Column(Modifier.weight(1f)) { Small("Your best"); Txt("${d.optInt("best")}", size = 28.sp, weight = FontWeight.ExtraBold, raw = true) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Btn("Play solo", Modifier.weight(1f), icon = "timer", busy = busy) { start(null) }
                Btn("Duel a friend", Modifier.weight(1f), kind = "cta", icon = "users", busy = busy) { s.sheet = { FriendPicker("Duel…") { f -> s.sheet = null; start(f) } } }
            }
        }
        val games = d.optJSONArray("games")?.let { a -> (0 until a.length()).map { a.getJSONObject(it) } }.orEmpty().filter { "math:${it.optString("id")}" !in s.inboxHidden }
        if (games.isNotEmpty()) {
            SectionHead("Duels")
            games.forEach { g ->
                val f = card(g.getJSONObject("friend")); val myTurn = g.optBoolean("my_turn"); val done = g.optString("state") == "done"
                val mine = if (g.isNull("mine")) null else g.optInt("mine"); val theirs = if (g.isNull("theirs")) null else g.optInt("theirs")
                val status = when {
                    myTurn -> tr("Your turn · {0} to beat").replace("{0}", "${theirs ?: "?"}")
                    done && mine != null && theirs != null -> (if (mine > theirs) tr("You won {0}–{1}") else if (mine < theirs) tr("You lost {0}–{1}") else tr("Tied {0}–{1}")).replace("{0}", "$mine").replace("{1}", "$theirs")
                    done -> tr("Declined")
                    else -> tr("Waiting for {0}").replace("{0}", f.name)
                }
                CardBox(pad = 12.dp, border = if (myTurn) p.gold else null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CardAvatar(f, 40.dp)
                        Column(Modifier.weight(1f)) { Txt(f.name, weight = FontWeight.Bold, lines = 1, raw = true); Small(status, color = if (myTurn) p.goldText else p.muted, lines = 1) }
                        if (myTurn) Btn("Play", kind = "cta", height = 38.dp) { s.launch { try { s.go(Route.MathsRun(s.game.mathPlay(g.optString("id")))) } catch (e: Exception) { s.toast(s.errorText(e)) } } }
                        IconBtn("close", if (myTurn) "Decline" else "Remove") {
                            val k = "math:${g.optString("id")}"; s.inboxHidden.add(k)
                            s.withUndo(tr(if (myTurn) "Duel declined" else "Removed"), onUndo = { s.inboxHidden.remove(k) }) {
                                s.game.mathRemove(g.optString("id")); data = s.game.mathList(); s.refreshInbox(); s.inboxHidden.remove(k)
                            }
                        }
                    }
                }
            }
        }
        val board = d.optJSONArray("board")?.let { a -> (0 until a.length()).map { a.getJSONObject(it) } }.orEmpty()
        if (board.size > 1) {
            SectionHead("Friends' best")
            CardBox(pad = 10.dp) { board.forEachIndexed { i, r -> val c = card(r.getJSONObject("card")); BoardLine(i, c, c.id == s.profile?.card?.id, "", "${r.optInt("best")}") } }
        }
    }
}

/** one 60-second run */
@Composable
fun MathsRunScreen(run: JSONObject) {
    val s = LocalApp.current; val p = pal
    val id = run.optString("id")
    val problems = remember { run.optJSONArray("problems")?.let { a -> (0 until a.length()).map { a.getJSONObject(it).let { o -> o.optString("q") to o.optInt("a") } } }.orEmpty() }
    val friendName = run.optJSONObject("friend")?.optString("name")
    val toBeat = if (run.has("to_beat") && !run.isNull("to_beat")) run.optInt("to_beat") else null
    val total = run.optInt("secs", 60) * 1000
    var countdown by remember { mutableIntStateOf(3) }
    var left by remember { mutableIntStateOf(total) }
    var i by remember { mutableIntStateOf(0) }
    var typed by remember { mutableStateOf("") }
    val answers = remember { mutableStateListOf<Int?>() }
    var result by remember { mutableStateOf<JSONObject?>(null) }
    var sending by remember { mutableStateOf(false) }
    val shake = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val right = answers.count { it != null }

    fun finish() {
        if (sending || result != null) return; sending = true
        s.launch {
            try { result = s.game.mathFinish(id, answers.toList()); s.refreshProfile(); s.refreshInbox() } catch (e: Exception) { s.toast(s.errorText(e)) }
            sending = false
        }
    }
    LaunchedEffect(Unit) {
        while (countdown > 0) { delay(1000); countdown-- }
        val end = System.currentTimeMillis() + total
        while (left > 0 && result == null) { delay(100); left = (end - System.currentTimeMillis()).toInt().coerceAtLeast(0) }
        finish()
    }
    fun key(k: String) {
        if (countdown > 0 || left <= 0 || i >= problems.size) return
        when (k) {
            "⌫" -> typed = typed.dropLast(1)
            "skip" -> { answers.add(null); i++; typed = "" }
            else -> {
                if (typed.length >= 4) return
                typed += k
                val want = problems[i].second
                if (typed.toIntOrNull() == want) { answers.add(want); i++; typed = ""; Sfx.play("right") }
                else if (typed.length >= "$want".length) { typed = ""; scope.launch { shake.animateTo(0f, spring(dampingRatio = 0.2f, stiffness = 1200f), initialVelocity = 2400f) } }
            }
        }
    }

    Page(scroll = false) {
        TopBar("Speed Maths", friendName?.let { tr("Duel with {0}").replace("{0}", it) } ?: tr("Solo run"))
        val r = result
        if (r != null) {
            val mine = r.optInt("mine"); val theirs = if (r.isNull("theirs")) null else r.optInt("theirs")
            Column(Modifier.fillMaxWidth().weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)) {
                Txt("$mine", size = 72.sp, weight = FontWeight.ExtraBold, color = MATHS_COLOR, display = true, raw = true)
                Txt(if (mine == 1) tr("right answer") else tr("right answers"), color = p.muted, raw = true)
                when {
                    theirs != null && friendName != null -> Txt((if (mine > theirs) tr("You beat {0}!") else if (mine < theirs) tr("{0} wins this one") else tr("A tie with {0}")).replace("{0}", friendName), size = 20.sp, weight = FontWeight.Bold, raw = true)
                    friendName != null -> Small(tr("Sent! {0} gets the same sums.").replace("{0}", friendName))
                    else -> Small(tr("Your best: {0}").replace("{0}", "${r.optInt("best")}"))
                }
                Btn("Done", Modifier.fillMaxWidth(), kind = "cta") { s.back() }
            }
            return@Page
        }
        if (countdown > 0) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (toBeat != null) Small(tr("{0} to beat").replace("{0}", "$toBeat"))
                    Txt("$countdown", size = 96.sp, weight = FontWeight.ExtraBold, color = MATHS_COLOR, display = true, raw = true)
                }
            }
            return@Page
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Txt(tr("{0} right").replace("{0}", "$right"), Modifier.weight(1f), weight = FontWeight.Bold, raw = true)
            if (toBeat != null) Small(tr("{0} to beat").replace("{0}", "$toBeat"))
            Spacer(Modifier.width(10.dp))
            Txt("${(left + 999) / 1000}s", weight = FontWeight.Bold, color = if (left < 10_000) p.bad else p.ink, raw = true)
        }
        Bar(left / total.toFloat(), color = if (left < 10_000) p.bad else MATHS_COLOR)
        Column(Modifier.fillMaxWidth().weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            if (left <= 0 || i >= problems.size) { Txt(if (sending) tr("Counting…") else tr("Time's up!"), size = 24.sp, weight = FontWeight.Bold, raw = true); return@Column }
            Txt(problems[i].first + " =", Modifier.testTag("math-q"), size = 44.sp, weight = FontWeight.ExtraBold, display = true, raw = true)
            Box(Modifier.padding(top = 14.dp).widthIn(min = 120.dp).height(64.dp).graphicsLayer { translationX = shake.value / 60f }.clip(RoundedCornerShape(16.dp)).border(2.dp, MATHS_COLOR, RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
                Txt(typed.ifEmpty { " " }, Modifier.padding(horizontal = 18.dp), size = 34.sp, weight = FontWeight.Bold, raw = true)
            }
        }
        // a phone-style number pad
        val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("skip", "0", "⌫"))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            rows.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { k ->
                        Box(Modifier.weight(1f).height(58.dp).clip(RoundedCornerShape(14.dp)).background(if (k.length == 1 && k[0].isDigit()) p.s2 else p.s1)
                            .press(label = if (k == "skip") "Skip" else if (k == "⌫") "Delete" else k) { key(k) }.testTag("key-$k"), contentAlignment = Alignment.Center) {
                            Txt(if (k == "skip") tr("Skip") else k, size = if (k == "skip") 15.sp else 24.sp, weight = FontWeight.Bold, color = if (k == "skip") p.muted else p.ink, raw = true)
                        }
                    }
                }
            }
        }
    }
}
