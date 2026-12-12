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
                val gs = day?.optInt("streak") ?: 0
                Chip(if (gs > 0) tr("{0}-day streak").replace("{0}", "$gs") else tr("Start a streak"), "flame", Color(0xFFFF9F43))
            }
            day?.let { DailyGoal(it) }
        }
        event?.let { EventCard(it) }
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
        if (who != null) Avatar(who.name, who.color, 34.dp, who.frame)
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
