package io.github.dante3750.twominds.screens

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.dante3750.twominds.LocalApp
import io.github.dante3750.twominds.Route
import io.github.dante3750.twominds.data.*
import io.github.dante3750.twominds.ui.*

private val CATS = listOf("all" to "All", "know" to "Knowledge", "pop" to "Pop culture", "world" to "World", "play" to "Sports & games")

@Composable
fun TopicsScreen() {
    val s = LocalApp.current
    var cat by remember { mutableStateOf("all") }; var q by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { s.refreshTopics() }
    val shown = s.playable.filter { (cat == "all" || it.category == cat) && it.name.contains(q.trim(), true) }
    val fresh = s.counts.values.sumOf { it.new }
    Page(tabs = true, onRefresh = { s.refreshTopics() }) {
        H1("Play")
        // quick ways to play a quiz
        SectionHead("Quiz")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            if (s.on("live")) Way("zap", "Live", Color(0xFF00BA7C)) { s.sheet = { FriendPicker("Play live with…") { f -> s.sheet = { TopicPicker("Pick a topic", mixed = true) { s.startLive(it, f.id) } } } } }
            Way("send", "Challenge", Color(0xFF1D9BF0)) { s.sheet = { TopicPicker("Challenge on…") { t -> s.sheet = { ChallengeChoice(t) } } } }
            Way("bot", "Practice", Color(0xFF7856FF)) { s.sheet = { TopicPicker("Practice on…") { s.startBot(it) } } }
            if (s.on("daily")) Way("sun", "Daily", Color(0xFFE8A200)) { s.startDaily() }
            Way("shuffle", "Any topic", Color(0xFFF4212E)) { if (s.on("quick")) s.startQuick("mixed") else s.toast(RESTING) }
        }
        // the other games
        SectionHead("Games")
        val games = buildList {
            if (s.on("draw")) add(GameT("pen", Color(0xFFE8A200), "Draw & Guess", "Draw, they guess", s.drawTurns.size + s.roomInvites.size) { s.go(Route.Draw) })
            if (s.on("hum")) add(GameT("music", HUM_COLOR, "Hum & Guess", "Hum, they name it", s.humWaiting.size) { s.go(Route.Hum) })
            if (s.on("words")) add(GameT("link", CHAIN_COLOR, "Word Chain", "Last letter, live", s.playInvites.count { it.kind == "chain" }) { s.go(Route.Words("chain")) })
            if (s.on("mind")) add(GameT("users", MIND_COLOR, "Mind Match", "Think alike", s.mindWaiting.size) { s.go(Route.Mind) })
            if (s.on("words")) add(GameT("book", STORY_COLOR, "One-Line Story", "A story, a line each", s.playInvites.count { it.kind == "story" }) { s.go(Route.Words("story")) })
            if (s.on("cards")) add(GameT("zap", CARDS_COLOR, "Card games", "Rummy, Gadha, Kachuful…", s.cardWaiting.size) { s.go(Route.Cards) })
            if (s.on("maths")) add(GameT("timer", MATHS_COLOR, "Speed Maths", "60 seconds of sums", s.mathWaiting.size) { s.go(Route.Maths) })
            if (s.on("couple")) add(GameT("heart", Color(0xFFF91880), "Couple corner", "Games for two", 0) { s.go(Route.Couple) })
        }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            games.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pair.forEach { g -> GameTile(g, Modifier.weight(1f)) }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        // every quiz topic
        SectionHead(if (fresh > 0) tr("Topics · {0} new this week").replace("{0}", "$fresh") else "Topics")
        Field(q, { q = it }, "Search topics")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CATS.forEach { (id, n) -> Chip(n, active = cat == id) { cat = id } }
        }
        TopicGrid(shown) { s.go(Route.TopicPage(it.id)) }
        if (shown.isEmpty()) Small(if (s.topics.isEmpty()) "Loading topics…" else "No topic matches \"$q\"", Modifier.fillMaxWidth(), align = TextAlign.Center)
    }
}

