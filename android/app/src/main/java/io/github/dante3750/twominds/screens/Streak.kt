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
import io.github.dante3750.twominds.ui.*
import org.json.JSONObject

val FLAME = Color(0xFFFF9F43)
val ICE = Color(0xFF38BDF8)

/** the one daily streak: the last 30 days, best ever, freezes you hold and how to get more */
@Composable
fun StreakScreen() {
    val s = LocalApp.current; val p = pal
    var d by remember { mutableStateOf<JSONObject?>(null) }
    LaunchedEffect(Unit) { d = try { s.game.myDay() } catch (e: Exception) { s.toast(s.errorText(e)); null } }
    Page(onRefresh = { d = s.game.myDay() }) {
        TopBar("Your streak")
        val x = d ?: run { Skeleton(); return@Page }
        val streak = x.optInt("streak"); val fz = x.optInt("freezes"); val spare = x.optInt("spare_xp")
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(Modifier.size(96.dp).clip(CircleShape).background(FLAME.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) { Icon("flame", 52.dp, FLAME, 2f) }
            Txt("$streak", size = 44.sp, weight = FontWeight.ExtraBold, display = true, raw = true)
            Txt(if (streak == 1) tr("day in a row") else tr("days in a row"), color = p.muted, raw = true)
            Small(if (x.optBoolean("met")) "Today's done. See you tomorrow!" else tr("Play {0} more today to keep it going").replace("{0}", "${(x.optInt("goal", 2) - x.optInt("done")).coerceAtLeast(0)}"))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StreakStat(Modifier.weight(1f), "trophy", FLAME, "${x.optInt("best")}", "Best streak")
            StreakStat(Modifier.weight(1f), "snow", ICE, "$fz / 2", "Freezes")
        }
        SectionHead("Last 30 days")
        CardBox(pad = 12.dp) {
            val days = x.optJSONArray("days")?.let { a -> (0 until a.length()).map { a.getJSONObject(it) } }.orEmpty()
            days.chunked(7).forEach { wk ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    wk.forEach { o ->
                        val st = o.optString("s"); val dd = java.time.LocalDate.parse(o.optString("d"))
                        val bg = when (st) { "played" -> FLAME; "frozen" -> ICE; "some" -> FLAME.copy(alpha = 0.3f); else -> p.line2 }
                        Box(Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(8.dp)).background(bg), contentAlignment = Alignment.Center) {
                            if (st == "frozen") Icon("snow", 14.dp, Color.White) else Txt("${dd.dayOfMonth}", size = 11.sp, color = if (st == "played") Color.White else p.ink2, raw = true)
                        }
                    }
                    repeat(7 - wk.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Legend(FLAME, "Goal met"); Legend(ICE, "Frozen"); Legend(FLAME.copy(alpha = 0.3f), "1 game")
            }
        }
        SectionHead("Streak freezes")
        CardBox {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(44.dp).clip(CircleShape).background(ICE.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) { Icon("snow", 22.dp, ICE, 2f) }
                Column(Modifier.weight(1f)) {
                    Txt(tr("You hold {0} of 2").replace("{0}", "$fz"), weight = FontWeight.Bold, raw = true)
                    Small("Miss a day and a freeze is used for you, so your streak lives on.")
                }
            }
            Small(tr("Earn one every 7 days of streak · next in {0} days").replace("{0}", "${x.optInt("next_freeze", 7)}"))
            Btn(tr("Get one for 300 XP"), Modifier.fillMaxWidth(), icon = "snow", sub = tr("You have {0} spare XP. Spending it never lowers your level.").replace("{0}", "$spare"), enabled = fz < 2 && spare >= 300) {
                s.launch { try { d = s.game.buyFreeze(); s.toast("❄️ Freeze added") } catch (e: Exception) { s.toast(s.errorText(e)) } }
            }
        }
        Small("Any 2 games a day count: quiz, draw, hum, word chain, story or Mind Match.", Modifier.fillMaxWidth(), align = TextAlign.Center)
    }
}

@Composable
private fun StreakStat(m: Modifier, icon: String, c: Color, v: String, label: String) {
    val p = pal
    Column(m.clip(RoundedCornerShape(16.dp)).background(p.s1).border(OUTLINE, p.line2, RoundedCornerShape(16.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(icon, 20.dp, c, 2f); Txt(v, size = 22.sp, weight = FontWeight.ExtraBold, raw = true); Small(label)
    }
}

@Composable
private fun Legend(c: Color, t: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) { Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(c)); Small(t) }
}
