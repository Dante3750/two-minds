package io.github.dante3750.twominds.screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.dante3750.twominds.LocalApp
import io.github.dante3750.twominds.Logo
import io.github.dante3750.twominds.Route
import io.github.dante3750.twominds.data.*
import io.github.dante3750.twominds.ui.*
import java.time.LocalDate
import java.time.ZoneOffset

const val RESTING = "Quick match is resting for a bit. Try a practice match!"

@Composable
fun HomeScreen() {
    val s = LocalApp.current; val p = pal; val prof = s.profile ?: return
    LaunchedEffect(Unit) { s.refreshInbox(); s.refreshProfile() }

    val lv = overallLevel(prof.card.xp); val tier = tierOf(prof.seasonPts)
    val today = LocalDate.now(ZoneOffset.UTC).toString(); val yesterday = LocalDate.now(ZoneOffset.UTC).minusDays(1).toString()
    val dayBefore = LocalDate.now(ZoneOffset.UTC).minusDays(2).toString()
    // a missed day is covered by the weekly streak freeze, so the streak still shows
    val streak = if (prof.streakDay == today || prof.streakDay == yesterday || (prof.streakDay == dayBefore && prof.freezeReady)) prof.streakCur else 0
    var lg by remember { mutableStateOf<League?>(null) }
    var day by remember { mutableStateOf<org.json.JSONObject?>(null) }
    var event by remember { mutableStateOf<org.json.JSONObject?>(null) }
    LaunchedEffect(prof.played, s.inbox) { day = try { s.game.myDay() } catch (_: Exception) { day }; event = try { s.game.currentEvent() } catch (_: Exception) { event } }
    LaunchedEffect(prof.weekPoints) { lg = try { s.game.league() } catch (_: Exception) { lg } }
    // tell them once when the freeze saved their streak
    LaunchedEffect(prof.freezeUsed) {
        val sp = s.app.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE)
        if (prof.freezeUsed == today && sp.getString("freeze_told", null) != today) {
            sp.edit().putString("freeze_told", today).apply()
            s.toast(tr("❄️ Your streak freeze saved your {0}-day streak").replace("{0}", "${prof.streakCur}"))
        }
    }
    val mine = (prof.topics.entries.sortedByDescending { it.value.xp }.map { s.topic(it.key) } + s.favTopics.map { s.topic(it) }).filter { it.id != "mixed" }.distinctBy { it.id }
    val row = (mine + s.playable.filter { it.id !in prof.topics }).distinctBy { it.id }.take(10)

    Page(tabs = true, onRefresh = { s.refreshProfile(); s.refreshInbox(); s.refreshTopics() }) {
        Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { Logo() }
            val waiting = inboxItems(s).size
            IconBtn("bell", "Inbox", badge = waiting > 0) { s.go(Route.Inbox) }
        }
        HomeBanners()
        AnnouncementBanner()
        SeasonCeremony()
        if (prof.guest) Banner(null, "user", p.gold, "You're playing as a guest", "Add your email to keep your progress", "Keep") { s.go(Route.Settings) }

        CardBox(Modifier.appear(1).press(label = "Your profile") { s.go(Route.Me) }) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                LevelAvatar(prof.card.name, prof.card.color, prof.card.xp, 52.dp, prof.card.frame)
                Column(Modifier.weight(1f)) {
                    H2("Hi, ${prof.card.name}")
                    Small("${titleFor(lv.lv)} · ${lv.need - lv.into} XP to level ${lv.lv + 1}", lines = 1)
                }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                lg?.let { l ->
                    val rank = l.rows.indexOfFirst { it.me } + 1
                    Chip(tr("{0} League").replace("{0}", tr(leagueName(l.tier))) + if (rank > 0) " · #$rank" else "", "trophy", leagueColor(l.tier)) { s.go(Route.League) }
                }
                // one streak for the whole app: play any 2 games a day
                val gs = day?.optInt("streak") ?: 0; val fz = day?.optInt("freezes") ?: 0
                Chip((if (gs > 0) tr("{0}-day streak").replace("{0}", "$gs") else tr("Start a streak")) + if (fz > 0) " · ❄️×$fz" else "", "flame", Color(0xFFFF9F43)) { s.go(Route.Streak) }
            }
            day?.let { DailyGoal(it) }
        }
        event?.let { EventCard(it) }
        TournamentCard()
        if (java.time.LocalDate.now().dayOfWeek.value in listOf(7, 1)) WrappedCard()

        // what needs me right now (the full list is behind the bell)
        InboxPreview(3)

        Box(Modifier.appear(2)) { Hero(onQuick = { if (s.on("quick")) s.sheet = { TopicPicker("Quick match on…") { s.startQuick(it) } } else s.toast(RESTING) },
            onAny = { if (s.on("quick")) s.startQuick("mixed") else s.toast(RESTING) }) }

        // today: what's fresh
        Row(Modifier.fillMaxWidth().appear(3), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val news = s.counts["news"]
            TodayCard(Modifier.weight(1f), "news", Color(0xFFF4212E), "Current Affairs",
                if ((news?.new ?: 0) > 0) "${news!!.new} new this week" else "From this week's news") { s.go(Route.TopicPage("news")) }
            if (s.on("daily")) TodayCard(Modifier.weight(1f), "sun", Color(0xFFE8A200), "Daily Duel", "Same 7 for everyone today") { s.startDaily() }
        }

        DailyQuestionCard()
        WeekMissions(prof)
        RulesOnce()

        SectionHead(if (mine.isNotEmpty()) "Your topics" else "Popular topics", "All ${s.playable.size}") { s.go(Route.Topics) }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            row.forEach { t -> TopicTile(t, Modifier.width(118.dp)) { s.go(Route.TopicPage(t.id)) } }
        }

    }
}

