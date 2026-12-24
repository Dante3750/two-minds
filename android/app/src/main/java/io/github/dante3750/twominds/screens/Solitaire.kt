package io.github.dante3750.twominds.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.dante3750.twominds.LocalApp
import io.github.dante3750.twominds.ui.*
import kotlinx.coroutines.delay

/**
 * Solitaire (Klondike, draw one) for playing alone, entirely on the phone.
 * Tap a card and it goes to the best place it can: up to the foundations first, then onto a tableau column.
 */
private const val SOL_RANKS = "A23456789TJQK"
private fun solRank(c: String) = SOL_RANKS.indexOf(c[0]) + 1
private fun solRed(c: String) = c.last() == 'H' || c.last() == 'D'
private const val SOL_SUITS = "SHDC"

/** one position of the game: everything is immutable so undo is just "go back to the last one" */
private data class Sol(
    val stock: List<String>, val waste: List<String>,
    val found: List<List<String>>,          // one pile per suit, in SOL_SUITS order
    val tab: List<List<String>>,            // seven columns
    val up: List<Int>,                      // in each column, cards from this index on are face up
    val moves: Int = 0,
)

private fun deal(seed: Long): Sol {
    val deck = SOL_SUITS.flatMap { su -> SOL_RANKS.map { "$it$su" } }.shuffled(java.util.Random(seed))
    var k = 0
    val tab = (0 until 7).map { i -> List(i + 1) { deck[k++] } }
    return Sol(deck.drop(k), emptyList(), List(4) { emptyList() }, tab, (0 until 7).toList())
}

private fun fitsFoundation(s: Sol, c: String): Int? {
    val f = SOL_SUITS.indexOf(c.last()); val pile = s.found[f]
    return if ((pile.isEmpty() && solRank(c) == 1) || (pile.isNotEmpty() && solRank(c) == solRank(pile.last()) + 1)) f else null
}

private fun fitsColumn(s: Sol, c: String, except: Int = -1): Int? = (0 until 7).firstOrNull { i ->
    if (i == except) return@firstOrNull false
    val col = s.tab[i]
    if (col.isEmpty()) solRank(c) == 13
    else s.up[i] <= col.lastIndex && solRed(col.last()) != solRed(c) && solRank(col.last()) == solRank(c) + 1
}

/** after a column loses cards, its new top card turns face up */
private fun flipped(tab: List<List<String>>, up: List<Int>) = up.mapIndexed { i, u -> if (tab[i].isNotEmpty() && u > tab[i].lastIndex) tab[i].lastIndex else minOf(u, maxOf(0, tab[i].lastIndex)) }

/** the waste's top card goes wherever it fits */
private fun playWaste(s: Sol): Sol? {
    val c = s.waste.lastOrNull() ?: return null
    fitsFoundation(s, c)?.let { f -> return s.copy(waste = s.waste.dropLast(1), found = s.found.mapIndexed { i, p -> if (i == f) p + c else p }, moves = s.moves + 1) }
    fitsColumn(s, c)?.let { t -> return s.copy(waste = s.waste.dropLast(1), tab = s.tab.mapIndexed { i, p -> if (i == t) p + c else p }, moves = s.moves + 1) }
    return null
}

/** a card in column [col] at [idx] (and everything on top of it) goes wherever it fits */
private fun playColumn(s: Sol, col: Int, idx: Int): Sol? {
    val run = s.tab[col].drop(idx); val c = run.first()
    if (run.size == 1) fitsFoundation(s, c)?.let { f ->
        val tab = s.tab.mapIndexed { i, p -> if (i == col) p.dropLast(1) else p }
        return s.copy(tab = tab, up = flipped(tab, s.up), found = s.found.mapIndexed { i, p -> if (i == f) p + c else p }, moves = s.moves + 1)
    }
    // don't shuffle a king from one empty-bottomed column to another
    if (solRank(c) == 13 && idx == 0) return null
    fitsColumn(s, c, except = col)?.let { t ->
        val tab = s.tab.mapIndexed { i, p -> when (i) { col -> p.take(idx); t -> p + run; else -> p } }
        return s.copy(tab = tab, up = flipped(tab, s.up).mapIndexed { i, u -> if (i == t && s.tab[t].isEmpty()) 0 else u }, moves = s.moves + 1)
    }
    return null
}

