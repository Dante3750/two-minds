package io.github.dante3750.twominds.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.dante3750.twominds.AppState
import io.github.dante3750.twominds.LocalApp
import io.github.dante3750.twominds.Route
import io.github.dante3750.twominds.data.*
import io.github.dante3750.twominds.ui.*

/**
 * One thing that needs me: who it's from, what it is, the main action, and a way to say no.
 * [no] removes it with Undo (the "no" is only sent to the server once the Undo bar goes away).
 */
class InboxItem(
    val key: String, val who: Card?, val icon: String, val title: String, val sub: String,
    val action: String, val onAction: () -> Unit,
    val noLabel: String? = null, val noDone: String = "Removed", val no: (suspend () -> Unit)? = null,
    val more: (@Composable () -> Unit)? = null,
)

/** Everything waiting on me, newest kinds first: invites (they expire), then turns, then the rest. */
fun inboxItems(s: AppState): List<InboxItem> {
    val ib = s.inbox
    val out = mutableListOf<InboxItem>()
    ib?.invites?.forEach { m ->
        val h = m.player(m.host) ?: return@forEach
        out += InboxItem("live:${m.id}", h.card, "zap", tr("{0} wants to play live").replace("{0}", h.card.name), "${tr(s.topic(m.topic).name)} · ${m.timeMs / 1000}s", "Join", {
            s.launch { val j = s.game.join(m.id); Sfx.play("vs"); s.go(Route.Play(j)) }
        }, "Decline", "Invite declined", { s.game.leave(m.id) })
    }
    s.roomInvites.forEach { r ->
        out += InboxItem("room:${r.id}", r.from, "pen", tr("{0} wants to draw live with you").replace("{0}", r.from.name), tr("Draw & Guess"), "Join", {
            s.launch { val j = s.game.roomJoin(r.id); s.go(Route.LiveDraw(j.id)) }
        }, "Decline", "Invite declined", { s.game.roomDecline(r.id) })
    }
    ib?.requestFrom?.forEach { c ->
        out += InboxItem("req:${c.id}", c, "useradd", tr("{0} sent you a friend request").replace("{0}", c.name), "@${c.username}", "Accept", {
            s.launch { s.game.friendRespond(c.id, true); s.toast(tr("You and {0} are friends now").replace("{0}", c.name)); s.refreshInbox(); s.friendsVersion++ }
        }, "Decline", "Request declined", { s.game.friendRespond(c.id, false) }, more = {
            Btn(tr("Decline and block {0}").replace("{0}", c.name), Modifier.fillMaxWidth(), kind = "danger", icon = "block") {
                s.sheet = null; s.launch { s.game.block(c.id); s.refreshInbox(); s.toast(tr("{0} is blocked").replace("{0}", c.name)) }
            }
        })
    }
    ib?.challenges?.forEach { m ->
        val h = m.player(m.host) ?: return@forEach
        out += InboxItem("ch:${m.id}", h.card, "send", tr("{0} challenged you").replace("{0}", h.card.name), "${tr(s.topic(m.topic).name)} · ${tr("{0} to beat").replace("{0}", "${h.score}")}",
            "Play", { s.go(Route.Challenge(m.id)) }, "Decline", "Challenge declined", { s.game.declineChallenge(m.id) })
    }
    s.drawTurns.forEach { c ->
        out += InboxItem("draw:${c.id}", c.friend, "pen", if (c.state == "pick") tr("Your turn to draw for {0}").replace("{0}", c.friend.name) else tr("Guess {0}'s drawing").replace("{0}", c.friend.name),
            tr("Draw & Guess"), "Open", { s.go(Route.DrawGame(c.id)) }, "Remove", tr("Game with {0} removed").replace("{0}", c.friend.name), { s.game.drawEnd(c.id) })
    }
    s.playInvites.forEach { pi ->
        out += InboxItem("play:${pi.id}", pi.from, if (pi.kind == "chain") "link" else "book",
            (if (pi.kind == "chain") tr("{0} wants to play Word Chain") else tr("{0} wants to write a story with you")).replace("{0}", pi.from.name), tr("Live now"),
            "Join", { s.launch { val r = s.game.playJoin(pi.id); s.go(Route.PlayRoom(r.id)) } }, "Decline", "Invite declined", { s.game.playDecline(pi.id) })
    }
    s.mindWaiting.forEach { g ->
        out += InboxItem("mind:${g.id}", g.friend, "users", tr("Mind Match with {0}").replace("{0}", g.friend.name), tr("Your turn to answer"), "Answer", { s.go(Route.MindGame(g.id)) },
            "Decline", "Mind Match declined", { s.game.mindRemove(g.id) })
    }
    s.cardWaiting.forEach { g ->
        val k = cardKind(g.optString("kind"))
        val others = g.optJSONArray("players")?.let { a -> (0 until a.length()).map { a.optString(it) } }.orEmpty().filter { it != s.profile?.card?.name }
        out += InboxItem("card:${g.optString("id")}:${g.optString("updated")}", null, "zap", tr("Your turn in {0}").replace("{0}", tr(k.name)),
            tr("with {0}").replace("{0}", others.joinToString(", ")), "Play", { s.go(Route.CardGame(g.optString("id"))) },
            "Leave", "Left the game", { s.game.cardLeave(g.optString("id")) })
    }
    s.mathWaiting.forEach { g ->
        val f = card(g.getJSONObject("friend"))
        out += InboxItem("math:${g.optString("id")}", f, "timer", tr("{0} challenged you to Speed Maths").replace("{0}", f.name),
            tr("{0} to beat").replace("{0}", if (g.isNull("theirs")) "?" else "${g.optInt("theirs")}"), "Play",
            { s.launch { try { s.go(Route.MathsRun(s.game.mathPlay(g.optString("id")))) } catch (e: Exception) { s.toast(s.errorText(e)) } } },
            "Decline", "Duel declined", { s.game.mathRemove(g.optString("id")) })
    }
    s.humWaiting.forEach { h ->
        out += InboxItem("hum:${h.id}", h.from, "music", tr("{0} hummed a song").replace("{0}", h.from.name), tr("Hum & Guess"), "Listen", { s.go(Route.HumGuess(h.id)) },
            "Skip", "Hum skipped", { s.game.humSkip(h.id) })
    }
    ib?.notes?.forEach { n ->
        out += InboxItem("note:${n.id}", n.from, "heart", tr("Note from {0}").replace("{0}", n.from.name), n.body, "Open", { s.go(Route.Couple) },
            "Delete", "Note deleted", { s.game.deleteNote(n.id) })
    }
    if (ib?.partnerWaiting == true) out += InboxItem("partner:${java.time.LocalDate.now()}", null, "heart", tr("Your turn ❤️"), tr("Your partner answered today's 3 questions about you two"), "Open", { s.go(Route.Couple) },
        "Dismiss", "Dismissed", {})
    ib?.results?.forEach { r ->
        out += InboxItem("res:${r.match}:${r.player.id}", r.player, "trophy", tr("{0} played your challenge").replace("{0}", r.player.name),
            "${tr(s.topic(r.topic).name)} · ${tr("you {0}–{1}").replace("{0}", "${r.myScore}").replace("{1}", "${r.score}")}", "See", { s.go(Route.Results(r.match)) },
            "Dismiss", "Dismissed", {})
    }
    return out.filter { it.key !in s.inboxHidden && it.key !in s.inboxGone }
}

