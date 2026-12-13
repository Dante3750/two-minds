package io.github.dante3750.twominds.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.dante3750.twominds.LocalApp
import io.github.dante3750.twominds.data.*
import io.github.dante3750.twominds.ui.*
import org.json.JSONObject
import androidx.compose.ui.draw.alpha
import java.time.LocalDate

// ---------------------------------------------------------------------------------------------- shared by your profile and other people's

/** a badge as an emblem: its rarity sets the shape (hexagon, shield, wings, crown), its own colours fill it */
@Composable
fun BadgeMedal(b: Badge, on: Boolean, size: androidx.compose.ui.unit.Dp = 64.dp) {
    Emblem(rarityEmblem(b.rarity, Color(b.colors.first), Color(b.colors.second)), size, b.icon, locked = !on)
}

/** the profile banner: painted in your league's colours, with your league emblem, your best badge and a title built from them */
@Composable
fun ProfileHeader(c: Card, sub: String, right: (@Composable () -> Unit)? = null) {
    val st = leagueEmblem(c.league); val top = c.league >= 6
    val ink = if (c.league >= 2) Color.White else PAPER_INK
    val accent = if (top) Color(0xFFFFD54F) else ink.copy(alpha = 0.85f)
    val best = c.best?.let { id -> BADGES.firstOrNull { it.id == id } }
    val shape = RoundedCornerShape(22.dp)
    Box(Modifier.fillMaxWidth().clip(shape)
        .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(st.face.first(), st.face.last(), st.face.last().copy(alpha = 0.92f))))
        .border(if (top) 2.dp else 1.dp, androidx.compose.ui.graphics.Brush.linearGradient(st.rim), shape)) {
        // a big faint emblem in the corner, like a crest on a banner
        Box(Modifier.align(Alignment.CenterEnd).offset(x = 28.dp).graphicsLayer { alpha = 0.18f }) { Emblem(st, 150.dp, null) }
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            LevelAvatar(c.name, c.color, c.xp, 70.dp, c.frame)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Txt(c.name, size = 22.sp, weight = FontWeight.ExtraBold, color = ink, raw = true, lines = 1, spacing = (-0.4).sp)
                // the title: your league, then your best badge
                Txt(tr("{0} League").replace("{0}", tr(leagueName(c.league))) + (best?.let { " · " + tr(it.name) } ?: ""),
                    size = 13.sp, weight = FontWeight.Bold, color = accent, raw = true, lines = 1)
                Txt(sub, size = 12.sp, color = ink.copy(alpha = 0.75f), raw = true, lines = 2)
            }
            Column(Modifier.padding(top = if (right != null) 30.dp else 0.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Emblem(st, 56.dp, "trophy")
                if (best != null) BadgeMedal(best, true, 30.dp)
            }
        }
        if (right != null) Box(Modifier.align(Alignment.TopEnd).padding(6.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.85f))) { right() }
    }
}

/** four numbers in a row, no boxes */
@Composable
fun StatRow(items: List<Pair<String, String>>) {
    val p = pal
    Row(Modifier.fillMaxWidth().border(OUTLINE, p.line2, RoundedCornerShape(16.dp)).padding(vertical = 12.dp)) {
        items.forEach { (k, v) ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { Txt(v, size = 19.sp, display = true, raw = true); Small(k) }
        }
    }
}

/** up to three pinned badges */
@Composable
fun ShowcaseRow(ids: List<String>, own: Boolean) {
    val p = pal
    val list = BADGES.filter { it.id in ids }
    if (list.isEmpty()) { if (own) Small("Tip: pin up to 3 badges to the top of your profile from the Badges tab."); return }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        list.forEach { b ->
            Row(Modifier.weight(1f).clip(RoundedCornerShape(999.dp)).background(Color(b.colors.second).copy(alpha = 0.12f)).padding(horizontal = 6.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                BadgeMedal(b, true, 30.dp); Txt(b.name, size = 12.5.sp, weight = FontWeight.SemiBold, lines = 1)
            }
        }
        repeat(3 - list.size) { Spacer(Modifier.weight(1f)) }
    }
}

