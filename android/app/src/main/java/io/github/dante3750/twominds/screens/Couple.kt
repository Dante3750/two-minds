package io.github.dante3750.twominds.screens

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.dante3750.twominds.LocalApp
import io.github.dante3750.twominds.R
import io.github.dante3750.twominds.Route
import io.github.dante3750.twominds.data.*
import io.github.dante3750.twominds.ui.*
import org.json.JSONObject


/** Pass-the-phone games for two people on one phone. Scores stay on this phone. */
@Composable
fun CoupleScreen() {
    val s = LocalApp.current; val p = pal; val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("couple", Context.MODE_PRIVATE) }
    var c by remember { mutableStateOf<Couple?>(null) }
    var failed by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        try { c = s.game.couple(); if (c?.partner != null) { s.game.readNotes(); s.refreshInbox() } } catch (e: ApiException) { failed = e.message }
    }
    // the pass-the-phone games use the partner's name when there is one
    var partner by remember { mutableStateOf(prefs.getString("partner", "") ?: "") }
    LaunchedEffect(c?.partner?.name) { c?.partner?.name?.let { partner = it; prefs.edit().putString("partner", it).apply() } }
    Page {
        TopBar("Couple corner")
        val cp = c
        when {
            failed != null && cp == null -> Small(failed!!)
            cp == null -> Skeleton()
            cp.partner == null -> PickPartner(cp) { c = it }
            else -> {
                val pt: Card = cp.partner
                PartnerHeader(cp, pt)
                AnniversaryRow(pt)
                cp.today?.let { day -> UsToday(day, pt) { c = it } }
                RecapCard(pt)
                Notes(cp, pt) { c = it }
            }
        }
        SectionHead("Pass-the-phone games")
        if (cp?.partner == null) CardBox {
            Label("Playing with")
            Field(partner, { partner = it.take(20); prefs.edit().putString("partner", partner).apply() }, "Their name")
        }
        val ok = partner.isNotBlank()
        CoupleRow("eye", pal.p1, "How well do you know me?", "One answers in secret, the other guesses", "${prefs.getInt("bestKnow", 0)}%", ok) { s.go(Route.CoupleGame("know", partner.trim())) }
        CoupleRow("scale", pal.p1, "Who's more likely to…", "Vote in secret, then see if you agree", "${prefs.getInt("bestLikely", 0)}%", ok) { s.go(Route.CoupleGame("likely", partner.trim())) }
        val current = cp?.partner
        if (current != null) Btn("Change partner", Modifier.fillMaxWidth(), kind = "ghost") {
            s.sheet = {
                H2("Stop being partners with ${current.name}?")
                Small("Your streak and notes stay saved if you pick each other again later.")
                Btn("Yes, change", Modifier.fillMaxWidth(), kind = "danger") { s.sheet = null; s.launch { c = s.game.setPartner(null) } }
                Btn("Cancel", Modifier.fillMaxWidth(), kind = "ghost") { s.sheet = null }
            }
        }
    }
}