@Composable
internal fun TodayCard(modifier: Modifier, icon: String, color: Color, title: String, sub: String, onClick: () -> Unit) {
    val p = pal; val shape = RoundedCornerShape(20.dp)
    Column(modifier.press(label = title, onClick = onClick).clip(shape)
        .background(p.s1).border(OUTLINE, p.line2, shape).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(color.copy(alpha = if (p.dark) 0.18f else 0.12f)),
            contentAlignment = Alignment.Center) { Icon(icon, 20.dp, color, 2f) }
        Column {
            Txt(title, size = 15.sp, weight = FontWeight.Bold, lines = 1)
            Txt(sub, size = 12.sp, color = p.muted, lines = 1)
        }
    }
}

@Composable
private fun Banner(who: Card?, icon: String?, color: Color, title: String, sub: String, action: String, onClick: () -> Unit) {
    val p = pal; val shape = RoundedCornerShape(16.dp)
    Row(Modifier.fillMaxWidth().press(label = title, onClick = onClick).clip(shape).background(p.s1).border(OUTLINE, p.line2, shape).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (who != null) CardAvatar(who, 34.dp)
        else Box(Modifier.size(34.dp).clip(CircleShape).background(p.s3), contentAlignment = Alignment.Center) { Icon(icon ?: "bell", 18.dp, p.ink) }
        Column(Modifier.weight(1f)) { Txt(title, size = 14.sp, weight = FontWeight.Bold, lines = 1); Small(sub, lines = 1) }
        Box(Modifier.clip(RoundedCornerShape(999.dp)).background(p.ink).padding(horizontal = 14.dp, vertical = 8.dp)) { Txt(action, size = 13.sp, weight = FontWeight.Bold, color = p.bg) }
    }
}

@Composable
internal fun Way(icon: String, label: String, color: Color, count: Int = 0, onClick: () -> Unit) {
    val p = pal
    Column(Modifier.width(62.dp).press(label = label, onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(56.dp)) {
            Box(Modifier.size(56.dp).clip(CircleShape).background(color.copy(alpha = if (p.dark) 0.18f else 0.12f)), contentAlignment = Alignment.Center) { Icon(icon, 24.dp, color, 2f) }
            if (count > 0) Box(Modifier.align(Alignment.TopEnd).size(20.dp).clip(CircleShape).background(p.bad).border(2.dp, p.bg, CircleShape), contentAlignment = Alignment.Center) {
                Txt("$count", size = 10.sp, weight = FontWeight.Bold, color = Color.White, raw = true)
            }
        }
        Txt(label, size = 12.sp, weight = FontWeight.Medium, color = p.ink, lines = 1)
    }
}

