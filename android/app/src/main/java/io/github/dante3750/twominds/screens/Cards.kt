package io.github.dante3750.twominds.screens

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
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
private val FELT_TOP = Color(0xFF138A5E)
private val FELT_BOTTOM = Color(0xFF0A5C40)
private val CARD_RED = Color(0xFFD7263D)
private val CARD_BLACK = Color(0xFF15181C)
private val GOLD_TXT = Color(0xFFFFE08A)

class CardKind(val id: String, val name: String, val sub: String, val players: String, val maxFriends: Int, val glyph: String, val group: String)
val CARD_KINDS = listOf(
    CardKind("rummy", "Rummy", "13 cards. Make runs and sets, then declare.", "2 players", 1, "🂡", "Two players"),
    CardKind("gin", "Gin Rummy", "10 cards. Knock with 10 or less deadwood, or go gin.", "2 players", 1, "🂮", "Two players"),
    CardKind("lastcard", "Last Card", "Match the suit or number. First to empty wins.", "2–4 players", 3, "8", "Quick & easy"),
    CardKind("memory", "Memory Pairs", "Flip two cards, find the pairs.", "1–2 players", 1, "❓", "Quick & easy"),
    CardKind("war", "War", "Flip, and the higher card takes both. Pure luck!", "2 players", 1, "⚔️", "Quick & easy"),
    CardKind("speed", "Speed", "Both play at once, one up or one down. Fast!", "2 players", 1, "⚡", "Quick & easy"),
    CardKind("gofish", "Go Fish", "Ask for cards, collect sets of four.", "2–4 players", 3, "🐟", "Quick & easy"),
    CardKind("cheat", "Cheat", "Play face down and bluff. Call \"Cheat!\" on liars.", "2–4 players", 3, "🤥", "With friends"),
    CardKind("gadha", "Gadha (Donkey)", "Follow suit or someone picks up. Last one holding cards is the donkey!", "3–4 players", 3, "🫏", "With friends"),
    CardKind("kachuful", "Kachuful", "Bid how many hands you'll win. Exactly.", "3–4 players", 3, "🎯", "With friends"),
    CardKind("hearts", "Hearts", "Dodge the hearts and the queen of spades.", "4 players", 3, "♥", "Four at a table"),
    CardKind("spades", "Spades", "Bid your hands with a partner. Spades are trumps.", "4 players, teams", 3, "♠", "Four at a table"),
    CardKind("twentynine", "29", "Bid for points with a partner: J, 9, A and 10 count.", "4 players, teams", 3, "29", "Four at a table"),
    CardKind("courtpiece", "Court Piece", "Pick trumps from five cards. First team to 7 hands wins.", "4 players, teams", 3, "👑", "Four at a table"),
)
fun cardKind(id: String) = CARD_KINDS.firstOrNull { it.id == id } ?: CARD_KINDS[0]
fun cardKindName(id: String?) = cardKind(id ?: "").name

val CARD_RULES = mapOf(
    "rummy" to listOf("13 cards each. On your turn draw one (from the deck or the open card) and throw one.",
        "Runs: 3+ cards of one suit in a row (A-2-3 or Q-K-A). Sets: 3 or 4 of a rank, all different suits.",
        "To declare you need at least 2 runs, one of them pure (no jokers). All 13 cards must be in runs or sets.",
        "Jokers: the printed joker and every card of the cut joker's rank fill any gap.",
        "A wrong declaration loses the game."),
    "gin" to listOf("10 cards each. Draw one, throw one.", "Runs (3+ of a suit in a row, ace low) and sets (3-4 of a rank) are melds; everything else is deadwood.",
        "Knock when your deadwood is 10 or less: lowest deadwood wins. Gin (0 deadwood) wins big. If they have less than you, they undercut you."),
    "lastcard" to listOf("Play a card of the same suit or number as the open card.",
        "8 is wild: pick the next suit. 2: the next player picks up 2 (or plays a 2). J: skip. A: reverse.",
        "Can't play? Draw a card. First to empty their hand wins."),
    "memory" to listOf("Tap two cards. A pair (same number, same colour) stays yours and you go again.",
        "No pair? They turn back over: remember where they were!", "Most pairs wins. Alone, try to clear the table in as few tries as you can."),
    "war" to listOf("You each get half the deck. Tap Flip: the higher card takes both.", "A tie is WAR: three cards face down, then flip again for the lot.",
        "Take every card to win (or have the most after 80 flips)."),
    "speed" to listOf("You both play at the same time, no turns.", "Put a card on either middle pile if it's one higher or one lower (A goes with K and 2).",
        "Your hand refills from your pile. If nobody can go, two new middle cards appear.", "First to play all their cards wins."),
    "gofish" to listOf("Pick a card (its rank) and a player, then Ask.", "They give you all of that rank and you go again. If they have none: \"Go fish!\" and you draw.",
        "Four of a kind is a book. Most books wins."),
    "cheat" to listOf("Play 1–4 cards face down and say they're the rank it's up to (A, 2, 3 … K, then A again).",
        "You can lie! The next player believes you (and plays) or calls \"Cheat!\".",
        "Caught lying? You pick up the pile. Called wrong? The caller picks it up.", "Empty your hand (without getting caught) to win."),
    "gadha" to listOf("All the cards are dealt. Whoever has the ace of spades starts.",
        "Follow the suit that was led if you can. If everyone follows, the trick is cleared and the highest card leads next.",
        "Can't follow? Play any card: whoever played the highest of the led suit picks up the whole trick.",
        "Empty your hand to be safe. The last one holding cards is the Gadha!"),
    "kachuful" to listOf("Rounds go 7, 6, 5 … down to 1 card. Trumps change each round.",
        "Before playing, everyone bids how many hands they'll win. The last bidder can't make the total come out exact.",
        "Follow suit if you can; trumps beat other suits.", "Win exactly what you bid: 10 + your bid. Miss it: 0."),
    "hearts" to listOf("13 cards each; the 2 of clubs starts. Follow suit if you can.", "Each heart you take is 1 point, the queen of spades is 13. Fewest points wins.",
        "You can't lead hearts until one has been played. Take all 26 points to \"shoot the moon\": everyone else gets 26!"),
    "spades" to listOf("You and the player opposite are a team.", "Everyone bids how many hands they'll win. Spades always win over other suits.",
        "Make your team's bid: 10 × bid (+1 per extra hand). Miss it: −10 × bid."),
    "twentynine" to listOf("A 32-card deck. Card order: J, 9, A, 10, K, Q, 8, 7. Points: J 3, 9 2, A 1, 10 1 (28 in all).",
        "Bid on your first 4 cards (16 to 28). The highest bidder picks trumps.",
        "You and the player opposite are a team. The bidding team needs at least its bid in points."),
    "courtpiece" to listOf("You and the player opposite are a team.", "The first player sees 5 cards and picks trumps, then everyone gets 13.",
        "Follow suit if you can; trumps beat the rest. First team to win 7 hands wins."),
)