@Composable
fun InboxRow(it: InboxItem) {
    val s = LocalApp.current; val p = pal
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (it.who != null) CardAvatar(it.who, 44.dp)
        else Box(Modifier.size(44.dp).clip(CircleShape).background(p.p1.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) { Icon(it.icon, 20.dp, p.p1) }
        Column(Modifier.weight(1f)) {
            Txt(it.title, size = 14.5.sp, weight = FontWeight.SemiBold, lines = 2, raw = true)
            Small(it.sub, lines = 1)
        }
        Btn(it.action, kind = "cta", height = 38.dp, onClick = it.onAction)
        if (it.no != null || it.more != null) Box(Modifier.size(38.dp).press(label = it.noLabel ?: "More") {
            if (it.more != null) s.sheet = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Txt(it.title, size = 16.sp, weight = FontWeight.Bold, raw = true)
                    if (it.no != null) Btn(it.noLabel ?: "Decline", Modifier.fillMaxWidth()) { s.sheet = null; say(s, it) }
                    it.more.invoke()
                    Btn("Cancel", Modifier.fillMaxWidth(), kind = "ghost") { s.sheet = null }
                }
            } else say(s, it)
        }, contentAlignment = Alignment.Center) { Icon(if (it.more != null) "more" else "close", 18.dp, p.muted) }
    }
}

/** hide it now; send the "no" once the Undo bar is gone */
private fun say(s: AppState, it: InboxItem) {
    // gone for good on this phone straight away (so it can't pop back if the app closes or the server is slow), Undo brings it back
    s.inboxHidden.add(it.key); s.inboxGone(it.key, true)
    s.withUndo(tr(it.noDone), onUndo = { s.inboxHidden.remove(it.key); s.inboxGone(it.key, false) }) {
        it.no?.invoke(); s.refreshInbox(); s.inboxHidden.remove(it.key)
    }
}

/** the top few on Home, with "See all" */
@Composable
fun InboxPreview(max: Int) {
    val s = LocalApp.current
    val items = inboxItems(s)
    if (items.isEmpty()) return
    SectionHead(tr("Your turn · {0}").replace("{0}", "${items.size}"), if (items.size > max) tr("See all ({0})").replace("{0}", "${items.size}") else null) { s.go(Route.Inbox) }
    CardBox(pad = 10.dp) { items.take(max).forEach { InboxRow(it) } }
}

@Composable
fun InboxScreen() {
    val s = LocalApp.current
    LaunchedEffect(Unit) { s.refreshInbox() }
    val items = inboxItems(s)
    Page(onRefresh = { s.refreshInbox() }) {
        TopBar("Inbox", if (items.isEmpty()) null else tr("{0} waiting for you").replace("{0}", "${items.size}"))
        if (items.isEmpty()) Empty("inbox", "All caught up", "Invites, challenges, drawings and friend requests show up here.")
        else CardBox(pad = 10.dp) { items.forEach { InboxRow(it) } }
    }
}
