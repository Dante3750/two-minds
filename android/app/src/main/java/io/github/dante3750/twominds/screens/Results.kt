package io.github.dante3750.twominds.screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.dante3750.twominds.LocalApp
import io.github.dante3750.twominds.Route
import io.github.dante3750.twominds.data.*
import io.github.dante3750.twominds.ui.*
import kotlinx.coroutines.delay

@Composable
fun ResultsScreen(id: String) {
    val s = LocalApp.current; val p = pal; val ctx = LocalContext.current; val me = s.me
    var m by remember { mutableStateOf<Match?>(null) }
    var rounds by remember { mutableStateOf<List<DetailRound>?>(null) }
    var after by remember { mutableStateOf<Profile?>(null) }
    val before = remember { s.profile }
    var levelUp by remember { mutableStateOf<Int?>(null) }
    var partnerId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { partnerId = try { s.game.couple().partner?.id } catch (_: Exception) { null } }

    LaunchedEffect(id) {
        var x: Match? = null
        try {
            x = s.game.get(id)
            if (x.player(me)?.state != "done") x = s.game.finish(id)
            var tries = 0
            // live: the result is settled when the other player finishes (or goes quiet)
            while ((x!!.mode == "live" || x.mode == "quick") && x.player(me)?.result == null && tries++ < 120) { m = x; delay(2500); x = s.game.finish(id) }
        } catch (e: Exception) { s.toast(s.errorText(e)) }
        val done = x ?: return@LaunchedEffect
        m = done
        val r = done.player(me)?.result
        Sfx.play(when (r) { "w" -> "win"; "l" -> "lose"; else -> "badge" }); Sfx.buzz(if (r == "w") "success" else "light")
        try { rounds = s.game.detail(id).second } catch (_: Exception) { }
        val a = s.refreshProfile(); after = a
        if (a != null && before != null) {
            val l0 = levelOf(before.topics[done.topic]?.xp ?: 0).lv; val l1 = levelOf(a.topics[done.topic]?.xp ?: 0).lv
            if (l1 > l0) { delay(1400); levelUp = l1; Sfx.play("badge"); Sfx.buzz("success") }
        }
    }

    val x = m
    if (x == null) { Page { Spacer(Modifier.height(200.dp)); H2("Adding up…", Modifier.fillMaxWidth(), align = TextAlign.Center) }; return }
    val t = s.topic(x.topic); val tc = hex(t.color)
    val mine = x.player(me) ?: return
    val isHost = x.host == me
    val opp = if (x.mode == "challenge") (if (isHost) null else x.player(x.host)) else x.players.firstOrNull { it.card.id != me }
    val oppScore: Int? = opp?.score ?: if (x.bot != null) rounds?.sumOf { it.bot?.points ?: 0 } else null
    val oppName = opp?.card?.name ?: x.bot?.name ?: if (x.mode == "daily") "Everyone" else "Anyone"
    val oppColor = opp?.card?.color ?: "#9aa3d1"
    val res = mine.result
    val head = when (res) {
        null -> "Waiting for the other score…"
        "p" -> if (x.mode == "daily") (if (x.practice) "Practice done" else "Daily Duel done") else "Challenge ready"
        "w" -> "You win!"; "l" -> "$oppName wins"; else -> "It's a draw!"
    }
    val newBadges = if (after != null && before != null) after!!.badges.filter { it !in before.badges } else emptyList()
    val tl = after?.let { levelOf(it.topics[x.topic]?.xp ?: 0) }
    val modeName = mapOf("bot" to "Practice", "live" to "Live", "quick" to "Quick match", "replay" to "Quick match", "challenge" to "Challenge", "daily" to if (x.practice) "Daily practice" else "Daily Duel")[x.mode] ?: ""

    Box(Modifier.fillMaxSize()) {
        Page {
            Column(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Pill("${t.name} · $modeName", t.icon, tc)
                val hs = remember { Animatable(0.6f) }
                LaunchedEffect(res) { hs.snapTo(0.6f); hs.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 260f)) }
                SerifTxt(head, Modifier.graphicsLayer { scaleX = hs.value; scaleY = hs.value }, size = 36.sp, heavy = true,
                    color = p.ink, align = TextAlign.Center, lineHeight = 40.sp)
            }
            CardBox(pad = 18.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ScoreCol(s.profile?.card?.name ?: "You", s.profile?.card?.color ?: "#ff6b5a", s.profile?.card?.frame, mine.score, res == "w", Modifier.weight(1f))
                    Txt("vs", size = 14.sp, weight = FontWeight.SemiBold, color = p.muted)
                    ScoreCol(oppName, oppColor, opp?.card?.frame, oppScore, res == "l", Modifier.weight(1f))
                }
                val rs = rounds
                if (rs != null && oppScore != null) {
                    val c0 = p.p1; val c1 = p.muted
                    // two players with the same colour: draw the other line in gold so they can be told apart
                    val close = kotlin.math.abs(c0.red - c1.red) + kotlin.math.abs(c0.green - c1.green) + kotlin.math.abs(c0.blue - c1.blue) < 0.35f
                    Race(rs, me, opp?.card?.id, c0, if (close) p.gold else c1)
                }
            }
            // the running record with a real person, and where a Daily Duel score ranks today
            val oppId = opp?.card?.id
            var h2h by remember { mutableStateOf<Triple<Int, Int, Int>?>(null) }
            var rank by remember { mutableStateOf<Pair<Int, Int>?>(null) }
            LaunchedEffect(res, oppId) {
                if (res != null && oppId != null && x.bot == null) h2h = try { s.game.h2h(oppId) } catch (_: Exception) { null }
                if (res != null && x.mode == "daily" && !x.practice) rank = try { s.game.dailyRank(x.id) } catch (_: Exception) { null }
            }
            h2h?.let { (w, l, d) ->
                if (w + l + d > 1) Small(when {
                    w > l -> tr("You lead {0} {1}–{2}")
                    l > w -> tr("{0} leads you {2}–{1}")
                    else -> tr("You and {0} are level {1}–{2}")
                }.replace("{0}", oppName).replace("{1}", "$w").replace("{2}", "$l"), Modifier.fillMaxWidth(), align = TextAlign.Center)
            }
            rank?.let { (r, of) ->
                CardBox { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon("trophy", 22.dp, p.goldText)
                    Txt(tr("#{0} of {1} who played today").replace("{0}", "$r").replace("{1}", "$of"), weight = FontWeight.Bold, raw = true)
                } }
            }
            if (x.practice) CardBox { Small("Practice: no XP. Today's Daily score is already in.") }
            else if (tl != null) CardBox(border = if (levelUp != null) p.gold.copy(alpha = 0.5f) else null) {
                Row { Txt("+${maxOf(0, mine.xpGained)} XP", Modifier.weight(1f), weight = FontWeight.Bold, color = p.goldText); Small("Lv ${tl.lv} · ${titleFor(tl.lv, TOPIC_TITLES)}") }
                Bar(tl.pct)
            }
            newBadges.forEach { bid ->
                val b = BADGES.firstOrNull { it.id == bid } ?: return@forEach
                CardBox(border = p.gold.copy(alpha = 0.45f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.size(42.dp).clip(CircleShape).background(p.gold), contentAlignment = Alignment.Center) { Icon(b.icon, color = p.goldInk) }
                        Column { Txt("Badge: ${b.name}", weight = FontWeight.Bold); Small(b.text) }
                    }
                }
            }
            if (isHost && x.mode == "challenge") {
                val others = x.players.filter { it.card.id != me && it.state == "done" }.sortedByDescending { it.score }
                CardBox {
                    H2(if (others.isNotEmpty()) "Who played it" else "Send it to someone")
                    if (others.isEmpty()) Small("Anyone with the link plays the same 7 questions. Their score shows up here.")
                    others.forEach { o ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Avatar(o.card.name, o.card.color, 32.dp, o.card.frame); Txt(o.card.name, Modifier.weight(1f), weight = FontWeight.Medium, lines = 1)
                            Txt("${o.score}", size = 18.sp, display = true, color = if (o.score > mine.score) p.bad else if (o.score < mine.score) p.good else p.goldText)
                        }
                    }
                    Btn("Send the challenge", Modifier.fillMaxWidth(), kind = "green", icon = "chat") {
                        share(ctx, "${s.profile?.card?.name} challenged you on Two Minds: ${t.name}. ${mine.score} points to beat!\n${challengeUrl(x.id)}")
                    }
                }
            }
            // rematch the real person you just played (live, or a quick-match stranger); they're told it's a rematch
            val canRematch = opp != null && (x.mode == "live" || x.mode == "quick")
            if (canRematch) Btn("Rematch ${opp!!.card.name}", Modifier.fillMaxWidth(), kind = "cta", icon = "swords") {
                s.startLive(x.topic, opp.card.id, rematch = x.id)
            }
            if (x.mode != "daily" && x.mode != "live") Btn(when { x.mode == "challenge" && !isHost -> "Challenge back"; x.mode == "quick" -> "New opponent"; else -> "Play again" },
                Modifier.fillMaxWidth(), kind = if (canRematch) "plain" else "cta", icon = "repeat") {
                when {
                    x.mode == "bot" -> s.startBot(x.topic)
                    x.mode == "quick" || x.mode == "replay" -> s.startQuick(x.topic)
                    x.mode == "challenge" && !isHost && opp != null -> s.startChallenge(x.topic, opp.card.id, rematch = x.id)
                    else -> s.startChallenge(x.topic)
                }
            }
            if (oppScore != null && res != "p" && res != null) {
                // an image of the result in the app's notebook style, with a link (the challenge itself, or the app on Google Play)
                val wa = remember { ShareCard.hasWhatsApp(ctx) }
                Btn(if (wa) "Share on WhatsApp" else "Share this result", Modifier.fillMaxWidth(), kind = if (wa) "green" else "plain", icon = if (wa) "chat" else "share") {
                    val myCard = s.profile?.card
                    ShareCard.share(ctx, ShareCard.Side(myCard?.name ?: "Me", myCard?.color ?: "#E4572E", mine.score), ShareCard.Side(oppName, oppColor, oppScore),
                        t.name, t.color, if (res == "w" || res == "l") res else "d", if (x.mode == "challenge") challengeUrl(x.id) else ShareCard.PLAY, whatsapp = wa)
                }
            }
            if (opp != null && partnerId == opp.card.id) Btn("Send ${opp.card.name} a note", Modifier.fillMaxWidth(), icon = "heart") {
                s.sheet = {
                    H2("A note for ${opp.card.name}")
                    val picks = when (res) { "w" -> listOf("Good game ❤️", "Better luck next time 😘", "Rematch? 😏"); "l" -> listOf("You're too smart ❤️", "Lucky win 😤", "Rematch? 😏"); else -> listOf("Same brain ❤️", "Rematch? 😏", "Good game ❤️") }
                    picks.forEach { n -> Btn(n, Modifier.fillMaxWidth()) { s.sheet = null; s.launch { s.game.sendNote(n, x.id); s.toast("Note sent ❤️") } } }
                    Btn("Write my own in Couple corner", Modifier.fillMaxWidth(), kind = "ghost") { s.sheet = null; s.go(Route.Couple) }
                }
            }
            if (res == "w") RatePrompt()
            GuestNudge()
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Btn("See every round", Modifier.weight(1f), icon = "eye") { s.go(Route.Detail(x.id)) }
                Btn("Home", Modifier.weight(1f), icon = "home") { s.resetTo(Route.Home) }
            }
        }
        Confetti(res == "w")
        levelUp?.let { LevelUp(it, t.name, tc) { levelUp = null } }
    }
}

