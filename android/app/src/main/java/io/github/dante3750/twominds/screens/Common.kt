package io.github.dante3750.twominds.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.dante3750.twominds.*
import io.github.dante3750.twominds.data.*
import io.github.dante3750.twominds.ui.*

const val WEB_BASE = "https://dante3750.github.io/two-minds/"
/** Postgres timestamps ("2026-01-02 10:00:00+00" or ISO) to an Instant */
fun parseTs(ts: String): java.time.Instant? = try { java.time.Instant.parse(ts.replace(" ", "T").let { if (it.endsWith("Z") || it.contains("+")) it.replace(Regex("\\+00(:00)?$"), "Z") else it + "Z" }) } catch (_: Exception) { try { java.time.OffsetDateTime.parse(ts.replace(" ", "T")).toInstant() } catch (_: Exception) { null } }
/** "now", "5m", "3h", "2d" */
fun ago(ts: String): String {
    val t = parseTs(ts) ?: return ""
    val m = java.time.Duration.between(t, java.time.Instant.now()).toMinutes()
    return when { m < 1 -> tr("now"); m < 60 -> "${m}m"; m < 60 * 24 -> "${m / 60}h"; else -> "${m / 60 / 24}d" }
}
fun challengeUrl(id: String) = "${WEB_BASE}app/?m=$id"

fun share(ctx: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, tr(text))
    ctx.startActivity(Intent.createChooser(send, tr("Send with")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
fun copy(ctx: Context, text: String) {
    (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Two Minds", text))
}

@Composable
fun TopBar(title: String? = null, sub: String? = null, right: @Composable (() -> Unit)? = null) {
    val s = LocalApp.current
    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        IconBtn("back", "Back") { s.back() }
        Column(Modifier.weight(1f)) {
            if (title != null) H1(title)
            if (sub != null) Small(sub, lines = 1)
        }
        right?.invoke()
    }
}

@Composable
fun TopicBadge(t: Topic, size: Dp = 36.dp, bg: Color = pal.p1.copy(alpha = 0.12f)) = TopicSticker(t, size)

/** A topic's sticker: its line icon on a round patch of the topic colour, outlined in ink */
@Composable
fun TopicSticker(t: Topic, size: Dp = 44.dp) {
    val p = pal; val c = hex(t.color)
    Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.3f)).background(c.copy(alpha = if (p.dark) 0.2f else 0.14f)),
        contentAlignment = Alignment.Center) { Icon(t.icon, size * 0.5f, if (p.dark) c else mix(c, Color.Black, 0.25f), 2f) }
}

@Composable
fun TopicTile(t: Topic, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val s = LocalApp.current; val p = pal; val st = s.profile?.topics?.get(t.id); val c = s.counts[t.id]
    val sub = when { st != null -> "Level ${levelOf(st.xp).lv}"; c != null && c.new > 0 -> "${c.new} new"; else -> "" }
    val shape = RoundedCornerShape(22.dp)
    Box(modifier.heightIn(min = 122.dp).press(label = t.name, onClick = onClick).clip(shape).background(p.s1).border(OUTLINE, p.line2, shape)) {
        Column(Modifier.padding(12.dp).heightIn(min = 98.dp), verticalArrangement = Arrangement.SpaceBetween) {
            TopicSticker(t, 42.dp)
            Column {
                Txt(t.name, size = 13.sp, weight = FontWeight.Bold, color = p.ink, lines = 2)
                if (sub.isNotEmpty()) Txt(sub, size = 11.sp, weight = FontWeight.Medium, color = if (c != null && c.new > 0 && st == null) p.goldText else p.muted)
            }
        }
        if (c != null && c.new > 0 && st != null) HandTxt("new!", Modifier.align(Alignment.TopEnd).padding(10.dp).graphicsLayer { }, 18.sp, p.goldText)
    }
}

/** A grid of tiles, three to a row. */
@Composable
fun TopicGrid(list: List<Topic>, onPick: (Topic) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        list.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { t -> TopicTile(t, Modifier.weight(1f)) { onPick(t) } }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
fun TopicPicker(title: String, mixed: Boolean = true, onPick: (String) -> Unit) {
    val s = LocalApp.current
    H2(title)
    TopicGrid((if (mixed) listOf(MIXED) else emptyList()) + s.playable) { s.sheet = null; onPick(it.id) }
}

@Composable
fun FriendPicker(title: String, onPick: (Card) -> Unit) {
    val s = LocalApp.current; val p = pal
    var list by remember { mutableStateOf<List<Friend>?>(null) }
    LaunchedEffect(Unit) { list = try { s.game.friends() } catch (_: Exception) { emptyList() } }
    H2(title)
    // friends who are around right now first, with a green dot, so live invites go to someone who'll see them
    val online = { f: Friend -> parseTs(f.lastSeen)?.let { java.time.Duration.between(it, java.time.Instant.now()).toMinutes() < 5 } == true }
    val fr = list?.filter { it.accepted }?.sortedByDescending { online(it) }
    when {
        fr == null -> Skeleton()
        fr.isEmpty() -> { Small("Add a friend first: share your code from the Friends tab."); Btn("Go to Friends", Modifier.fillMaxWidth(), icon = "users") { s.sheet = null; s.go(Route.Friends) } }
        else -> fr.forEach { f ->
            Row(Modifier.fillMaxWidth().press(label = f.card.name) { s.sheet = null; onPick(f.card) }.clip(RoundedCornerShape(16.dp)).background(p.bg).border(OUTLINE, p.line2, RoundedCornerShape(16.dp)).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box { CardAvatar(f.card, 36.dp); if (online(f)) Box(Modifier.align(Alignment.BottomEnd).size(11.dp).clip(CircleShape).background(p.good).border(2.dp, p.bg, CircleShape)) }
                Column(Modifier.weight(1f)) { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) { Txt(f.card.name, Modifier.weight(1f, fill = false), weight = FontWeight.Bold, lines = 1); LeagueTag(f.card.league) }; Small(if (online(f)) "online now" else "@${f.card.username}") }
                Icon("next", 18.dp, p.muted)
            }
        }
    }
}