/** "Together since…", a countdown in the last month, and a little party on the day. Both partners share one date. */
@Composable
private fun AnniversaryRow(partner: Card) {
    val s = LocalApp.current; val p = pal; val ctx = LocalContext.current
    var day by remember { mutableStateOf<java.time.LocalDate?>(null) }; var loaded by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { day = try { s.game.myAnniversary()?.let { java.time.LocalDate.parse(it) } } catch (_: Exception) { null }; loaded = true }
    if (!loaded) return
    fun pick() {
        val d = day ?: java.time.LocalDate.now()
        android.app.DatePickerDialog(ctx, { _, y, m, dd ->
            val nd = java.time.LocalDate.of(y, m + 1, dd)
            s.launch { s.game.setAnniversary(nd.toString()); day = nd; s.toast("Saved for both of you") }
        }, d.year, d.monthValue - 1, d.dayOfMonth).apply { datePicker.maxDate = System.currentTimeMillis() }.show()
    }
    val d = day
    val shape = RoundedCornerShape(16.dp)
    Row(Modifier.fillMaxWidth().press(label = "Anniversary") { pick() }.clip(shape).background(p.p1.copy(alpha = 0.08f)).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon("heart", 20.dp, p.p1)
        Column(Modifier.weight(1f)) {
            if (d == null) { Txt("Add your anniversary", weight = FontWeight.SemiBold); Small("We'll remind you both on the day") }
            else {
                val today = java.time.LocalDate.now()
                var next = d.withYear(today.year); if (next.isBefore(today)) next = next.plusYears(1)
                val until = java.time.temporal.ChronoUnit.DAYS.between(today, next)
                val years = next.year - d.year
                val fmt = java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy")
                when {
                    until == 0L && years > 0 -> Txt(tr("Happy anniversary! {0} year(s) with {1} 💞").replace("{0}", "$years").replace("{1}", partner.name), weight = FontWeight.Bold, raw = true)
                    until <= 30 && years > 0 -> Txt(tr("{0} days to your anniversary").replace("{0}", "$until"), weight = FontWeight.SemiBold, raw = true)
                    else -> Txt(tr("Together since {0}").replace("{0}", d.format(fmt)), weight = FontWeight.SemiBold, raw = true)
                }
                Small(tr("{0} days together").replace("{0}", "${java.time.temporal.ChronoUnit.DAYS.between(d, today)}"))
            }
        }
        Icon(if (d == null) "plus" else "pen", 16.dp, p.muted)
    }
}

@Composable
private fun PickPartner(c: Couple, set: (Couple) -> Unit) {
    val s = LocalApp.current; val p = pal
    CardBox(border = pal.p1.copy(alpha = 0.5f)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { Icon("hearts", 28.dp, pal.p1); H2("Pair up with your person") }
        Small("Pick a friend as your partner. When they pick you too, you both get 3 questions about each other every day, a shared streak and love notes.")
        c.pickedMe.forEach { who ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Avatar(who.name, who.color, 40.dp, who.frame)
                Txt("${who.name} picked you!", Modifier.weight(1f), weight = FontWeight.Bold)
            }
            Btn("Pick ${who.name} too", Modifier.fillMaxWidth(), kind = "cta", icon = "heart") { s.launch { set(s.game.setPartner(who.id)); Sfx.buzz("success") } }
        }
        if (c.picked != null) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Avatar(c.picked.name, c.picked.color, 40.dp, c.picked.frame)
                Column(Modifier.weight(1f)) { Txt("You picked ${c.picked.name}", weight = FontWeight.Bold); Small("Waiting for them to pick you back in their Couple corner.") }
            }
        }
        Btn(if (c.picked == null) "Choose from my friends" else "Pick someone else", Modifier.fillMaxWidth(), kind = if (c.pickedMe.isEmpty() && c.picked == null) "cta" else "plain",
            color = pal.p1, icon = "users") {
            s.sheet = { FriendPicker("Who's your partner?") { f -> s.launch { set(s.game.setPartner(f.id)); s.toast("Now ask ${f.name} to pick you too") } } }
        }
    }
}

@Composable
private fun PartnerHeader(c: Couple, partner: Card) {
    val s = LocalApp.current; val p = pal; val me = s.profile?.card
    CardBox(border = pal.p1.copy(alpha = 0.45f)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(84.dp)) {
                if (me != null) Avatar(me.name, me.color, 46.dp, me.frame)
                Box(Modifier.padding(start = 32.dp)) { Avatar(partner.name, partner.color, 46.dp, partner.frame) }
            }
            Column(Modifier.weight(1f)) {
                Txt("You & ${partner.name}", size = 18.sp, weight = FontWeight.Bold, lines = 1)
                Small(if (c.days == 0) "Answer today's questions to start your streak" else "${c.days} day${if (c.days == 1) "" else "s"} together in the game")
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Stat(Modifier.weight(1f), "flame", pal.p1, "${c.streak}", "Day streak")
            Stat(Modifier.weight(1f), "crown", pal.p1, "${c.best}", "Best streak")
            Stat(Modifier.weight(1f), "eye", pal.p1, if (c.asked == 0) "–" else "${c.matched * 100 / c.asked}%", "Guessed right")
        }
    }
}