/** a foundation's top card back down onto a column (sometimes you need it) */
private fun playFoundation(s: Sol, f: Int): Sol? {
    val c = s.found[f].lastOrNull() ?: return null
    val t = fitsColumn(s, c) ?: return null
    val tab = s.tab.mapIndexed { i, p -> if (i == t) p + c else p }
    return s.copy(found = s.found.mapIndexed { i, p -> if (i == f) p.dropLast(1) else p }, tab = tab, up = s.up.mapIndexed { i, u -> if (i == t && s.tab[t].isEmpty()) 0 else u }, moves = s.moves + 1)
}

private fun draw(s: Sol): Sol? = when {
    s.stock.isNotEmpty() -> s.copy(stock = s.stock.dropLast(1), waste = s.waste + s.stock.last(), moves = s.moves + 1)
    s.waste.isNotEmpty() -> s.copy(stock = s.waste.reversed(), waste = emptyList(), moves = s.moves + 1)
    else -> null
}

private fun won(s: Sol) = s.found.all { it.size == 13 }
private fun allOpen(s: Sol) = s.stock.isEmpty() && s.waste.isEmpty() && s.tab.indices.all { s.up[it] == 0 || s.tab[it].isEmpty() }

/** one automatic move toward the foundations, for "Finish" */
private fun autoStep(s: Sol): Sol? {
    s.tab.indices.forEach { i -> val col = s.tab[i]; if (col.isNotEmpty() && fitsFoundation(s, col.last()) != null) return playColumn(s, i, col.lastIndex) }
    return playWaste(s)?.takeIf { s.waste.isNotEmpty() && fitsFoundation(s, s.waste.last()) != null }
}

