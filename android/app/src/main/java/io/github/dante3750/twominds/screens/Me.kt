package io.github.dante3750.twominds.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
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
import java.time.LocalDate

@Composable
fun MeScreen() {
    val s = LocalApp.current; val p = pal; val prof = s.profile ?: return
    var edit by remember { mutableStateOf(false) }; var name by remember { mutableStateOf(prof.card.name) }; var all by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { s.refreshProfile() }
    val L = overallLevel(prof.card.xp); val tier = tierOf(prof.seasonPts); val next = TIERS.firstOrNull { it.from > prof.seasonPts }
    val acc = if (prof.answered > 0) prof.correct * 100 / prof.answered else 0
    val got = BADGES.filter { it.id in prof.badges }; val todo = BADGES.filter { it.id !in prof.badges }
    val top = prof.topics.entries.sortedByDescending { it.value.xp }.take(4)

    Page(tabs = true) {
        Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
            H1("Profile", Modifier.weight(1f)); IconBtn("history", "Match history") { s.go(Route.History) }; IconBtn("gear", "Settings") { s.go(Route.Settings) }
        }
        CardBox(pad = 18.dp) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                LevelAvatar(prof.card.name, prof.card.color, prof.card.xp, 88.dp, prof.card.frame)
                H1(prof.card.name, align = TextAlign.Center)
                Small("@${prof.card.username} · ${titleFor(L.lv)} · ${L.need - L.into} XP to level ${L.lv + 1}", align = TextAlign.Center)
                Row(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                    listOf("Played" to "${prof.played}", "Won" to "${prof.won}", "Correct" to "$acc%", "Best streak" to "${prof.streakBest}").forEach { (k, v) ->
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { Txt(v, size = 20.sp, display = true); Small(k) }
                    }
                }
            }
        }
        if (edit) CardBox {
            Label("Name"); Field(name, { name = it.take(24) }, "Your name")
            Label("Colour")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                COLORS.forEach { c -> Box(Modifier.size(34.dp).press(label = "Colour $c") { s.launch { s.game.updateProfile(color = c); s.refreshProfile() } }.clip(CircleShape).background(hex(c)).then(if (prof.card.color == c) Modifier.border(3.dp, p.ink, CircleShape) else Modifier)) }
            }
            Label("Avatar frame")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (TIERS.filter { prof.seasonPts >= it.from }.map { it.id to it.name } + (if ("squad" in prof.badges) listOf("heart" to "Heart") else emptyList()) + ("" to "None")).forEach { (id, n) ->
                    Column(Modifier.press(label = "Frame $n") { s.launch { s.game.updateProfile(frame = id); s.refreshProfile() } }.clip(RoundedCornerShape(12.dp))
                        .border(1.dp, if ((prof.card.frame ?: "") == id) p.gold else p.line, RoundedCornerShape(12.dp)).padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Avatar(prof.card.name, prof.card.color, 30.dp, id.ifBlank { null }); Small(n)
                    }
                }
            }
            Btn("Save", Modifier.fillMaxWidth(), kind = "cta") { s.launch { s.game.updateProfile(name = name); s.refreshProfile(); edit = false } }
        } else Btn("Edit name, colour and frame", Modifier.fillMaxWidth(), icon = "pen") { name = prof.card.name; edit = true }

        SectionHead("Season · ${LocalDate.now().month.name.lowercase().replaceFirstChar { it.uppercase() }}")
        CardBox {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val tc = hex(tier.color)
                Box(Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(tc.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) { Icon("medal", color = tc) }
                Column(Modifier.weight(1f)) { H2(tier.name); Small("${prof.seasonPts} pts" + if (next != null) " · ${next.from - prof.seasonPts} to ${next.name}" else " · top tier!") }
            }
            if (next != null) Bar((prof.seasonPts - tier.from).toFloat() / (next.from - tier.from))
            Small("Points from matches against people this month. Each tier unlocks an avatar frame.")
        }
        if (top.isNotEmpty()) {
            SectionHead("Top topics")
            CardBox {
                top.forEach { (id, st) ->
                    val t = s.topic(id); val l = levelOf(st.xp)
                    Row(Modifier.press(label = t.name) { s.go(Route.TopicPage(id)) }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        TopicBadge(t, 36.dp)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row { Txt(t.name, Modifier.weight(1f), 13.5.sp, FontWeight.Medium, lines = 1); Small("Lv ${l.lv} · ${titleFor(l.lv, TOPIC_TITLES)}") }
                            Bar(l.pct)
                        }
                    }
                }
            }
        }
        SectionHead("Badges · ${got.size}/${BADGES.size}", if (all) "Less" else "All") { all = !all }
        BadgeGrid(if (all) BADGES else got + todo.take(3), prof.badges)

    }
}

