package io.github.dante3750.twominds.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.dante3750.twominds.LocalApp
import io.github.dante3750.twominds.Route
import io.github.dante3750.twominds.data.*
import io.github.dante3750.twominds.ui.*
import java.time.LocalDate
import java.time.temporal.ChronoUnit

fun leagueName(tier: Int) = LEAGUES.getOrElse(tier) { LEAGUES[0] }.first
fun leagueColor(tier: Int) = hex(LEAGUES.getOrElse(tier) { LEAGUES[0] }.second)

/** This week's league: your group of up to 20, who's moving up and who's going down. */
@Composable
fun LeagueScreen() {
    val s = LocalApp.current; val p = pal
    var lg by remember { mutableStateOf<League?>(null) }
    LaunchedEffect(Unit) { lg = try { s.game.league() } catch (e: Exception) { s.toast(s.errorText(e)); null } }
    Page(onRefresh = { lg = s.game.league() }) {
        val l = lg
        val days = l?.let { try { ChronoUnit.DAYS.between(LocalDate.now(java.time.ZoneOffset.UTC), LocalDate.parse(it.ends)).toInt().coerceAtLeast(0) } catch (_: Exception) { 0 } } ?: 0
        TopBar(if (l != null) tr("{0} League").replace("{0}", tr(leagueName(l.tier))) else "League",
            if (l != null) tr("Ends in {0} days").replace("{0}", "$days") else null)
        if (l == null) { Skeleton(6); return@Page }
        // the seven leagues, mine highlighted
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            LEAGUES.indices.forEach { i ->
                val on = i == l.tier; val c = leagueColor(i)
                Box(Modifier.size(if (on) 40.dp else 28.dp).clip(CircleShape).background(if (i <= l.tier) c else p.s3)
                    .then(if (on) Modifier.border(3.dp, c.copy(alpha = 0.35f), CircleShape) else Modifier), contentAlignment = Alignment.Center) {
                    Icon(if (i < l.tier) "check" else "trophy", if (on) 20.dp else 14.dp, if (i <= l.tier) Color.White else p.muted, 2.2f)
                }
            }
        }
        Small(if (l.tier < 6) "Finish in the top 5 this week to move up a league. Every match's XP counts." else "This is the top league. Stay in the top half to keep your place.", align = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        if (!l.joined) {
            Empty("trophy", "You're not in this week's league yet", "Play any match and you'll join a group of up to 20 players at your level.")
            Btn("Play now", Modifier.fillMaxWidth(), kind = "cta", icon = "zap") { s.sheet = { TopicPicker("Quick match on…") { s.startQuick(it) } } }
            return@Page
        }
        if (l.rows.size < 10) Small(tr("Your group has {0} so far. It fills up as more people play this week.").replace("{0}", "${l.rows.size}"), Modifier.fillMaxWidth(), align = TextAlign.Center)
        CardBox(pad = 6.dp) {
            l.rows.forEachIndexed { i, r ->
                val n = l.rows.size
                if (l.up > 0 && i == l.up) ZoneLine("Promotion zone ↑", p.good)
                if (l.down > 0 && i == n - l.down) ZoneLine("Demotion zone ↓", p.bad)
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (r.me) p.gold.copy(alpha = 0.10f) else Color.Transparent)
                    .press(label = r.card.name) { s.go(Route.Player(r.card.id)) }.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    val zc = when { l.up > 0 && i < l.up -> p.good; l.down > 0 && i >= n - l.down -> p.bad; else -> p.muted }
                    Txt("${i + 1}", Modifier.width(24.dp), 15.sp, FontWeight.Bold, zc, align = TextAlign.Center, raw = true)
                    Avatar(r.card.name, r.card.color, 36.dp, r.card.frame)
                    Txt(if (r.me) tr("{0} (you)").replace("{0}", r.card.name) else r.card.name, Modifier.weight(1f), 15.sp, if (r.me) FontWeight.Bold else FontWeight.Medium, lines = 1, raw = true)
                    Txt("${r.points} XP", size = 14.sp, weight = FontWeight.SemiBold, color = p.ink2, raw = true)
                }
            }
        }
    }
}

@Composable
private fun ZoneLine(label: String, color: Color) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f).height(1.dp).background(color.copy(alpha = 0.5f)))
        Txt(label, size = 11.sp, weight = FontWeight.Bold, color = color)
        Box(Modifier.weight(1f).height(1.dp).background(color.copy(alpha = 0.5f)))
    }
}
