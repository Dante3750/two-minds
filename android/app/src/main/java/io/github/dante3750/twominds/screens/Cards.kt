package io.github.dante3750.twominds.screens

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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.dante3750.twominds.LocalApp
import io.github.dante3750.twominds.Route
import io.github.dante3750.twominds.data.*
import io.github.dante3750.twominds.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import org.json.JSONArray
import org.json.JSONObject

val CARDS_COLOR = Color(0xFF0E9F6E)
private val FELT = Color(0xFF0B6B4B)

class CardKind(val id: String, val name: String, val sub: String, val players: String, val maxFriends: Int)
val CARD_KINDS = listOf(
    CardKind("rummy", "Rummy", "13 cards. Make runs and sets, then declare.", "2 players", 1),
    CardKind("lastcard", "Last Card", "Match the colour or number. First to empty wins.", "2–4 players", 3),
    CardKind("memory", "Memory Pairs", "Flip two cards, find the pairs.", "1–2 players", 1),
    CardKind("gadha", "Gadha (Donkey)", "Follow suit or someone picks up. Last one holding cards is the donkey!", "3–4 players", 3),
    CardKind("kachuful", "Kachuful", "Bid how many hands you'll win. Exactly.", "3–4 players", 3),
)
fun cardKind(id: String) = CARD_KINDS.firstOrNull { it.id == id } ?: CARD_KINDS[0]

val CARD_RULES = mapOf(
    "rummy" to listOf("13 cards each. On your turn draw one (from the deck or the open card) and throw one.",
        "Runs: 3+ cards of one suit in a row (A-2-3 or Q-K-A). Sets: 3 or 4 of a rank, all different suits.",
        "To declare you need at least 2 runs, one of them pure (no jokers). All 13 cards must be in runs or sets.",
        "Jokers: the printed joker and every card of the cut joker's rank fill any gap.",
        "A wrong declaration loses the game."),
    "lastcard" to listOf("Play a card of the same suit or number as the open card.",
        "8 is wild: pick the next suit. 2: the next player picks up 2 (or plays a 2). J: skip. A: reverse.",
        "Can't play? Draw a card. First to empty their hand wins."),
    "memory" to listOf("Tap two cards. A pair (same number, same colour) stays yours and you go again.",
        "No pair? They turn back over: remember where they were!", "Most pairs wins. Alone, try to clear the table in as few tries as you can."),
    "gadha" to listOf("All the cards are dealt. Whoever has the ace of spades starts.",
        "Follow the suit that was led if you can. If everyone follows, the trick is cleared and the highest card leads next.",
        "Can't follow? Play any card: whoever played the highest of the led suit picks up the whole trick.",
        "Empty your hand to be safe. The last one holding cards is the Gadha!"),
    "kachuful" to listOf("Rounds go 7, 6, 5 … down to 1 card. Trumps change each round.",
        "Before playing, everyone bids how many hands they'll win. The last bidder can't make the total come out exact.",
        "Follow suit if you can; trumps beat other suits.", "Win exactly what you bid: 10 + your bid. Miss it: 0."),
)

