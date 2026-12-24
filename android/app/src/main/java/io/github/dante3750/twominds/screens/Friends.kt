package io.github.dante3750.twominds.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.style.TextAlign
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

internal fun isOnline(f: Friend) = try { Instant.now().toEpochMilli() - Instant.parse(f.lastSeen.replace(" ", "T").let { if (it.endsWith("Z") || it.contains("+")) it else it + "Z" }).toEpochMilli() < 5 * 60_000 } catch (_: Exception) { false }

/** Friends: simple rows that scale to hundreds. Online now, recently played, then everyone A to Z. Actions live behind ⋯ (or a long press). */
@Composable
fun FriendsScreen() {
    val s = LocalApp.current; val p = pal; val prof = s.profile ?: return
    var list by remember { mutableStateOf<List<Friend>?>(null) }
    var board by remember { mutableStateOf<List<BoardRow>>(emptyList()) }
    var recent by remember { mutableStateOf<List<String>>(emptyList()) }
    var maybe by remember { mutableStateOf<List<Pair<Card, String>>>(emptyList()) }
    var tick by remember { mutableIntStateOf(0) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var feed by remember { mutableStateOf<List<FeedItem>?>(null) }
    var q by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(tick, s.friendsVersion) {
        maybe = try { s.game.friendSuggestions() } catch (_: Exception) { maybe }
        recent = try { s.game.recentFriends() } catch (_: Exception) { recent }
    }
    LaunchedEffect(tab) { if (tab == 1) feed = try { s.game.friendFeed() } catch (_: Exception) { feed ?: emptyList() } }
    LaunchedEffect(tick, s.friendsVersion) {
        while (isActive) {
            try { list = s.game.friends(); board = s.game.weekly("friends"); s.refreshInbox() } catch (e: Exception) { if (list == null) list = emptyList() }
            delay(s.poll(6000))
        }
    }
    var suggest by remember { mutableStateOf<List<io.github.dante3750.twominds.data.Card>>(emptyList()) }
    LaunchedEffect(Unit) { suggest = try { s.game.suggestedFriends().take(5) } catch (_: Exception) { emptyList() } }
    LaunchedEffect(Unit) { while (true) { try { UNREAD = s.game.msgUnread() } catch (_: Exception) { }; kotlinx.coroutines.delay(s.poll(8000)) } }
    val fl = list.orEmpty()
    val incoming = fl.filter { !it.accepted && it.incoming }; val outgoing = fl.filter { !it.accepted && !it.incoming }
    val friends = fl.filter { it.accepted }.sortedBy { it.card.name.lowercase() }
    val pendingIds = fl.map { it.card.id }.toSet()
    val sugg = maybe.filter { it.first.id !in pendingIds }
    val daysLeft = 8 - LocalDate.now(ZoneOffset.UTC).dayOfWeek.value

    Page(tabs = true, scroll = false, onRefresh = { list = s.game.friends(); board = s.game.weekly("friends"); recent = s.game.recentFriends(); s.refreshInbox(); if (tab == 1) feed = s.game.friendFeed() }) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { H1("Friends") }
            // once you have friends, the big invite card shrinks to this button
            if (friends.isNotEmpty()) Btn("Add friend", kind = "cta", icon = "useradd", height = 40.dp) { s.sheet = { AddFriendSheet { tick++ } } }
        }
        Tabs(listOf("People", "Activity"), tab) { tab = it }
        androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp),
            contentPadding = PaddingValues(bottom = 24.dp)) {
            if (tab == 1) { item { Column(verticalArrangement = Arrangement.spacedBy(16.dp)) { ActivityTab(feed, board, friends.isNotEmpty(), daysLeft) } }; return@LazyColumn }
            if (prof.guest) item {
                Row(Modifier.fillMaxWidth().press(label = "Keep your account") { s.go(Route.Settings) }.clip(RoundedCornerShape(14.dp)).background(p.gold.copy(alpha = 0.10f)).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon("user", 20.dp, p.goldText)
                    Small("You're a guest. Add your email so your friends don't lose you.", Modifier.weight(1f), color = p.ink)
                    Icon("next", 16.dp, p.muted)
                }
            }
            // requests (in and out) and people you may know: one row, its own screen
            val waiting = incoming.size + outgoing.size + sugg.size
            if (waiting > 0) item {
                Row(Modifier.fillMaxWidth().press(label = "Friend requests") { s.go(Route.FriendRequests) }.clip(RoundedCornerShape(14.dp))
                    .background(if (incoming.isNotEmpty()) p.p1.copy(alpha = 0.10f) else p.s1).border(OUTLINE, p.line2, RoundedCornerShape(14.dp)).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon("useradd", 20.dp, if (incoming.isNotEmpty()) p.p1 else p.ink2)
                    Txt(if (incoming.isNotEmpty()) tr("Friend requests ({0})").replace("{0}", "${incoming.size}") else tr("Requests & people you may know"), Modifier.weight(1f), weight = FontWeight.SemiBold, raw = true)
                    if (incoming.isNotEmpty()) Box(Modifier.size(22.dp).clip(CircleShape).background(p.bad), contentAlignment = Alignment.Center) { Txt("${incoming.size}", size = 11.sp, weight = FontWeight.Bold, color = Color.White, raw = true) }
                    Icon("next", 16.dp, p.muted)
                }
            }
            if (list == null) { item { Skeleton() }; return@LazyColumn }
            if (friends.isEmpty()) { item { Column(verticalArrangement = Arrangement.spacedBy(16.dp)) { InviteCard(prof) { tick++ }; ClaimCard(prof, friends.isEmpty(), list != null) { tick++ } } }; return@LazyColumn }
            if (friends.size > 6) item { Field(q, { q = it }, "Search friends", tag = "friend-search") }
            if (q.isNotBlank()) {
                val hits = friends.filter { it.card.name.contains(q.trim(), true) || it.card.username.contains(q.trim(), true) }
                if (hits.isEmpty()) item { Small(tr("No friend called \"{0}\"").replace("{0}", q.trim())) }
                items(hits.size, key = { "q" + hits[it].card.id }) { FriendRow(hits[it]) { tick++ } }
                return@LazyColumn
            }
            // your pinned people always sit at the top
            val pins = friends.filter { it.card.id in s.pinned }
            if (pins.isNotEmpty()) {
                item { RowHead(tr("Pinned")) }
                items(pins.size, key = { "pin" + pins[it].card.id }) { i -> FriendRow(pins[i], live = isOnline(pins[i])) { tick++ } }
            }
            val online = friends.filter { isOnline(it) && it.card.id !in s.pinned }.take(5)
            if (online.isNotEmpty()) {
                item { RowHead(tr("Online now · {0}").replace("{0}", "${friends.count { isOnline(it) }}")) }
                items(online.size, key = { "on" + online[it].card.id }) { i -> FriendRow(online[i], live = true) { tick++ } }
            }
            val byId = friends.associateBy { it.card.id }
            val rec = recent.mapNotNull { byId[it] }.filter { it !in online }.take(5)
            if (rec.isNotEmpty() && friends.size > 5) {
                item { RowHead(tr("Recently played")) }
                items(rec.size, key = { "re" + rec[it].card.id }) { i -> FriendRow(rec[i]) { tick++ } }
            }
            if (suggest.isNotEmpty()) {
                item { RowHead(tr("People you've played")) }
                items(suggest.size, key = { "sg" + suggest[it].id }) { i -> SuggestRow(suggest[i]) { suggest = suggest - suggest[i]; tick++ } }
            }
            item { RowHead(tr("All friends · {0}").replace("{0}", "${friends.size}")) }
            // A to Z with a letter above each group (only once the list is long enough to need it)
            friends.groupBy { it.card.name.trim().take(1).uppercase().ifBlank { "#" } }.toSortedMap().forEach { (letter, group) ->
                if (friends.size > 12) item(key = "L$letter") { Txt(letter, Modifier.padding(start = 6.dp, top = 6.dp), size = 13.sp, weight = FontWeight.Bold, color = p.muted, raw = true) }
                items(group.size, key = { "a" + group[it].card.id }) { i -> FriendRow(group[i]) { tick++ } }
            }
        }
    }
}

