package io.github.dante3750.twominds

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.dante3750.twominds.data.Api
import io.github.dante3750.twominds.data.Game
import io.github.dante3750.twominds.data.Inbox
import io.github.dante3750.twominds.data.Card
import io.github.dante3750.twominds.screens.challengeUrl
import io.github.dante3750.twominds.ui.Lang
import io.github.dante3750.twominds.ui.tr
import java.util.concurrent.TimeUnit

/**
 * Phone notifications without Firebase: Android checks the inbox in the background about every 15 minutes
 * and posts a notification for anything new (a challenge, a challenge result, a friend request).
 * While the app is open the inbox is already polled, and whatever was shown there is marked as seen.
 */
object Alerts {
    private const val CHANNEL = "play2"   // "play2": the same channel with the app's own chime
    const val COUPLE_LINK = "twominds://couple"
    const val FRIENDS_LINK = "twominds://friends"
    const val DRAW_LINK = "twominds://draw"
    @Volatile var foreground = false
    /** notification types the person can switch off one by one (Settings) */
    val TYPES = listOf("challenges", "results", "friends", "partner", "streak")

    fun schedule(ctx: Context) {
        Lang.init(ctx)
        channel(ctx)
        val req = PeriodicWorkRequestBuilder<InboxWorker>(15, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build()
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("inbox", ExistingPeriodicWorkPolicy.KEEP, req)
    }

    /** a daily nudge at the hour you picked, only on days you haven't opened the app yet */
    fun scheduleDaily(ctx: Context, hour: Int) {
        val wm = WorkManager.getInstance(ctx)
        if (hour < 0) { wm.cancelUniqueWork("daily"); return }
        val now = java.time.LocalDateTime.now()
        var at = now.toLocalDate().atTime(hour, 0); if (!at.isAfter(now)) at = at.plusDays(1)
        val wait = java.time.Duration.between(now, at).toMinutes()
        wm.enqueueUniquePeriodicWork("daily", ExistingPeriodicWorkPolicy.UPDATE,
            PeriodicWorkRequestBuilder<DailyWorker>(24, TimeUnit.HOURS).setInitialDelay(wait, TimeUnit.MINUTES).build())
    }

    fun enabled(ctx: Context) = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE).getBoolean("notify", true)
    private fun wants(ctx: Context, type: String) = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE).getBoolean("n_$type", true)
    /** quiet hours (11pm–8am) when switched on: nothing buzzes; whatever arrived shows up after 8 */
    fun quietNow(ctx: Context): Boolean {
        if (!ctx.getSharedPreferences("settings", Context.MODE_PRIVATE).getBoolean("quiet", false)) return false
        val h = java.time.LocalTime.now().hour
        return h >= 23 || h < 8
    }

    private fun channel(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, tr("Challenges and friends"), NotificationManager.IMPORTANCE_HIGH).apply {
            description = tr("When someone challenges you, beats your score or adds you as a friend")
            setSound(Uri.parse("android.resource://" + ctx.packageName + "/" + R.raw.sfx_badge),
                android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION).build())
        })
        nm.deleteNotificationChannel("play")
    }

    private fun seen(ctx: Context) = ctx.getSharedPreferences("alerts", Context.MODE_PRIVATE)

    /** Everything in this inbox counts as seen (the person is looking at the app). */
    fun markSeen(ctx: Context, ib: Inbox) {
        val keys = ib.challenges.map { "c:" + it.id } + ib.results.map { "r:" + it.match } + ib.notes.map { "n:" + it.id } +
            ib.requestFrom.map { "q:" + it.id } + ib.accepted.map { "a:" + it.id } +
            (if (ib.partnerWaiting) listOf("w:" + java.time.LocalDate.now()) else emptyList())
        val p = seen(ctx); val old = p.getStringSet("keys", emptySet())!!
        p.edit().putStringSet("keys", (old + keys).toList().takeLast(300).toSet()).putInt("requests", ib.requests).apply()
    }

    /** Friend requests and accepts not seen yet (empty on the very first check, so old news isn't replayed). */
    fun friendNews(ctx: Context, ib: Inbox): Pair<List<Card>, List<Card>> {
        val p = seen(ctx)
        if (!p.contains("keys")) return emptyList<Card>() to emptyList()
        val old = p.getStringSet("keys", emptySet())!!
        return ib.requestFrom.filter { "q:" + it.id !in old } to ib.accepted.filter { "a:" + it.id !in old }
    }

    /** Posts notifications for what's new since last time; returns how many. */
    fun notifyNew(ctx: Context, ib: Inbox, myId: String?): Int {
        Lang.init(ctx)
        val p = seen(ctx)
        if (!p.contains("keys")) { markSeen(ctx, ib); return 0 }     // first run: don't replay old news
        if (quietNow(ctx)) return 0                                  // keep it unseen: it's posted after quiet hours
        val old = p.getStringSet("keys", emptySet())!!
        var n = 0
        for (m in ib.challenges) {
            if ("c:" + m.id in old || !wants(ctx, "challenges")) continue
            val host = m.players.firstOrNull { it.card.id != myId }?.card?.name ?: "A friend"
            post(ctx, ("c" + m.id).hashCode(), tr("{0} challenged you").replace("{0}", host), "${topicName(m.topic)}: can you beat their score?", challengeUrl(m.id)); n++
        }
        for (r in ib.results) {
            if ("r:" + r.match in old || !wants(ctx, "results")) continue
            val verdict = when { r.score > r.myScore -> "beat you"; r.score < r.myScore -> "lost to you"; else -> "tied with you" }
            post(ctx, ("r" + r.match).hashCode(), "${r.player.name} $verdict", "${topicName(r.topic)}: ${r.score} vs your ${r.myScore}", null); n++
        }
        for (note in ib.notes) {
            if ("n:" + note.id in old || !wants(ctx, "partner")) continue
            post(ctx, ("n" + note.id).hashCode(), "💌 ${note.from.name}", note.body, COUPLE_LINK); n++
        }
        if (ib.partnerWaiting && "w:" + java.time.LocalDate.now() !in old && wants(ctx, "partner")) {
            post(ctx, 8, "Your turn ❤️", "Your partner answered today's 3 questions about you two", COUPLE_LINK); n++
        }
        if (wants(ctx, "friends")) {
            val (asked, accepted) = friendNews(ctx, ib)
            for (c in asked) { post(ctx, ("q" + c.id).hashCode(), tr("{0} sent you a friend request").replace("{0}", c.name), "Tap to accept and play", FRIENDS_LINK); n++ }
            for (c in accepted) { post(ctx, ("a" + c.id).hashCode(), tr("{0} accepted your friend request 🎉").replace("{0}", c.name), "Challenge them now", FRIENDS_LINK); n++ }
            if (ib.requestFrom.isEmpty() && ib.requests > p.getInt("requests", 0)) {      // older server: no names
                post(ctx, 7, "New friend request", "Someone wants to play with you on Two Minds", FRIENDS_LINK); n++
            }
        }
        markSeen(ctx, ib)
        return n
    }

    /** set by the open app: a push that arrives while you're looking at the app refreshes it instead of buzzing */
    @Volatile var onPushInApp: (() -> Unit)? = null

    /**
     * An instant notification from the server (see supabase/functions/push). The server only says what happened;
     * the words are made here, so they follow the phone's language, and your switches and quiet hours apply.
     */
    fun fromPush(ctx: Context, d: Map<String, String>) {
        Lang.init(ctx)
        val kind = d["kind"] ?: return
        val key = d["key"]
        val type = when (kind) { "friend_request", "friend_accepted" -> "friends"; "challenge", "live_invite", "drawing", "guessed", "draw_live", "hum", "hum_result", "play_chain", "play_story", "mind", "mind_done", "math", "math_done", "cards_invite", "cards_turn", "cards_done", "cards_nudge" -> "challenges"; "msg" -> "friends"; "fixed" -> "results"; "result" -> "results"; "announce", "freeze_used" -> "results"; else -> "partner" }
        val p = seen(ctx)
        if (key != null && key in p.getStringSet("keys", emptySet())!!) return            // already shown (by the 15-minute check)
        if (foreground) { onPushInApp?.invoke(); return }
        if (!enabled(ctx) || !wants(ctx, type) || quietNow(ctx)) return                  // quiet hours: the 15-minute check shows it after 8am
        val name = d["name"] ?: "A friend"; val topic = topicName(d["topic"] ?: "")
        when (kind) {
            "friend_request" -> post(ctx, ("q" + key).hashCode(), tr("{0} sent you a friend request").replace("{0}", name), "Tap to accept and play", FRIENDS_LINK)
            "friend_accepted" -> post(ctx, ("a" + key).hashCode(), tr("{0} accepted your friend request 🎉").replace("{0}", name), "Challenge them now", FRIENDS_LINK)
            "live_invite" -> post(ctx, ("l" + key).hashCode(), if (d["rematch"] == "1") tr("{0} wants a rematch! ⚔️").replace("{0}", name) else tr("{0} wants to play live now ⚡").replace("{0}", name), "Open Two Minds to join", null)
            "challenge" -> post(ctx, ("c" + key).hashCode(), if (d["rematch"] == "1") tr("{0} wants a rematch! ⚔️").replace("{0}", name) else tr("{0} challenged you").replace("{0}", name), "$topic: can you beat their score?", d["match"]?.let { challengeUrl(it) })
            "result" -> {
                val sc = d["score"]?.toIntOrNull() ?: 0; val mine = d["my"]?.toIntOrNull() ?: 0
                val verdict = when { sc > mine -> "beat you"; sc < mine -> "lost to you"; else -> "tied with you" }
                post(ctx, ("r" + key).hashCode(), "$name $verdict", "$topic: $sc vs your $mine", null)
            }
            "note" -> post(ctx, ("n" + key).hashCode(), "💌 $name", d["body"] ?: "", COUPLE_LINK)
            "draw_live" -> post(ctx, ("r" + key).hashCode(), tr("{0} wants to draw live with you ✏️").replace("{0}", name), "Open Two Minds to join", DRAW_LINK)
            "fixed" -> post(ctx, ("f" + key).hashCode(), "Thanks for reporting ✅", "A question you reported has been taken out of the game", null)
            "drawing" -> post(ctx, ("d" + key).hashCode(), tr("{0} drew something for you ✏️").replace("{0}", name), "Can you guess it?", DRAW_LINK)
            "guessed" -> post(ctx, ("g" + key).hashCode(), tr("{0} guessed your drawing!").replace("{0}", name), "Now they draw one for you", DRAW_LINK)
            "hum" -> post(ctx, ("h" + key).hashCode(), tr("{0} hummed a song for you 🎵").replace("{0}", name), "Can you name it?", null)
            "hum_result" -> post(ctx, ("hr" + key).hashCode(), if (d["right"] == "true") tr("{0} named your song! 🎵").replace("{0}", name) else tr("{0} couldn't name your song").replace("{0}", name), "Hum another one", null)
            "play_chain" -> post(ctx, ("pc" + key).hashCode(), tr("{0} wants to play Word Chain 🔗").replace("{0}", name), "Open Two Minds to join", null)
            "play_story" -> post(ctx, ("ps" + key).hashCode(), tr("{0} wants to write a story with you 📖").replace("{0}", name), "Open Two Minds to join", null)
            "mind" -> post(ctx, ("m" + key).hashCode(), tr("{0} answered Mind Match 🧠").replace("{0}", name), "Your turn: did you think alike?", null)
            "mind_done" -> post(ctx, ("md" + key).hashCode(), "Mind Match with $name: ${d["matched"] ?: "0"}/5", "See what you both said", null)
            "cards_invite" -> post(ctx, ("ci" + key).hashCode(), tr("{0} wants to play {1} 🃏").replace("{0}", name).replace("{1}", tr(io.github.dante3750.twominds.screens.cardKindName(d["game"]))), tr("Your seat is waiting"), null)
            "msg" -> post(ctx, ("m" + (d["from"] ?: "")).hashCode(), name, d["text"] ?: "", "twominds://chat?u=" + (d["from"] ?: "") + "&n=" + Uri.encode(name))
            "cards_nudge" -> post(ctx, ("cn" + (d["key"] ?: key ?: "")).hashCode(), tr("{0} is waiting for you").replace("{0}", name), tr("It's your turn in {0}").replace("{0}", tr(io.github.dante3750.twominds.screens.cardKindName(d["game"]))), null)
            "cards_turn" -> post(ctx, ("ct" + (d["key"] ?: key ?: "").substringBeforeLast(":")).hashCode(), tr("Your turn in {0}").replace("{0}", tr(io.github.dante3750.twominds.screens.cardKindName(d["game"]))), tr("{0} played").replace("{0}", name), null)
            "cards_done" -> post(ctx, ("cd" + key).hashCode(), tr("{0} is over").replace("{0}", tr(io.github.dante3750.twominds.screens.cardKindName(d["game"]))), tr("See who won"), null)
            "math" -> post(ctx, ("mt" + key).hashCode(), tr("{0} challenged you to Speed Maths ➗").replace("{0}", name), tr("{0} to beat. 60 seconds, same sums.").replace("{0}", d["score"] ?: "?"), null)
            "math_done" -> {
                val sc = d["score"]?.toIntOrNull() ?: 0; val mine = d["my"]?.toIntOrNull() ?: 0
                post(ctx, ("md2" + key).hashCode(), if (sc > mine) tr("{0} beat you at Speed Maths").replace("{0}", name) else if (sc < mine) tr("You beat {0} at Speed Maths! 🎉").replace("{0}", name) else tr("Speed Maths tie with {0}").replace("{0}", name), "$sc – $mine", null)
            }
            "announce" -> post(ctx, ("an" + key).hashCode(), d["title"] ?: "Two Minds", d["body"] ?: "", null)
            "freeze_used" -> post(ctx, ("fz" + key).hashCode(), tr("❄️ A streak freeze saved your streak"), tr("You missed a day, so a freeze was used. Play 2 games today to keep going."), null)
            "partner_answered" -> post(ctx, 8, "Your turn ❤️", "Your partner answered today's 3 questions about you two", COUPLE_LINK)
            else -> return
        }
        if (key != null) { val old = p.getStringSet("keys", emptySet())!!; p.edit().putStringSet("keys", (old + key).toList().takeLast(300).toSet()).apply() }
    }

    /** an evening nudge when a streak is about to end: once a day, 7–10pm, only if there's a streak to keep */
    suspend fun streakReminder(ctx: Context, game: Game) {
        if (!wants(ctx, "streak") || quietNow(ctx)) return
        val h = java.time.LocalTime.now().hour
        if (h < 19 || h > 21) return
        val p = seen(ctx); val today = java.time.LocalDate.now().toString()
        if (p.getString("streak_nudge", null) == today) return
        val prof = game.me() ?: return
        val utcToday = java.time.LocalDate.now(java.time.ZoneOffset.UTC); val utcYesterday = utcToday.minusDays(1)
        if (prof.streakCur < 2 || prof.streakDay != utcYesterday.toString()) return     // played today already, or no streak
        p.edit().putString("streak_nudge", today).apply()
        post(ctx, 9, "Keep your ${prof.streakCur}-day streak 🔥", "One match today keeps it going", null)
    }

    /** the couple corner: an evening nudge if today's questions are still open with a streak going, and a note on your anniversary */
    suspend fun coupleReminder(ctx: Context, game: Game) {
        if (!wants(ctx, "partner") || quietNow(ctx)) return
        val p = seen(ctx); val today = java.time.LocalDate.now()
        val c = game.couple(); val partner = c.partner ?: return
        val ann = try { game.myAnniversary()?.let { java.time.LocalDate.parse(it) } } catch (_: Exception) { null }
        if (ann != null && ann.monthValue == today.monthValue && ann.dayOfMonth == today.dayOfMonth && ann.year < today.year && p.getString("ann_nudge", null) != today.toString()) {
            p.edit().putString("ann_nudge", today.toString()).apply()
            val years = today.year - ann.year
            post(ctx, 11, "Happy anniversary 💞", "$years year${if (years > 1) "s" else ""} with ${partner.name} today", null)
        }
        val h = java.time.LocalTime.now().hour
        if (h < 19 || h > 21 || p.getString("couple_nudge", null) == today.toString()) return
        if (c.streak < 2 || c.today == null || c.today.answered) return
        p.edit().putString("couple_nudge", today.toString()).apply()
        post(ctx, 10, tr("Your {0}-day streak with {1}").replace("{0}", "${c.streak}").replace("{1}", partner.name), "Answer today's questions to keep it going", null)
    }

    private fun topicName(id: String) = when (id) { "mixed" -> "Mixed Bag"; "daily" -> "Daily Duel"; else -> id.replaceFirstChar { it.uppercase() } }

    private const val GROUP = "two-minds"

    fun post(ctx: Context, id: Int, title: String, text: String, link: String?) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val open = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (link != null) { action = Intent.ACTION_VIEW; data = Uri.parse(link) }
        }
        val pi = PendingIntent.getActivity(ctx, id, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        // "Remind me in 1 hour": hides it now and brings it back later
        val later = PendingIntent.getBroadcast(ctx, id, Intent(ctx, SnoozeReceiver::class.java)
            .putExtra("id", id).putExtra("title", tr(title)).putExtra("text", tr(text)).putExtra("link", link),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat).setColor(0xFFFF4FA3.toInt())
            .setContentTitle(tr(title)).setContentText(tr(text)).setStyle(NotificationCompat.BigTextStyle().bigText(tr(text))).setAutoCancel(true).setContentIntent(pi)
            .addAction(0, tr("Remind me in 1 hour"), later)
            .setGroup(GROUP)
            .setPriority(NotificationCompat.PRIORITY_HIGH).build()
        try {
            val nm = NotificationManagerCompat.from(ctx)
            nm.notify(id, n)
            // three or more waiting: bundle them under one summary instead of a wall of pings
            val mine = (ctx.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager).activeNotifications
                .filter { it.notification.group == GROUP && it.id != SUMMARY }
            if (mine.size >= 3) {
                val style = NotificationCompat.InboxStyle()
                mine.take(6).forEach { sb -> sb.notification.extras.getCharSequence(android.app.Notification.EXTRA_TITLE)?.let { style.addLine(it) } }
                nm.notify(SUMMARY, NotificationCompat.Builder(ctx, CHANNEL).setSmallIcon(R.drawable.ic_stat).setColor(0xFFFF4FA3.toInt())
                    .setContentTitle(tr("{0} things waiting in Two Minds").replace("{0}", "${mine.size}")).setStyle(style)
                    .setGroup(GROUP).setGroupSummary(true).setAutoCancel(true).setContentIntent(pi).build())
            }
        } catch (_: SecurityException) { }
    }
    private const val SUMMARY = 999
}