// ============================================================ a playing card
/** a real-looking card: corner indexes, a big suit in the middle (or a letter for J Q K), a patterned back */
@Composable
fun PlayingCard(c: String?, w: Dp = 56.dp, up: Boolean = true, selected: Boolean = false, glow: Boolean = false, dim: Boolean = false, onClick: (() -> Unit)? = null) {
    val h = w * 1.4f; val shape = RoundedCornerShape(w / 7)
    val red = c != null && (c.endsWith("H") || c.endsWith("D"))
    val ink = if (red) CARD_RED else CARD_BLACK
    var m = Modifier.width(w).height(h).alpha(if (dim) 0.55f else 1f).shadow(if (selected) 8.dp else 2.dp, shape)
    if (onClick != null) m = m.press(label = c?.let { cardName(it) } ?: "card", onClick = onClick)
    Box(m.clip(shape).background(if (up && c != null) Color.White else Color(0xFF1E40AF))
        .border(if (selected || glow) 2.5.dp else 0.5.dp, when { selected -> Color(0xFFF5B800); glow -> Color(0xFF34D399); else -> Color(0x22000000) }, shape)) {
        if (!up || c == null) { CardBack(w); return@Box }
        if (c == "XJ") {
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Txt("🃏", size = (w.value * 0.42f).sp, raw = true); Txt("JOKER", size = (w.value * 0.13f).sp, weight = FontWeight.Bold, color = CARD_RED, raw = true)
            }
            return@Box
        }
        val rank = when (c[0]) { 'T' -> "10"; else -> c[0].toString() }
        val suit = suitGlyph(c.last())
        Column(Modifier.align(Alignment.TopStart).padding(start = w / 14, top = w / 20), horizontalAlignment = Alignment.CenterHorizontally) {
            Txt(rank, size = (w.value * 0.27f).sp, weight = FontWeight.ExtraBold, color = ink, raw = true)
            Txt(suit, Modifier.offset(y = (-w.value * 0.06f).dp), size = (w.value * 0.2f).sp, color = ink, raw = true)
        }
        if (w >= 44.dp) Column(Modifier.align(Alignment.BottomEnd).padding(end = w / 14, bottom = w / 20).rotate(180f), horizontalAlignment = Alignment.CenterHorizontally) {
            Txt(rank, size = (w.value * 0.27f).sp, weight = FontWeight.ExtraBold, color = ink, raw = true)
            Txt(suit, Modifier.offset(y = (-w.value * 0.06f).dp), size = (w.value * 0.2f).sp, color = ink, raw = true)
        }
        if (c[0] in "JQK") {
            Box(Modifier.align(Alignment.Center).size(w * 0.5f, w * 0.62f).clip(RoundedCornerShape(w / 12)).background(ink.copy(alpha = 0.1f)), contentAlignment = Alignment.Center) {
                Txt(rank, size = (w.value * 0.38f).sp, weight = FontWeight.Black, color = ink, raw = true)
            }
        } else Txt(suit, Modifier.align(Alignment.Center), size = (w.value * (if (c[0] == 'A') 0.62f else 0.46f)).sp, color = ink, raw = true)
    }
}

@Composable
private fun CardBack(w: Dp) {
    Box(Modifier.fillMaxSize().padding(w / 12).clip(RoundedCornerShape(w / 10)).background(Brush.linearGradient(listOf(Color(0xFF3B82F6), Color(0xFF1E3A8A)))), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val step = size.width / 5
            var x = -size.height
            while (x < size.width) { drawLine(Color.White.copy(alpha = 0.12f), Offset(x, 0f), Offset(x + size.height, size.height), strokeWidth = 2f); x += step }
        }
        Txt("2M", size = (w.value * 0.2f).sp, weight = FontWeight.Black, color = Color.White.copy(alpha = 0.85f), raw = true)
    }
}

private fun suitGlyph(s: Char) = when (s) { 'S' -> "♠"; 'H' -> "♥"; 'D' -> "♦"; else -> "♣" }
private fun suitName(s: String) = when (s) { "S" -> "♠ Spades"; "H" -> "♥ Hearts"; "D" -> "♦ Diamonds"; else -> "♣ Clubs" }
private fun rankName(r: String) = when (r) { "T" -> "10"; else -> r }
fun cardName(c: String) = if (c == "XJ") "Joker" else rankName(c.take(1)) + suitGlyph(c.last())
private fun JSONArray?.strs(): List<String> = this?.let { a -> (0 until a.length()).map { a.optString(it) } }.orEmpty()
private fun JSONArray?.objs(): List<JSONObject> = this?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it) } }.orEmpty()

// ============================================================ your hand: a fan that fits the screen; playable cards stand up
@Composable
fun FanHand(cards: List<String>, playable: Set<String>? = null, selected: Set<String> = emptySet(), cardW: Dp = 58.dp, onTap: ((String) -> Unit)? = null) {
    if (cards.isEmpty()) return
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        val rows = if (cards.size > 14) cards.chunked((cards.size + 1) / 2) else listOf(cards)
        val full = maxWidth
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            rows.forEach { row ->
                val step = if (row.size <= 1) 0.dp else minOf(cardW + 4.dp, (full - cardW) / (row.size - 1))
                val total = cardW + step * (row.size - 1)
                Box(Modifier.fillMaxWidth().height(cardW * 1.4f + 18.dp)) {
                    Box(Modifier.width(total).height(cardW * 1.4f + 18.dp).align(Alignment.BottomCenter)) {
                        row.forEachIndexed { i, c ->
                            val ok = playable == null || c in playable
                            val up = playable != null && ok && playable.isNotEmpty()
                            val lift by animateDpAsState(when { c in selected -> 18.dp; up -> 8.dp; else -> 0.dp }, spring(stiffness = Spring.StiffnessMediumLow), label = "lift")
                            Box(Modifier.offset(x = step * i, y = 18.dp - lift).testTag("card-$c")) {
                                PlayingCard(c, cardW, selected = c in selected, glow = up && c !in selected,
                                    dim = playable != null && !ok, onClick = if (onTap != null && ok) ({ onTap(c) }) else null)
                            }
                        }
                    }
                }
            }
        }
    }
}