@Composable
private fun Stat(modifier: Modifier, icon: String, color: Color, value: String, label: String) {
    val p = pal; val shape = RoundedCornerShape(16.dp)
    Column(modifier.clip(shape).background(p.bg).padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Icon(icon, 20.dp, color); Txt(value, size = 20.sp, display = true); Txt(label, size = 11.sp, color = p.muted)
    }
}

/** "Our year": a look back at everything you two did in the app this year, to keep or share */
@Composable
private fun RecapCard(partner: Card) {
    val s = LocalApp.current; val p = pal
    val shape = RoundedCornerShape(16.dp); val year = java.time.LocalDate.now().year
    Row(Modifier.fillMaxWidth().press(label = "Our year") { s.sheet = { RecapSheet() } }.clip(shape).background(p.p1.copy(alpha = 0.08f)).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(p.p1.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) { Icon("calendar", 22.dp, p.p1, 2f) }
        Column(Modifier.weight(1f)) {
            Txt(tr("Our {0}").replace("{0}", "$year"), weight = FontWeight.Bold, raw = true)
            Small(tr("Your year with {0} in Two Minds").replace("{0}", partner.name), lines = 1)
        }
        Icon("next", 18.dp, p.muted)
    }
}

@Composable
private fun RecapSheet() {
    val s = LocalApp.current; val p = pal; val ctx = LocalContext.current
    var r by remember { mutableStateOf<Recap?>(null) }
    LaunchedEffect(Unit) { r = try { s.game.recap() } catch (e: Exception) { s.toast(s.errorText(e)); null } }
    val x = r ?: run { Skeleton(4); return }
    val me = s.profile?.card
    Txt(tr("Our {0}").replace("{0}", "${x.year}"), size = 28.sp, weight = FontWeight.ExtraBold, raw = true, spacing = (-0.5).sp)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (me != null) Avatar(me.name, me.color, 48.dp, me.frame)
        Avatar(x.partner.name, x.partner.color, 48.dp, x.partner.frame)
    }
    val topic = x.topTopic?.let { tr(s.topic(it).name) }
    val lines = listOf(
        "swords" to tr(if (x.games == 1) "1 match against each other" else "{0} matches against each other").replace("{0}", "${x.games}"),
        "trophy" to tr("You won {0}, {1} won {2}").replace("{0}", "${x.myWins}").replace("{1}", x.partner.name).replace("{2}", "${x.theirWins}"),
        "sun" to tr(if (x.days == 1) "1 day of questions about each other" else "{0} days of questions about each other").replace("{0}", "${x.days}"),
        "flame" to tr(if (x.streakBest == 1) "Best streak together: 1 day" else "Best streak together: {0} days").replace("{0}", "${x.streakBest}"),
        "heart" to tr("You know each other {0}% of the time").replace("{0}", "${x.matchPct}"),
        "mail" to tr(if (x.notesMe == 1) "1 love note sent, {1} received" else "{0} love notes sent, {1} received").replace("{0}", "${x.notesMe}").replace("{1}", "${x.notesThem}"),
        "pen" to tr(if (x.drawings == 1) "1 drawing guessed" else "{0} drawings guessed").replace("{0}", "${x.drawings}"),
    ) + (if (topic != null) listOf("star" to tr("Your topic: {0}").replace("{0}", topic)) else emptyList())
    lines.forEach { (icon, text) ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(icon, 20.dp, p.p1, 2f); Txt(text, size = 15.sp, raw = true)
        }
    }
    Btn("Share our year", Modifier.fillMaxWidth(), kind = "cta", icon = "share") {
        share(ctx, tr("Our {0} in Two Minds ❤️").replace("{0}", "${x.year}") + "\n" + lines.joinToString("\n") { "• " + it.second } + "\n" + ShareCard.PLAY)
    }
}

private fun about(q: String, who: String?) = (if (who == null) "Your " else "$who's ") + q.trimEnd('?') + "?"

