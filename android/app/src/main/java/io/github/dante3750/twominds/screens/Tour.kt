package io.github.dante3750.twominds.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.dante3750.twominds.LocalApp
import io.github.dante3750.twominds.Route
import io.github.dante3750.twominds.ui.*

/** First run: three quick steps so a new player knows where things are. Shown once; Skip any time. */
@Composable
fun TourOverlay() {
    val s = LocalApp.current; val p = pal
    val prefs = remember { s.app.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE) }
    var step by remember { mutableIntStateOf(0) }
    val picked = remember { mutableStateListOf<String>() }
    fun done() { prefs.edit().putBoolean("tour_done", true).putString("fav_topics", picked.joinToString(",")).apply(); s.tour = false }
    Box(Modifier.fillMaxSize().background(p.bg).windowInsetsPadding(WindowInsets.systemBars).padding(20.dp)) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(3) { i -> Box(Modifier.height(4.dp).width(28.dp).clip(CircleShape).background(if (i <= step) p.ink else p.line2)) }
                }
                Txt("Skip", Modifier.press(label = "Skip") { done() }.padding(8.dp), weight = androidx.compose.ui.text.font.FontWeight.SemiBold, color = p.muted)
            }
            when (step) {
                0 -> {
                    H1("What do you like?")
                    Small("Pick a few topics. They'll show first on your Home.")
                    s.playable.chunked(2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            row.forEach { t ->
                                val on = t.id in picked
                                Box(Modifier.weight(1f)) { Chip(tr(t.name), t.icon, active = on) { if (on) picked.remove(t.id) else picked.add(t.id) } }
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                    Btn(if (picked.isEmpty()) "Skip this" else tr("Next ({0} picked)").replace("{0}", "${picked.size}"), Modifier.fillMaxWidth(), kind = "cta") { step = 1 }
                }
                1 -> {
                    H1("Play with someone")
                    Small("Two Minds is best with a friend: same questions, fastest right answer wins.")
                    Btn("Add a friend", Modifier.fillMaxWidth(), sub = "Share your link or type their username", kind = "cta", icon = "useradd") { step = 2; s.resetTo(Route.Friends) }
                    Btn("Warm up with a bot first", Modifier.fillMaxWidth(), sub = "A quick 7-question match", icon = "bot") { done(); s.startBot(picked.firstOrNull() ?: "gk") }
                    Btn("Next", Modifier.fillMaxWidth(), kind = "ghost") { step = 2 }
                }
                else -> {
                    H1("More than a quiz")
                    Small("All of these are on the Play tab.")
                    listOf(
                        Triple("pen", Color(0xFFE8A200), "Draw & Guess: draw it, they guess it"),
                        Triple("music", HUM_COLOR, "Hum & Guess: hum a song, they name it"),
                        Triple("link", CHAIN_COLOR, "Word Chain: live, start with their last letter"),
                        Triple("users", MIND_COLOR, "Mind Match: do you think alike?"),
                        Triple("heart", Color(0xFFF91880), "Couple corner: questions about each other"),
                    ).forEach { (ic, c, t) ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Box(Modifier.size(40.dp).clip(CircleShape).background(c.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) { Icon(ic, 20.dp, c, 2f) }
                            Txt(t, Modifier.weight(1f))
                        }
                    }
                    Small("Play any 2 games a day to keep your streak going.", align = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    Btn("Let's go", Modifier.fillMaxWidth(), kind = "cta") { done() }
                }
            }
        }
    }
}
