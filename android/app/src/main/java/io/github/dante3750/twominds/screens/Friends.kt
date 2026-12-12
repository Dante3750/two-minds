package io.github.dante3750.twominds.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.dante3750.twominds.LocalApp
import io.github.dante3750.twominds.Route
import io.github.dante3750.twominds.data.*
import io.github.dante3750.twominds.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@Composable
fun FriendsScreen() {
    val s = LocalApp.current; val p = pal; val ctx = LocalContext.current; val prof = s.profile ?: return
    var list by remember { mutableStateOf<List<Friend>?>(null) }
    var board by remember { mutableStateOf<List<BoardRow>>(emptyList()) }
    var who by remember { mutableStateOf("") }; var busy by remember { mutableStateOf(false) }
    var tick by remember { mutableIntStateOf(0) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var feed by remember { mutableStateOf<List<FeedItem>?>(null) }
    var maybe by remember { mutableStateOf<List<Pair<Card, String>>>(emptyList()) }
    LaunchedEffect(tick, s.friendsVersion) { maybe = try { s.game.friendSuggestions() } catch (_: Exception) { maybe } }
    LaunchedEffect(tab) { if (tab == 1) feed = try { s.game.friendFeed() } catch (_: Exception) { feed ?: emptyList() } }
    LaunchedEffect(tick, s.friendsVersion) {
        while (isActive) {
            try { list = s.game.friends(); board = s.game.weekly("friends"); s.refreshInbox() } catch (e: Exception) { if (list == null) list = emptyList() }
            delay(6000)      // requests and accepts show up within a few seconds
        }
    }
    val code = prof.code.uppercase().let { if (it.length == 6) it.substring(0, 3) + " " + it.substring(3) else it }
    val fl = list.orEmpty()
    val incoming = fl.filter { !it.accepted && it.incoming }; val outgoing = fl.filter { !it.accepted && !it.incoming }; val friends0 = fl.filter { it.accepted }
    fun add() {
        if (who.isBlank()) return; busy = true
        s.launch {
            try {
                val r = s.game.friendRequest(who.trim())
                s.toast(mapOf("sent" to "Request sent", "accepted" to "You are friends now!", "already" to "Already friends", "pending" to "Request already sent", "self" to "That's you!", "not_found" to "No player with that username or code", "blocked" to BLOCKED_MSG)[r] ?: r)
                if (r == "sent" || r == "accepted") who = ""
                tick++
            } finally { busy = false }
        }
    }
    val online = { f: Friend -> try { Instant.now().toEpochMilli() - Instant.parse(f.lastSeen.replace(" ", "T").let { if (it.endsWith("Z") || it.contains("+")) it else it + "Z" }).toEpochMilli() < 5 * 60_000 } catch (_: Exception) { false } }
    val friends = friends0.sortedByDescending { online(it) }        // who's around right now comes first
    val daysLeft = 8 - LocalDate.now(ZoneOffset.UTC).dayOfWeek.value

    Page(tabs = true, onRefresh = { list = s.game.friends(); board = s.game.weekly("friends"); s.refreshInbox(); if (tab == 1) feed = s.game.friendFeed() }) {
        H1("Friends")
        Tabs(listOf("People", "Activity"), tab) { tab = it }
        if (tab == 1) { ActivityTab(feed, board, friends.isNotEmpty(), daysLeft); return@Page }
        if (prof.guest) Row(Modifier.fillMaxWidth().press(label = "Keep your account") { s.go(Route.Settings) }.clip(RoundedCornerShape(14.dp)).background(p.gold.copy(alpha = 0.10f)).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon("user", 20.dp, p.goldText)
            Small("You're a guest. Add your email so your friends don't lose you.", Modifier.weight(1f), color = p.ink)
            Icon("next", 16.dp, p.muted)
        }
        CardBox {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                CardAvatar(prof.card, 60.dp)
                Column(Modifier.weight(1f)) {
                    H2(prof.card.name); Small("@${prof.card.username}")
                    Row(Modifier.padding(top = 6.dp).press(label = "Copy friend code") { copy(ctx, prof.code); s.toast("Friend code copied") }.clip(RoundedCornerShape(12.dp)).background(p.bg).border(OUTLINE, p.line2, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Txt(code, size = 18.sp, color = p.goldText, display = true, spacing = 2.sp); Icon("copy", 16.dp, p.muted)
                    }
                }
            }
            Btn("Invite a friend", Modifier.fillMaxWidth(), kind = "cta", icon = "useradd") {
                share(ctx, tr("Play Two Minds with me! Tap to add me (we both get the heart frame ❤️), or enter my code {0}\n{1}").replace("{0}", code).replace("{1}", "${WEB_BASE}add/?c=${prof.code}"))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Field(who, { who = it }, "Username or friend code", Modifier.weight(1f), onDone = { add() }, tag = "add-who")
                Btn("Add", kind = "cta", busy = busy, height = 48.dp) { add() }
            }
        }
        // new here and joined without a code? enter one now (first week only)
        val newbie = list != null && !prof.invited && friends.isEmpty() && try { java.time.Duration.between(Instant.parse(prof.createdAt.replace(" ", "T").let { if (it.endsWith("Z") || it.contains("+")) it else it + "Z" }), Instant.now()).toDays() < 7 } catch (_: Exception) { false }
        if (newbie) {
            var code2 by remember { mutableStateOf("") }
            CardBox(border = p.p1.copy(alpha = 0.4f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon("heart", 22.dp, p.p1); Txt("Joined because of a friend?", weight = FontWeight.Bold)
                }
                Small("Enter their friend code: you'll be friends and you both get the heart frame.")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Field(code2, { code2 = it.take(16) }, "Their code", Modifier.weight(1f), tag = "invite-code")
                    Btn("Claim", kind = "cta", height = 48.dp, enabled = code2.isNotBlank()) {
                        s.launch {
                            val r = s.game.claimInvite(code2)
                            s.toast(mapOf("ok" to "You're friends now, and you both got the heart frame ❤️", "not_found" to "No player with that code", "self" to "That's your own code!",
                                "already" to "You've already used a friend's code", "too_late" to "Codes only work in your first week")[r] ?: r)
                            if (r == "ok") { s.refreshProfile(); tick++ }
                        }
                    }
                }
            }
        }
        if (incoming.isNotEmpty()) {
            SectionHead("Friend requests")
            incoming.forEach { f ->
                CardBox(pad = 12.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CardAvatar(f.card, 36.dp)
                        Column(Modifier.weight(1f)) { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) { Txt(f.card.name, Modifier.weight(1f, fill = false), weight = FontWeight.Bold, lines = 1); LeagueTag(f.card.league) }; Small("@${f.card.username}") }
                        Btn("Decline", height = 40.dp) { s.launch { s.game.friendRespond(f.card.id, false); tick++ } }
                        Btn("Accept", kind = "cta", height = 40.dp) { s.launch { s.game.friendRespond(f.card.id, true); s.toast("You and ${f.card.name} are friends now"); tick++ } }
                    }
                }
            }
        }
        SectionHead("Your friends · ${friends.size}")
        when {
            list == null -> Skeleton()
            friends.isEmpty() -> Empty("users", "No friends yet", "Tap Invite a friend and send it, or type their username or code above. Once they accept, play live or challenge them from here.")
            else -> friends.forEach { f ->
                CardBox(pad = 12.dp) {
                    Row(Modifier.press(label = f.card.name) { s.go(Route.Player(f.card.id)) }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box { CardAvatar(f.card, 40.dp); if (online(f)) Box(Modifier.align(Alignment.BottomEnd).size(12.dp).clip(CircleShape).background(p.good).border(2.dp, p.s1, CircleShape)) }
                        Column(Modifier.weight(1f)) { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) { Txt(f.card.name, Modifier.weight(1f, fill = false), weight = FontWeight.Bold, lines = 1); LeagueTag(f.card.league) }; Small("Lv ${overallLevel(f.card.xp).lv} · ${if (online(f)) "online now" else "@" + f.card.username}", lines = 1) }
                        Icon("next", 18.dp, p.muted)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Btn("Live", Modifier.weight(1f), icon = "zap", color = p.good.copy(alpha = 0.16f), height = 42.dp) { s.sheet = { TopicPicker("Play live with ${f.card.name} on…") { s.startLive(it, f.card.id) } } }
                        Btn("Challenge", Modifier.weight(1f), kind = "cta", icon = "send", height = 42.dp) { s.sheet = { TopicPicker("Challenge ${f.card.name} on…") { s.startChallenge(it, f.card.id) } } }
                    }
                }
            }
        }
        // people you may know: friends of friends, and people you played lately
        val pending = fl.map { it.card.id }.toSet()
        val sugg = maybe.filter { it.first.id !in pending }
        if (sugg.isNotEmpty()) {
            SectionHead("People you may know")
            sugg.forEach { (c, why) ->
                CardBox(pad = 12.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.press(label = c.name) { s.go(Route.Player(c.id)) }) { CardAvatar(c, 36.dp) }
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) { Txt(c.name, Modifier.weight(1f, fill = false), weight = FontWeight.Bold, lines = 1); LeagueTag(c.league) }
                            Small(if (why == "played") tr("You played them lately") else tr("{0} friend in common").replace("{0}", why.substringAfter(":")).let { if (why.substringAfter(":") != "1") tr("{0} friends in common").replace("{0}", why.substringAfter(":")) else it }, lines = 1)
                        }
                        Btn("Add", kind = "cta", icon = "useradd", height = 38.dp) {
                            s.launch { val r = s.game.friendRequest(c.username); s.toast(if (r == "accepted") "You are friends now!" else "Request sent"); tick++ }
                        }
                    }
                }
            }
        }
        if (outgoing.isNotEmpty()) {
            SectionHead("Requests you sent")
            outgoing.forEach { f ->
                CardBox(pad = 12.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CardAvatar(f.card, 32.dp)
                        Column(Modifier.weight(1f)) { Txt(f.card.name, weight = FontWeight.Medium, lines = 1); Small("Waiting for them to accept") }
                        Btn("Cancel", kind = "ghost", height = 38.dp) { s.launch { s.game.friendRemove(f.card.id); tick++ } }
                    }
                }
            }
        }
    }
}
@Composable
private fun ActivityTab(feed: List<FeedItem>?, board: List<BoardRow>, hasFriends: Boolean, daysLeft: Int) {
    val s = LocalApp.current; val p = pal
    if (!hasFriends) { Empty("users", "Nothing here yet", "Add friends and you'll see their best games here, and how you all rank this week."); return }
    SectionHead("This week · $daysLeft day${if (daysLeft > 1) "s" else ""} left")
    CardBox(pad = 10.dp) {
        if (board.isEmpty()) Small("Play a match against anyone (not a bot) to get on the board.", Modifier.padding(6.dp))
        board.forEachIndexed { i, r -> BoardLine(i, r.card, r.me, "${r.games} game${if (r.games == 1) "" else "s"}", "${r.points}") }
        Small("Points from every match this week. Resets Monday.", Modifier.padding(horizontal = 6.dp))
    }
    SectionHead("Lately")
    when {
        feed == null -> Skeleton()
        feed.isEmpty() -> Small("When a friend wins a match, gets all 7 right or scores big, it shows up here.", Modifier.padding(horizontal = 6.dp))
        else -> feed.forEach { e ->
            val t = s.topic(e.topic)
            val what = when (e.kind) {
                "perfect" -> tr("{0} got all 7 right in {1}").replace("{0}", e.who.name).replace("{1}", tr(t.name))
                "win" -> tr("{0} won a match in {1}").replace("{0}", e.who.name).replace("{1}", tr(t.name))
                else -> tr("{0} scored {1} in {2}").replace("{0}", e.who.name).replace("{1}", "${e.score}").replace("{2}", tr(t.name))
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.press(label = e.who.name) { s.go(Route.Player(e.who.id)) }) { CardAvatar(e.who, 40.dp) }
                Column(Modifier.weight(1f)) {
                    Txt(what, size = 14.sp, raw = true, lines = 2)
                    Txt("${e.score} pts · ${ago(e.at)}", size = 12.sp, color = p.muted, raw = true)
                }
                if (e.topic != "daily") Btn("Beat it", kind = "plain", height = 36.dp) { s.startChallenge(e.topic, e.who.id) }
            }
        }
    }
}
@Suppress("unused") private val keepDow = DayOfWeek.MONDAY