/** the last 4 weeks as a small calendar (darker = more games); "See all" opens the 6-month grid */
@Composable
fun PlayCalendar(days: JSONObject?) {
    val p = pal
    if (days == null) return
    var all by remember { mutableStateOf(false) }
    val today = LocalDate.now()
    val weeks = if (all) 26 else 4
    val start = today.minusWeeks((weeks - 1).toLong()).with(java.time.DayOfWeek.MONDAY)
    val active = days.keys().asSequence().count()
    SectionHead(if (active == 1) tr("Played on 1 day") else tr("Played on {0} days").replace("{0}", "$active"), if (all) "Less" else "See all") { all = !all }
    fun shade(day: LocalDate): Color {
        val n = if (day.isAfter(today)) -1 else days.optInt(day.toString(), 0)
        return when { n < 0 -> Color.Transparent; n == 0 -> p.line2; n == 1 -> p.good.copy(alpha = 0.35f); n <= 3 -> p.good.copy(alpha = 0.65f); else -> p.good }
    }
    CardBox(pad = 12.dp) {
        if (!all) {
            // a month view: one row per week, Monday to Sunday
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                listOf("M", "T", "W", "T", "F", "S", "S").forEach { Txt(it, Modifier.width(30.dp), size = 11.sp, color = p.muted, align = TextAlign.Center, raw = true) }
            }
            repeat(4) { w ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    repeat(7) { d ->
                        val day = start.plusDays((w * 7 + d).toLong())
                        Box(Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)).background(shade(day)).then(if (day == today) Modifier.border(2.dp, p.ink, RoundedCornerShape(8.dp)) else Modifier),
                            contentAlignment = Alignment.Center) { if (!day.isAfter(today)) Txt("${day.dayOfMonth}", size = 10.sp, color = p.ink2, raw = true) }
                    }
                }
            }
        } else {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val gap = 3.dp; val cell = (maxWidth - gap * 25) / 26
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    repeat(26) { w ->
                        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                            repeat(7) { d -> Box(Modifier.size(cell).clip(RoundedCornerShape(2.dp)).background(shade(start.plusDays((w * 7 + d).toLong())))) }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Small("6 months ago"); Small("Today") }
        }
    }
}

/** the last few drawings, tap one to watch it being drawn again */
@Composable
fun DrawingGallery(list: List<JSONObject>) {
    val s = LocalApp.current; val p = pal
    if (list.isEmpty()) return
    SectionHead("Drawings")
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        list.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { d ->
                    val strokes = strokesOf(d.optJSONArray("strokes")); val shape = RoundedCornerShape(14.dp)
                    Box(Modifier.weight(1f).aspectRatio(1f).press(label = d.optString("word")) { s.sheet = { DrawingReplay(strokes, d.optString("word"), d.optString("result")) } }
                        .clip(shape).background(BOARD).border(OUTLINE, p.line2, shape)) {
                        Canvas(Modifier.fillMaxSize()) { paint(strokes) }
                        if (d.optString("result") == "solved") Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(18.dp).clip(CircleShape).background(p.good), contentAlignment = Alignment.Center) { Icon("check", 11.dp, Color.White, 3f) }
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun DrawingReplay(strokes: List<Stroke>, word: String, result: String) {
    val s = LocalApp.current; val p = pal; val ctx = LocalContext.current
    val total = remember { strokes.sumOf { it.pts.size / 2 } }
    val progress = remember { Animatable(0f) }
    var again by remember { mutableIntStateOf(0) }
    LaunchedEffect(again) { progress.snapTo(0f); progress.animateTo(total.toFloat(), tween((total * 14).coerceIn(1200, 7000), easing = LinearEasing)) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { H2(word); Small(if (result == "solved") "Guessed right" else "Not guessed") }
        IconBtn("repeat", "Watch again") { again++ }
        IconBtn("download", "Save drawing") { if (SaveDrawing.save(ctx, strokes, word)) s.toast("Saved to your photos") }
    }
    val shape = RoundedCornerShape(18.dp)
    Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(shape).background(BOARD).border(OUTLINE, p.line2, shape)) {
        Canvas(Modifier.fillMaxSize()) { paint(strokes, progress.value.toInt()) }
    }
}

/** one card per game, with the numbers that matter for it */
@Composable
fun GamesTab(prof: Profile?, g: JSONObject?, quiz: Triple<Int, Int, Int>) {
    val p = pal
    if (g == null) { Skeleton(); return }
    @Composable fun gameCard(icon: String, color: Color, title: String, stats: List<Pair<String, Any>>) {
        CardBox(pad = 14.dp) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(38.dp).clip(CircleShape).background(color.copy(alpha = if (p.dark) 0.18f else 0.12f)), contentAlignment = Alignment.Center) { Icon(icon, 19.dp, color, 2f) }
                Txt(title, Modifier.weight(1f), size = 16.sp, weight = FontWeight.Bold)
            }
            Row(Modifier.fillMaxWidth()) {
                stats.forEach { (k, v) -> Column(Modifier.weight(1f)) { Txt("$v", size = 18.sp, display = true, raw = true); Small(k, lines = 2) } }
            }
        }
    }
    val (played, won, acc) = quiz
    gameCard("bulb", p.p2, "Quiz", listOf("Played" to played, "Won" to won, "Correct" to "$acc%"))
    g.optJSONObject("draw")?.let { d -> gameCard("pen", Color(0xFFE8A200), "Draw & Guess", listOf("Drawn" to d.optInt("made"), "Guessed" to d.optInt("guessed"), "Best streak" to d.optInt("best"))) }
    g.optJSONObject("hum")?.let { h -> gameCard("music", HUM_COLOR, "Hum & Guess", listOf("Hummed" to h.optInt("hummed"), "Got named" to h.optInt("named_by_them"), "Named" to h.optInt("named"))) }
    g.optJSONObject("chain")?.let { c -> gameCard("link", CHAIN_COLOR, "Word Chain", listOf("Games" to c.optInt("games"), "Wins" to c.optInt("wins"), "" to "")) }
    g.optJSONObject("mind")?.let { m -> gameCard("users", MIND_COLOR, "Mind Match", listOf("Games" to m.optInt("games"), "Matches" to m.optInt("matches"), "" to "")) }
    g.optJSONObject("couple")?.let { c ->
        val partner = c.optJSONObject("partner")?.let { card(it) }
        gameCard("heart", Color(0xFFF91880), tr("Couple · with {0}").replace("{0}", partner?.name ?: ""), listOf("Streak" to c.optInt("streak"), "Best" to c.optInt("best"), "In sync" to "${c.optInt("sync")}%"))
    }
}