@Composable
fun BadgeGrid(list: List<Badge>, have: List<String>) {
    val p = pal
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        list.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { b ->
                    val on = b.id in have; val shape = RoundedCornerShape(16.dp)
                    Column(Modifier.weight(1f).clip(shape).background(if (on) p.gold.copy(alpha = 0.08f) else p.s2).padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.size(44.dp).clip(CircleShape).background(if (on) p.gold else p.s2), contentAlignment = Alignment.Center) { Icon(b.icon, 20.dp, if (on) p.goldInk else p.muted) }
                        Txt(b.name, size = 12.5.sp, weight = FontWeight.Medium, color = if (on) p.ink else p.ink2, align = TextAlign.Center, lines = 2)
                        Txt(b.text, size = 11.sp, color = p.muted, align = TextAlign.Center, lines = 3)
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
fun Seg(label: String, opts: List<Pair<String, Boolean>>, onPick: (Int) -> Unit) {
    val p = pal
    Small(label)
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.s1).border(OUTLINE, p.line2, RoundedCornerShape(14.dp)).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        opts.forEachIndexed { i, (n, on) ->
            Box(Modifier.weight(1f).press(label = n) { onPick(i) }.heightIn(min = 40.dp).clip(RoundedCornerShape(10.dp)).background(if (on) p.ink else Color.Transparent), contentAlignment = Alignment.Center) {
                Txt(n, size = 13.sp, weight = FontWeight.Medium, color = if (on) p.bg else p.ink2, lines = 1)
            }
        }
    }
}

@Composable
fun PlayerScreen(id: String) {
    val s = LocalApp.current; val p = pal
    var o by remember { mutableStateOf<org.json.JSONObject?>(null) }; var h by remember { mutableStateOf<Triple<Int, Int, Int>?>(null) }
    var rel by remember { mutableStateOf("none") }          // none · friends · sent · incoming
    var muted by remember { mutableStateOf(false) }
    LaunchedEffect(id) {
        try {
            o = s.game.profileOf(id)
            if (id != s.me) {
                h = s.game.h2h(id)
                muted = try { s.game.myMutes().any { it.id == id } } catch (_: Exception) { false }
                rel = s.game.friends().find { it.card.id == id }?.let { f -> if (f.accepted) "friends" else if (f.incoming) "incoming" else "sent" } ?: "none"
            }
        } catch (e: Exception) { s.toast(e.message ?: "") }
    }
    val x = o
    Page {
        TopBar()
        if (x == null) { Skeleton(); return@Page }
        val c = card(x); val L = overallLevel(c.xp)
        val badges = x.optJSONArray("badges")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList()
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LevelAvatar(c.name, c.color, c.xp, 88.dp, c.frame); H1(c.name, align = TextAlign.Center)
            Small("@${c.username} · ${titleFor(L.lv)}", align = TextAlign.Center)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Played" to x.optInt("played"), "Won" to x.optInt("won"), "Best" to x.optInt("best_score")).forEach { (k, v) -> CardBox(Modifier.weight(1f), pad = 12.dp) { Label(k); Txt("$v", size = 22.sp, display = true) } }
        }
        h?.let { (w, l, d) ->
            CardBox { Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Label("You vs ${c.name}")
                Row { Txt("$w", size = 28.sp, color = p.good, display = true); Txt(" – ", size = 28.sp, display = true); Txt("$l", size = 28.sp, color = p.bad, display = true); if (d > 0) Txt(" – $d", size = 28.sp, display = true) }
            } }
        }
        if (id != s.me) when (rel) {
            "friends" -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Btn("Friends", Modifier.weight(1f), kind = "ghost", icon = "check") { s.toast("You're friends") }
                Btn("Draw", Modifier.weight(1f), icon = "pen") { s.launch { val g = s.game.drawOpen(id); s.go(Route.DrawGame(g.id)) } }
            }
            "sent" -> Btn("Request sent", Modifier.fillMaxWidth(), kind = "ghost", icon = "hourglass") { s.toast("Waiting for them to accept") }
            else -> Btn(if (rel == "incoming") "Accept request" else "Add friend", Modifier.fillMaxWidth(), kind = "cta", icon = "useradd") {
                s.launch {
                    val r = s.game.friendRequest(c.username)
                    rel = when (r) { "accepted", "already" -> "friends"; "sent", "pending" -> "sent"; else -> rel }
                    s.toast(when (r) { "already" -> "Already friends"; "accepted" -> "You are friends now!"; "blocked" -> BLOCKED_MSG; else -> "Request sent" })
                }
            }
        }
        SectionHead("Badges · ${badges.size}")
        BadgeGrid(BADGES.filter { it.id in badges }, badges)
        if (id != s.me) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Btn("Report", Modifier.weight(1f), kind = "ghost", icon = "flagx") { s.sheet = { ReportSheet(c) } }
            // mute: no invites, challenges or notifications from them, but you stay friends
            Btn(if (muted) "Unmute" else "Mute", Modifier.weight(1f), kind = "ghost", icon = "bell") {
                s.launch { s.game.mute(id, !muted); muted = !muted; s.toast(if (muted) tr("Muted {0}: no invites or notifications from them").replace("{0}", c.name) else tr("Unmuted {0}").replace("{0}", c.name)) }
            }
            Btn("Block", Modifier.weight(1f), kind = "danger", icon = "block") { s.sheet = { BlockSheet(c) } }
        }
    }
}