// ============================================================ the home of card games
@Composable
fun CardsHomeScreen() {
    val s = LocalApp.current
    var list by remember { mutableStateOf<List<JSONObject>?>(null) }
    LaunchedEffect(Unit) { list = try { s.game.cardList() } catch (e: Exception) { s.toast(s.errorText(e)); emptyList() } }
    Page(onRefresh = { list = s.game.cardList() }) {
        TopBar("Card games", "Play friends or our bots, turn by turn")
        val mine = list ?: run { Skeleton(); return@Page }
        val going = mine.filter { it.optString("status") == "playing" }
        if (going.isNotEmpty()) { SectionHead("Your games"); going.forEach { g -> CardGameRow(g) } }
        CARD_KINDS.groupBy { it.group }.forEach { (group, kinds) ->
            SectionHead(group)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                kinds.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        pair.forEach { k -> CardKindTile(k, Modifier.weight(1f)) }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
        val done = mine.filter { it.optString("status") == "done" }
        if (done.isNotEmpty()) { SectionHead("Finished"); done.take(6).forEach { CardGameRow(it) } }
    }
}

@Composable
private fun CardKindTile(k: CardKind, modifier: Modifier) {
    val s = LocalApp.current; val shape = RoundedCornerShape(18.dp)
    Column(modifier.press(label = k.name) { s.sheet = { CardStartSheet(k) } }.testTag("cards-${k.id}").clip(shape)
        .background(Brush.verticalGradient(listOf(FELT_TOP, FELT_BOTTOM))).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(38.dp, 50.dp).shadow(3.dp, RoundedCornerShape(7.dp)).clip(RoundedCornerShape(7.dp)).background(Color.White), contentAlignment = Alignment.Center) {
                Txt(k.glyph, size = 19.sp, weight = FontWeight.Black, color = if (k.glyph == "♥") CARD_RED else CARD_BLACK, raw = true)
            }
            Spacer(Modifier.weight(1f))
            Txt(tr(k.players), size = 11.sp, color = Color.White.copy(alpha = 0.8f), raw = true)
        }
        Txt(tr(k.name), size = 16.sp, weight = FontWeight.ExtraBold, color = Color.White, lines = 1, raw = true)
        Txt(tr(k.sub), size = 12.sp, color = Color.White.copy(alpha = 0.85f), lines = 2, raw = true)
    }
}

@Composable
private fun CardGameRow(g: JSONObject) {
    val s = LocalApp.current; val p = pal
    val k = cardKind(g.optString("kind")); val myTurn = g.optBoolean("my_turn") && g.optString("status") == "playing"
    val others = g.optJSONArray("players").strs().filter { it != s.profile?.card?.name }
    CardBox(Modifier.press(label = k.name) { s.go(Route.CardGame(g.optString("id"))) }, pad = 12.dp, border = if (myTurn) p.gold else null) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(34.dp, 46.dp).clip(RoundedCornerShape(6.dp)).background(FELT_BOTTOM), contentAlignment = Alignment.Center) { Txt(k.glyph, size = 16.sp, color = Color.White, raw = true) }
            Column(Modifier.weight(1f)) {
                Txt(tr(k.name), weight = FontWeight.Bold, raw = true)
                Small(tr("with {0}").replace("{0}", others.joinToString(", ")), lines = 1)
            }
            val label = when { g.optString("status") == "done" -> if (g.optBoolean("won")) tr("You won") else tr("Finished"); myTurn -> tr("Your turn"); else -> tr("Their turn") }
            Box(Modifier.clip(RoundedCornerShape(50)).background(if (myTurn) p.gold.copy(alpha = 0.18f) else p.s2).padding(horizontal = 10.dp, vertical = 4.dp)) {
                Txt(label, size = 12.sp, weight = FontWeight.Bold, color = if (myTurn) p.goldText else p.muted, raw = true)
            }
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
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(44.dp, 58.dp).shadow(3.dp, RoundedCornerShape(8.dp)).clip(RoundedCornerShape(8.dp)).background(Color.White), contentAlignment = Alignment.Center) {
            Txt(k.glyph, size = 22.sp, weight = FontWeight.Black, color = if (k.glyph == "♥") CARD_RED else CARD_BLACK, raw = true)
        }
        Column { H2(k.name); Small(k.players) }
    }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.bg).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        CARD_RULES[k.id]?.forEach { l -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Box(Modifier.padding(top = 7.dp).size(5.dp).clip(CircleShape).background(CARDS_COLOR)); Small(l) } }
    }
    Btn(if (k.id == "memory") "Play alone" else "Play the bots", Modifier.fillMaxWidth(), kind = "cta", icon = "zap", busy = busy, color = CARDS_COLOR) { start(emptyList()) }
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
        Btn(tr("Start with {0}").replace("{0}", fr.filter { it.card.id in picked }.joinToString(", ") { it.card.name }.ifEmpty { "…" }), Modifier.fillMaxWidth(), busy = busy, enabled = picked.isNotEmpty()) { start(picked.toList()) }
    }
}

// ============================================================ the table
/** where each seat sits around the table, as seen by me: me at the bottom */
private fun seatSpot(seat: Int, me: Int, n: Int): String {
    val rel = ((seat - me) % n + n) % n
    return when (n) { 1 -> "bottom"; 2 -> if (rel == 0) "bottom" else "top"; 3 -> listOf("bottom", "left", "right")[rel]; else -> listOf("bottom", "left", "top", "right")[rel] }
}