/** a playing card drawn in Compose */
@Composable
fun PlayingCard(c: String?, w: Dp = 52.dp, up: Boolean = true, selected: Boolean = false, dim: Boolean = false, onClick: (() -> Unit)? = null) {
    val p = pal; val h = w * 1.42f; val shape = RoundedCornerShape(w / 8)
    val red = c != null && (c.endsWith("H") || c.endsWith("D"))
    val ink = if (red) Color(0xFFD7263D) else Color(0xFF111418)
    var m = Modifier.width(w).height(h).offset(y = if (selected) (-10).dp else 0.dp).alpha(if (dim) 0.45f else 1f)
    if (onClick != null) m = m.press(label = c ?: "card", onClick = onClick)
    Box(m.clip(shape).background(if (up && c != null) Color.White else Color(0xFF1D4ED8)).border(if (selected) 2.dp else 1.dp, if (selected) p.gold else Color(0x33000000), shape),
        contentAlignment = Alignment.Center) {
        if (!up || c == null) {
            Box(Modifier.fillMaxSize().padding(w / 10).clip(RoundedCornerShape(w / 12)).background(Brush.linearGradient(listOf(Color(0xFF3B82F6), Color(0xFF1E3A8A)))))
            return@Box
        }
        if (c == "XJ") { Txt("🃏", size = (w.value * 0.5f).sp, raw = true); return@Box }
        val rank = when (c[0]) { 'T' -> "10"; else -> c[0].toString() }
        val suit = when (c.last()) { 'S' -> "♠"; 'H' -> "♥"; 'D' -> "♦"; else -> "♣" }
        Column(Modifier.align(Alignment.TopStart).padding(start = w / 12, top = w / 16), horizontalAlignment = Alignment.CenterHorizontally) {
            Txt(rank, size = (w.value * 0.28f).sp, weight = FontWeight.Bold, color = ink, raw = true)
            Txt(suit, size = (w.value * 0.24f).sp, color = ink, raw = true)
        }
        Txt(suit, Modifier.align(Alignment.Center).padding(top = w / 5), size = (w.value * 0.46f).sp, color = ink, raw = true)
    }
}

private fun suitName(s: String) = when (s) { "S" -> "♠ Spades"; "H" -> "♥ Hearts"; "D" -> "♦ Diamonds"; else -> "♣ Clubs" }
private fun JSONArray?.strs(): List<String> = this?.let { a -> (0 until a.length()).map { a.optString(it) } }.orEmpty()

@Composable
fun CardsHomeScreen() {
    val s = LocalApp.current; val p = pal
    var list by remember { mutableStateOf<List<JSONObject>?>(null) }
    LaunchedEffect(Unit) { list = try { s.game.cardList() } catch (e: Exception) { s.toast(s.errorText(e)); emptyList() } }
    Page(onRefresh = { list = s.game.cardList() }) {
        TopBar("Card games", "Play friends or our bots, turn by turn")
        val mine = list ?: run { Skeleton(); return@Page }
        val going = mine.filter { it.optString("status") == "playing" }
        if (going.isNotEmpty()) {
            SectionHead("Your games")
            going.forEach { g -> CardGameRow(g) }
        }
        SectionHead("Start a game")
        CARD_KINDS.forEach { k ->
            CardBox(Modifier.press(label = k.name) { s.sheet = { CardStartSheet(k) } }.testTag("cards-${k.id}"), pad = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(46.dp).clip(RoundedCornerShape(12.dp)).background(FELT), contentAlignment = Alignment.Center) {
                        Txt(when (k.id) { "rummy" -> "🂡"; "lastcard" -> "8"; "memory" -> "❓"; "gadha" -> "🫏"; else -> "♠" }, size = 22.sp, color = Color.White, raw = true)
                    }
                    Column(Modifier.weight(1f)) {
                        Txt(k.name, weight = FontWeight.Bold)
                        Small(k.sub, lines = 2)
                    }
                    Small(k.players)
                }
            }
        }
        val done = mine.filter { it.optString("status") == "done" }
        if (done.isNotEmpty()) { SectionHead("Finished"); done.take(8).forEach { CardGameRow(it) } }
    }
}

@Composable
private fun CardGameRow(g: JSONObject) {
    val s = LocalApp.current; val p = pal
    val k = cardKind(g.optString("kind")); val myTurn = g.optBoolean("my_turn") && g.optString("status") == "playing"
    val others = g.optJSONArray("players").strs().drop(0).filter { it != s.profile?.card?.name }
    CardBox(Modifier.press(label = k.name) { s.go(Route.CardGame(g.optString("id"))) }, pad = 12.dp, border = if (myTurn) p.gold else null) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f)) {
                Txt(tr(k.name), weight = FontWeight.Bold, raw = true)
                Small(tr("with {0}").replace("{0}", others.joinToString(", ")), lines = 1)
            }
            Small(when { g.optString("status") == "done" -> if (g.optBoolean("won")) tr("You won") else tr("Finished"); myTurn -> tr("Your turn"); else -> tr("Their turn") },
                color = if (myTurn) p.goldText else p.muted)
        }
    }
}

