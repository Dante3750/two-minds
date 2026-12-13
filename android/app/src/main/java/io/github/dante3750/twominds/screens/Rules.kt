package io.github.dante3750.twominds.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.dante3750.twominds.ui.*

/** What counts and what doesn't, for every game: one folded card at the top of each game's page */
val RULES = mapOf(
    "draw" to listOf(
        "The drawer picks one of three words and draws it. No letters or numbers in the drawing.",
        "The guesser builds the word from the letter tiles. Spaces and capitals don't matter.",
        "Stuck? Pass: you see the word and it's your turn to draw.",
        "A rude or unfair drawing can be reported, and you can block the person."),
    "hum" to listOf(
        "Pick a song in Hindi, Malayalam or English and hum the tune for up to 15 seconds.",
        "No singing the words, just the tune (\"hmm hmm\" or \"la la\").",
        "They pick the song from four. Right answer: you both get 15 XP.",
        "Don't want to guess one? Skip it. Sent the wrong one? Unsend it before they listen."),
    "chain" to listOf(
        "Your word starts with the last letter of theirs: APPLE → EGG → GOAT.",
        "One word, at least 2 letters, no numbers, and no word twice in a game.",
        "English words must be in our dictionary (plurals and common Indian words like samosa count). Names of people and places don't.",
        "Hindi and Malayalam: vowel signs don't count as the last letter. If they make a word up, tap \"Not a word!\" and they lose a life.",
        "15 seconds a turn. A missed turn or a fake word costs a life; 3 lives each."),
    "story" to listOf(
        "Take turns adding one line (up to 140 letters), 10 lines in all.",
        "30 seconds a line; a missed turn just passes.",
        "Bad words are blocked. Keep it fun to share."),
    "mind" to listOf(
        "Five prompts. You both answer in secret; you see each other's answers only at the end.",
        "Same answer = a match: capitals, spaces and punctuation don't matter, plurals count (mango = mangoes), and one slip in a long word counts.",
        "Same answer in different languages (mango and आम)? Tap \"That counts!\" to count it.",
        "5 XP each for every match."),
    "maths" to listOf(
        "60 seconds of quick sums. They start easy and get harder.",
        "Type the answer; it moves on by itself when it's right. Skip one if you're stuck.",
        "Duel: your friend gets the exact same sums. Most right answers wins.",
        "1 XP for every right answer. Your best solo score goes on the friends board."),
)

@Composable
fun GameRules(game: String) {
    val p = pal
    var open by remember { mutableStateOf(false) }
    val lines = RULES[game] ?: return
    CardBox(Modifier.press(label = "What counts") { open = !open }, pad = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon("info", 18.dp, p.ink2)
            Txt("How to play & what counts", Modifier.weight(1f), size = 14.sp, weight = FontWeight.SemiBold)
            Icon(if (open) "close" else "next", 16.dp, p.muted)
        }
        if (open) lines.forEach { l -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Box(Modifier.padding(top = 7.dp).size(6.dp).clip(CircleShape).background(p.muted)); Small(l) } }
    }
}