@Composable
private fun UsToday(t: CoupleDay, partner: Card, set: (Couple) -> Unit) {
    val s = LocalApp.current; val p = pal
    var step by remember(t) { mutableStateOf(-1) }               // -1 = intro, 0..2 about me, 3..5 guess partner
    val picks = remember(t) { mutableStateListOf(-1, -1, -1, -1, -1, -1) }
    var busy by remember { mutableStateOf(false) }
    SectionHead("Us today")
    CardBox(border = pal.p1.copy(alpha = 0.5f)) {
        when {
            t.reveal != null -> RevealCard(t, t.reveal, partner)
            t.answered -> {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { Icon("hourglass", 24.dp, pal.p1); H2("Waiting for ${partner.name}") }
                Small("You've answered. The answers show up here as soon as ${partner.name} answers too.")
                Btn("Send a nudge", Modifier.fillMaxWidth(), icon = "bell") { s.launch { set(s.game.sendNote("Your turn for today's 3 questions 😘")); s.toast("Nudge sent") } }
            }
            step == -1 -> {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { Icon("sun", 24.dp, pal.p1); H2("3 questions about you two") }
                Small(if (t.partnerAnswered) "${partner.name} already answered. Your turn!" else "Answer about yourself, then guess what ${partner.name} said. You'll both see the answers once you're done.")
                Btn("Start", Modifier.fillMaxWidth(), kind = "cta", icon = "zap") { step = 0 }
            }
            else -> {
                val i = step % 3; val guess = step >= 3; val pr = t.prompts[i]
                Label(if (guess) "Guess ${partner.name} · ${i + 1} of 3" else "About you · ${i + 1} of 3")
                Bar((step + 1) / 6f, height = 6.dp)
                Txt(about(pr.q, if (guess) partner.name else null), size = 19.sp, weight = FontWeight.Bold, lineHeight = 25.sp)
                pr.options.forEachIndexed { k, o ->
                    val on = picks[step] == k; val shape = RoundedCornerShape(16.dp)
                    Box(Modifier.fillMaxWidth().press(label = o) {
                        picks[step] = k; Sfx.play("tap")
                        if (step < 5) step++ else {
                            busy = true
                            s.launch { try { set(s.game.coupleAnswer(picks.take(3), picks.drop(3))); Sfx.buzz("success") } finally { busy = false } }
                        }
                    }.clip(shape).background(if (on) pal.p1.copy(alpha = 0.2f) else p.bg).border(1.dp, if (on) pal.p1 else p.line2, shape).padding(14.dp)) {
                        Txt(o, weight = FontWeight.Medium)
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    if (step > 0) Txt("Back", Modifier.press(label = "Back") { step-- }.padding(6.dp), 13.sp, color = p.goldText) else Spacer(Modifier)
                    if (busy) Small("Saving…")
                }
            }
        }
    }
}

@Composable
private fun RevealCard(t: CoupleDay, r: Reveal, partner: Card) {
    val p = pal
    val got = (0 until 3).count { r.myGuess[it] == r.theirSelf[it] } + (0 until 3).count { r.theirGuess[it] == r.mySelf[it] }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon("hearts", 24.dp, pal.p1); H2("$got of 6 right today")
    }
    Small(when { got >= 5 -> "You two are basically one mind."; got >= 3 -> "Nicely in sync!"; else -> "Plenty to learn about each other. Talk about it tonight 😄" })
    t.prompts.forEachIndexed { i, pr ->
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.bg).padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Txt(pr.q.replaceFirstChar { it.uppercase() }, weight = FontWeight.Bold)
            Line("You", pr.options.getOrElse(r.mySelf[i]) { "?" }, "${partner.name} guessed", pr.options.getOrElse(r.theirGuess[i]) { "?" }, r.theirGuess[i] == r.mySelf[i])
            Line(partner.name, pr.options.getOrElse(r.theirSelf[i]) { "?" }, "You guessed", pr.options.getOrElse(r.myGuess[i]) { "?" }, r.myGuess[i] == r.theirSelf[i])
        }
    }
    Small("New questions tomorrow. Keep the streak going!", Modifier.fillMaxWidth(), align = TextAlign.Center)
}

@Composable
private fun Line(who: String, said: String, guesser: String, guessed: String, right: Boolean) {
    val p = pal
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(if (right) "check" else "close", 16.dp, if (right) p.good else p.bad)
        Small("$who: $said · $guesser: $guessed", color = p.ink2)
    }
}

private val QUICK = listOf("Miss you", "Good game ❤️", "Rematch? 😏", "You're too smart", "Lucky win 😤", "Proud of you")