@Composable
fun CardStartSheet(k: CardKind) {
    val s = LocalApp.current; val p = pal
    var friends by remember { mutableStateOf<List<Friend>?>(null) }
    val picked = remember { mutableStateListOf<String>() }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { friends = try { s.game.friends().filter { it.accepted } } catch (_: Exception) { emptyList() } }
    fun start(ids: List<String>) {
        busy = true
        s.launch { try { val v = s.game.cardNew(k.id, ids); s.sheet = null; s.go(Route.CardGame(v.optString("id"))) } catch (e: Exception) { s.toast(s.errorText(e)) }; busy = false }
    }
    H2(k.name); Small(k.sub)
    CARD_RULES[k.id]?.forEach { l -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Box(Modifier.padding(top = 7.dp).size(5.dp).clip(CircleShape).background(p.muted)); Small(l) } }
    Btn(if (k.id == "memory") "Play alone" else "Play the bots", Modifier.fillMaxWidth(), icon = "zap", busy = busy) { start(emptyList()) }
    val fr = friends
    if (fr == null) Skeleton() else if (fr.isNotEmpty()) {
        Label(if (k.maxFriends == 1) tr("Or play a friend") else tr("Or pick up to {0} friends (bots fill the other seats)").replace("{0}", "${k.maxFriends}"))
        fr.forEach { f ->
            val on = f.card.id in picked
            Row(Modifier.fillMaxWidth().press(label = f.card.name) {
                    if (on) picked.remove(f.card.id) else { if (k.maxFriends == 1) picked.clear(); if (picked.size < k.maxFriends) picked.add(f.card.id) }
                }.clip(RoundedCornerShape(14.dp)).background(if (on) CARDS_COLOR.copy(alpha = 0.12f) else p.bg).border(OUTLINE, if (on) CARDS_COLOR else p.line2, RoundedCornerShape(14.dp)).padding(10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CardAvatar(f.card, 32.dp); Txt(f.card.name, Modifier.weight(1f), weight = FontWeight.SemiBold, lines = 1, raw = true)
                if (on) Icon("check", 18.dp, CARDS_COLOR, 2.4f)
            }
        }
        Btn(tr("Start with {0}").replace("{0}", fr.filter { it.card.id in picked }.joinToString(", ") { it.card.name }.ifEmpty { "…" }), Modifier.fillMaxWidth(), kind = "cta", busy = busy, enabled = picked.isNotEmpty()) { start(picked.toList()) }
    }
}