class GameT(val icon: String, val color: Color, val title: String, val sub: String, val count: Int, val onClick: () -> Unit)

/** a small square-ish tile for one game in the Play tab's grid */
@Composable
fun GameTile(g: GameT, modifier: Modifier) {
    val p = pal; val shape = RoundedCornerShape(16.dp)
    Box(modifier.press(label = g.title, onClick = g.onClick).clip(shape).background(p.s1).border(OUTLINE, p.line2, shape).padding(12.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(38.dp).clip(CircleShape).background(g.color.copy(alpha = if (p.dark) 0.18f else 0.12f)), contentAlignment = Alignment.Center) { Icon(g.icon, 20.dp, g.color, 2f) }
            Column { Txt(g.title, size = 14.sp, weight = FontWeight.Bold, lines = 1); Small(g.sub, lines = 1) }
        }
        if (g.count > 0) Box(Modifier.align(Alignment.TopEnd).size(20.dp).clip(CircleShape).background(p.bad), contentAlignment = Alignment.Center) { Txt("${g.count}", size = 10.sp, weight = FontWeight.Bold, color = Color.White, raw = true) }
    }
}

/** one game on the Play tab: icon, name, one line about it, and how many turns wait on me */
@Composable
fun GameCard(icon: String, color: Color, title: String, sub: String, count: Int, onClick: () -> Unit) {
    val p = pal; val shape = RoundedCornerShape(16.dp)
    Row(Modifier.fillMaxWidth().press(label = title, onClick = onClick).clip(shape).background(p.s1).border(OUTLINE, p.line2, shape).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(color.copy(alpha = if (p.dark) 0.18f else 0.12f)), contentAlignment = Alignment.Center) { Icon(icon, 22.dp, color, 2f) }
        Column(Modifier.weight(1f)) { Txt(title, size = 16.sp, weight = FontWeight.Bold); Small(sub, lines = 2) }
        if (count > 0) Box(Modifier.size(22.dp).clip(CircleShape).background(p.bad), contentAlignment = Alignment.Center) { Txt("$count", size = 11.sp, weight = FontWeight.Bold, color = Color.White, raw = true) }
        Icon("next", 18.dp, p.muted)
    }
}

