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
    var recent by remember { mutableStateOf<List<Match>>(emptyList()) }
    LaunchedEffect(prof.played) { try { recent = s.game.history().take(3) } catch (_: Exception) { } }
    LaunchedEffect(Unit) { s.refreshInbox(); s.refreshProfile() }

    val lv = overallLevel(prof.card.xp); val tier = tierOf(prof.seasonPts)
    val today = LocalDate.now(ZoneOffset.UTC).toString(); val yesterday = LocalDate.now(ZoneOffset.UTC).minusDays(1).toString()
    val streak = if (prof.streakDay == today || prof.streakDay == yesterday) prof.streakCur else 0
    val mine = prof.topics.entries.sortedByDescending { it.value.xp }.map { s.topic(it.key) }.filter { it.id != "mixed" }
    val row = (mine + s.playable.filter { it.id !in prof.topics }).distinctBy { it.id }.take(10)

    Page(tabs = true) {
        Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { Logo() }
            IconBtn("history", "Match history") { s.go(Route.History) }
        }
        HomeBanners()

        CardBox(Modifier.appear(1).press(label = "Your profile") { s.go(Route.Me) }) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                LevelAvatar(prof.card.name, prof.card.color, prof.card.xp, 52.dp, prof.card.frame)
                Column(Modifier.weight(1f)) {
                    H2("Hi, ${prof.card.name}")
                    Small("${titleFor(lv.lv)} · ${lv.need - lv.into} XP to level ${lv.lv + 1}", lines = 1)
                }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip(if (streak > 0) "$streak-day streak" else "Start a streak", "flame", Color(0xFFFF9F43))
                Chip("${tier.name} · ${prof.seasonPts} pts", "medal", hex(tier.color))
                Chip("${prof.weekPoints} pts this week", "trophy", p.gold)
            }
        }

        s.inbox?.let { ib ->
            ib.challenges.forEach { m ->
                val h = m.player(m.host) ?: return@forEach
                Banner(h.card, null, p.gold, "${h.card.name} challenged you", "${s.topic(m.topic).name} · ${h.score} to beat", "Play") { s.go(Route.Challenge(m.id)) }
            }
            ib.results.take(2).forEach { r ->
                Banner(r.player, null, if (r.myScore > r.score) p.good else if (r.myScore < r.score) p.bad else p.gold, "${r.player.name} played your challenge",
                    "${s.topic(r.topic).name} · you ${r.myScore}–${r.score}", "See") { s.go(Route.Results(r.match)) }
            }
            if (ib.requests > 0) Banner(null, "useradd", p.p2, "${ib.requests} friend request${if (ib.requests > 1) "s" else ""}", "Tap to answer", "Open") { s.go(Route.Friends) }
        }

        Box(Modifier.appear(2)) { Hero(onQuick = { if (s.on("quick")) s.sheet = { TopicPicker("Quick match on…") { s.startQuick(it) } } else s.toast(RESTING) },
            onAny = { if (s.on("quick")) s.startQuick("mixed") else s.toast(RESTING) }) }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            if (s.on("live")) Way("zap", "Live", Color(0xFF3DDC97)) { s.sheet = { FriendPicker("Play live with…") { f -> s.sheet = { TopicPicker("Pick a topic", mixed = true) { s.startLive(it, f.id) } } } } }
            Way("send", "Challenge", Color(0xFF5CC8FF)) { s.sheet = { TopicPicker("Challenge on…") { s.startChallenge(it) } } }
            if (s.on("daily")) Way("sun", "Daily", Color(0xFFFFC53D)) { s.startDaily() }
            Way("bot", "Practice", Color(0xFFFF7A6B)) { s.sheet = { TopicPicker("Practice on…") { s.startBot(it) } } }
            if (s.on("couple")) Way("heart", "Couple", Color(0xFFFF7096)) { s.go(Route.Couple) }
        }
        if (s.on("draw")) DrawBanner { s.go(Route.Draw) }

        // today: what's fresh
        Row(Modifier.fillMaxWidth().appear(3), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val news = s.counts["news"]
            TodayCard(Modifier.weight(1f), "news", Color(0xFFEF4444), "Current Affairs",
                if ((news?.new ?: 0) > 0) "${news!!.new} new this week" else "From this week's news") { s.go(Route.TopicPage("news")) }
            if (s.on("daily")) TodayCard(Modifier.weight(1f), "sun", Color(0xFFFFC53D), "Daily Duel", "Same 7 for everyone today") { s.startDaily() }
        }

        // couple nudges: an unread love note, or your partner already answered today's questions
        val ib = s.inbox
        val note = ib?.notes?.firstOrNull()
        if (note != null || ib?.partnerWaiting == true) {
            val shape = RoundedCornerShape(20.dp); val pink = p.p1
            Row(Modifier.fillMaxWidth().press(label = "Open couple corner") { s.go(Route.Couple) }.clip(shape).background(p.s1)
                .border(OUTLINE, p.outline, shape).padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(if (note != null) "heart" else "sun", 26.dp, pink)
                Column(Modifier.weight(1f)) {
                    if (note != null) { Txt("Note from ${note.from.name}", weight = FontWeight.Bold); Small(note.body, lines = 2) }
                    else { Txt("Your turn ❤️", weight = FontWeight.Bold); Small("Your partner answered today's 3 questions about you two") }
                }
                Icon("next", 18.dp, p.muted)
            }
        }

        SectionHead(if (mine.isNotEmpty()) "Your topics" else "Popular topics", "All ${s.playable.size}") { s.go(Route.Topics) }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            row.forEach { t -> TopicTile(t, Modifier.width(118.dp)) { s.go(Route.TopicPage(t.id)) } }
        }

        if (recent.isNotEmpty()) {
            SectionHead("Recent matches", "See all") { s.go(Route.History) }
            recent.forEach { m -> MatchRow(m) { s.go(Route.Detail(m.id)) } }
        }
    }
}

