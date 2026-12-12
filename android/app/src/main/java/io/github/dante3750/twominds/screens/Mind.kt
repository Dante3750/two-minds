package io.github.dante3750.twominds.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.dante3750.twominds.LocalApp
import io.github.dante3750.twominds.Route
import io.github.dante3750.twominds.data.*
import io.github.dante3750.twominds.ui.*

/** Mind Match: five prompts, both answer in secret, then see how alike you think */
@Composable
fun MindHomeScreen() {
    val s = LocalApp.current; val p = pal
    var list by remember { mutableStateOf<List<MindGame>?>(null) }
    LaunchedEffect(Unit) { list = try { s.game.mindList() } catch (e: Exception) { emptyList() } }
    Page(onRefresh = { list = s.game.mindList() }) {
        TopBar("Mind Match", "Answer 5 prompts in secret. Score when you think alike.")
        Btn("Start with a friend", Modifier.fillMaxWidth(), kind = "cta", icon = "users") {
            s.sheet = { FriendPicker("Play with…") { f -> s.sheet = null; s.launch { val g = s.game.mindStart(f.id); s.go(Route.MindGame(g.id)) } } }
        }
        val l = list
        when {
            l == null -> Skeleton()
            l.isEmpty() -> Empty("users", "No games yet", "\"Name a fruit\", \"Best Shah Rukh film\"… You both answer, then see if you matched. Great for couples.")
            else -> l.filter { "mind:${it.id}" !in s.inboxHidden }.forEach { g ->
                val status = when {
                    g.state == "done" -> tr("{0} of 5 matched").replace("{0}", "${g.matched}")
                    !g.answered -> tr("Your turn to answer")
                    else -> tr("Waiting for {0}").replace("{0}", g.friend.name)
                }
                CardBox(pad = 12.dp, border = if (g.state == "open" && !g.answered) p.gold else null) {
                    Row(Modifier.press(label = g.friend.name) { s.go(Route.MindGame(g.id)) }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Avatar(g.friend.name, g.friend.color, 40.dp, g.friend.frame)
                        Column(Modifier.weight(1f)) { Txt(g.friend.name, weight = FontWeight.Bold, lines = 1); Small(status, color = if (g.state == "open" && !g.answered) p.goldText else p.muted, lines = 1) }
                        if (g.state == "done") Box(Modifier.size(38.dp).clip(CircleShape).background(MIND_COLOR.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) { Txt("${g.matched}/5", size = 12.sp, weight = FontWeight.Bold, color = MIND_COLOR, raw = true) }
                        // remove: an open game goes for both of you, a finished one just leaves your list
                        IconBtn("close", if (g.state == "open") "Decline" else "Remove") {
                            val k = "mind:${g.id}"; s.inboxHidden.add(k)
                            s.withUndo(tr(if (g.state == "open") "Mind Match declined" else "Removed"), onUndo = { s.inboxHidden.remove(k) }) {
                                s.game.mindRemove(g.id); list = s.game.mindList(); s.refreshInbox(); s.inboxHidden.remove(k)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MindGameScreen(id: String) {
    val s = LocalApp.current; val p = pal
    var g by remember { mutableStateOf<MindGame?>(null) }
    val answers = remember { mutableStateListOf("", "", "", "", "") }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(id) { g = try { s.game.mindOpen(id) } catch (e: Exception) { s.toast(s.errorText(e)); null } }
    Page {
        val x = g
        TopBar("Mind Match", x?.let { tr("with {0}").replace("{0}", it.friend.name) })
        if (x == null) { Skeleton(); return@Page }
        when {
            !x.answered -> {
                Small(tr("Answer the first thing that comes to mind. {0} answers the same five, without seeing yours.").replace("{0}", x.friend.name))
                x.prompts.forEachIndexed { i, q ->
                    Label("${i + 1}. $q")
                    Field(answers[i], { answers[i] = it.take(40) }, tr("Your answer"), tag = "mind$i")
                }
                Btn("Lock in my answers", Modifier.fillMaxWidth(), kind = "cta", icon = "lock", busy = busy, enabled = answers.all { it.isNotBlank() }) {
                    busy = true
                    s.launch {
                        try { g = s.game.mindAnswer(id, answers.map { it.trim() }); Sfx.play("tap") } catch (e: Exception) { s.toast(s.errorText(e)) } finally { busy = false }
                    }
                }
            }
            x.state != "done" -> {
                CardBox {
                    Txt(tr("Locked in! Waiting for {0}…").replace("{0}", x.friend.name), weight = FontWeight.Bold, raw = true)
                    Small("We'll tell you when they've answered. Then you'll see how alike you think.")
                }
                x.prompts.forEachIndexed { i, q -> ResultRow(q, x.mine?.getOrNull(i) ?: "", null, false, x.friend.name) {} }
            }
            else -> {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Txt("${x.matched}/5", size = 44.sp, weight = FontWeight.ExtraBold, color = MIND_COLOR, raw = true)
                    Txt(when (x.matched) { 5 -> tr("Same brain! 🤯"); 4 -> tr("Almost telepathic"); 3 -> tr("Nicely in sync"); 2 -> tr("Getting there"); else -> tr("Opposites attract?") }, size = 17.sp, weight = FontWeight.Bold, raw = true)
                    Small(tr("+{0} XP each").replace("{0}", "${5 * x.matched}"))
                }
                x.prompts.forEachIndexed { i, q ->
                    ResultRow(q, x.mine?.getOrNull(i) ?: "", x.theirs?.getOrNull(i) ?: "", i in x.hits, x.friend.name) {
                        s.launch { g = s.game.mindClaim(id, i) }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Btn("Play again", Modifier.weight(1f), kind = "cta", icon = "repeat") { s.launch { val n = s.game.mindStart(x.friend.id); s.replace(Route.MindGame(n.id)) } }
                    Btn("Someone else", Modifier.weight(1f), icon = "users") {
                        s.sheet = { FriendPicker("Play with…") { f -> s.sheet = null; s.launch { val n = s.game.mindStart(f.id); s.replace(Route.MindGame(n.id)) } } }
                    }
                }
            }
        }
    }
}

@Composable
private fun ResultRow(prompt: String, mine: String, theirs: String?, hit: Boolean, them: String, claim: () -> Unit) {
    val p = pal; val shape = RoundedCornerShape(16.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(if (hit) p.good.copy(alpha = 0.10f) else p.s1).padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Small(prompt, Modifier.weight(1f))
            if (hit) Icon("check", 18.dp, p.good, 2.6f)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) { Small("You"); Txt(mine, weight = FontWeight.SemiBold, raw = true) }
            if (theirs != null) Column(Modifier.weight(1f)) { Small(them); Txt(theirs, weight = FontWeight.SemiBold, raw = true) }
        }
        if (theirs != null && !hit) Txt(tr("Same thing? Count it"), Modifier.press(label = "Count it") { claim() }, size = 13.sp, weight = FontWeight.SemiBold, color = MIND_COLOR, raw = true)
    }
}