@Composable
fun CardGameScreen(id: String) {
    val s = LocalApp.current; val p = pal
    var v by remember { mutableStateOf<JSONObject?>(null) }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    val speed = v?.optString("kind") == "speed"
    LaunchedEffect(id, speed) {
        while (isActive) {
            val cur = v
            try {
                if (cur != null && cur.optString("kind") == "speed" && cur.optString("status") == "playing") v = s.game.cardTick(id) ?: v
                else if (cur == null || !(cur.optBoolean("my_turn") || cur.optString("status") == "done")) v = s.game.cardState(id)
            } catch (e: Exception) { if (v == null) err = s.errorText(e) }
            delay(if (speed) 1100 else 2500)
        }
    }
    fun move(m: JSONObject) {
        if (busy) return; busy = true; err = null
        s.launch { try { v = s.game.cardMove(id, m); s.refreshInbox() } catch (e: Exception) { err = tr(s.errorText(e)) }; busy = false }
    }
    val g = v
    val k = cardKind(g?.optString("kind") ?: "rummy")
    Page(onRefresh = { v = s.game.cardState(id) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { TopBar(k.name, null) }
            IconBtn("info", tr("How to play")) { s.sheet = { H2(k.name); CARD_RULES[k.id]?.forEach { Small("• " + tr(it)) } } }
            if (v?.optString("status") == "playing") IconBtn("close", tr("Leave")) {
                s.sheet = {
                    H2("Leave this game?"); Small("A bot takes your seat so the others can carry on.")
                    Btn("Leave the game", Modifier.fillMaxWidth(), kind = "danger", icon = "close") { s.sheet = null; s.launch { s.game.cardLeave(id); s.toast(tr("A bot took your seat")); s.back() } }
                    Btn("Keep playing", Modifier.fillMaxWidth()) { s.sheet = null }
                }
            }
        }
        if (g == null) { if (err != null) Small(err!!) else Skeleton(); return@Page }
        val me = g.optInt("my_seat"); val turn = if (g.isNull("turn")) -1 else g.optInt("turn"); val done = g.optString("status") == "done"
        val players = g.optJSONArray("players").objs()
        val t = g.optJSONObject("table") ?: JSONObject()
        val myTurn = !done && (turn == me || k.id == "speed") && !busy
        if (!done) TurnBanner(if (k.id == "speed") tr("Go go go! Play as fast as you can") else if (turn == me) tr("Your turn")
            else tr("{0} is thinking…").replace("{0}", players.getOrNull(turn)?.optString("name")?.removeSuffix(" (bot)") ?: ""), turn == me || k.id == "speed")
        Table(g, k, players, me, turn, t) {
            when (k.id) {
                "memory" -> MemoryCenter(t, myTurn) { a, b -> move(JSONObject().put("a", a).put("b", b)) }
                "lastcard" -> LastCardCenter(t, myTurn) { move(JSONObject().put("draw", true)) }
                "rummy", "gin" -> DrawCenter(t, myTurn, k.id) { from -> move(JSONObject().put("draw", from)) }
                "war" -> WarCenter(t, players, me)
                "speed" -> SpeedCenter(t)
                "cheat" -> CheatCenter(t, players, me)
                "gofish" -> GoFishCenter(t, me)
                else -> TrickCenter(t, players, me)
            }
        }
        err?.let { Small(it, color = p.bad) }
        if (done) { CardResult(g, k); return@Page }
        when (k.id) {
            "memory" -> {}
            "lastcard" -> LastCardHand(g, t, myTurn, ::move)
            "rummy" -> RummyHand(g, t, myTurn, ::move)
            "gin" -> GinHand(g, t, myTurn, ::move)
            "war" -> Btn("Flip", Modifier.fillMaxWidth(), kind = "cta", icon = "zap", color = CARDS_COLOR, enabled = myTurn, busy = busy) { move(JSONObject().put("flip", true)) }
            "speed" -> FanHand(g.optJSONArray("hand").strs(), playable = t.optJSONArray("playable").strs().toSet()) { c -> move(JSONObject().put("play", c)) }
            "cheat" -> CheatHand(g, t, myTurn, ::move)
            "gofish" -> GoFishHand(g, players, me, myTurn, ::move)
            "kachuful", "spades", "twentynine", "courtpiece" -> BidOrPlay(g, t, k.id, myTurn, ::move)
            else -> FanHand(g.optJSONArray("hand").strs(), playable = if (myTurn) t.optJSONArray("playable").strs().toSet() else emptySet()) { c -> move(JSONObject().put("play", c)) }
        }
    }
}

@Composable
private fun TurnBanner(text: String, mine: Boolean) {
    val pulse = rememberInfiniteTransition(label = "turn").animateFloat(1f, if (mine) 1.04f else 1f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "p")
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Row(Modifier.scale(pulse.value).clip(RoundedCornerShape(50)).background(if (mine) CARDS_COLOR else pal.s2).padding(horizontal = 18.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!mine) ThinkingDots()
            Txt(text, size = 14.sp, weight = FontWeight.Bold, color = if (mine) Color.White else pal.ink2, raw = true)
        }
    }
}

@Composable
private fun ThinkingDots() {
    val t = rememberInfiniteTransition(label = "dots")
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        (0..2).forEach { i ->
            val a by t.animateFloat(0.25f, 1f, infiniteRepeatable(tween(500, delayMillis = i * 160), RepeatMode.Reverse), label = "d$i")
            Box(Modifier.size(6.dp).alpha(a).clip(CircleShape).background(pal.ink2))
        }
    }
}

/** the green table with the other players seated around it */
@Composable
private fun Table(g: JSONObject, k: CardKind, players: List<JSONObject>, me: Int, turn: Int, t: JSONObject, center: @Composable BoxScope.() -> Unit) {
    val n = players.size
    val shape = RoundedCornerShape(28.dp)
    Box(Modifier.fillMaxWidth().shadow(6.dp, shape).clip(shape).background(Brush.radialGradient(listOf(FELT_TOP, FELT_BOTTOM), radius = 900f))
        .border(5.dp, Color(0xFF6B3F1F), shape).padding(horizontal = 10.dp, vertical = 12.dp)) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val spots = players.indices.associateWith { seatSpot(it, me, n) }
            spots.filterValues { it == "top" }.keys.forEach { Seat(players[it], it, it == turn, g, k, t) }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                val side = spots.values.any { it == "left" || it == "right" }
                if (side) Box(Modifier.width(70.dp)) { spots.filterValues { it == "left" }.keys.forEach { Seat(players[it], it, it == turn, g, k, t) } }
                Box(Modifier.weight(1f).heightIn(min = 150.dp), contentAlignment = Alignment.Center, content = center)
                if (side) Box(Modifier.width(70.dp)) { spots.filterValues { it == "right" }.keys.forEach { Seat(players[it], it, it == turn, g, k, t) } }
            }
            g.optJSONArray("log").strs().lastOrNull()?.let { l ->
                Box(Modifier.clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.22f)).padding(horizontal = 12.dp, vertical = 5.dp)) {
                    Txt(l, size = 12.sp, color = Color.White, lines = 1, raw = true)
                }
            }
            if (me in players.indices) Seat(players[me], me, me == turn, g, k, t, isMe = true)
        }
    }
}