/** the table: whose turn, the cards in the middle, your hand */
@Composable
fun CardGameScreen(id: String) {
    val s = LocalApp.current; val p = pal
    var v by remember { mutableStateOf<JSONObject?>(null) }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(id) {
        while (isActive) {
            val cur = v
            if (cur == null || !(cur.optBoolean("my_turn") || cur.optString("status") == "done")) {
                try { v = s.game.cardState(id) } catch (e: Exception) { if (v == null) err = s.errorText(e) }
            }
            delay(3000)
        }
    }
    fun move(m: JSONObject) {
        if (busy) return; busy = true; err = null
        s.launch { try { v = s.game.cardMove(id, m); s.refreshInbox() } catch (e: Exception) { err = tr(s.errorText(e)) }; busy = false }
    }
    val g = v
    val k = cardKind(g?.optString("kind") ?: "rummy")
    Page(onRefresh = { v = s.game.cardState(id) }) {
        TopBar(k.name, null)
        if (g == null) { if (err != null) Small(err!!) else Skeleton(); return@Page }
        val me = g.optInt("my_seat"); val turn = if (g.isNull("turn")) -1 else g.optInt("turn"); val done = g.optString("status") == "done"
        val players = g.optJSONArray("players")?.let { a -> (0 until a.length()).map { a.getJSONObject(it) } }.orEmpty()
        val scores = g.optJSONArray("scores")
        val t = g.optJSONObject("table") ?: JSONObject()
        // the players around the table
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            players.forEachIndexed { i, pl ->
                val on = i == turn
                Column(Modifier.clip(RoundedCornerShape(14.dp)).background(if (on) p.gold.copy(alpha = 0.16f) else p.s1).border(if (on) 2.dp else OUTLINE, if (on) p.gold else p.line2, RoundedCornerShape(14.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp).widthIn(min = 76.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Txt(if (i == me) tr("You") else pl.optString("name"), size = 13.sp, weight = FontWeight.Bold, lines = 1, raw = true)
                    val extra = when (k.id) {
                        "kachuful" -> t.optJSONArray("bids")?.let { b -> if (b.isNull(i)) "–" else "${t.optJSONArray("won")?.optInt(i)}/${b.optInt(i)}" } ?: ""
                        "memory" -> tr("{0} pairs").replace("{0}", "${scores?.optInt(i)}")
                        else -> tr("{0} cards").replace("{0}", "${pl.optInt("count")}")
                    }
                    Small(extra)
                    if (k.id == "kachuful") Small("${scores?.optInt(i)} pts")
                }
            }
        }
        // what just happened
        g.optJSONArray("log").strs().takeLast(2).forEach { Small(it) }
        if (done) { CardResult(g, k); return@Page }
        Txt(if (turn == me) tr("Your turn") else tr("{0}'s turn").replace("{0}", players.getOrNull(turn)?.optString("name") ?: ""), weight = FontWeight.Bold,
            color = if (turn == me) CARDS_COLOR else p.muted, raw = true)
        err?.let { Small(it, color = p.bad) }
        val myTurn = turn == me && !busy
        when (k.id) {
            "memory" -> MemoryTable(t, myTurn) { a, b -> move(JSONObject().put("a", a).put("b", b)) }
            "lastcard" -> LastCardTable(g, t, myTurn, ::move)
            "gadha", "kachuful" -> TrickTable(g, t, players, me, myTurn, k.id, ::move)
            "rummy" -> RummyTable(g, t, myTurn, ::move)
        }
        Spacer(Modifier.height(8.dp))
        Btn("Leave the game", Modifier.fillMaxWidth(), kind = "ghost", icon = "close") {
            s.launch { s.game.cardLeave(id); s.toast(tr("A bot took your seat")); s.back() }
        }
    }
}

@Composable
private fun Felt(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Brush.verticalGradient(listOf(Color(0xFF0E7A55), FELT))).padding(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
}

@Composable
private fun Hand(cards: List<String>, w: Dp = 48.dp, playable: Set<String>? = null, selected: Set<String> = emptySet(), onTap: ((String) -> Unit)? = null) {
    // overlapping fan that wraps onto rows of 7
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
        cards.chunked(7).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy((-6).dp), modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                row.forEach { c ->
                    val ok = playable == null || c in playable
                    PlayingCard(c, w, selected = c in selected, dim = !ok, onClick = if (onTap != null && ok) ({ onTap(c) }) else null)
                }
            }
        }
    }
}

@Composable
private fun MemoryTable(t: JSONObject, myTurn: Boolean, onPair: (Int, Int) -> Unit) {
    val board = t.optJSONArray("board"); val taken = t.optJSONObject("taken") ?: JSONObject()
    var first by remember { mutableStateOf<Int?>(null) }
    Felt {
        (0 until 24).chunked(6).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { i ->
                    val c = board?.let { if (it.isNull(i)) null else it.optString(i) }
                    val gone = taken.has("$i")
                    if (gone) Spacer(Modifier.width(44.dp).height(62.dp))
                    else PlayingCard(c, 44.dp, up = c != null, selected = first == i,
                        onClick = if (myTurn) ({ val f = first; if (f == null) first = i else if (f != i) { first = null; onPair(f, i) } }) else null)
                }
            }
        }
        Small(tr("{0} tries").replace("{0}", "${t.optInt("tries")}"), color = Color.White)
    }
}

