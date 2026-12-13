package io.github.dante3750.twominds.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.dante3750.twominds.LocalApp
import io.github.dante3750.twominds.Route
import io.github.dante3750.twominds.data.*
import io.github.dante3750.twominds.ui.*
import org.json.JSONObject

/** one question for everyone today; answer it and see how everyone did */
@Composable
fun DailyQuestionCard() {
    val s = LocalApp.current; val p = pal
    var q by remember { mutableStateOf<JSONObject?>(null) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { q = try { s.game.dailyQuestion() } catch (_: Exception) { null } }
    val x = q ?: return
    val answered = x.optBoolean("answered"); val right = x.optString("right"); val mine = x.optString("mine")
    CardBox(Modifier.testTag("daily-q")) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon("bulb", 18.dp, Color(0xFFE8A200), 2f)
            Txt("Question of the day", Modifier.weight(1f), size = 13.sp, weight = FontWeight.Bold, color = p.ink2)
            if (!answered) Small("+10 XP")
        }
        Txt(x.optString("q"), size = 17.sp, weight = FontWeight.SemiBold, raw = true)
        val opts = x.optJSONArray("options")?.let { a -> (0 until a.length()).map { a.getString(it) } }.orEmpty()
        opts.forEach { o ->
            val isRight = answered && o == right; val isMine = answered && o == mine
            val bg = when { isRight -> p.good.copy(alpha = 0.16f); isMine -> p.bad.copy(alpha = 0.14f); else -> p.s2 }
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(bg)
                .then(if (!answered && !busy) Modifier.press(label = o) { busy = true; s.launch { try { q = s.game.answerDailyQuestion(o); s.refreshProfile() } catch (e: Exception) { s.toast(s.errorText(e)) }; busy = false } } else Modifier)
                .padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Txt(o, Modifier.weight(1f), size = 15.sp, raw = true)
                if (isRight) Icon("check", 18.dp, p.good, 2.4f) else if (isMine) Icon("close", 18.dp, p.bad, 2.4f)
            }
        }
        x.optJSONObject("stats")?.let { st ->
            Txt(tr("{0}% got it right · {1} played today").replace("{0}", "${st.optInt("pct")}").replace("{1}", "${st.optInt("n")}"), size = 13.sp, weight = FontWeight.SemiBold,
                color = if (mine == right) p.good else p.ink2, raw = true)
        }
    }
}

/** this weekend's tournament: one topic, best single score wins, top 3 get a badge */
@Composable
fun TournamentCard() {
    val s = LocalApp.current; val p = pal
    var t by remember { mutableStateOf<JSONObject?>(null) }
    LaunchedEffect(s.profile?.played) { t = try { s.game.tournament() } catch (_: Exception) { t } }
    val x = t ?: return
    val c = hex(x.optString("color", "#f59e0b")); val live = x.optBoolean("live")
    val starts = parseTs(x.optString("starts")); val ends = parseTs(x.optString("ends"))
    val now = java.time.Instant.now()
    fun left(i: java.time.Instant?): String { val d = i?.let { java.time.Duration.between(now, it) } ?: return ""; return if (d.toHours() >= 24) tr("{0} days").replace("{0}", "${d.toDays()}") else tr("{0} h").replace("{0}", "${d.toHours().coerceAtLeast(0)}") }
    val topic = s.topic(x.optString("topic"))
    val me = x.optJSONObject("me")
    CardBox(Modifier.press(label = x.optString("name")) { s.sheet = { TournamentSheet(x) } }, border = c) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(c.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) { Icon("trophy", 22.dp, c, 2f) }
            Column(Modifier.weight(1f)) {
                Txt(x.optString("name"), size = 17.sp, weight = FontWeight.ExtraBold, raw = true)
                Small(if (live) tr("{0} · ends in {1}").replace("{0}", tr(topic.name)).replace("{1}", left(ends)) else tr("{0} · starts in {1}").replace("{0}", tr(topic.name)).replace("{1}", left(starts)))
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Txt(if (me != null) tr("You're #{0} with {1} · {2} playing").replace("{0}", "${me.optInt("rank")}").replace("{1}", "${me.optInt("best")}").replace("{2}", "${x.optInt("players")}")
                else if (live) tr("Your best score in {0} counts. Top 3 win a badge.").replace("{0}", tr(topic.name)) else tr("Top 3 win a badge and frame"),
                Modifier.weight(1f), size = 13.sp, weight = FontWeight.SemiBold, raw = true)
            if (live) Btn("Play", kind = "cta", height = 38.dp, color = c) { s.startQuick(topic.id) }
        }
    }
}