@Composable
fun MatchRow(m: Match, onClick: () -> Unit) {
    val s = LocalApp.current; val p = pal; val t = s.topic(m.topic)
    val mine = m.player(s.me); val opp = m.players.firstOrNull { it.card.id != s.me && (m.mode != "challenge" || it.card.id == m.host) }
    val r = mine?.result
    val col = when (r) { "w" -> p.good; "l" -> p.bad; "d" -> p.goldText; else -> p.muted }
    val word = when (r) { "w" -> "WON"; "l" -> "LOST"; "d" -> "DRAW"; else -> "PLAYED" }
    val who = opp?.card?.name ?: m.bot?.name ?: if (m.mode == "daily") "everyone" else "anyone"
    val mode = mapOf("bot" to "Practice", "live" to "Live", "quick" to "Quick match", "replay" to "Quick match", "challenge" to "Challenge", "daily" to "Daily")[m.mode]
    val shape = RoundedCornerShape(16.dp)
    Row(Modifier.fillMaxWidth().press(label = "${t.name} $word", onClick = onClick).clip(shape).background(p.s1).border(OUTLINE, p.line2, shape).padding(12.dp).heightIn(min = 40.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        TopicBadge(t, 36.dp)
        Column(Modifier.weight(1f)) {
            Txt(t.name, size = 14.sp, weight = FontWeight.Bold, lines = 1)
            Small("$mode${if (m.practice) " practice" else ""} vs $who · ${m.createdAt.take(10)}", lines = 1)
        }
        Column(horizontalAlignment = Alignment.End) {
            Txt("${mine?.score ?: 0}${if (opp != null) "–${opp.score}" else ""}", size = 16.sp, display = true)
            Txt(word, size = 11.sp, weight = FontWeight.Bold, color = col, spacing = 0.5.sp)
        }
    }
}

/** match screens sit on the same dotted paper as the rest of the app */
@Composable
fun GameBackground(color: Color) {
    val p = pal
    Box(Modifier.fillMaxSize().background(p.bg))
}

/** Challenge on a topic: straight to a friend's inbox, or a link for anyone */
@Composable
fun ChallengeChoice(topic: String) {
    val s = LocalApp.current
    H2(tr("Challenge on {0}").replace("{0}", tr(s.topic(topic).name)))
    Small("You play first. They play the same 7 questions later and try to beat your score.")
    Btn("A friend", Modifier.fillMaxWidth(), sub = "Lands in their inbox", kind = "cta", icon = "useradd") {
        s.sheet = { FriendPicker("Challenge…") { f -> s.sheet = null; s.startChallenge(topic, f.id) } }
    }
    Btn("Anyone, with a link", Modifier.fillMaxWidth(), sub = "Share it on WhatsApp or anywhere", icon = "link") { s.sheet = null; s.startChallenge(topic) }
}

// ---------------------------------------------------------------- starting matches
fun AppState.startBot(topic: String) = launch { val m = game.startMatch("bot", topic, bot = bot, timeMs = timeMs); Sfx.play("vs"); go(Route.Play(m)) }
fun AppState.startChallenge(topic: String, friend: String? = null, rematch: String? = null) = launch { val m = game.startMatch("challenge", topic, opponent = friend, timeMs = timeMs, rematch = rematch); Sfx.play("vs"); go(Route.Play(m)) }
fun AppState.startDaily() = launch {
    val m = game.startMatch("daily", "daily", timeMs = 10000)
    if (m.practice) toast("Today's score is already in. This one is practice")
    Sfx.play("vs"); go(Route.Play(m))
}
fun AppState.startLive(topic: String, friend: String, rematch: String? = null) = launch { val m = game.startMatch("live", topic, opponent = friend, timeMs = timeMs, rematch = rematch); go(Route.Lobby(m)) }
fun AppState.startQuick(topic: String) = go(Route.Search(topic))

@Composable
fun Dot(name: String, color: String) {
    Box(Modifier.size(26.dp).clip(CircleShape).background(hex(color)).border(OUTLINE, pal.line2, CircleShape), contentAlignment = Alignment.Center) {
        Txt(initial(name), size = 11.sp, color = TILE_INK, display = true)
    }
}

@Composable
fun copyAndToast(text: String, msg: String): () -> Unit { val ctx = LocalContext.current; val s = LocalApp.current; return { copy(ctx, text); s.toast(msg) } }