/** "Remind me in 1 hour" on a notification */
class SnoozeReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        val id = i.getIntExtra("id", 0)
        NotificationManagerCompat.from(ctx).cancel(id)
        val data = androidx.work.Data.Builder().putInt("id", id).putString("title", i.getStringExtra("title")).putString("text", i.getStringExtra("text"))
            .putString("link", i.getStringExtra("link")).build()
        androidx.work.WorkManager.getInstance(ctx).enqueue(androidx.work.OneTimeWorkRequestBuilder<SnoozeWorker>()
            .setInitialDelay(1, java.util.concurrent.TimeUnit.HOURS).setInputData(data).build())
    }
}
class SnoozeWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val d = inputData
        Alerts.post(applicationContext, d.getInt("id", 0), d.getString("title") ?: return Result.success(), d.getString("text") ?: "", d.getString("link"))
        return Result.success()
    }
}

class InboxWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        if (Alerts.foreground || !Alerts.enabled(ctx)) return Result.success()
        val api = Api(ctx)
        if (!api.signedIn) return Result.success()
        return try {
            val game = Game(api)
            Alerts.notifyNew(ctx, game.inbox(), api.userId)
            try { Alerts.streakReminder(ctx, game) } catch (_: Exception) { }
            try { Alerts.coupleReminder(ctx, game) } catch (_: Exception) { }
            Result.success()
        } catch (_: Exception) { Result.retry() }
    }
}

class DailyWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val prefs = applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)
        if (!Alerts.enabled(applicationContext) || Alerts.quietNow(applicationContext)) return Result.success()
        if (prefs.getString("last_open", null) == java.time.LocalDate.now().toString()) return Result.success()
        Lang.init(applicationContext)
        Alerts.post(applicationContext, 7701, "Time for today's quiz", "One quick game keeps your streak alive", null)
        return Result.success()
    }
}