@Composable
fun SolitaireScreen() {
    val s = LocalApp.current; val p = pal
    val prefs = remember { s.app.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE) }
    var game by remember { mutableStateOf(deal(System.nanoTime())) }
    val history = remember { mutableStateListOf<Sol>() }
    var seconds by remember { mutableIntStateOf(0) }
    var finishing by remember { mutableStateOf(false) }
    val done = won(game)
    LaunchedEffect(game.moves == 0, done) { if (!done) while (true) { delay(1000); if (game.moves > 0) seconds++ } }
    LaunchedEffect(done) {
        if (done) { Sfx.play("win"); Sfx.buzz("success"); prefs.edit().putInt("sol_won", prefs.getInt("sol_won", 0) + 1).apply() }
    }
    LaunchedEffect(finishing) { if (finishing) { while (true) { val n = autoStep(game) ?: break; history.add(game); game = n; Sfx.play("tap"); delay(90) }; finishing = false } }
    fun go(next: Sol?) { if (next == null) { Sfx.buzz("light"); return }; history.add(game); game = next; Sfx.play("tap") }
    fun newGame() { game = deal(System.nanoTime()); history.clear(); seconds = 0; prefs.edit().putInt("sol_played", prefs.getInt("sol_played", 0) + 1).apply() }

    Box(Modifier.fillMaxSize()) {
        Page {
            TopBar("Solitaire", tr("{0} moves · {1}").replace("{0}", "${game.moves}").replace("{1}", "%d:%02d".format(seconds / 60, seconds % 60)))
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val gap = 5.dp
                val w: Dp = (maxWidth - gap * 6) / 7
                val h = w * CARD_RATIO
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    // stock, waste, then the four foundations
                    Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                        Box(Modifier.press(label = "Draw") { go(draw(game)) }) {
                            if (game.stock.isNotEmpty()) PlayingCard(null, w, up = false) else RecycleSlot(w, h, game.waste.isNotEmpty())
                        }
                        Box(Modifier.width(w)) { game.waste.lastOrNull()?.let { c -> PlayingCard(c, w, onClick = { go(playWaste(game)) }) } ?: Slot(w, h, "") }
                        Spacer(Modifier.width(w))
                        game.found.forEachIndexed { f, pile ->
                            Box(Modifier.width(w)) { pile.lastOrNull()?.let { c -> PlayingCard(c, w, onClick = { go(playFoundation(game, f)) }) } ?: SuitSlot(w, h, SOL_SUITS[f]) }
                        }
                    }
                    // the seven columns
                    Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                        game.tab.forEachIndexed { i, col ->
                            Box(Modifier.width(w).heightIn(min = h * 3)) {
                                if (col.isEmpty()) Slot(w, h, "K")
                                var y = 0.dp
                                col.forEachIndexed { j, c ->
                                    val open = j >= game.up[i]
                                    Box(Modifier.offset(y = y)) {
                                        PlayingCard(if (open) c else null, w, up = open, onClick = if (open) ({ go(playColumn(game, i, j)) }) else null)
                                    }
                                    y += if (open) w * 0.42f else w * 0.18f
                                }
                            }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Btn("Undo", Modifier.weight(1f), icon = "undo", enabled = history.isNotEmpty() && !done) { game = history.removeAt(history.lastIndex) }
                if (allOpen(game) && !done) Btn("Finish", Modifier.weight(1f), kind = "cta", icon = "zap", color = BLUE) { finishing = true }
                else Btn("New game", Modifier.weight(1f), icon = "plus") { newGame() }
            }
            if (done) CardBox(border = p.gold) {
                Txt("🏆", size = 44.sp, raw = true, modifier = Modifier.align(Alignment.CenterHorizontally))
                Txt(tr("Solved in {0} moves!").replace("{0}", "${game.moves}"), Modifier.fillMaxWidth(), size = 18.sp, weight = FontWeight.ExtraBold, align = androidx.compose.ui.text.style.TextAlign.Center, raw = true)
                Small(tr("{0} games solved so far").replace("{0}", "${prefs.getInt("sol_won", 0)}"), Modifier.fillMaxWidth(), align = androidx.compose.ui.text.style.TextAlign.Center)
                Btn("Play again", Modifier.fillMaxWidth(), kind = "cta", icon = "zap", color = BLUE) { newGame() }
            }
            Small("Tap a card to send it where it fits. Build down in alternating colours; aces go up top.")
        }
        Confetti(done)
    }
}

@Composable
private fun Slot(w: Dp, h: Dp, label: String) {
    val sh = RoundedCornerShape(w * 0.08f)
    Box(Modifier.size(w, h).clip(sh).border(1.5.dp, pal.line2, sh).background(pal.s2), contentAlignment = Alignment.Center) {
        if (label.isNotEmpty()) Txt(label, size = 16.sp, weight = FontWeight.Bold, color = pal.muted, raw = true)
    }
}

@Composable
private fun SuitSlot(w: Dp, h: Dp, su: Char) {
    val sh = RoundedCornerShape(w * 0.08f)
    Box(Modifier.size(w, h).clip(sh).border(1.5.dp, pal.line2, sh).background(pal.s2), contentAlignment = Alignment.Center) {
        SuitIcon(su, w * 0.4f, pal.line2)
    }
}

/** the empty stock: tap to turn the waste back over (a round arrow), or nothing left at all */
@Composable
private fun RecycleSlot(w: Dp, h: Dp, canTurn: Boolean) {
    val sh = RoundedCornerShape(w * 0.08f)
    Box(Modifier.size(w, h).clip(sh).border(1.5.dp, if (canTurn) BLUE.copy(alpha = 0.6f) else pal.line2, sh).background(pal.s2), contentAlignment = Alignment.Center) {
        if (canTurn) Icon("repeat", w * 0.42f, BLUE, 2.2f)
    }
}