@Composable
private fun Hero(onQuick: () -> Unit, onAny: () -> Unit) {
    // a plain card with the two-circles mark (two minds) in the corner
    val p = pal; val shape = RoundedCornerShape(20.dp)
    Box(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().clip(shape).background(p.s2)) {
            // the app's logo, the same art as the icon on the phone and in the Play Store
            androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(io.github.dante3750.twominds.R.drawable.ic_art), contentDescription = null,
                modifier = Modifier.align(Alignment.TopEnd).padding(18.dp).size(44.dp).clip(RoundedCornerShape(12.dp)))
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(Modifier.press(label = "Quick match", onClick = onQuick).padding(end = 70.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    HandTxt("quick match", size = 19.sp, color = p.goldText)
                    SerifTxt("Find an opponent", size = 28.sp, heavy = true, lineHeight = 32.sp)
                    Small("Pick a topic. Anyone playing it right now gets matched with you.")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Btn("Pick a topic", Modifier.weight(1f), kind = "cta", onClick = onQuick)
                    Btn("Any topic", Modifier.weight(1f), icon = "shuffle", onClick = onAny)
                }
            }
        }
    }
}

/** "Today: 1 of 2 games" with two dots that fill in */
@Composable
private fun DailyGoal(d: org.json.JSONObject) {
    val p = pal; val goal = d.optInt("goal", 2); val done = d.optInt("done").coerceAtMost(goal); val met = d.optBoolean("met")
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (met) p.good.copy(alpha = 0.10f) else p.s2).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(if (met) "check" else "flame", 18.dp, if (met) p.good else Color(0xFFFF9F43), 2.2f)
        Column(Modifier.weight(1f)) {
            Txt(if (met) tr("Today's goal done!") else tr("Today: {0} of {1} games").replace("{0}", "$done").replace("{1}", "$goal"), size = 14.sp, weight = FontWeight.SemiBold, raw = true)
            Small(if (met) "Come back tomorrow to keep your streak" else "Any game counts: quiz, draw, hum, word chain…")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { repeat(goal) { i -> Box(Modifier.size(10.dp).clip(CircleShape).background(if (i < done) (if (met) p.good else Color(0xFFFF9F43)) else p.line2)) } }
    }
}

/** a seasonal event: play N matches before it ends for a badge and a frame */
@Composable
private fun EventCard(e: org.json.JSONObject) {
    val s = LocalApp.current; val c = hex(e.optString("color", "#1d9bf0"))
    val goal = e.optInt("goal", 5); val done = e.optInt("done"); val ends = parseTs(e.optString("ends"))
    val daysLeft = ends?.let { java.time.Duration.between(java.time.Instant.now(), it).toDays().coerceAtLeast(0) } ?: 0
    CardBox(border = c) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(c.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) { Icon(e.optString("icon", "star"), 22.dp, c, 2f) }
            Column(Modifier.weight(1f)) {
                Txt(tr(e.optString("name")), size = 17.sp, weight = FontWeight.ExtraBold, raw = true)
                Small(tr("{0} days left · play {1} matches for the festive badge and the snow frame").replace("{0}", "$daysLeft").replace("{1}", "$goal"))
            }
        }
        Bar(done / goal.toFloat(), color = c)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Txt(if (done >= goal) tr("Unlocked! 🎉 Pick the frame in Edit profile") else tr("{0} of {1} matches").replace("{0}", "$done").replace("{1}", "$goal"), Modifier.weight(1f), size = 13.sp, weight = FontWeight.SemiBold, raw = true)
            e.optString("topic").takeIf { it.isNotBlank() }?.let { t -> Btn("Join in", kind = "cta", height = 38.dp, color = c) { s.go(Route.TopicPage(t)) } }
        }
    }
}

/** Sundays and Mondays: a look back at your week */
@Composable
private fun WrappedCard() {
    val s = LocalApp.current
    var w by remember { mutableStateOf<org.json.JSONObject?>(null) }
    LaunchedEffect(Unit) { w = try { s.game.myWrapped() } catch (_: Exception) { null } }
    val x = w ?: return
    if (x.optInt("days") == 0) return
    Banner(null, "calendar", Color(0xFF7856FF), tr("Your week in Two Minds"), tr("Played {0} of 7 days · tap to see it all").replace("{0}", "${x.optInt("days")}"), "Open") { s.sheet = { WrappedSheet(x) } }
}