@Composable
private fun RowHead(t: String) = Txt(t, Modifier.padding(start = 4.dp, top = 10.dp, bottom = 2.dp), size = 13.sp, weight = FontWeight.Bold, color = pal.ink2, raw = true)

/** one friend: avatar with an online dot, name and league, ⋯ for everything you can do. Tap opens the profile, long press opens the menu. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun FriendRow(f: Friend, live: Boolean = false, changed: () -> Unit) {
    val s = LocalApp.current; val p = pal; val on = isOnline(f)
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
        .combinedClickable(onClickLabel = tr("Open profile"), onLongClick = { s.sheet = { FriendMenuSheet(f, changed) } }) { s.go(Route.Player(f.card.id)) }
        .background(p.s1).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box { CardAvatar(f.card, 38.dp); if (on) Box(Modifier.align(Alignment.BottomEnd).size(12.dp).clip(CircleShape).background(p.good).border(2.dp, p.s1, CircleShape)) }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) { Txt(f.card.name, Modifier.weight(1f, fill = false), weight = FontWeight.Bold, lines = 1, raw = true); if (f.card.id in s.pinned) Icon("star", 13.dp, p.gold); LeagueTag(f.card.league) }
            Small(if (on) "online now" else "@" + f.card.username, lines = 1)
        }
        if (live) Btn("Play live", kind = "cta", icon = "zap", height = 36.dp, color = p.good) { s.sheet = { TopicPicker(tr("Play live with {0} on…").replace("{0}", f.card.name)) { s.startLive(it, f.card.id) } } }
        val un = UNREAD[f.card.id] ?: 0
        if (un > 0) Box(Modifier.clip(RoundedCornerShape(50)).background(BLUE).press(label = tr("Messages")) { s.go(Route.Chat(f.card.id, f.card.name)) }.padding(horizontal = 8.dp, vertical = 3.dp)) {
            Txt("💬 $un", size = 12.sp, weight = FontWeight.Bold, color = androidx.compose.ui.graphics.Color.White, raw = true)
        }
        IconBtn("more", tr("More for {0}").replace("{0}", f.card.name)) { s.sheet = { FriendMenuSheet(f, changed) } }
    }
}

@Composable
fun FriendMenuSheet(f: Friend, changed: () -> Unit) {
    val s = LocalApp.current
    var confirm by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { CardAvatar(f.card, 44.dp); Column { H2(f.card.name); Small("@${f.card.username}") } }
    Btn("Challenge", Modifier.fillMaxWidth(), kind = "cta", icon = "send") { s.sheet = { TopicPicker(tr("Challenge {0} on…").replace("{0}", f.card.name)) { s.startChallenge(it, f.card.id) } } }
    if (s.on("live")) Btn("Play live", Modifier.fillMaxWidth(), icon = "zap") { s.sheet = { TopicPicker(tr("Play live with {0} on…").replace("{0}", f.card.name)) { s.startLive(it, f.card.id) } } }
    if (s.on("draw")) Btn("Draw for them", Modifier.fillMaxWidth(), icon = "pen") { s.sheet = null; s.launch { val c = s.game.drawOpen(f.card.id); s.go(Route.DrawGame(c.id)) } }
    Btn("Message", Modifier.fillMaxWidth(), icon = "chat") { s.sheet = null; s.go(Route.Chat(f.card.id, f.card.name)) }
    Btn("View profile", Modifier.fillMaxWidth(), icon = "user") { s.sheet = null; s.go(Route.Player(f.card.id)) }
    Btn(if (f.card.id in s.pinned) "Unpin" else "Pin to the top", Modifier.fillMaxWidth(), icon = "star") { s.togglePin(f.card.id); s.sheet = null; changed() }
    Btn("Mute", Modifier.fillMaxWidth(), sub = "No invites, challenges or notifications from them", icon = "bell") {
        s.sheet = null; s.launch { s.game.mute(f.card.id, true); s.toast(tr("Muted {0}: no invites or notifications from them").replace("{0}", f.card.name)) }
    }
    if (!confirm) Btn("Remove friend", Modifier.fillMaxWidth(), kind = "danger", icon = "close") { confirm = true }
    else Btn(tr("Yes, remove {0}").replace("{0}", f.card.name), Modifier.fillMaxWidth(), kind = "danger", icon = "close") {
        s.sheet = null; s.launch { s.game.friendRemove(f.card.id); s.toast(tr("Removed {0}").replace("{0}", f.card.name)); changed() }
    }
}

/** your code, the invite link and the add box: the whole card when you have no friends, a sheet behind "Add friend" after that */
@Composable
private fun InviteCard(prof: Profile, changed: () -> Unit) {
    val s = LocalApp.current; val p = pal; val ctx = LocalContext.current
    var who by remember { mutableStateOf("") }; var busy by remember { mutableStateOf(false) }
    val code = prof.code.uppercase().let { if (it.length == 6) it.substring(0, 3) + " " + it.substring(3) else it }
    fun add() {
        if (who.isBlank()) return; busy = true
        s.launch {
            try {
                val r = s.game.friendRequest(who.trim())
                s.toast(mapOf("sent" to "Request sent", "accepted" to "You are friends now!", "already" to "Already friends", "pending" to "Request already sent", "self" to "That's you!", "not_found" to "No player with that username or code", "blocked" to BLOCKED_MSG)[r] ?: r)
                if (r == "sent" || r == "accepted") who = ""
                changed()
            } finally { busy = false }
        }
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
        Btn("Show my QR code", Modifier.fillMaxWidth(), icon = "grid") { s.sheet = { QrSheet("${WEB_BASE}add/?c=${prof.code}", code) } }
        Btn("Invite a friend", Modifier.fillMaxWidth(), kind = "cta", icon = "useradd") {
            share(ctx, tr("Play Two Minds with me! Tap to add me (we both get the heart frame ❤️), or enter my code {0}\n{1}").replace("{0}", code).replace("{1}", "${WEB_BASE}add/?c=${prof.code}"))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Field(who, { who = it }, "Username or friend code", Modifier.weight(1f), onDone = { add() }, tag = "add-who")
            Btn("Add", kind = "cta", busy = busy, height = 48.dp) { add() }
        }
    }
}

