package io.github.dante3750.twominds.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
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

/** Word Chain and One-Line Story: the same live room, two sets of rules */
private fun kindTitle(kind: String) = if (kind == "chain") "Word Chain" else "One-Line Story"
private fun kindSub(kind: String) = if (kind == "chain") "Say a word that starts with their last letter. 15 seconds, 3 lives." else "Take turns adding one line each. 10 lines, then share it."
private fun kindIcon(kind: String) = if (kind == "chain") "link" else "book"
private fun kindColor(kind: String) = if (kind == "chain") CHAIN_COLOR else STORY_COLOR

// ---------------------------------------------------------------------------------------------- pick a friend
@Composable
fun WordsHomeScreen(kind: String) {
    val s = LocalApp.current; val p = pal
    var friends by remember { mutableStateOf<List<Friend>?>(null) }
    var invites by remember { mutableStateOf<List<PlayInvite>>(emptyList()) }
    LaunchedEffect(Unit) {
        while (isActive) {
            try { friends = s.game.friends().filter { it.accepted }; invites = s.game.playInvites().filter { it.kind == kind } } catch (_: Exception) { if (friends == null) friends = emptyList() }
            delay(5000)
        }
    }
    val online = { f: Friend -> parseTs(f.lastSeen)?.let { java.time.Duration.between(it, java.time.Instant.now()).toMinutes() < 5 } == true }
    Page {
        TopBar(kindTitle(kind), kindSub(kind))
        invites.forEach { inv ->
            CardBox(pad = 12.dp, border = p.gold) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CardAvatar(inv.from, 40.dp)
                    Column(Modifier.weight(1f)) { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) { Txt(inv.from.name, Modifier.weight(1f, fill = false), weight = FontWeight.Bold, lines = 1); LeagueTag(inv.from.league) }; Small("wants to play now", color = p.goldText) }
                    Btn("Join", kind = "cta", height = 40.dp) { s.launch { val r = s.game.playJoin(inv.id); s.go(Route.PlayRoom(r.id)) } }
                    IconBtn("close", "Decline") { s.launch { s.game.playDecline(inv.id); invites = invites - inv } }
                }
            }
        }
        if (kind == "chain") HowTo(listOf("They say APPLE, you say EGG, they say GOAT…", "Works in English, Hindi and Malayalam", "Think a word is made up? Tap \"Not a word!\" and they lose a life"))
        else HowTo(listOf("One of you starts the story, the other adds the next line", "30 seconds a line, 10 lines in all", "At the end, share it on WhatsApp"))
        val list = friends
        when {
            list == null -> Skeleton()
            list.isEmpty() -> Empty("users", "Add a friend first", "This is a live game for two. Add someone on the Friends tab.")
            else -> {
                SectionHead("Play live with")
                list.sortedByDescending { online(it) }.forEach { f ->
                    CardBox(pad = 12.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box { CardAvatar(f.card, 38.dp); if (online(f)) Box(Modifier.align(Alignment.BottomEnd).size(11.dp).clip(CircleShape).background(p.good).border(2.dp, p.bg, CircleShape)) }
                            Column(Modifier.weight(1f)) { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) { Txt(f.card.name, Modifier.weight(1f, fill = false), weight = FontWeight.Bold, lines = 1); LeagueTag(f.card.league) }; Small(if (online(f)) "online now" else "@${f.card.username}") }
                            Btn("Play", kind = "cta", icon = kindIcon(kind), height = 40.dp) { s.launch { val r = s.game.playInvite(f.card.id, kind); s.go(Route.PlayRoom(r.id)) } }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HowTo(lines: List<String>) {
    val p = pal
    CardBox(pad = 14.dp) {
        lines.forEach { l -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Box(Modifier.padding(top = 7.dp).size(6.dp).clip(CircleShape).background(p.muted)); Small(l) } }
    }
}

// ---------------------------------------------------------------------------------------------- the live room
@Composable
fun PlayRoomScreen(id: String) {
    val s = LocalApp.current; val p = pal; val ctx = LocalContext.current
    var r by remember { mutableStateOf<PlayRoom?>(null) }
    var text by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    // moves arrive instantly over Supabase Realtime (a "poke" says something changed); a slower poll is the safety net
    var poke by remember { mutableIntStateOf(0) }
    val live = remember(id) { LiveChannel(s.api, "play-$id") { ev, _ -> if (ev == "poke") poke++ } }
    DisposableEffect(id) { live.open(); onDispose { live.close() } }
    suspend fun pull() { try { val n = s.game.playState(id); if (r?.myTurn == false && n.myTurn) Sfx.buzz("light"); r = n } catch (_: Exception) { } }
    LaunchedEffect(poke) { if (poke > 0) pull() }
    LaunchedEffect(id) {
        while (isActive) { pull(); delay(if (r?.state == "over") 6000 else if (live.joined) 3000 else 1000) }
    }
    // a smooth countdown between polls
    var left by remember { mutableIntStateOf(0) }
    LaunchedEffect(r) { val st = r?.leftMs ?: return@LaunchedEffect; left = st; while (left > 0) { delay(100); left = (left - 100).coerceAtLeast(0) } }
    fun send() {
        val t = text.trim(); if (t.isEmpty() || busy) return
        busy = true; err = null
        s.launch {
            try { r = s.game.playMove(id, t); text = ""; Sfx.play("tap"); live.send("poke", org.json.JSONObject()) } catch (e: Exception) { err = s.errorText(e); Sfx.buzz("light") } finally { busy = false }
        }
    }
    Page(scroll = false) {
        val x = r
        TopBar(kindTitle(x?.kind ?: "chain"), x?.let { tr("with {0}").replace("{0}", it.friend.name) }, right = {
            if (x != null && x.state != "over") IconBtn("close", "Leave") { s.launch { s.game.playLeave(id); live.send("poke", org.json.JSONObject()); s.back() } }
        })
        if (x == null) { Skeleton(); return@Page }
        val color = kindColor(x.kind)
        if (x.state == "lobby") {
            Column(Modifier.fillMaxWidth().padding(top = 40.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                CardAvatar(x.friend, 72.dp)
                H2(tr("Waiting for {0} to join…").replace("{0}", x.friend.name), align = TextAlign.Center)
                Small("They got a notification. The game starts as soon as they join.", align = TextAlign.Center)
            }
            return@Page
        }
        // lives and the clock
        if (x.kind == "chain") Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Lives(tr("You"), x.myLives); Spacer(Modifier.weight(1f)); Lives(x.friend.name, x.theirLives)
        }
        if (x.state == "playing") {
            val secs = if (x.kind == "chain") 15_000 else 30_000
            Bar(left / secs.toFloat(), color = if (left < 5000) p.bad else color)
            Txt(if (x.myTurn) tr("Your turn · {0}s").replace("{0}", "${(left + 999) / 1000}") else tr("{0} is thinking… {1}s").replace("{0}", x.friend.name).replace("{1}", "${(left + 999) / 1000}"),
                size = 14.sp, weight = FontWeight.SemiBold, color = if (x.myTurn) p.ink else p.muted, raw = true)
        }
        // the moves so far
        Column(Modifier.weight(1f).fillMaxWidth().verticalScrollBottom(x.moves.size), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (x.kind == "story") StoryText(x) else x.moves.forEach { m -> ChainBubble(m, x.friend.name) }
        }
        if (x.state == "over") { OverCard(x, ctx); return@Page }
        if (x.kind == "chain" && x.need != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Small("Next word starts with")
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(color), contentAlignment = Alignment.Center) { Txt(x.need.uppercase(), size = 20.sp, weight = FontWeight.ExtraBold, color = Color.White, raw = true) }
        }
        val last = x.moves.lastOrNull()
        if (x.kind == "chain" && x.myTurn && last != null && !last.mine && last.body != null && last.ok)
            Btn(tr("\"{0}\" is not a word!").replace("{0}", last.body), Modifier.fillMaxWidth(), kind = "ghost", icon = "flagx") { s.launch { try { r = s.game.playReject(id); live.send("poke", org.json.JSONObject()) } catch (e: Exception) { s.toast(s.errorText(e)) } } }
        err?.let { Txt(it, size = 13.sp, color = p.bad, raw = true) }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) { Field(text, { text = it.take(if (x.kind == "chain") 24 else 140); err = null }, if (!x.myTurn) tr("Wait for your turn…") else if (x.kind == "chain") tr("Your word") else tr("Your line"), tag = "play-input", keepFocus = true, onDone = { send() }) }
            Btn("Send", kind = "cta", icon = "send", enabled = x.myTurn && text.isNotBlank(), busy = busy, height = 48.dp) { send() }
        }
    }
}