@Composable
private fun TodayCard(modifier: Modifier, icon: String, color: Color, title: String, sub: String, onClick: () -> Unit) {
    val p = pal; val shape = RoundedCornerShape(20.dp)
    Column(modifier.press(label = title, onClick = onClick).clip(shape)
        .background(p.s1).border(OUTLINE, p.outline, shape).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(p.s1).background(color.copy(alpha = 0.3f)).border(2.dp, p.outline, CircleShape),
            contentAlignment = Alignment.Center) { Icon(icon, 20.dp, p.ink, 2.1f) }
        Column {
            Txt(title, size = 15.sp, weight = FontWeight.Bold, lines = 1)
            Txt(sub, size = 12.sp, color = p.muted, lines = 1)
        }
    }
}

@Composable
private fun Banner(who: Card?, icon: String?, color: Color, title: String, sub: String, action: String, onClick: () -> Unit) {
    val p = pal; val shape = RoundedCornerShape(16.dp)
    Row(Modifier.fillMaxWidth().press(label = title, onClick = onClick).clip(shape).background(p.s1).border(OUTLINE, p.outline, shape).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (who != null) Avatar(who.name, who.color, 34.dp, who.frame)
        else Box(Modifier.size(34.dp).clip(CircleShape).background(p.s3), contentAlignment = Alignment.Center) { Icon(icon ?: "bell", 18.dp, p.ink) }
        Column(Modifier.weight(1f)) { Txt(title, size = 14.sp, weight = FontWeight.Bold, lines = 1); Small(sub, lines = 1) }
        Box(Modifier.clip(RoundedCornerShape(12.dp)).background(p.gold).border(OUTLINE, p.outline, RoundedCornerShape(12.dp)).padding(horizontal = 14.dp, vertical = 8.dp)) { Txt(action, size = 13.sp, weight = FontWeight.Bold, color = p.goldInk) }
    }
}