@Composable
private fun ScoreCol(name: String, color: String, frame: String?, score: Int?, win: Boolean, modifier: Modifier) {
    val p = pal; val anim = remember { Animatable(0f) }
    LaunchedEffect(score) { if (score != null) anim.animateTo(score.toFloat(), tween(1100, easing = FastOutSlowInEasing)) }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.height(24.dp)) { if (win) Icon("crown", color = p.goldText) }
        Box(Modifier.then(if (win) Modifier.border(3.dp, p.gold, CircleShape).padding(3.dp) else Modifier)) { Avatar(name, color, 70.dp, frame) }
        Txt(if (score == null) "?" else "${anim.value.toInt()}", size = 42.sp, color = p.ink, display = true)
        Txt(name, size = 13.sp, weight = FontWeight.Medium, color = p.ink2, lines = 1)
    }
}

// both running totals after each round (QuizUp's score race)
@Composable
private fun Race(rounds: List<DetailRound>, me: String?, opp: String?, c0: Color, c1: Color) {
    val p = pal
    val a = mutableListOf(0); val b = mutableListOf(0)
    rounds.forEach { r -> a.add(a.last() + (r.picks[me]?.points ?: 0)); b.add(b.last() + (if (opp != null) r.picks[opp]?.points ?: 0 else r.bot?.points ?: 0)) }
    val showB = opp != null || rounds.any { it.bot != null }
    val grow = remember { Animatable(0f) }
    LaunchedEffect(Unit) { grow.animateTo(1f, tween(1200, 300)) }
    Canvas(Modifier.fillMaxWidth().height(64.dp)) {
        val n = (a.size - 1).coerceAtLeast(1); val max = maxOf(1, a.last(), b.last()).toFloat()
        for (i in 1..n) drawLine(p.line, Offset(size.width * i / n, 2f), Offset(size.width * i / n, size.height - 2f), 1f)
        fun path(v: List<Int>) = Path().apply { v.forEachIndexed { i, x -> val px = size.width * i / n; val py = size.height - 4 - x / max * (size.height - 10); if (i == 0) moveTo(px, py) else lineTo(px, py) } }
        clipRectSafe(size.width * grow.value) {
            if (showB) drawPath(path(b), c1, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(path(a), c0, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

private inline fun androidx.compose.ui.graphics.drawscope.DrawScope.clipRectSafe(right: Float, block: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit) {
    drawContext.canvas.save(); drawContext.canvas.clipRect(-10f, -10f, right + 10f, size.height + 10f); block(); drawContext.canvas.restore()
}

@Composable
private fun LevelUp(lv: Int, topic: String, color: Color, onClose: () -> Unit) {
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) { a.animateTo(1f, spring(dampingRatio = 0.45f)); delay(2000); onClose() }
    Box(Modifier.fillMaxSize().background(pal.gold).clickable(remember { MutableInteractionSource() }, null, onClick = onClose), contentAlignment = Alignment.Center) {
        Column(Modifier.scale(a.value), horizontalAlignment = Alignment.CenterHorizontally) {
            HandTxt("level up!", size = 30.sp, color = TILE_INK)
            SerifTxt("$lv", size = 130.sp, color = TILE_INK, heavy = true, raw = true)
            Txt(if (Lang.hi) "${tr(topic)} में ${tr(titleFor(lv, TOPIC_TITLES))}" else if (Lang.ml) "${tr(topic)}: ${tr(titleFor(lv, TOPIC_TITLES))}" else "${titleFor(lv, TOPIC_TITLES)} in $topic", size = 16.sp, weight = FontWeight.Bold, color = TILE_INK)
        }
    }
}

/** After a win, at most once a month and only once someone has played a while: a small, skippable ask to rate the app */
@Composable
private fun RatePrompt() {
    val ctx = LocalContext.current; val p = pal
    val prefs = remember { ctx.getSharedPreferences("rate", android.content.Context.MODE_PRIVATE) }
    val show = remember {
        val wins = prefs.getInt("wins", 0) + 1; prefs.edit().putInt("wins", wins).apply()
        !prefs.getBoolean("done", false) && wins >= 5 && System.currentTimeMillis() - prefs.getLong("asked", 0) > 30L * 24 * 3600 * 1000
    }
    var open by remember { mutableStateOf(show) }
    LaunchedEffect(show) { if (show) prefs.edit().putLong("asked", System.currentTimeMillis()).apply() }
    if (!open) return
    CardBox(pad = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon("star", 22.dp, p.gold)
            Column(Modifier.weight(1f)) { Txt("Enjoying Two Minds?", weight = FontWeight.Bold); Small("A quick rating helps other people find us.") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Btn("Not now", Modifier.weight(1f), kind = "ghost", height = 40.dp) { open = false }
            Btn("Rate", Modifier.weight(1f), kind = "cta", icon = "star", height = 40.dp) { prefs.edit().putBoolean("done", true).apply(); open = false; openStore(ctx) }
        }
    }
}

/** guests: after a few games, a gentle nudge to save progress before it's lost with the phone */
@Composable
private fun GuestNudge() {
    val s = LocalApp.current; val p = pal; val prof = s.profile ?: return
    if (!prof.guest || prof.played < 3) return
    var open by remember { mutableStateOf(true) }
    if (!open) return
    CardBox(pad = 14.dp, border = p.gold) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon("lock", 22.dp, p.goldText)
            Column(Modifier.weight(1f)) {
                Txt(tr("Save your {0} games").replace("{0}", "${prof.played}"), weight = FontWeight.Bold, raw = true)
                Small("You're playing as a guest. Add Google or your email so your level, friends and streak are never lost.")
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Btn("Later", Modifier.weight(1f), kind = "ghost", height = 40.dp) { open = false }
            Btn("Save my progress", Modifier.weight(1f), kind = "cta", height = 40.dp) { s.go(Route.Settings) }
        }
    }
}