@Composable
private fun LastCardTable(g: JSONObject, t: JSONObject, myTurn: Boolean, move: (JSONObject) -> Unit) {
    val s = LocalApp.current
    val playable = t.optJSONArray("playable").strs().toSet()
    Felt {
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                PlayingCard(null, 56.dp, up = false, onClick = if (myTurn) ({ move(JSONObject().put("draw", true)) }) else null)
                Small(tr("Draw"), color = Color.White)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                PlayingCard(t.optString("top"), 64.dp)
                Small(suitName(t.optString("suit")), color = Color.White)
            }
        }
        val d2 = t.optInt("draw2")
        if (d2 > 0) Txt(tr("Play a 2 or pick up {0}").replace("{0}", "$d2"), color = Color(0xFFFFE08A), weight = FontWeight.Bold, raw = true)
    }
    Hand(g.optJSONArray("hand").strs(), playable = if (myTurn) playable else emptySet()) { c ->
        if (c.startsWith("8")) s.sheet = {
            H2("Pick the next suit")
            listOf("S", "H", "D", "C").forEach { su -> Btn(suitName(su), Modifier.fillMaxWidth()) { s.sheet = null; move(JSONObject().put("play", c).put("suit", su)) } }
        } else move(JSONObject().put("play", c))
    }
}

@Composable
private fun TrickTable(g: JSONObject, t: JSONObject, players: List<JSONObject>, me: Int, myTurn: Boolean, kind: String, move: (JSONObject) -> Unit) {
    val playable = t.optJSONArray("playable").strs().toSet()
    val trick = t.optJSONArray("trick")?.let { a -> (0 until a.length()).map { a.getJSONObject(it) } }.orEmpty()
    val last = t.optJSONArray("last_trick")?.let { a -> (0 until a.length()).map { a.getJSONObject(it) } }.orEmpty()
    if (kind == "kachuful") Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Chip(tr("Round {0} of {1}").replace("{0}", "${t.optInt("round")}").replace("{1}", "${t.optInt("rounds")}"))
        Chip(tr("Trumps: {0}").replace("{0}", suitName(t.optString("trump"))))
    }
    Felt {
        val shown = if (trick.isNotEmpty()) trick else last
        if (shown.isEmpty()) Small(tr("Waiting for the first card"), color = Color.White)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            shown.forEach { x ->
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.alpha(if (trick.isEmpty()) 0.55f else 1f)) {
                    PlayingCard(x.optString("c"), 50.dp)
                    val sIdx = x.optInt("s")
                    Small(if (sIdx == me) tr("You") else players.getOrNull(sIdx)?.optString("name")?.substringBefore(" (") ?: "", color = Color.White, lines = 1)
                }
            }
        }
    }
    if (kind == "kachuful" && t.optString("phase") == "bid") {
        Txt(if (myTurn) tr("How many hands will you win?") else tr("Bidding…"), weight = FontWeight.Bold, raw = true)
        if (myTurn) {
            val banned = if (t.isNull("banned_bid")) -1 else t.optInt("banned_bid", -1)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (0..t.optInt("cards")).forEach { b -> Btn("$b", kind = if (b == banned) "ghost" else "cta", enabled = b != banned, height = 44.dp) { move(JSONObject().put("bid", b)) } }
            }
            if (banned >= 0) Small(tr("You're last to bid, so {0} isn't allowed").replace("{0}", "$banned"))
        }
    }
    Hand(g.optJSONArray("hand").strs(), playable = if (myTurn && (kind != "kachuful" || t.optString("phase") == "play")) playable else emptySet()) { c -> move(JSONObject().put("play", c)) }
}