@Composable
fun AddFriendSheet(changed: () -> Unit) {
    val s = LocalApp.current; val prof = s.profile ?: return
    H2("Add friend")
    InviteCard(prof, changed)
}

@Composable
private fun ClaimCard(prof: Profile, noFriends: Boolean, loaded: Boolean, changed: () -> Unit) {
    val s = LocalApp.current; val p = pal
    // new here and joined without a code? enter one now (first week only)
    val newbie = loaded && !prof.invited && noFriends && try { java.time.Duration.between(Instant.parse(prof.createdAt.replace(" ", "T").let { if (it.endsWith("Z") || it.contains("+")) it else it + "Z" }), Instant.now()).toDays() < 7 } catch (_: Exception) { false }
    if (!newbie) { Empty("users", "No friends yet", "Tap Invite a friend and send it, or type their username or code above. Once they accept, play live or challenge them from here."); return }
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
                    if (r == "ok") { s.refreshProfile(); changed() }
                }
            }
        }
    }
}

/** requests to you, requests you sent, and people you may know */
@Composable
fun FriendRequestsScreen() {
    val s = LocalApp.current
    var list by remember { mutableStateOf<List<Friend>?>(null) }
    var maybe by remember { mutableStateOf<List<Pair<Card, String>>>(emptyList()) }
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(tick) { list = try { s.game.friends() } catch (_: Exception) { list ?: emptyList() }; maybe = try { s.game.friendSuggestions() } catch (_: Exception) { maybe }; s.friendsVersion++ }
    val fl = list.orEmpty()
    val incoming = fl.filter { !it.accepted && it.incoming }; val outgoing = fl.filter { !it.accepted && !it.incoming }
    val ids = fl.map { it.card.id }.toSet(); val sugg = maybe.filter { it.first.id !in ids }
    Page(onRefresh = { tick++ }) {
        TopBar("Friend requests")
        if (list == null) { Skeleton(); return@Page }
        if (incoming.isEmpty() && outgoing.isEmpty() && sugg.isEmpty()) Empty("useradd", "No requests", "When someone adds you, it shows up here.")
        if (incoming.isNotEmpty()) {
            SectionHead(tr("Asked to be your friend · {0}").replace("{0}", "${incoming.size}"))
            incoming.forEach { f ->
                CardBox(pad = 12.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.press(label = f.card.name) { s.go(Route.Player(f.card.id)) }) { CardAvatar(f.card, 36.dp) }
                        Column(Modifier.weight(1f)) { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) { Txt(f.card.name, Modifier.weight(1f, fill = false), weight = FontWeight.Bold, lines = 1, raw = true); LeagueTag(f.card.league) }; Small("@${f.card.username}") }
                        Btn("Decline", height = 40.dp) { s.launch { s.game.friendRespond(f.card.id, false); tick++ } }
                        Btn("Accept", kind = "cta", height = 40.dp) { s.launch { s.game.friendRespond(f.card.id, true); s.toast(tr("You and {0} are friends now").replace("{0}", f.card.name)); tick++ } }
                    }
                }
            }
        }
        if (sugg.isNotEmpty()) {
            SectionHead("People you may know")
            sugg.forEach { (c, why) ->
                CardBox(pad = 12.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.press(label = c.name) { s.go(Route.Player(c.id)) }) { CardAvatar(c, 36.dp) }
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) { Txt(c.name, Modifier.weight(1f, fill = false), weight = FontWeight.Bold, lines = 1, raw = true); LeagueTag(c.league) }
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
                        Column(Modifier.weight(1f)) { Txt(f.card.name, weight = FontWeight.Medium, lines = 1, raw = true); Small("Waiting for them to accept") }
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

/** a friend scans this with their camera to add you */
@Composable
private fun QrSheet(link: String, code: String) {
    val bmp = remember(link) {
        val m = com.google.zxing.qrcode.QRCodeWriter().encode(link, com.google.zxing.BarcodeFormat.QR_CODE, 512, 512, mapOf(com.google.zxing.EncodeHintType.MARGIN to 1))
        val b = android.graphics.Bitmap.createBitmap(m.width, m.height, android.graphics.Bitmap.Config.RGB_565)
        for (x in 0 until m.width) for (y in 0 until m.height) b.setPixel(x, y, if (m[x, y]) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
        b.asImageBitmap()
    }
    H2("Scan to add me")
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Image(bmp, tr("QR code to add me"), Modifier.size(240.dp).clip(RoundedCornerShape(16.dp)).background(androidx.compose.ui.graphics.Color.White).padding(10.dp))
    }
    Small(tr("Or enter my code {0}").replace("{0}", code), Modifier.fillMaxWidth(), align = TextAlign.Center)
}

/** someone you played but haven't added: one tap sends a friend request */
@Composable
private fun SuggestRow(c: io.github.dante3750.twominds.data.Card, done: () -> Unit) {
    val s = LocalApp.current; val p = pal
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.s1).press(label = c.name) { s.go(Route.Player(c.id)) }.padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        CardAvatar(c, 38.dp)
        Column(Modifier.weight(1f)) { Txt(c.name, weight = FontWeight.Bold, lines = 1, raw = true); Small("@" + c.username, lines = 1) }
        Btn("Add", kind = "cta", icon = "useradd", height = 36.dp) {
            s.launch { val r = try { s.game.friendRequest(c.username) } catch (e: Exception) { s.errorText(e) }; s.toast(if (r == "accepted") "You are friends now!" else "Request sent"); done() }
        }
    }
}

/** unread messages per friend, refreshed with the friends list */
private var UNREAD by mutableStateOf<Map<String, Int>>(emptyMap())