@Composable
private fun Seat(pl: JSONObject, i: Int, on: Boolean, g: JSONObject, k: CardKind, t: JSONObject, isMe: Boolean = false) {
    val scores = g.optJSONArray("scores")
    val ring by animateColorAsState(if (on) Color(0xFFF5B800) else Color.White.copy(alpha = 0.35f), label = "ring")
    val c = pl.optJSONObject("card")
    val extra = when (k.id) {
        "kachuful" -> t.optJSONArray("bids")?.let { b -> if (b.isNull(i)) tr("bidding") else "${t.optJSONArray("won")?.optInt(i)}/${b.optInt(i)} · ${scores?.optInt(i)} pts" } ?: ""
        "spades" -> t.optJSONArray("bids")?.let { b -> if (b.isNull(i)) tr("bidding") else "${t.optJSONArray("won")?.optInt(i)}/${b.optInt(i)}" } ?: ""
        "hearts", "twentynine" -> "${t.optJSONArray("pts")?.optInt(i) ?: 0} pts"
        "courtpiece" -> tr("{0} hands").replace("{0}", "${t.optJSONArray("won")?.optInt(i) ?: 0}")
        "memory" -> tr("{0} pairs").replace("{0}", "${scores?.optInt(i)}")
        "gofish" -> tr("{0} books").replace("{0}", "${t.optJSONArray("books")?.optJSONArray(i)?.length() ?: 0}")
        "war" -> tr("{0} cards").replace("{0}", "${scores?.optInt(i)}")
        "speed" -> tr("{0} left").replace("{0}", "${pl.optInt("count") + (t.optJSONArray("stock")?.optInt(i) ?: 0)}")
        else -> tr("{0} cards").replace("{0}", "${pl.optInt("count")}")
    }
    val partner = t.optBoolean("teams") && !isMe && i % 2 == (g.optInt("my_seat") % 2)
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.widthIn(max = 96.dp)) {
        Box(Modifier.size(if (isMe) 34.dp else 42.dp).border(2.5.dp, ring, CircleShape).padding(3.dp), contentAlignment = Alignment.Center) {
            if (c != null) CardAvatar(card(c), if (isMe) 26.dp else 34.dp)
            else Box(Modifier.fillMaxSize().clip(CircleShape).background(Color.White.copy(alpha = 0.9f)), contentAlignment = Alignment.Center) { Txt("🤖", size = 16.sp, raw = true) }
        }
        Txt(if (isMe) tr("You") else pl.optString("name").removeSuffix(" (bot)"), size = 12.sp, weight = FontWeight.Bold, color = Color.White, lines = 1, raw = true)
        Txt(extra + if (partner) " · " + tr("partner") else "", size = 11.sp, color = if (on) GOLD_TXT else Color.White.copy(alpha = 0.8f), lines = 1, align = TextAlign.Center, raw = true)
    }
}

// ============================================================ what's in the middle of the table
@Composable
private fun MemoryCenter(t: JSONObject, myTurn: Boolean, onPair: (Int, Int) -> Unit) {
    val board = t.optJSONArray("board"); val taken = t.optJSONObject("taken") ?: JSONObject()
    var first by remember { mutableStateOf<Int?>(null) }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        (0 until 24).chunked(6).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                row.forEach { i ->
                    val c = board?.let { if (it.isNull(i)) null else it.optString(i) }
                    if (taken.has("$i")) Spacer(Modifier.width(40.dp).height(56.dp))
                    else PlayingCard(c, 40.dp, up = c != null, selected = first == i,
                        onClick = if (myTurn) ({ val f = first; if (f == null) first = i else if (f != i) { first = null; onPair(f, i) } }) else null)
                }
            }
        }
        Txt(tr("{0} tries").replace("{0}", "${t.optInt("tries")}"), size = 12.sp, color = Color.White, raw = true)
    }
}

@Composable
private fun Pile(c: String?, label: String, w: Dp = 58.dp, up: Boolean = true, count: Int? = null, onClick: (() -> Unit)? = null) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box {
            if (!up && (count ?: 2) > 1) Box(Modifier.offset(3.dp, 3.dp)) { PlayingCard(null, w, up = false) }
            PopCard(c, w, up, onClick)
        }
        Txt(label + (count?.let { " · $it" } ?: ""), Modifier.padding(top = 4.dp), size = 11.sp, color = Color.White.copy(alpha = 0.85f), raw = true)
    }
}

/** a card that pops in when it changes */
@Composable
private fun PopCard(c: String?, w: Dp, up: Boolean, onClick: (() -> Unit)?) {
    val sc = remember(c) { Animatable(if (up && c != null) 0.7f else 1f) }
    LaunchedEffect(c) { sc.animateTo(1f, spring(dampingRatio = 0.55f)) }
    Box(Modifier.scale(sc.value)) { PlayingCard(c, w, up = up, glow = onClick != null, onClick = onClick) }
}

@Composable
private fun LastCardCenter(t: JSONObject, myTurn: Boolean, draw: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(22.dp), verticalAlignment = Alignment.Bottom) {
            Pile(null, tr("Draw"), up = false, count = t.optInt("deck"), onClick = if (myTurn) draw else null)
            Pile(t.optString("top"), tr("Open card"), w = 66.dp)
        }
        val su = t.optString("suit")
        Row(Modifier.clip(RoundedCornerShape(50)).background(Color.White).padding(horizontal = 12.dp, vertical = 4.dp)) {
            Txt(tr(suitName(su)), size = 13.sp, weight = FontWeight.Bold, color = if (su == "H" || su == "D") CARD_RED else CARD_BLACK, raw = true)
        }
        val d2 = t.optInt("draw2")
        if (d2 > 0) Txt(tr("Play a 2 or pick up {0}").replace("{0}", "$d2"), color = GOLD_TXT, weight = FontWeight.Bold, raw = true)
    }
}

@Composable
private fun DrawCenter(t: JSONObject, myTurn: Boolean, kind: String, draw: (String) -> Unit) {
    val drawn = t.optBoolean("drawn")
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(22.dp), verticalAlignment = Alignment.Bottom) {
            Pile(null, tr("Deck"), up = false, count = t.optInt("deck"), onClick = if (myTurn && !drawn) ({ draw("deck") }) else null)
            val top = if (t.isNull("top")) null else t.optString("top")
            Pile(top, tr("Open card"), up = top != null, onClick = if (myTurn && !drawn && top != null) ({ draw("pile") }) else null)
            if (kind == "rummy") Column(horizontalAlignment = Alignment.CenterHorizontally) {
                PlayingCard(t.optString("wild_card"), 40.dp)
                Txt(tr("Joker"), Modifier.padding(top = 4.dp), size = 11.sp, color = Color.White.copy(alpha = 0.85f), raw = true)
            }
        }
        if (myTurn) Txt(if (drawn) tr("Throw one card") else tr("Take a card from the deck or the open pile"), size = 12.sp, color = GOLD_TXT, raw = true)
    }
}

@Composable
private fun WarCenter(t: JSONObject, players: List<JSONObject>, me: Int) {
    val shown = t.optJSONArray("shown")?.let { a -> (0 until a.length()).mapNotNull { a.optJSONArray(it) } }.orEmpty()
    val last = shown.lastOrNull()
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (shown.size > 1) Txt("⚔️ " + tr("WAR!"), size = 18.sp, weight = FontWeight.Black, color = GOLD_TXT, raw = true)
        Row(horizontalArrangement = Arrangement.spacedBy(26.dp)) {
            listOf(1 - me, me).forEach { s ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Txt(if (s == me) tr("You") else players.getOrNull(s)?.optString("name")?.removeSuffix(" (bot)") ?: "", size = 12.sp, color = Color.White, raw = true)
                    if (last != null) PopCard(last.optString(s), 66.dp, true, null) else PlayingCard(null, 66.dp, up = false)
                }
            }
        }
    }
}