@Composable
private fun RummyTable(g: JSONObject, t: JSONObject, myTurn: Boolean, move: (JSONObject) -> Unit) {
    val p = pal
    val hand = g.optJSONArray("hand").strs()
    val drawn = t.optBoolean("drawn")
    // your arrangement: groups you made (kept on this phone), the rest loose
    var groups by remember { mutableStateOf<List<List<String>>>(emptyList()) }
    val sel = remember { mutableStateListOf<String>() }
    val inHand = hand.toMutableList()
    val keep = groups.map { gr -> gr.filter { c -> inHand.remove(c) } }.filter { it.isNotEmpty() }
    if (keep != groups) groups = keep
    val loose = inHand
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Small(tr("Joker:"))
        PlayingCard(t.optString("wild_card"), 30.dp)
        Small(tr("and 🃏"))
    }
    Felt {
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                PlayingCard(null, 56.dp, up = false, onClick = if (myTurn && !drawn) ({ move(JSONObject().put("draw", "deck")) }) else null)
                Small(tr("Deck"), color = Color.White)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val top = if (t.isNull("top")) null else t.optString("top")
                PlayingCard(top, 56.dp, up = top != null, onClick = if (myTurn && !drawn && top != null) ({ move(JSONObject().put("draw", "pile")) }) else null)
                Small(tr("Open card"), color = Color.White)
            }
        }
        if (myTurn) Small(if (drawn) tr("Throw one card (or declare)") else tr("Take a card from the deck or the open pile"), color = Color(0xFFFFE08A))
    }
    groups.forEachIndexed { i, gr ->
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.s1).padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy((-8).dp)) { gr.forEach { c -> PlayingCard(c, 40.dp, selected = c in sel) { if (c in sel) sel.remove(c) else sel.add(c) } } }
            IconBtn("close", "Break group") { groups = groups.filterIndexed { j, _ -> j != i } }
        }
    }
    Hand(loose, 44.dp, selected = sel.toSet()) { c -> if (c in sel) sel.remove(c) else sel.add(c) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Btn("Group", Modifier.weight(1f), icon = "users", enabled = sel.size >= 2) { groups = groups.map { gr -> gr.filter { it !in sel } }.filter { it.isNotEmpty() } + listOf(sel.toList()); sel.clear() }
        Btn("Throw", Modifier.weight(1f), kind = "cta", enabled = myTurn && drawn && sel.size == 1) { val c = sel.first(); sel.clear(); move(JSONObject().put("discard", c)) }
    }
    if (myTurn && drawn) {
        val ready = sel.size == 1 && loose.filter { it !in sel }.isEmpty()
        Btn("Declare", Modifier.fillMaxWidth(), kind = if (ready) "green" else "ghost", icon = "trophy", enabled = ready,
            sub = if (ready) tr("Throws the selected card and shows your groups") else tr("Group all other cards, select the one to throw, then declare")) {
            val c = sel.first(); sel.clear()
            move(JSONObject().put("discard", c).put("declare", JSONArray(groups.map { gr -> JSONArray(gr.filter { it != c }) }.filter { it.length() > 0 })))
        }
    }
}

@Composable
private fun CardResult(g: JSONObject, k: CardKind) {
    val s = LocalApp.current; val p = pal
    val r = g.optJSONObject("result") ?: JSONObject()
    val me = g.optInt("my_seat")
    val players = g.optJSONArray("players")?.let { a -> (0 until a.length()).map { a.getJSONObject(it) } }.orEmpty()
    val winners = r.optJSONArray("winners")?.let { a -> (0 until a.length()).map { a.optInt(it) } }.orEmpty()
    val won = me in winners
    CardBox(border = if (won) p.gold else null) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Txt(if (won) "🎉" else if (k.id == "gadha" && r.optInt("donkey", -1) == me) "🫏" else "🃏", size = 44.sp, raw = true)
            Txt(when {
                k.id == "gadha" && r.optInt("donkey", -1) == me -> tr("You're the Gadha!")
                won -> tr("You won!")
                else -> tr("{0} won").replace("{0}", winners.joinToString(", ") { players.getOrNull(it)?.optString("name") ?: "" })
            }, size = 22.sp, weight = FontWeight.ExtraBold, align = TextAlign.Center, raw = true)
            r.optString("text").takeIf { it.isNotBlank() }?.let { Small(it) }
            if (r.has("points")) Small(tr("{0} points").replace("{0}", "${r.optInt("points")}"))
        }
    }
    Btn("Play again", Modifier.fillMaxWidth(), kind = "cta", icon = "zap") {
        val friends = players.mapNotNull { it.optJSONObject("card")?.optString("id") }.filter { it != s.profile?.card?.id }
        s.launch { try { val v = s.game.cardNew(k.id, friends); s.back(); s.go(Route.CardGame(v.optString("id"))) } catch (e: Exception) { s.toast(s.errorText(e)) } }
    }
}

fun cardKindName(id: String?) = cardKind(id ?: "").name