@Composable
fun TournamentSheet(x: JSONObject) {
    val s = LocalApp.current
    H2(x.optString("name"))
    Small(tr("Best single score in {0} wins. 1st, 2nd and 3rd get a badge (and its frame).").replace("{0}", tr(s.topic(x.optString("topic")).name)))
    val top = x.optJSONArray("top")?.let { a -> (0 until a.length()).map { a.getJSONObject(it) } }.orEmpty()
    if (top.isEmpty()) Small("Nobody has played yet. Be first!")
    CardBox(pad = 10.dp) { top.forEach { r -> val c = card(r.getJSONObject("card")); BoardLine(r.optInt("rank") - 1, c, c.id == s.profile?.card?.id, "", "${r.optInt("best")}") } }
    if (x.optBoolean("live")) Btn("Play now", Modifier.fillMaxWidth(), kind = "cta") { s.sheet = null; s.startQuick(x.optString("topic")) }
}

/** news from us (set in the admin portal): shown until you close it */
@Composable
fun AnnouncementBanner() {
    val s = LocalApp.current; val p = pal
    val sp = remember { s.app.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE) }
    var list by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var hidden by remember { mutableStateOf(sp.getStringSet("ann_closed", emptySet()).orEmpty()) }
    LaunchedEffect(Unit) { list = try { s.game.announcements() } catch (_: Exception) { emptyList() } }
    val a = list.firstOrNull { it.optString("id") !in hidden } ?: return
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.p1.copy(alpha = 0.10f)).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon("bell", 20.dp, p.p1, 2f)
        Column(Modifier.weight(1f)) {
            Txt(a.optString("title"), weight = FontWeight.Bold, raw = true)
            a.optString("body").takeIf { it.isNotBlank() && it != "null" }?.let { Txt(it, size = 13.sp, color = p.ink2, raw = true) }
        }
        IconBtn("close", "Close") { hidden = hidden + a.optString("id"); sp.edit().putStringSet("ann_closed", hidden).apply() }
    }
}

/** the first open after a season ends: "You finished Gold!" with the frame you keep */
@Composable
fun SeasonCeremony() {
    val s = LocalApp.current; val p = pal; val ctx = LocalContext.current
    var r by remember { mutableStateOf<JSONObject?>(null) }
    LaunchedEffect(Unit) { r = try { s.game.seasonResult() } catch (_: Exception) { null } }
    val x = r ?: return
    val tier = TIERS.getOrElse(x.optInt("tier")) { TIERS[0] }
    val month = try { java.time.YearMonth.parse(x.optString("season")).month.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.getDefault()) } catch (_: Exception) { x.optString("season") }
    fun close() { val id = x.optString("season"); r = null; s.launch { try { s.game.seasonResultSeen(id) } catch (_: Exception) { } } }
    Dialog(onDismissRequest = { close() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val c = hex(tier.color)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(c.copy(alpha = 0.95f), Color(0xFF0F1419)))), contentAlignment = Alignment.Center) {
            Column(Modifier.padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Txt(tr("{0} season is over").replace("{0}", month), color = Color.White.copy(alpha = 0.8f), raw = true)
                Emblem(seasonEmblem(tier.id), 150.dp, "trophy")
                Txt(tr("You finished {0}!").replace("{0}", tr(tier.name)), size = 30.sp, weight = FontWeight.ExtraBold, color = Color.White, align = TextAlign.Center, display = true, raw = true)
                Txt(tr("{0} season points").replace("{0}", "${x.optInt("pts")}"), color = Color.White.copy(alpha = 0.85f), raw = true)
                Row(Modifier.clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.12f)).padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Avatar(s.profile?.card?.name ?: "?", s.profile?.card?.color ?: "#1d9bf0", 40.dp, tier.id)
                    Txt(tr("The {0} frame is yours to keep").replace("{0}", tr(tier.name)), color = Color.White, size = 14.sp, raw = true)
                }
                Spacer(Modifier.height(8.dp))
                Btn("Share", Modifier.fillMaxWidth(), kind = "green", icon = "share") {
                    share(ctx, tr("I finished the {0} season in {1} on Two Minds! 🏆").replace("{0}", month).replace("{1}", tr(tier.name)) + "\n" + ShareCard.PLAY)
                }
                Btn("Start the new season", Modifier.fillMaxWidth(), kind = "cta", color = Color.White) { close() }
            }
        }
    }
}