@Composable
fun WrappedSheet(x: org.json.JSONObject) {
    val s = LocalApp.current; val p = pal; val ctx = androidx.compose.ui.platform.LocalContext.current
    val lines = buildList {
        add("bulb" to tr("{0} matches, {1} won").replace("{0}", "${x.optInt("matches")}").replace("{1}", "${x.optInt("wins")}"))
        x.optString("topic").takeIf { it.isNotBlank() && it != "null" }?.let { add("star" to tr("Favourite topic: {0}").replace("{0}", tr(s.topic(it).name))) }
        if (x.optInt("drawings") + x.optInt("guessed") > 0) add("pen" to tr("{0} drawings, {1} guessed").replace("{0}", "${x.optInt("drawings")}").replace("{1}", "${x.optInt("guessed")}"))
        if (x.optInt("hums") + x.optInt("named") > 0) add("music" to tr("{0} songs hummed, {1} named").replace("{0}", "${x.optInt("hums")}").replace("{1}", "${x.optInt("named")}"))
        if (x.optInt("words") > 0) add("link" to tr("{0} words chained").replace("{0}", "${x.optInt("words")}"))
        if (x.optInt("stories") > 0) add("book" to tr("{0} stories written").replace("{0}", "${x.optInt("stories")}"))
        if (x.optInt("mind") > 0) add("users" to tr("{0} Mind Match matches").replace("{0}", "${x.optInt("mind")}"))
        if (!x.isNull("rank") && x.optInt("of") > 1) add("trophy" to tr("#{0} of {1} among your friends").replace("{0}", "${x.optInt("rank")}").replace("{1}", "${x.optInt("of")}"))
    }
    H2("Your week")
    Small(tr("You played {0} of the last 7 days").replace("{0}", "${x.optInt("days")}"))
    CardBox {
        lines.forEach { (ic, t) -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { Icon(ic, 18.dp, p.ink2); Txt(t, size = 15.sp, raw = true) } }
    }
    Btn("Share my week", Modifier.fillMaxWidth(), kind = "green", icon = "share") {
        share(ctx, tr("My week in Two Minds:") + "\n" + lines.joinToString("\n") { "• " + it.second } + "\n" + ShareCard.PLAY)
    }
}

/** three goals for the week, reset every Monday: a reason to come back that isn't just the streak */
@Composable
private fun WeekMissions(prof: io.github.dante3750.twominds.data.Profile) {
    val p = pal
    val goals = listOf(
        Triple("gamepad", tr("Play 10 games"), prof.weekGames to 10),
        Triple("star", tr("Score 1,000 league points"), prof.weekPoints to 1000),
        Triple("flame", tr("Keep a 5-day streak"), prof.streakCur to 5),
    )
    val done = goals.count { (_, _, v) -> v.first >= v.second }
    SectionHead(tr("This week's missions · {0}/3").replace("{0}", "$done"))
    CardBox(pad = 14.dp) {
        goals.forEach { (icon, title, v) ->
            val (have, need) = v; val ok = have >= need
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(34.dp).clip(CircleShape).background(if (ok) p.good.copy(alpha = 0.15f) else p.s2), contentAlignment = Alignment.Center) {
                    Icon(if (ok) "check" else icon, 17.dp, if (ok) p.good else p.muted, 2.2f)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row { Txt(title, Modifier.weight(1f), size = 14.sp, weight = FontWeight.SemiBold, raw = true); Small("${minOf(have, need)}/$need") }
                    Bar(minOf(1f, have.toFloat() / need))
                }
            }
        }
    }
}

/** players who joined before the Community rules existed agree to them once */
@Composable
private fun RulesOnce() {
    val s = LocalApp.current
    val prefs = remember { s.app.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE) }
    LaunchedEffect(Unit) {
        if (!prefs.getBoolean("rules_ok", false)) s.sheet = {
            H2("Our Community rules")
            Small("Two Minds is for playing with friends and family. Be kind, play fair, and report anything that isn't OK. Messages between friends are quick phrases only.")
            Btn("Read the rules", Modifier.fillMaxWidth(), icon = "book") { s.sheet = null; s.go(Route.Rules) }
            Btn("I agree", Modifier.fillMaxWidth(), kind = "cta", icon = "check") { prefs.edit().putBoolean("rules_ok", true).apply(); s.sheet = null }
        }
    }
}