/** keeps the list scrolled to the newest move */
@Composable
private fun Modifier.verticalScrollBottom(n: Int): Modifier {
    val st = androidx.compose.foundation.rememberScrollState()
    LaunchedEffect(n) { st.animateScrollTo(st.maxValue) }
    return this.verticalScroll(st)
}

@Composable
private fun Lives(who: String, n: Int) {
    val p = pal
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Txt(who, size = 13.sp, weight = FontWeight.SemiBold, raw = true, lines = 1)
        repeat(3) { i -> Icon("heart", 16.dp, if (i < n) p.bad else p.line2, 2.2f) }
    }
}

@Composable
private fun ChainBubble(m: PlayMove, them: String) {
    val p = pal; val shape = RoundedCornerShape(18.dp)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (m.mine) Arrangement.End else Arrangement.Start) {
        val body = m.body
        when {
            body == null -> Small(if (m.mine) "You ran out of time (−1 life)" else tr("{0} ran out of time (−1 life)").replace("{0}", them), color = p.bad)
            else -> Box(Modifier.clip(shape).background(if (m.mine) p.ink else p.s2).padding(horizontal = 14.dp, vertical = 8.dp)) {
                Txt(body + if (!m.ok) "  ✗" else "", size = 16.sp, weight = FontWeight.SemiBold, color = if (m.mine) p.bg else if (!m.ok) p.bad else p.ink, raw = true)
            }
        }
    }
}