@Composable
private fun Notes(c: Couple, partner: Card, set: (Couple) -> Unit) {
    val s = LocalApp.current; val p = pal
    var text by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    fun send(body: String) { if (body.isBlank() || busy) return; busy = true
        s.launch { try { set(s.game.sendNote(body)); text = ""; Sfx.play("tap") } finally { busy = false } } }
    SectionHead("Love notes")
    CardBox {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { QUICK.forEach { q -> Chip(q) { send(q) } } }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) { Field(text, { text = it.take(280) }, "Write to ${partner.name}…", onDone = { send(text) }, tag = "note") }
            IconBtn("send", "Send note") { send(text) }
        }
        if (c.notes.isEmpty()) Small("No notes yet. Say something nice!")
        val gone = remember { mutableStateListOf<Long>() }
        c.notes.filter { it.id !in gone }.take(12).forEach { n ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = if (n.mine) Arrangement.End else Arrangement.Start) {
                val shape = RoundedCornerShape(18.dp)
                // tap a note to delete it (with Undo)
                Txt(n.body, Modifier.widthIn(max = 280.dp).press(label = "Delete note") {
                    gone.add(n.id); s.withUndo(tr("Note deleted"), onUndo = { gone.remove(n.id) }) { s.game.deleteNote(n.id) }
                }.clip(shape).background(if (n.mine) pal.p1.copy(alpha = 0.22f) else p.bg).padding(horizontal = 14.dp, vertical = 9.dp), 14.sp, raw = true)
            }
        }
        if (c.notes.isNotEmpty()) Small("Tap a note to delete it.")
        val off = s.profile?.notesOff == true
        ToggleRow("bell", "Pause notes", if (off) tr("{0} can't send you notes right now").replace("{0}", partner.name) else "Turn this on to stop notes for a while", off, last = true) { v ->
            s.launch { s.game.setNotesOff(v); s.refreshProfile() }
        }
    }
}

@Composable
private fun CoupleRow(icon: String, color: Color, title: String, sub: String, best: String, enabled: Boolean, onClick: () -> Unit) {
    val p = pal; val shape = RoundedCornerShape(22.dp)
    Row(Modifier.fillMaxWidth().press(enabled, label = title, onClick = onClick).clip(shape).background(p.s1).border(OUTLINE, p.line2, shape).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(color), contentAlignment = Alignment.Center) { Icon(icon, color = TILE_INK) }
        Column(Modifier.weight(1f)) { Txt(title, size = 15.5.sp, weight = FontWeight.Bold); Small(sub) }
        Txt(best, size = 13.sp, weight = FontWeight.Medium, color = p.muted)
    }
}