/** everything you two have played, side by side */
@Composable
fun VsCard(them: Card, quiz: Triple<Int, Int, Int>?, vs: JSONObject?) {
    val p = pal
    CardBox {
        Txt(tr("You vs {0}").replace("{0}", them.name), size = 16.sp, weight = FontWeight.Bold, raw = true)
        @Composable fun line(game: String, me: Int, they: Int, note: String? = null) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Txt(game, Modifier.weight(1f), size = 14.sp)
                if (note != null) Small(note) else {
                    Txt("$me", size = 16.sp, weight = FontWeight.Bold, color = if (me > they) p.good else p.ink, raw = true)
                    Txt("  –  ", size = 14.sp, color = p.muted, raw = true)
                    Txt("$they", size = 16.sp, weight = FontWeight.Bold, color = if (they > me) p.bad else p.ink, raw = true)
                }
            }
        }
        quiz?.let { (w, l, _) -> line(tr("Quiz wins"), w, l) }
        vs?.let { v ->
            line(tr("Songs named"), v.optInt("hum_me"), v.optInt("hum_them"))
            line(tr("Word Chain wins"), v.optInt("chain_me"), v.optInt("chain_them"))
            v.optJSONObject("draw")?.let { d -> line(tr("Draw & Guess"), 0, 0, tr("streak {0} · best {1}").replace("{0}", "${d.optInt("streak")}").replace("{1}", "${d.optInt("best")}")) }
            if (v.optInt("mind") > 0) line(tr("Mind Match"), 0, 0, tr("{0} matches").replace("{0}", "${v.optInt("mind")}"))
        }
    }
}