/** Draw & Guess: a strip under the ways to play, with how many drawings wait on me */
@Composable
private fun DrawBanner(onClick: () -> Unit) {
    val s = LocalApp.current; val p = pal; val shape = RoundedCornerShape(18.dp)
    var waiting by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { waiting = try { s.game.drawList().count { it.myTurn } } catch (_: Exception) { 0 } }
    PressBox(Modifier.fillMaxWidth(), "Draw & Guess", true, LIP, shape, p.outline, onClick) {
        Row(Modifier.clip(shape).background(p.s1).border(2.dp, p.outline, shape).padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(Color(0xFFE86FA8).copy(alpha = if (p.dark) 0.35f else 0.26f)).border(2.dp, p.outline, CircleShape),
                contentAlignment = Alignment.Center) { Icon("pen", 20.dp, p.ink, 2.1f) }
            Column(Modifier.weight(1f)) {
                SerifTxt("Draw & Guess", size = 18.sp, heavy = true)
                Small(if (waiting > 0) tr("{0} waiting for you").replace("{0}", "$waiting") else tr("Draw and guess with friends"), lines = 1, color = if (waiting > 0) p.goldText else p.muted)
            }
            if (waiting == 0) HandTxt("new!", size = 18.sp, color = p.bad) else Box(Modifier.size(24.dp).clip(CircleShape).background(p.bad), contentAlignment = Alignment.Center) {
                Txt("$waiting", size = 12.sp, weight = FontWeight.Bold, color = Color.White, raw = true) }
            Icon("next", 18.dp, p.muted)
        }
    }
}

@Composable
private fun Way(icon: String, label: String, color: Color, onClick: () -> Unit) {
    val p = pal; val shape = RoundedCornerShape(18.dp)
    Column(Modifier.width(62.dp).press(label = label, onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(56.dp, 59.dp)) {
            Box(Modifier.align(Alignment.BottomCenter).size(56.dp).clip(CircleShape).background(p.outline))
            Box(Modifier.align(Alignment.TopCenter).size(56.dp).clip(CircleShape).background(p.s1).background(color.copy(alpha = if (p.dark) 0.35f else 0.26f))
                .border(2.dp, p.outline, CircleShape), contentAlignment = Alignment.Center) { Icon(icon, color = p.ink, stroke = 2.1f) }
        }
        Txt(label, size = 11.5.sp, weight = FontWeight.Medium, color = p.ink2, lines = 1)
    }
}

@Composable
private fun Hero(onQuick: () -> Unit, onAny: () -> Unit) {
    // a paper card "stuck" on the page: ink outline, a solid offset edge, and two overlapping circles (two minds)
    val p = pal; val shape = RoundedCornerShape(24.dp)
    Box(Modifier.fillMaxWidth().padding(end = 5.dp, bottom = 5.dp)) {
        Box(Modifier.matchParentSize().offset(5.dp, 5.dp).clip(shape).background(p.outline))
        Box(Modifier.fillMaxWidth().clip(shape).background(p.s1).border(2.dp, p.outline, shape)) {
            Canvas(Modifier.align(Alignment.TopEnd).padding(14.dp).size(70.dp, 48.dp)) {
                val r = size.height / 2; val w = 2.dp.toPx()
                drawCircle(p.p1.copy(alpha = 0.85f), r, Offset(r, r)); drawCircle(p.p2.copy(alpha = 0.85f), r, Offset(size.width - r, r))
                drawCircle(p.outline, r, Offset(r, r), style = Stroke(w)); drawCircle(p.outline, r, Offset(size.width - r, r), style = Stroke(w))
            }
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(Modifier.press(label = "Quick match", onClick = onQuick).padding(end = 70.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    HandTxt("quick match", size = 21.sp, color = p.goldText)
                    SerifTxt("Find an opponent", size = 30.sp, heavy = true, lineHeight = 33.sp)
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