@Composable
private fun StoryText(x: PlayRoom) {
    val p = pal
    if (x.moves.isEmpty()) { Small(if (x.myTurn) "You start! Write the first line of the story." else tr("{0} is writing the first line…").replace("{0}", x.friend.name)); return }
    CardBox {
        x.moves.forEach { m ->
            if (m.body == null) Small(if (m.mine) "(you skipped a line)" else tr("({0} skipped a line)").replace("{0}", x.friend.name))
            else Txt(m.body, size = 16.sp, color = if (m.mine) p.ink else STORY_COLOR, raw = true, lineHeight = 23.sp)
        }
    }
}

@Composable
private fun OverCard(x: PlayRoom, ctx: android.content.Context) {
    val s = LocalApp.current; val p = pal
    CardBox(border = if (x.won == true) p.good else null) {
        if (x.kind == "chain") {
            Txt(when (x.won) { true -> tr("You won! 🎉"); false -> tr("{0} won this one").replace("{0}", x.friend.name); else -> tr("Game over") }, size = 20.sp, weight = FontWeight.ExtraBold, raw = true)
            Small(tr("{0} words in the chain").replace("{0}", "${x.moves.count { it.body != null && it.ok }}"))
        } else {
            Txt("The end!", size = 20.sp, weight = FontWeight.ExtraBold)
            Btn("Share the story", Modifier.fillMaxWidth(), kind = "green", icon = "share") {
                val story = x.moves.mapNotNull { it.body }.joinToString("\n")
                share(ctx, tr("A story I wrote with {0} on Two Minds:").replace("{0}", x.friend.name) + "\n\n" + story + "\n\n" + io.github.dante3750.twominds.screens.ShareCard.PLAY)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Btn("Play again", Modifier.weight(1f), kind = "cta", icon = "repeat") { s.launch { val n = s.game.playInvite(x.friend.id, x.kind); s.replace(Route.PlayRoom(n.id)) } }
            Btn("Someone else", Modifier.weight(1f), icon = "users") {
                s.sheet = { FriendPicker("Play with…") { f -> s.sheet = null; s.launch { val n = s.game.playInvite(f.id, x.kind); s.replace(Route.PlayRoom(n.id)) } } }
            }
        }
        // something not OK in what they wrote? report it (and block them if needed)
        Txt(tr("Report what {0} wrote").replace("{0}", x.friend.name), Modifier.press(label = "Report") { s.sheet = { ReportSheet(x.friend) } }.padding(vertical = 4.dp),
            size = 13.sp, color = p.muted, raw = true)
    }
}