@Composable
fun TopicScreen(id: String) {
    val s = LocalApp.current; val p = pal; val t = s.topic(id); val color = hex(t.color)
    var scope by remember { mutableStateOf("all") }
    var board by remember { mutableStateOf<List<BoardRow>?>(null) }
    LaunchedEffect(id, scope) { board = null; board = try { s.game.topicBoard(id, scope) } catch (_: Exception) { emptyList() } }
    val st = s.profile?.topics?.get(id); val L = levelOf(st?.xp ?: 0); val c = s.counts[id]

    Page {
        TopBar(sub = "Topic")
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(p.s1).border(OUTLINE, p.line2, RoundedCornerShape(26.dp))) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    TopicBadge(t, 60.dp)
                    Column(Modifier.weight(1f)) {
                        Txt(t.name, size = 26.sp, weight = FontWeight.Bold, color = p.ink, spacing = (-0.6).sp, lines = 2)
                        Txt(if (c != null) "${c.total} questions · ${c.fresh} you haven't seen${if (c.new > 0) " · ${c.new} new" else ""}" else "7 rounds · last one counts double", size = 13.sp, color = p.muted)
                        if (t.id == "news") Txt("Fresh questions from the news every week", size = 12.5.sp, weight = FontWeight.Bold, color = p.p1)
                    }
                }
                Txt("Lv ${L.lv} · ${titleFor(L.lv, TOPIC_TITLES)}", size = 12.5.sp, weight = FontWeight.Bold, color = p.ink2)
                Bar(L.pct, track = p.line)
            }
        }
        if (c != null && c.total > 0 && c.fresh == 0) {
            val other = s.playable.filter { it.id != id }.maxByOrNull { s.counts[it.id]?.fresh ?: 0 }
            CardBox(border = p.gold.copy(alpha = 0.5f)) {
                Txt("You've seen every question here", weight = FontWeight.Bold)
                Small("Matches still work: the ones you saw longest ago come back first. New questions arrive every week.")
                if (other != null) Btn(tr("Try {0}").replace("{0}", tr(other.name)), Modifier.fillMaxWidth(), icon = "shuffle") { s.replace(Route.TopicPage(other.id)) }
            }
        }
        Btn("Play", Modifier.fillMaxWidth(), sub = "Quick match with anyone playing now", kind = "cta", icon = "zap", height = 68.dp) { s.startQuick(id) }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            WayTile("users", "Live", "With a friend", Modifier.weight(1f)) { s.sheet = { FriendPicker("Play live with…") { f -> s.startLive(id, f.id) } } }
            WayTile("send", "Challenge", "They play later", Modifier.weight(1f)) { s.sheet = { ChallengeChoice(id) } }
        }
        WayTile("bot", "Practice", "${listOf("Easy", "Normal", "Hard")[s.bot]} bot", Modifier.fillMaxWidth()) { s.startBot(id) }
        if (st != null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Played" to st.played, "Won" to st.won, "Best" to st.best).forEach { (k, v) -> CardBox(Modifier.weight(1f), pad = 12.dp) { Label(k); Txt("$v", size = 22.sp, display = true) } }
        }
        SectionHead("Leaderboard")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Chip("Everyone", active = scope == "all") { scope = "all" }; Chip("Friends", active = scope == "friends") { scope = "friends" } }
        CardBox(pad = 10.dp) {
            val b = board
            when {
                b == null -> Skeleton()
                b.isEmpty() -> Small("Nobody yet. Be the first on the board.", Modifier.padding(6.dp))
                else -> b.take(20).forEachIndexed { i, r -> BoardLine(i, r.card, r.me, "Lv ${levelOf(r.points).lv} · best ${r.best}", "${r.points}") { s.go(Route.Player(r.card.id)) } }
            }
        }
    }
}

@Composable
fun WayTile(icon: String, title: String, sub: String, modifier: Modifier, onClick: () -> Unit) {
    val p = pal; val shape = RoundedCornerShape(16.dp)
    Row(modifier.press(label = title, onClick = onClick).clip(shape).background(p.s1).border(OUTLINE, p.line2, shape).padding(12.dp).heightIn(min = 40.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(38.dp).clip(CircleShape).background(p.gold.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) { Icon(icon, 20.dp, p.goldText, 2f) }
        Column(Modifier.weight(1f)) { Txt(title, size = 14.sp, weight = FontWeight.Bold, lines = 1); Small(sub, lines = 1) }
    }
}

@Composable
fun BoardLine(i: Int, c: Card, me: Boolean, sub: String, value: String, onClick: (() -> Unit)? = null) {
    val p = pal; val shape = RoundedCornerShape(12.dp)
    Row(Modifier.fillMaxWidth().then(if (onClick != null) Modifier.press(label = c.name, onClick = onClick) else Modifier).clip(shape)
        .background(if (me) p.bg else Color.Transparent).then(if (me) Modifier.border(1.5.dp, p.gold, shape) else Modifier).padding(8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Txt("${i + 1}", Modifier.width(22.dp), 14.sp, color = if (i == 0) p.goldText else p.muted, display = true, align = TextAlign.Center)
        CardAvatar(c, 32.dp)
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Txt(c.name + if (me) " (you)" else "", Modifier.weight(1f, fill = false), weight = FontWeight.Medium, lines = 1); LeagueTag(c.league, 18.dp)
            }
            Small(sub, lines = 1)
        }
        Txt(value, size = 17.sp, display = true)
    }
}