@Composable
private fun SpeedCenter(t: JSONObject) {
    val piles = t.optJSONArray("piles").strs()
    Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) { piles.forEachIndexed { i, c -> Pile(c, tr("Pile {0}").replace("{0}", "${i + 1}"), w = 66.dp) } }
}

@Composable
private fun CheatCenter(t: JSONObject, players: List<JSONObject>, me: Int) {
    val last = t.optJSONObject("last"); val shown = t.optJSONObject("shown")
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.padding(6.dp)) {
            repeat(minOf(4, maxOf(1, t.optInt("pile")))) { i -> Box(Modifier.offset((i * 3).dp, (i * 2).dp).rotate((i * 7 - 8).toFloat())) { PlayingCard(null, 54.dp, up = false) } }
        }
        Txt(tr("{0} cards in the pile").replace("{0}", "${t.optInt("pile")}"), size = 12.sp, color = Color.White, raw = true)
        if (last != null) {
            val who = last.optInt("s")
            Txt(tr("{0} says: {1} × {2}").replace("{0}", if (who == me) tr("You") else players.getOrNull(who)?.optString("name")?.removeSuffix(" (bot)") ?: "")
                .replace("{1}", "${last.optInt("n")}").replace("{2}", rankName(last.optString("rank"))), size = 14.sp, weight = FontWeight.Bold, color = GOLD_TXT, raw = true)
        }
        if (shown != null) Row(horizontalArrangement = Arrangement.spacedBy((-14).dp)) { shown.optJSONArray("cards").strs().forEach { PlayingCard(it, 40.dp) } }
        Txt(tr("Next up: {0}s").replace("{0}", rankName(t.optString("rank"))), size = 12.sp, color = Color.White.copy(alpha = 0.85f), raw = true)
    }
}

@Composable
private fun GoFishCenter(t: JSONObject, me: Int) {
    val mine = t.optJSONArray("books")?.optJSONArray(me).strs()
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Pile(null, tr("Pond"), up = false, count = t.optInt("deck"))
        if (mine.isNotEmpty()) {
            Txt(tr("Your books"), size = 11.sp, color = Color.White.copy(alpha = 0.85f), raw = true)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { mine.forEach { r -> PlayingCard(r + "S", 30.dp) } }
        }
    }
}

@Composable
private fun TrickCenter(t: JSONObject, players: List<JSONObject>, me: Int) {
    val trick = t.optJSONArray("trick").objs(); val last = t.optJSONArray("last_trick").objs()
    val shown = if (trick.isNotEmpty()) trick else last
    val n = players.size
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (t.has("trump") && !t.isNull("trump")) {
            val tr0 = t.optString("trump")
            Row(Modifier.clip(RoundedCornerShape(50)).background(Color.White).padding(horizontal = 10.dp, vertical = 3.dp)) {
                Txt(tr("Trumps: {0}").replace("{0}", tr(suitName(tr0))), size = 12.sp, weight = FontWeight.Bold, color = if (tr0 == "H" || tr0 == "D") CARD_RED else CARD_BLACK, raw = true)
            }
        }
        Box(Modifier.size(200.dp, 170.dp).alpha(if (trick.isEmpty() && last.isNotEmpty()) 0.5f else 1f)) {
            if (shown.isEmpty()) Txt(tr("Waiting for the first card"), Modifier.align(Alignment.Center), size = 12.sp, color = Color.White.copy(alpha = 0.8f), raw = true)
            shown.forEach { x ->
                val spot = seatSpot(x.optInt("s"), me, n)
                val align = when (spot) { "top" -> Alignment.TopCenter; "left" -> Alignment.CenterStart; "right" -> Alignment.CenterEnd; else -> Alignment.BottomCenter }
                val from = when (spot) { "top" -> IntOffset(0, -200); "left" -> IntOffset(-200, 0); "right" -> IntOffset(200, 0); else -> IntOffset(0, 300) }
                Box(Modifier.align(align)) {
                    key(x.optString("c")) {
                        // the card slides in from the player who played it
                        val a = remember { Animatable(if (trick.isEmpty()) 1f else 0f) }
                        LaunchedEffect(Unit) { a.animateTo(1f, tween(280)) }
                        Box(Modifier.offset { IntOffset((from.x * (1 - a.value)).toInt(), (from.y * (1 - a.value)).toInt()) }.alpha(a.value)) { PlayingCard(x.optString("c"), 50.dp) }
                    }
                }
            }
        }
    }
}

// ============================================================ your side: hands and buttons
@Composable
private fun LastCardHand(g: JSONObject, t: JSONObject, myTurn: Boolean, move: (JSONObject) -> Unit) {
    val s = LocalApp.current
    val playable = t.optJSONArray("playable").strs().toSet()
    FanHand(g.optJSONArray("hand").strs(), playable = if (myTurn) playable else emptySet()) { c ->
        if (c.startsWith("8")) s.sheet = {
            H2("Pick the next suit")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf("S", "H", "D", "C").forEach { su ->
                    Box(Modifier.weight(1f).height(72.dp).press(label = suitName(su)) { s.sheet = null; move(JSONObject().put("play", c).put("suit", su)) }
                        .clip(RoundedCornerShape(14.dp)).background(Color.White).border(1.dp, pal.line2, RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                        Txt(suitGlyph(su[0]), size = 34.sp, color = if (su == "H" || su == "D") CARD_RED else CARD_BLACK, raw = true)
                    }
                }
            }
        } else move(JSONObject().put("play", c))
    }
    if (myTurn && playable.isEmpty()) Small(tr("Nothing matches: tap the deck to draw"), Modifier.fillMaxWidth(), align = TextAlign.Center)
}

/** Rummy helpers: sort a hand, and make sensible groups (runs first, then sets) to start from */
private fun rnk(c: String) = "23456789TJQKA".indexOf(c[0]) + 2
fun sortHand(h: List<String>, bySuit: Boolean) = if (bySuit) h.sortedWith(compareBy({ "SHCDX".indexOf(it.last()) }, { rnk(it) }))
    else h.sortedWith(compareBy({ if (it == "XJ") 99 else rnk(it) }, { "SHCD".indexOf(it.last()) }))