@Composable
fun CoupleGameScreen(kind: String, partner: String) {
    val s = LocalApp.current; val ctx = LocalContext.current
    val me = s.profile?.card?.name ?: "You"
    val myColor = s.profile?.card?.color ?: COLORS[0]; val theirColor = COLORS.first { it != myColor }
    val prefs = remember { ctx.getSharedPreferences("couple", Context.MODE_PRIVATE) }
    val data = remember { JSONObject(ctx.resources.openRawResource(R.raw.couple).bufferedReader().readText()) }
    val n = if (kind == "know") 5 else 8
    val items = remember {
        val arr = data.getJSONArray(kind); (0 until arr.length()).shuffled().take(n).map { arr.get(it) }
    }
    // know: the answerer picks in secret, then the guesser; likely: both vote on each prompt
    val answerer = remember { listOf(me, partner).random() }; val guesser = if (answerer == me) partner else me
    var stage by remember { mutableStateOf("cover1") }       // cover1, play1, cover2, play2, done
    var i by remember { mutableIntStateOf(0) }
    val first = remember { mutableStateListOf<Int>() }; val second = remember { mutableStateListOf<Int>() }
    val color = if (kind == "know") pal.p1 else pal.p1
    val firstName = if (kind == "know") answerer else me; val secondName = if (kind == "know") guesser else partner

    fun choose(v: Int) {
        Sfx.play("tap")
        if (stage == "play1") { first.add(v); if (first.size == n) { stage = "cover2"; i = 0 } else i++ }
        else { second.add(v); if (second.size == n) {
            stage = "done"
            val pct = (0 until n).count { first[it] == second[it] } * 100 / n
            val key = if (kind == "know") "bestKnow" else "bestLikely"
            prefs.edit().putInt(key, maxOf(prefs.getInt(key, 0), pct)).putInt("played", prefs.getInt("played", 0) + 1).apply()
            Sfx.play(if (pct >= 60) "win" else "badge")
        } else i++ }
    }

    Box(Modifier.fillMaxSize()) {
        GameBackground(color)
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars).padding(20.dp).widthIn(max = 560.dp).align(Alignment.TopCenter),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row { Spacer(Modifier.weight(1f)); Txt("Quit", Modifier.press(label = "Quit") { s.back() }.padding(8.dp), 12.5.sp, color = pal.ink2) }
            when (stage) {
                "cover1", "cover2" -> {
                    val who = if (stage == "cover1") firstName else secondName; val other = if (stage == "cover1") secondName else firstName
                    Spacer(Modifier.weight(1f))
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Avatar(who, if (who == me) myColor else theirColor, 90.dp)
                        Txt("$who's turn", size = 30.sp, weight = FontWeight.Bold, color = pal.ink, align = TextAlign.Center)
                        Txt(when {
                            kind == "know" && stage == "cover1" -> "Answer about yourself, in secret. $other, look away!"
                            kind == "know" -> "Guess how $answerer answered."
                            else -> "Vote in secret. $other, look away!"
                        }, color = pal.ink2, align = TextAlign.Center)
                        Btn("I'm ready", Modifier.fillMaxWidth(), kind = "cta") { stage = if (stage == "cover1") "play1" else "play2"; i = 0 }
                    }
                    Spacer(Modifier.weight(1f))
                }
                "play1", "play2" -> {
                    val who = if (stage == "play1") firstName else secondName
                    Txt("${who.uppercase()} · ${i + 1} OF $n", size = 11.5.sp, weight = FontWeight.Bold, color = pal.ink, spacing = 1.6.sp)
                    if (kind == "know") {
                        val o = items[i] as JSONObject; val opts = o.getJSONArray("o")
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Txt(if (stage == "play1") "Your ${o.getString("q")}?" else "$answerer's ${o.getString("q")}?", size = 28.sp, weight = FontWeight.Bold, color = pal.ink, align = TextAlign.Center)
                        }
                        (0 until opts.length()).forEach { k ->
                            PressBox(Modifier.fillMaxWidth(), opts.getString(k), true, LIP, RoundedCornerShape(16.dp), pal.outline, { choose(k) }) {
                                Box(Modifier.heightIn(min = 58.dp).clip(RoundedCornerShape(16.dp)).background(pal.s1).border(OUTLINE, pal.line2, RoundedCornerShape(16.dp)).padding(12.dp), contentAlignment = Alignment.Center) {
                                    Txt(opts.getString(k), size = 16.sp, weight = FontWeight.Medium, color = pal.ink, align = TextAlign.Center)
                                }
                            }
                        }
                    } else {
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Txt("Who's more likely to ${items[i] as String}?", size = 28.sp, weight = FontWeight.Bold, color = pal.ink, align = TextAlign.Center)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            listOf(me, partner).forEachIndexed { k, nm ->
                                Column(Modifier.weight(1f).press(label = nm) { choose(k) }.clip(RoundedCornerShape(22.dp)).background(pal.s1)
                                    .border(OUTLINE, pal.line2, RoundedCornerShape(22.dp)).padding(vertical = 22.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Avatar(nm, if (k == 0) myColor else theirColor, 70.dp)
                                    Txt(nm, weight = FontWeight.Bold, color = pal.ink, lines = 1)
                                }
                            }
                        }
                    }
                }
                "done" -> {
                    val pct = (0 until n).count { first[it] == second[it] } * 100 / n
                    Spacer(Modifier.weight(1f))
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        SerifTxt("$pct%", size = 80.sp, heavy = true, color = pal.goldText, raw = true)
                        Txt(if (kind == "know") (if (pct >= 80) "$guesser really knows $answerer!" else if (pct >= 40) "Not bad. Keep learning each other!" else "Time for a long chat…")
                            else (if (pct >= 75) "You two think alike" else "You see things differently"), size = 20.sp, weight = FontWeight.Bold, color = pal.ink, align = TextAlign.Center)
                        Btn("Play again", Modifier.fillMaxWidth(), kind = "cta") { s.replace(Route.CoupleGame(kind, partner)) }
                        Btn("Done", Modifier.fillMaxWidth(), kind = "ghost") { s.back() }
                    }
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
fun SuggestScreen() {
    val s = LocalApp.current
    var topic by remember { mutableStateOf<String?>(null) }; var q by remember { mutableStateOf("") }; var a by remember { mutableStateOf("") }
    val w = remember { mutableStateListOf("", "", "") }; var busy by remember { mutableStateOf(false) }
    val ok = topic != null && q.trim().length >= 8 && a.isNotBlank() && w.all { it.isNotBlank() }
    Page {
        TopBar("Suggest a question")
        Small("Good questions get approved and join the game for everyone. Write it so there's exactly one right answer.")
        CardBox {
            Label("Topic")
            Btn(topic?.let { s.topic(it).name } ?: "Pick a topic", Modifier.fillMaxWidth(), icon = "grid") { s.sheet = { TopicPicker("Which topic?", mixed = false) { topic = it } } }
            Label("Question"); Field(q, { q = it.take(300) }, "e.g. Which planet has the most moons?")
            Label("Right answer"); Field(a, { a = it.take(120) }, "The right answer")
            Label("Three wrong answers")
            (0..2).forEach { k -> Field(w[k], { w[k] = it.take(120) }, "Wrong answer ${k + 1}") }
            Btn("Send for review", Modifier.fillMaxWidth(), kind = "cta", busy = busy, enabled = ok) {
                busy = true
                s.launch { try { s.game.suggest(topic!!, q.trim(), a.trim(), w.map { it.trim() }); s.toast("Thanks! It's waiting for review"); q = ""; a = ""; (0..2).forEach { w[it] = "" } } finally { busy = false } }
            }
        }
    }
}

