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
    var tab by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(0) }
    var g by remember { mutableStateOf<org.json.JSONObject?>(null) }
    var pinned by remember { mutableStateOf<List<String>?>(null) }
    suspend fun load() { s.refreshProfile(); g = try { s.game.profileGames(prof.card.id) } catch (_: Exception) { g } }
    LaunchedEffect(Unit) { load() }
    val L = overallLevel(prof.card.xp); val tier = tierOf(prof.seasonPts); val next = TIERS.firstOrNull { it.from > prof.seasonPts }
    val acc = if (prof.answered > 0) prof.correct * 100 / prof.answered else 0
    val show = pinned ?: g?.optJSONArray("showcase")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList()
    val top = prof.topics.entries.sortedByDescending { it.value.xp }.take(4)

    Page(tabs = true, onRefresh = { load() }) {
        Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
            H1("Profile", Modifier.weight(1f)); IconBtn("book", "Saved questions") { s.go(Route.Saved) }; IconBtn("history", "Match history") { s.go(Route.History) }; IconBtn("gear", "Settings") { s.go(Route.Settings) }
        }
        ProfileHeader(prof.card, "@${prof.card.username} · ${tr(titleFor(L.lv))}\n" + tr("{0} XP to level {1}").replace("{0}", "${L.need - L.into}").replace("{1}", "${L.lv + 1}")) {
            IconBtn("pen", "Edit profile") { s.sheet = { EditProfileSheet() } }
        }
        StatRow(listOf(tr("Played") to "${prof.played}", tr("Won") to "${prof.won}", tr("Correct") to "$acc%", tr("Best streak") to "${prof.streakBest}"))
        ShowcaseRow(show, own = true)
        Tabs(listOf("Overview", "Games", "Badges"), tab) { tab = it }
        Column(Modifier.fillMaxWidth().swipeTabs(tab, 3) { tab = it }, verticalArrangement = Arrangement.spacedBy(12.dp)) { when (tab) {
            0 -> {
                CardBox {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        val tc = hex(tier.color)
                        Emblem(seasonEmblem(tier.id), 60.dp, "medal")
                        Column(Modifier.weight(1f)) {
                            Txt(tr("{0} · {1} season").replace("{0}", tr(tier.name)).replace("{1}", tr(LocalDate.now().month.name.lowercase().replaceFirstChar { it.uppercase() })), weight = FontWeight.Bold, raw = true)
                            Small("${prof.seasonPts} pts" + if (next != null) " · ${next.from - prof.seasonPts} to ${next.name}" else " · top tier!")
                        }
                    }
                    if (next != null) Bar((prof.seasonPts - tier.from).toFloat() / (next.from - tier.from))
                }
                // your year so far, in one tap
                Btn(tr("Your {0} in Two Minds").replace("{0}", "${LocalDate.now().year}"), Modifier.fillMaxWidth(), icon = "star") { s.sheet = { YearSheet(prof) } }
                PlayCalendar(g?.optJSONObject("calendar"))
                DrawingGallery(g?.optJSONArray("drawings")?.let { a -> (0 until a.length()).map { a.getJSONObject(it) } } ?: emptyList())
                if (top.isNotEmpty()) {
                    SectionHead("Top topics")
                    CardBox {
                        top.forEach { (id, st) ->
                            val t = s.topic(id); val l = levelOf(st.xp)
                            Row(Modifier.press(label = t.name) { s.go(Route.TopicPage(id)) }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                TopicBadge(t, 36.dp)
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row { Txt(t.name, Modifier.weight(1f), 13.5.sp, FontWeight.Medium, lines = 1); Small("Lv ${l.lv} · ${titleFor(l.lv, TOPIC_TITLES)}" + if (st.played > 0) " · " + tr("{0}% wins").replace("{0}", "${st.won * 100 / st.played}") else "") }
                                    Bar(l.pct)
                                }
                            }
                        }
                    }
                }
            }
            1 -> GamesTab(prof, g, Triple(prof.played, prof.won, acc))
            else -> BadgesTab(prof.badges, show) { id ->
                val nextPins = if (id in show) show - id else (show + id).takeLast(3)
                pinned = nextPins
                s.launch { s.game.setShowcase(nextPins) }
            }
        } }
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
                    Column(Modifier.weight(1f).clip(shape).background(if (on) Color(b.colors.second).copy(alpha = if (p.dark) 0.16f else 0.08f) else p.s1).padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        BadgeMedal(b, on)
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
    var g by remember { mutableStateOf<org.json.JSONObject?>(null) }
    var rel by remember { mutableStateOf("none") }          // none · friends · sent · incoming
    var muted by remember { mutableStateOf(false) }
    var tab by remember { mutableIntStateOf(0) }
    LaunchedEffect(id) {
        try {
            o = s.game.profileOf(id)
            g = try { s.game.profileGames(id) } catch (_: Exception) { null }
            if (id != s.me) {
                h = s.game.h2h(id)
                muted = try { s.game.myMutes().any { it.id == id } } catch (_: Exception) { false }
                rel = s.game.friends().find { it.card.id == id }?.let { f -> if (f.accepted) "friends" else if (f.incoming) "incoming" else "sent" } ?: "none"
            }
        } catch (e: Exception) { s.toast(s.errorText(e)) }
    }
    val x = o
    Page {
        TopBar(right = if (id != s.me && x != null) ({ IconBtn("more", "More") { s.sheet = { PlayerMoreSheet(card(x), muted) { muted = it } } } }) else null)
        if (x == null) { Skeleton(); return@Page }
        val c = card(x); val L = overallLevel(c.xp)
        val badges = x.optJSONArray("badges")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList()
        ProfileHeader(c, "@${c.username} · ${tr(titleFor(L.lv))}")
        val played = x.optInt("played"); val won = x.optInt("won")
        StatRow(listOf(tr("Played") to "$played", tr("Won") to "$won", tr("Best") to "${x.optInt("best_score")}", tr("Best streak") to "${x.optInt("streak_best")}"))
        ShowcaseRow(g?.optJSONArray("showcase")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList(), own = false)
        if (id != s.me) when (rel) {
            "friends" -> {
                // everything you can play with them, one tap away
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Btn("Challenge", Modifier.weight(1f), kind = "cta", icon = "swords") { s.startChallenge("mixed", id) }
                    Btn("Draw", Modifier.weight(1f), icon = "pen") { s.launch { val dg = s.game.drawOpen(id); s.go(Route.DrawGame(dg.id)) } }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Btn("Hum", Modifier.weight(1f), icon = "music") { s.go(Route.HumRecord(c)) }
                    Btn("Chain", Modifier.weight(1f), icon = "link") { s.launch { val r = s.game.playInvite(id, "chain"); s.go(Route.PlayRoom(r.id)) } }
                    Btn("Mind", Modifier.weight(1f), icon = "users") { s.launch { val m = s.game.mindStart(id); s.go(Route.MindGame(m.id)) } }
                }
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
        if (id != s.me) VsCard(c, h, g?.optJSONObject("vs"))
        Tabs(listOf("Overview", "Games", "Badges"), tab) { tab = it }
        Column(Modifier.fillMaxWidth().swipeTabs(tab, 3) { tab = it }, verticalArrangement = Arrangement.spacedBy(12.dp)) { when (tab) {
            0 -> {
                if (g?.has("calendar") != true) Small("Add each other as friends to see when they play and what they draw.")
                PlayCalendar(g?.optJSONObject("calendar"))
                DrawingGallery(g?.optJSONArray("drawings")?.let { a -> (0 until a.length()).map { a.getJSONObject(it) } } ?: emptyList())
            }
            1 -> GamesTab(null, g, Triple(played, won, 0).let { Triple(it.first, it.second, 0) })
            else -> if (badges.isEmpty()) Small("No badges yet.") else BadgesTab(badges, emptyList(), null)
        } }
    }
}

/** report, mute and block live behind the ⋯ button, out of the way */
@Composable
private fun PlayerMoreSheet(c: Card, muted: Boolean, setMuted: (Boolean) -> Unit) {
    val s = LocalApp.current
    H2(c.name)
    Btn(if (muted) "Unmute" else "Mute", Modifier.fillMaxWidth(), sub = "No invites, challenges or notifications from them", icon = "bell") {
        s.sheet = null
        s.launch { s.game.mute(c.id, !muted); setMuted(!muted); s.toast(if (!muted) tr("Muted {0}: no invites or notifications from them").replace("{0}", c.name) else tr("Unmuted {0}").replace("{0}", c.name)) }
    }
    Btn("Report", Modifier.fillMaxWidth(), icon = "flagx") { s.sheet = { ReportSheet(c) } }
    Btn("Block", Modifier.fillMaxWidth(), kind = "danger", icon = "block") { s.sheet = { BlockSheet(c) } }
    Btn("Cancel", Modifier.fillMaxWidth(), kind = "ghost") { s.sheet = null }
}

@Composable
fun HistoryScreen() {
    val s = LocalApp.current
    var list by remember { mutableStateOf<List<Match>?>(null) }
    LaunchedEffect(Unit) { list = try { s.game.history() } catch (e: Exception) { s.toast(s.errorText(e)); emptyList() } }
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
    LaunchedEffect(id) { try { d = s.game.detail(id) } catch (e: Exception) { s.toast(s.errorText(e)) } }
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

/** a little recap card: your numbers for the year, ready to screenshot */
@Composable
private fun YearSheet(prof: io.github.dante3750.twominds.data.Profile) {
    val s = LocalApp.current; val p = pal
    val acc = if (prof.answered > 0) prof.correct * 100 / prof.answered else 0
    val top = prof.topics.entries.maxByOrNull { it.value.xp }?.let { s.topic(it.key) }
    val sol = s.app.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE).getInt("sol_won", 0)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(BLUE).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Txt(tr("Your {0} in Two Minds").replace("{0}", "${LocalDate.now().year}"), size = 22.sp, weight = FontWeight.ExtraBold, color = androidx.compose.ui.graphics.Color.White, raw = true)
        listOf(
            tr("Games played") to "${prof.played}", tr("Wins") to "${prof.won}", tr("Answers right") to "$acc%",
            tr("Best streak") to tr("{0} days").replace("{0}", "${prof.streakBest}"), tr("Badges") to "${prof.badges.size}",
        ).plus(if (top != null) listOf(tr("Favourite topic") to top.name) else emptyList())
            .plus(if (sol > 0) listOf(tr("Solitaire solved") to "$sol") else emptyList())
            .chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { (k, v) ->
                        Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(androidx.compose.ui.graphics.Color.White.copy(alpha = 0.16f)).padding(12.dp)) {
                            Txt(v, size = 22.sp, weight = FontWeight.ExtraBold, color = androidx.compose.ui.graphics.Color.White, lines = 1, raw = true)
                            Txt(k, size = 12.sp, color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.85f), raw = true)
                        }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        Txt("@" + prof.card.username, size = 13.sp, color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.85f), raw = true)
    }
    Small("Take a screenshot to share it.", Modifier.fillMaxWidth(), align = androidx.compose.ui.text.style.TextAlign.Center)
}