@Composable
fun HistoryScreen() {
    val s = LocalApp.current
    var list by remember { mutableStateOf<List<Match>?>(null) }
    LaunchedEffect(Unit) { list = try { s.game.history() } catch (e: Exception) { s.toast(e.message ?: ""); emptyList() } }
    Page {
        TopBar("Match history")
        val l = list
        when {
            l == null -> Skeleton()
            l.isEmpty() -> Empty("history", "No matches yet", "Play anything and it shows up here, round by round.")
            else -> { Small("Tap a match to see every question and both answers."); l.forEach { m -> MatchRow(m) { s.go(Route.Detail(m.id)) } } }
        }
    }
}

@Composable
fun DetailScreen(id: String) {
    val s = LocalApp.current; val p = pal
    var d by remember { mutableStateOf<Pair<Match, List<DetailRound>>?>(null) }
    val reported = remember { mutableStateListOf<Int>() }
    LaunchedEffect(id) { try { d = s.game.detail(id) } catch (e: Exception) { s.toast(e.message ?: "") } }
    Page {
        val x = d
        if (x == null) { TopBar("Every round"); Skeleton(); return@Page }
        val (m, rounds) = x; val t = s.topic(m.topic)
        val opp = m.players.firstOrNull { it.card.id != s.me && (m.mode != "challenge" || it.card.id == m.host) }
        val oppName = opp?.card?.name ?: m.bot?.name
        TopBar("Every round", "${t.name} · ${m.createdAt.take(10)}", right = {
            IconBtn("close", "Hide from history") {
                s.back()
                s.withUndo(tr("Match hidden from your history"), onUndo = { s.go(Route.Detail(id)) }) { s.game.hideMatch(id) }
            }
        })
        rounds.forEach { r ->
            val mine = r.picks[s.me]; val theirs = if (opp != null) r.picks[opp.card.id] else r.bot
            CardBox(pad = 14.dp) {
                Small(if (r.round == ROUNDS - 1) "BONUS ROUND" else "ROUND ${r.round + 1}")
                Txt(r.q, raw = true, weight = FontWeight.Medium, lineHeight = 21.sp)
                Txt("✓ ${r.a}", raw = true, weight = FontWeight.Bold, color = p.good)
                PickLine("You", mine)
                if (oppName != null && theirs != null) PickLine(oppName, theirs)
                Txt(if (r.round in reported) "Thanks, reported" else "Report a wrong question", Modifier.press(enabled = r.round !in reported, label = "Report") {
                    s.launch { s.game.report(m.id, r.round, "wrong"); reported.add(r.round); s.toast("Thanks! We'll check it") }
                }.padding(vertical = 4.dp), size = 12.sp, color = p.muted)
            }
        }
    }
}

@Composable
private fun PickLine(who: String, pk: DetailPick?) {
    val p = pal
    val text = when { pk == null || pk.choice == -1 -> "no answer"; pk.choice == 0 -> "right · +${pk.points}"; else -> pk.text ?: "wrong" }
    Row { Small("$who: ", lines = 1); Txt(text, size = 13.sp, weight = FontWeight.Medium, color = when { pk == null || pk.choice == -1 -> p.muted; pk.choice == 0 -> p.good; else -> p.bad }, lines = 2) }
}


const val BLOCKED_MSG = "You blocked this player. Unblock them in Settings first."
const val PRIVACY_URL = "https://dante3750.github.io/two-minds/privacy/"

fun openUrl(ctx: android.content.Context, url: String) {
    try { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))) } catch (_: Exception) { }
}

@Composable
fun DeleteAccountSheet() {
    val s = LocalApp.current; val p = pal
    var typed by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { Icon("close", 24.dp, p.bad); H2("Delete your account?") }
    Small("This permanently deletes your account, profile, matches, friends, couple streak and notes. It can't be undone.")
    Label("Type DELETE to confirm")
    Field(typed, { typed = it }, "DELETE", tag = "confirm-delete")
    msg?.let { Txt(it, size = 13.sp, color = p.bad) }
    Btn("Delete my account", Modifier.fillMaxWidth(), kind = "danger", busy = busy, enabled = typed.trim().equals("DELETE", true)) {
        busy = true
        s.launch {
            try { s.game.deleteAccount(); s.sheet = null; s.signOut(); s.toast("Your account was deleted") }
            catch (e: ApiException) { msg = e.message } finally { busy = false }
        }
    }
    Btn("Keep my account", Modifier.fillMaxWidth(), kind = "ghost") { s.sheet = null }
}

/** English / Hindi switch. Changes every screen at once and is remembered on this phone. */
@Composable
fun LangSeg() {
    val s = LocalApp.current
    Seg("Language", listOf("English" to (Lang.lang == "en"), "हिन्दी" to Lang.hi, "മലയാളം" to Lang.ml)) { Lang.set(s.app, listOf("en", "hi", "ml")[it]); s.syncLang() }
}