@Composable
fun AdminScreen() {
    val s = LocalApp.current; val p = pal
    var queue by remember { mutableStateOf<List<io.github.dante3750.twominds.data.Submission>?>(null) }; var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(tick) { queue = try { s.game.reviewQueue() } catch (e: Exception) { s.toast(s.errorText(e)); emptyList() } }
    Page {
        TopBar("Review questions")
        val l = queue
        when {
            l == null -> Skeleton()
            l.isEmpty() -> Empty("check", "All clear", "No suggested questions waiting.")
            else -> l.forEach { sub ->
                CardBox {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { Avatar(sub.by.name, sub.by.color, 26.dp); Small("${sub.by.name} · ${s.topic(sub.topic).name}") }
                    Txt(sub.q, weight = FontWeight.Medium)
                    Txt("✓ ${sub.a}", weight = FontWeight.Bold, color = p.good)
                    sub.w.forEach { Small("✗ $it") }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Btn("Reject", Modifier.weight(1f), kind = "danger") { s.launch { s.game.review(sub.id, false); tick++ } }
                        Btn("Approve", Modifier.weight(1f), kind = "cta") { s.launch { s.game.review(sub.id, true); s.toast("Added to the game"); tick++ } }
                    }
                }
            }
        }
        // questions players get wrong most: either really hard, or the "right" answer is wrong (40+ tries and under 3% right are hidden by themselves)
        var hard by remember { mutableStateOf<org.json.JSONArray?>(null) }
        LaunchedEffect(Unit) { hard = try { s.game.adminHardQuestions() } catch (_: Exception) { null } }
        hard?.takeIf { it.length() > 0 }?.let { a ->
            SectionHead("Hardest questions")
            (0 until a.length()).map { a.getJSONObject(it) }.forEach { q ->
                CardBox(pad = 12.dp) {
                    Small("${s.topic(q.optString("topic")).name} · ${q.optInt("right")}/${q.optInt("seen")} right" + if (q.optString("status") == "hidden") " · hidden" else "")
                    Txt(q.optString("q"), size = 14.sp, raw = true)
                    Txt("✓ ${q.optString("a")}", size = 13.sp, color = p.good, raw = true)
                }
            }
        }
    }
}