fun autoGroups(hand: List<String>, wild: String?): List<List<String>> {
    val left = hand.filter { it != "XJ" && it[0].toString() != wild }.toMutableList()
    val out = mutableListOf<List<String>>()
    for (su in "SHDC") {
        while (true) {
            val rs = left.filter { it.last() == su }.map { rnk(it) }.distinct().sorted().let { if (14 in it) listOf(1) + it else it }
            var best = emptyList<Int>(); var cur = mutableListOf<Int>()
            rs.forEach { r -> if (cur.isNotEmpty() && r == cur.last() + 1) cur.add(r) else cur = mutableListOf(r); if (cur.size > best.size) best = cur.toList() }
            if (best.size < 3) break
            val run = best.map { r -> left.first { it.last() == su && rnk(it) == (if (r == 1) 14 else r) } }
            run.forEach { left.remove(it) }; out.add(run)
        }
    }
    left.groupBy { it[0] }.filter { (_, v) -> v.map { it.last() }.distinct().size >= 3 }.forEach { (_, v) -> val set = v.distinctBy { it.last() }.take(4); set.forEach { left.remove(it) }; out.add(set) }
    return out
}

@Composable
private fun Groups(groups: List<List<String>>, sel: Collection<String>, onTap: (String) -> Unit, onBreak: ((Int) -> Unit)?) {
    val p = pal
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        groups.forEachIndexed { i, gr ->
            Column(Modifier.clip(RoundedCornerShape(12.dp)).background(p.s1).border(OUTLINE, CARDS_COLOR.copy(alpha = 0.5f), RoundedCornerShape(12.dp)).padding(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Row(horizontalArrangement = Arrangement.spacedBy((-16).dp)) { gr.forEach { c -> PlayingCard(c, 44.dp, selected = c in sel) { onTap(c) } } }
                if (onBreak != null) Txt(tr("Break"), Modifier.press(label = "Break group") { onBreak(i) }.padding(top = 4.dp), size = 11.sp, color = p.muted, raw = true)
            }
        }
    }
}

@Composable
private fun RummyHand(g: JSONObject, t: JSONObject, myTurn: Boolean, move: (JSONObject) -> Unit) {
    val hand = g.optJSONArray("hand").strs()
    val drawn = t.optBoolean("drawn")
    var groups by remember { mutableStateOf<List<List<String>>>(emptyList()) }
    var bySuit by remember { mutableStateOf(true) }
    val sel = remember { mutableStateListOf<String>() }
    val inHand = hand.toMutableList()
    val kept = groups.map { gr -> gr.filter { c -> inHand.remove(c) } }.filter { it.isNotEmpty() }
    LaunchedEffect(kept) { if (kept != groups) groups = kept }
    LaunchedEffect(hand) { sel.removeAll { it !in hand } }
    val loose = sortHand(inHand, bySuit)
    val tap = { c: String -> if (c in sel) sel.remove(c) else sel.add(c); Unit }
    if (kept.isNotEmpty()) Groups(kept, sel, tap) { i -> groups = groups.filterIndexed { j, _ -> j != i } }
    FanHand(loose, selected = sel.toSet()) { c -> tap(c) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
        Btn(if (bySuit) "By number" else "By suit", Modifier.weight(1f), height = 42.dp) { bySuit = !bySuit }
        Btn("Auto group", Modifier.weight(1f), height = 42.dp) { groups = autoGroups(hand, t.optString("wild")); sel.clear() }
        Btn("Group", Modifier.weight(1f), height = 42.dp, enabled = sel.size >= 2) { groups = groups.map { gr -> gr.filter { it !in sel } }.filter { it.isNotEmpty() } + listOf(sel.toList()); sel.clear() }
    }
    Btn("Throw the selected card", Modifier.fillMaxWidth(), kind = "cta", color = CARDS_COLOR, enabled = myTurn && drawn && sel.size == 1) { val c = sel.first(); sel.clear(); move(JSONObject().put("discard", c)) }
    if (myTurn && drawn) {
        val ready = sel.size == 1 && loose.none { it !in sel }
        Btn("Declare", Modifier.fillMaxWidth(), kind = if (ready) "green" else "ghost", icon = "trophy", enabled = ready,
            sub = if (ready) tr("Throws the selected card and shows your groups") else tr("Group all other cards, select the one to throw, then declare")) {
            val c = sel.first(); sel.clear()
            move(JSONObject().put("discard", c).put("declare", JSONArray(kept.map { gr -> JSONArray(gr.filter { it != c }) }.filter { it.length() > 0 })))
        }
    }
}

@Composable
private fun GinHand(g: JSONObject, t: JSONObject, myTurn: Boolean, move: (JSONObject) -> Unit) {
    val p = pal
    val hand = g.optJSONArray("hand").strs(); val drawn = t.optBoolean("drawn")
    val best = t.optJSONObject("best"); val melds = best?.optJSONArray("melds")?.let { a -> (0 until a.length()).map { a.optJSONArray(it).strs() } }.orEmpty()
    val inMelds = melds.flatten().toSet()
    var sel by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(hand) { if (sel != null && sel !in hand) sel = null }
    val tap = { c: String -> sel = if (sel == c) null else c }
    if (melds.isNotEmpty()) Groups(melds, listOfNotNull(sel), tap, null)
    val dw = best?.optInt("dw") ?: 0
    Txt(tr("Deadwood: {0}").replace("{0}", "$dw"), Modifier.padding(top = 8.dp), weight = FontWeight.Bold, color = if (dw <= 10) CARDS_COLOR else p.ink2, raw = true)
    FanHand(sortHand(hand.filter { it !in inMelds }, true), selected = setOfNotNull(sel)) { c -> tap(c) }
    val pick = sel
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Btn("Throw", Modifier.weight(1f), kind = "cta", color = CARDS_COLOR, enabled = myTurn && drawn && pick != null) { move(JSONObject().put("discard", pick)); sel = null }
        Btn("Knock", Modifier.weight(1f), kind = "green", icon = "trophy", enabled = myTurn && drawn && pick != null) { move(JSONObject().put("discard", pick).put("knock", true)); sel = null }
    }
    Small(tr("Select a card to throw. Knock if your deadwood after throwing it is 10 or less."), Modifier.fillMaxWidth(), align = TextAlign.Center)
}

@Composable
private fun CheatHand(g: JSONObject, t: JSONObject, myTurn: Boolean, move: (JSONObject) -> Unit) {
    val hand = g.optJSONArray("hand").strs()
    val sel = remember { mutableStateListOf<String>() }
    LaunchedEffect(hand) { sel.removeAll { it !in hand } }
    val canCall = myTurn && t.optJSONObject("last")?.let { it.optInt("s") != g.optInt("my_seat") } == true
    FanHand(hand, selected = sel.toSet()) { c -> if (c in sel) sel.remove(c) else if (sel.size < 4) sel.add(c) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Btn(tr("Play as {0}s ({1})").replace("{0}", rankName(t.optString("rank"))).replace("{1}", "${sel.size}"), Modifier.weight(1.4f), kind = "cta", color = CARDS_COLOR, enabled = myTurn && sel.isNotEmpty()) {
            move(JSONObject().put("play", JSONArray(sel.toList()))); sel.clear()
        }
        Btn("Cheat!", Modifier.weight(1f), kind = "danger", enabled = canCall) { move(JSONObject().put("call", true)) }
    }
    Small(tr("Pick 1 to 4 cards. They don't have to be {0}s: that's the bluff.").replace("{0}", rankName(t.optString("rank"))), Modifier.fillMaxWidth(), align = TextAlign.Center)
}