/** the badge grid; on your own profile, tap an earned badge to pin it */
@Composable
fun BadgesTab(have: List<String>, pinned: List<String>, onPin: ((String) -> Unit)?) {
    val p = pal
    if (onPin != null) Small("Tap a badge you've earned to pin it to the top (up to 3).")
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        (BADGES.filter { it.id in have } + BADGES.filter { it.id !in have && onPin != null }).chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { b ->
                    val on = b.id in have; val pin = b.id in pinned; val shape = RoundedCornerShape(16.dp)
                    val tint = Color(b.colors.second)
                    Column(Modifier.weight(1f).then(if (on && onPin != null) Modifier.press(label = b.name) { onPin(b.id) } else Modifier)
                        .clip(shape).background(if (on) tint.copy(alpha = if (p.dark) 0.16f else 0.08f) else p.s1)
                        .border(if (pin) 2.dp else OUTLINE, if (pin) tint else if (on) tint.copy(alpha = 0.25f) else p.line2, shape).padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        BadgeMedal(b, on)
                        Txt(b.name, size = 12.5.sp, weight = FontWeight.Medium, color = if (on) p.ink else p.ink2, align = TextAlign.Center, lines = 2)
                        Txt(tr(b.rarity.replaceFirstChar { it.uppercase() }).uppercase(), size = 9.5.sp, weight = FontWeight.ExtraBold, color = rarityColor(b.rarity), raw = true, spacing = 0.8.sp)
                        Txt(if (pin) tr("📌 Pinned") else tr(b.text), size = 11.sp, color = if (pin) Color(b.colors.second) else p.muted, align = TextAlign.Center, lines = 3, raw = true)
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
fun EditProfileSheet() {
    val s = LocalApp.current; val p = pal; val prof = s.profile ?: return
    var name by remember { mutableStateOf(prof.card.name) }
    H2("Edit profile")
    Label("Name"); Field(name, { name = it.take(24) }, "Your name")
    Label("Colour")
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        COLORS.forEach { c -> Box(Modifier.size(34.dp).press(label = "Colour $c") { s.launch { s.game.updateProfile(color = c); s.refreshProfile() } }.clip(CircleShape).background(hex(c)).then(if (s.profile?.card?.color == c) Modifier.border(3.dp, p.ink, CircleShape) else Modifier)) }
    }
    Label("Avatar frame")
    FramePicker()
    Btn("Save", Modifier.fillMaxWidth(), kind = "cta") { s.launch { s.game.updateProfile(name = name); s.refreshProfile(); s.sheet = null } }
}

internal val CHAIN_COLOR = Color(0xFF00BA7C)
internal val MIND_COLOR = Color(0xFF1D9BF0)
internal val STORY_COLOR = Color(0xFFF4212E)

private class FrameOpt(val id: String, val name: String, val open: Boolean, val how: String)

/** every frame in the game: the ones you've earned in colour, the rest greyed out with how to get them */
@Composable
fun FramePicker() {
    val s = LocalApp.current; val p = pal; val prof = s.profile ?: return
    var info by remember { mutableStateOf<JSONObject?>(null) }
    LaunchedEffect(Unit) { info = try { s.game.myFrames() } catch (_: Exception) { null } }
    val lb = info?.optInt("league_best") ?: prof.card.league
    val sb = info?.optInt("season_best") ?: TIERS.indexOf(tierOf(prof.seasonPts))
    val streak = info?.optInt("streak_best") ?: prof.streakBest
    val events = info?.optJSONArray("events")?.let { a -> (0 until a.length()).map { a.getJSONObject(it) } }.orEmpty()
    val groups = listOf(
        "Leagues" to LEAGUES.indices.map { i -> FrameOpt("l$i", tr(leagueName(i)), i <= lb, tr("Reach {0} League (you keep it even if you drop)").replace("{0}", tr(leagueName(i)))) },
        "Season" to TIERS.mapIndexed { i, t -> FrameOpt(t.id, tr(t.name), i <= sb, tr("Reach {0} in a monthly season").replace("{0}", tr(t.name))) },
        "Badges" to BADGES.filter { it.rarity in listOf("epic", "legendary") }.sortedBy { if (it.id in prof.badges) 0 else 1 }
            .map { FrameOpt("b:${it.id}", tr(it.name), it.id in prof.badges, tr(it.text)) },
        "Special" to (listOf(FrameOpt("heart", tr("Heart"), "squad" in prof.badges, tr("Join with a friend's code")),
            FrameOpt("flame", tr("Flame"), streak >= 30, tr("Keep a 30-day streak"))) +
            events.distinctBy { it.optString("frame") }.map { e -> FrameOpt(e.optString("frame"), tr(e.optString("name")), e.optString("badge") in prof.badges, tr("Play {0} matches during {1}").replace("{0}", "${e.optInt("goal")}").replace("{1}", tr(e.optString("name")))) }),
    )
    val now = s.profile?.card?.frame ?: ""
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        groups.forEach { (title, list) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Small(title, Modifier.weight(1f)); Small("${list.count { it.open }}/${list.size}")
            }
            Row(Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (if (title == "Leagues") listOf(FrameOpt("", tr("None"), true, "")) + list else list).forEach { f ->
                    Column(Modifier.width(76.dp).press(label = "Frame ${f.name}") {
                            if (f.open) s.launch { try { s.game.updateProfile(frame = f.id); s.refreshProfile() } catch (e: Exception) { s.toast(s.errorText(e)) } }
                            else s.toast("🔒 " + f.how)
                        }.clip(RoundedCornerShape(12.dp))
                        .border(if (now == f.id) 2.dp else 1.dp, if (now == f.id) p.gold else p.line, RoundedCornerShape(12.dp)).padding(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(Modifier.alpha(if (f.open) 1f else 0.35f), contentAlignment = Alignment.Center) {
                            Avatar(prof.card.name, s.profile?.card?.color ?: prof.card.color, 30.dp, f.id.ifBlank { null })
                            if (!f.open) Icon("lock", 14.dp, p.ink)
                        }
                        Txt(f.name, size = 11.sp, color = if (f.open) p.ink else p.muted, lines = 1, raw = true)
                    }
                }
            }
        }
    }
}