@Composable
private fun GoFishHand(g: JSONObject, players: List<JSONObject>, me: Int, myTurn: Boolean, move: (JSONObject) -> Unit) {
    val hand = g.optJSONArray("hand").strs()
    var rank by remember { mutableStateOf<String?>(null) }
    var from by remember { mutableIntStateOf(players.indices.firstOrNull { it != me } ?: 0) }
    LaunchedEffect(hand) { if (rank != null && hand.none { it[0].toString() == rank }) rank = null }
    FanHand(sortHand(hand, false), selected = hand.filter { it[0].toString() == rank }.toSet()) { c -> rank = c[0].toString() }
    if (players.size > 2) Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        players.forEachIndexed { i, pl -> if (i != me) Chip(pl.optString("name").removeSuffix(" (bot)"), active = from == i) { from = i } }
    }
    val r = rank
    Btn(if (r != null) tr("Ask {0} for {1}s").replace("{0}", players.getOrNull(from)?.optString("name")?.removeSuffix(" (bot)") ?: "").replace("{1}", rankName(r)) else tr("Tap a card to pick what to ask for"),
        Modifier.fillMaxWidth(), kind = "cta", color = CARDS_COLOR, enabled = myTurn && r != null) { move(JSONObject().put("rank", r).put("from", from)) }
}

@Composable
private fun BidOrPlay(g: JSONObject, t: JSONObject, kind: String, myTurn: Boolean, move: (JSONObject) -> Unit) {
    val phase = t.optString("phase")
    val hand = g.optJSONArray("hand").strs()
    when (phase) {
        "trump" -> {
            FanHand(hand)
            Txt(if (myTurn) tr("Pick trumps") else tr("Trumps are being picked…"), Modifier.padding(top = 8.dp), weight = FontWeight.Bold, raw = true)
            if (myTurn) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf("S", "H", "D", "C").forEach { su ->
                    Box(Modifier.weight(1f).height(64.dp).press(label = suitName(su)) { move(JSONObject().put("trump", su)) }.clip(RoundedCornerShape(14.dp))
                        .background(Color.White).border(1.dp, pal.line2, RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                        Txt(suitGlyph(su[0]), size = 30.sp, color = if (su == "H" || su == "D") CARD_RED else CARD_BLACK, raw = true)
                    }
                }
            }
        }
        "bid" -> {
            FanHand(hand)
            Txt(if (!myTurn) tr("Bidding…") else if (kind == "twentynine") tr("Bid on your 4 cards (more than {0}) or pass").replace("{0}", "${t.optInt("bid")}") else tr("How many hands will you win?"),
                Modifier.padding(top = 8.dp), weight = FontWeight.Bold, raw = true)
            if (myTurn) {
                val range = when (kind) { "twentynine" -> (maxOf(16, t.optInt("bid") + 1)..28); "spades" -> (0..13); else -> (0..t.optInt("cards")) }
                val banned = if (kind == "kachuful" && !t.isNull("banned_bid")) t.optInt("banned_bid", -1) else -1
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (kind == "twentynine") Btn("Pass", kind = "ghost", height = 46.dp) { move(JSONObject().put("pass", true)) }
                    range.forEach { b ->
                        val ok = b != banned
                        Box(Modifier.size(46.dp).alpha(if (ok) 1f else 0.3f).then(if (ok) Modifier.press(label = "Bid $b") { move(JSONObject().put("bid", b)) } else Modifier)
                            .clip(CircleShape).background(CARDS_COLOR), contentAlignment = Alignment.Center) { Txt("$b", weight = FontWeight.Bold, color = Color.White, raw = true) }
                    }
                }
                if (banned >= 0) Small(tr("You're last to bid, so {0} isn't allowed").replace("{0}", "$banned"))
            }
        }
        else -> FanHand(hand, playable = if (myTurn) t.optJSONArray("playable").strs().toSet() else emptySet()) { c -> move(JSONObject().put("play", c)) }
    }
}

@Composable
private fun CardResult(g: JSONObject, k: CardKind) {
    val s = LocalApp.current; val p = pal
    val r = g.optJSONObject("result") ?: JSONObject()
    val me = g.optInt("my_seat")
    val players = g.optJSONArray("players").objs()
    val winners = r.optJSONArray("winners")?.let { a -> (0 until a.length()).map { a.optInt(it) } }.orEmpty()
    val won = me in winners
    val donkey = k.id == "gadha" && r.optInt("donkey", -1) == me
    val bounce = remember { Animatable(0.6f) }
    LaunchedEffect(Unit) { bounce.animateTo(1f, spring(dampingRatio = 0.4f)) }
    CardBox(border = if (won) p.gold else null) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Txt(if (won) "🏆" else if (donkey) "🫏" else "🃏", Modifier.scale(bounce.value), size = 52.sp, raw = true)
            Txt(when {
                donkey -> tr("You're the Gadha!")
                won && r.optBoolean("teams") -> tr("Your team won!")
                won -> tr("You won!")
                winners.isEmpty() -> tr("It's a draw")
                else -> tr("{0} won").replace("{0}", winners.joinToString(", ") { players.getOrNull(it)?.optString("name") ?: "" })
            }, size = 22.sp, weight = FontWeight.ExtraBold, align = TextAlign.Center, raw = true)
            r.optString("text").takeIf { it.isNotBlank() && it != "null" }?.let { Small(it) }
            if (r.has("points")) Small(tr("{0} points").replace("{0}", "${r.optInt("points")}"))
            val scores = g.optJSONArray("scores")
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.bg).padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                players.forEachIndexed { i, pl ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Txt((if (i in winners) "🏆 " else "") + (if (i == me) tr("You") else pl.optString("name")), Modifier.weight(1f), weight = if (i in winners) FontWeight.Bold else FontWeight.Normal, raw = true)
                        Txt("${scores?.optInt(i) ?: 0}", weight = FontWeight.Bold, raw = true)
                    }
                }
            }
        }
    }
    Btn("Play again", Modifier.fillMaxWidth(), kind = "cta", icon = "zap", color = CARDS_COLOR) {
        val friends = players.mapNotNull { it.optJSONObject("card")?.optString("id") }.filter { it != s.profile?.card?.id }
        s.launch { try { val v = s.game.cardNew(k.id, friends); s.back(); s.go(Route.CardGame(v.optString("id"))) } catch (e: Exception) { s.toast(s.errorText(e)) } }
    }
}
