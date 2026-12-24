package io.github.dante3750.twominds

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.dante3750.twominds.data.*
import io.github.dante3750.twominds.ui.Sfx
import io.github.dante3750.twominds.ui.THEMES
import io.github.dante3750.twominds.ui.themeFor
import io.github.dante3750.twominds.ui.Lang
import io.github.dante3750.twominds.screens.WHATS_NEW_ID
import kotlinx.coroutines.*

val VOLUMES = listOf(0.35f, 0.65f, 1f)

sealed class Route {
    data object Home : Route(); data object Topics : Route(); data object Friends : Route(); data object Me : Route()
    data object History : Route(); data object Couple : Route(); data object Suggest : Route(); data object Admin : Route()
    data object Settings : Route(); data object Blocked : Route(); data object AdminInbox : Route()
    data class TopicPage(val id: String) : Route()
    data class Play(val match: Match) : Route()
    data class Results(val id: String) : Route()
    data class Search(val topic: String) : Route()
    data class Lobby(val match: Match) : Route()
    data class Detail(val id: String) : Route()
    data class Player(val id: String) : Route()
    data class Chat(val id: String, val name: String) : Route()
    data class Challenge(val id: String) : Route()
    data class CoupleGame(val kind: String, val partner: String) : Route()
    data object Draw : Route()
    data class DrawGame(val id: String) : Route()
    data class LiveDraw(val id: String) : Route()
    data object Hum : Route()
    data class Words(val kind: String) : Route()
    data class PlayRoom(val id: String) : Route()
    data object Mind : Route()
    data object Privacy : Route()
    data object Rules : Route()
    data object FriendRequests : Route(); data object Streak : Route()
    data object Maths : Route(); data class MathsRun(val run: org.json.JSONObject) : Route()
    data object Solitaire : Route(); data object Saved : Route(); data object Cards : Route(); data class CardGame(val id: String) : Route()
    data class MindGame(val id: String) : Route()
    data class HumRecord(val friend: io.github.dante3750.twominds.data.Card) : Route()
    data class HumGuess(val id: Long) : Route()
    data object League : Route()
    data object Inbox : Route()
    val isTab get() = this is Home || this is Topics || this is Friends || this is Me
}

val MIXED = Topic("mixed", "Mixed Bag", "shuffle", "#9fb4ff", "all")
val DAILY = Topic("daily", "Daily Duel", "sun", "#ffc53d", "all")

/** Everything the screens share. Lives as long as the activity's process. */
class AppState(ctx: Context) {
    val app: Context = ctx.applicationContext
    val api = Api(app)
    val game = Game(api).also { it.cache = ctx.applicationContext.getSharedPreferences("cache", Context.MODE_PRIVATE) }
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val prefs = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)

    // settings
    /** "system" follows the phone's light/dark setting (the default); "light" or "dark" stick */
    var theme by mutableStateOf(prefs.getString("theme", null)?.let { if (it == "system") it else themeFor(it).id } ?: "system")
    var systemDark by mutableStateOf(false)
    var relaxed by mutableStateOf(prefs.getBoolean("relaxed", false))
    var bot by mutableStateOf(prefs.getInt("bot", 1))
    var sound by mutableStateOf(prefs.getBoolean("sound", true))
    var vibrate by mutableStateOf(prefs.getBoolean("vibrate", true))
    var notify by mutableStateOf(prefs.getBoolean("notify", true))
    var textSize by mutableStateOf(prefs.getInt("text_size", 0))          // 0 normal · 1 large · 2 larger
    var reduceMotion by mutableStateOf(prefs.getBoolean("reduce_motion", false))
    /** per-type notification switches and quiet hours (read by Alerts too) */
    val notifyTypes = androidx.compose.runtime.mutableStateMapOf<String, Boolean>().apply { Alerts.TYPES.forEach { put(it, prefs.getBoolean("n_$it", true)) } }
    var quiet by mutableStateOf(prefs.getBoolean("quiet", false))
    /** questions in the app's language (Hindi / Malayalam) where we have them */
    var qLang by mutableStateOf(prefs.getBoolean("q_lang", true))
    var cardBack by mutableStateOf(prefs.getString("card_back", "blue") ?: "blue")
    var bigCards by mutableStateOf(prefs.getBoolean("big_cards", false))
    var colorSafe by mutableStateOf(prefs.getBoolean("color_safe", false))
    var volume by mutableStateOf(prefs.getInt("volume", 2))              // 0 low · 1 medium · 2 high
    var remindHour by mutableStateOf(prefs.getInt("remind_hour", -1))    // -1 off
    var dataSaver by mutableStateOf(prefs.getBoolean("data_saver", false))
    /** how long to wait between checks for live updates; longer with data saver on */
    fun poll(ms: Long) = if (dataSaver) ms * 5 / 2 else ms
    var pinned by mutableStateOf(prefs.getStringSet("pinned", emptySet())!!.toSet())
    fun togglePin(id: String) { pinned = if (id in pinned) pinned - id else pinned + id; prefs.edit().putStringSet("pinned", pinned).apply() }
    /** tells the server which language this player wants questions in */
    fun syncLang() { prefs.edit().putBoolean("q_lang", qLang).apply(); if (profile != null) launch { game.setLang(if (qLang) Lang.lang else "en") } }
    val fontScale get() = when (textSize) { 1 -> 1.12f; 2 -> 1.25f; else -> 1f }
    val palette get() = (if (theme == "system") (if (systemDark) THEMES[1] else THEMES[0]) else themeFor(theme)).let { if (colorSafe) io.github.dante3750.twominds.ui.safeColors(it) else it }
    val timeMs get() = if (relaxed) 15000 else 10000
    fun saveSettings() {
        prefs.edit().putString("theme", theme).putBoolean("relaxed", relaxed).putInt("bot", bot).putBoolean("sound", sound).putBoolean("vibrate", vibrate).putBoolean("notify", notify)
            .putInt("text_size", textSize).putBoolean("reduce_motion", reduceMotion).putBoolean("quiet", quiet)
            .putString("card_back", cardBack).putBoolean("big_cards", bigCards).putBoolean("color_safe", colorSafe)
            .putInt("volume", volume).putInt("remind_hour", remindHour).putBoolean("data_saver", dataSaver)
            .apply { notifyTypes.forEach { (k, v) -> putBoolean("n_$k", v) } }.apply()
        Sfx.sound = sound; Sfx.vibrate = vibrate; Sfx.volume = VOLUMES[volume]
        Alerts.scheduleDaily(app, remindHour)
    }
    init { Sfx.sound = sound; Sfx.vibrate = vibrate; Sfx.volume = VOLUMES[volume]; prefs.edit().putString("last_open", java.time.LocalDate.now().toString()).apply(); io.github.dante3750.twominds.ui.Lang.init(ctx) }

    // session + data
    var signedIn by mutableStateOf(api.signedIn)
    var ready by mutableStateOf(false)
    var profile by mutableStateOf<Profile?>(null)
    var topics by mutableStateOf<List<Topic>>(emptyList())
    var counts by mutableStateOf<Map<String, Count>>(emptyMap())
    var inbox by mutableStateOf<Inbox?>(null)
    var invite by mutableStateOf<Match?>(null)
    /** a friend asking to draw live together */
    var roomInvite by mutableStateOf<io.github.dante3750.twominds.data.RoomInvite?>(null)
    /** drawing games where it's my move, and live-draw invites: part of the inbox */
    var playInvite by mutableStateOf<io.github.dante3750.twominds.data.PlayInvite?>(null)
    var playInvites by mutableStateOf<List<io.github.dante3750.twominds.data.PlayInvite>>(emptyList())
    private val seenPlays = mutableSetOf<String>()
    var mindWaiting by mutableStateOf<List<io.github.dante3750.twominds.data.MindGame>>(emptyList())
    var cardWaiting by mutableStateOf<List<org.json.JSONObject>>(emptyList())
    var mathWaiting by mutableStateOf<List<org.json.JSONObject>>(emptyList())
    var humWaiting by mutableStateOf<List<io.github.dante3750.twominds.data.HumWaiting>>(emptyList())
    var drawTurns by mutableStateOf<List<io.github.dante3750.twominds.data.DrawCard>>(emptyList())
    var roomInvites by mutableStateOf<List<io.github.dante3750.twominds.data.RoomInvite>>(emptyList())
    /** inbox items removed with Undo still pending, kept off screen meanwhile */
    val inboxHidden = mutableStateListOf<String>()
    /** inbox items you said no to (or dismissed): kept off the list for good, even if the server still lists them for a while */
    val inboxGone = mutableStateListOf<String>().apply { addAll(app.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE).getStringSet("inbox_gone", emptySet()).orEmpty()) }
    fun inboxGone(key: String, gone: Boolean) {
        if (gone) { if (key !in inboxGone) inboxGone.add(key) } else inboxGone.remove(key)
        app.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE).edit().putStringSet("inbox_gone", inboxGone.takeLast(300).toSet()).apply()
    }
    private val seenRooms = mutableSetOf<String>()
    /** server-side switches: minimum version, notice banner, features turned off */
    var config by mutableStateOf(AppConfig())
    fun on(feature: String) = feature !in config.off
    val mustUpdate get() = AppInfo.versionCode < config.minVersion
    val canUpdate get() = AppInfo.versionCode < config.latestVersion
    var updateDismissed by mutableStateOf(false)
    /** couldn't reach the server while loading (shows the offline screen instead of a broken one) */
    var offline by mutableStateOf(false)
    /** bumps when friend news arrives, so the Friends screen reloads at once */
    var friendsVersion by mutableStateOf(0)
    var showWhatsNew by mutableStateOf(false)
    private val seenInvites = HashSet<String>()
    val me get() = api.userId

    fun topic(id: String) = when (id) { "mixed" -> MIXED; "daily" -> DAILY; else -> topics.firstOrNull { it.id == id } ?: MIXED }
    val playable get() = topics.filter { (counts[it.id]?.total ?: 0) >= 7 }

    // navigation: tabs are roots, everything else stacks on top
    val stack = mutableStateListOf<Route>(Route.Home)
    val route get() = stack.last()
    /** how the last move happened, for the screen animation: push (slide in), pop (slide back) or tab (fade) */
    var navKind by mutableStateOf("tab")
    fun go(r: Route) { if (r.isTab) { navKind = "tab"; stack.clear(); stack.add(r) } else { navKind = "push"; stack.add(r) } }
    fun replace(r: Route) { navKind = "tab"; stack[stack.size - 1] = r }
    fun resetTo(r: Route) { navKind = if (stack.size > 1) "pop" else "tab"; stack.clear(); stack.add(r) }
    var backGuard: (() -> Boolean)? = null
    var sheet by mutableStateOf<(@Composable () -> Unit)?>(null)
    /** the first-run tour, shown once to a brand-new player */
    var tour by mutableStateOf(false)
    val favTopics get() = app.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE).getString("fav_topics", "")!!.split(",").filter { it.isNotBlank() }
    /** true when handled; false lets Android leave the app */
    fun back(): Boolean {
        if (sheet != null) { sheet = null; return true }
        backGuard?.let { if (it()) return true }
        if (stack.size > 1) { navKind = "pop"; stack.removeAt(stack.size - 1); return true }
        if (route != Route.Home) { resetTo(Route.Home); return true }
        return false
    }

    // "Removed · Undo": the change is only sent after a few seconds, so Undo really undoes it
    data class UndoBar(val text: String, val undo: () -> Unit)
    var undoBar by mutableStateOf<UndoBar?>(null)
    private var undoJob: Job? = null
    private var undoCommit: (suspend () -> Unit)? = null
    fun withUndo(text: String, onUndo: () -> Unit, commit: suspend () -> Unit) {
        // a new removal sends the previous one right away
        undoJob?.cancel(); undoCommit?.let { prev -> scope.launch { try { prev() } catch (_: Exception) { } } }
        undoCommit = commit
        undoBar = UndoBar(text) { undoJob?.cancel(); undoCommit = null; undoBar = null; onUndo() }
        undoJob = scope.launch {
            delay(4500)
            val c = undoCommit; undoCommit = null; undoBar = null
            if (c != null) try { c() } catch (e: Exception) { toast(e.message ?: "Something went wrong"); onUndo() }
        }
    }

    // toasts
    var toastText by mutableStateOf<String?>(null)
    private var toastJob: Job? = null
    fun toast(msg: String) { toastText = msg; toastJob?.cancel(); toastJob = scope.launch { delay(3500); toastText = null } }

    /** run a server call; failures become a toast */
    fun launch(block: suspend CoroutineScope.() -> Unit) = scope.launch { try { block() } catch (e: CancellationException) { throw e } catch (e: Exception) { toast(errorText(e)) } }
    /** what to tell the player: our own messages as they are, anything technical as a plain "try again" */
    fun errorText(e: Exception): String = if (e is io.github.dante3750.twominds.data.ApiException) (e.message ?: "Something went wrong") else "Something went wrong. Try again."

    suspend fun refreshProfile(): Profile? = try { game.me().also { profile = it; offline = false } } catch (e: ApiException) {
        if (e.code == "network") { if (profile == null) offline = true } else if (!api.signedIn) signedIn = false
        null
    }
    suspend fun refreshTopics() { try { topics = game.topics(); counts = game.counts() } catch (_: Exception) { } }
    suspend fun refreshInbox() {
        try {
            val ib = game.inbox(); inbox = ib
            // friend news while the app is open: say it on screen and refresh the friends list right away
            val (asked, accepted) = Alerts.friendNews(app, ib)
            accepted.firstOrNull()?.let { toast("${it.name} accepted your friend request 🎉") }
                ?: asked.firstOrNull()?.let { toast("${it.name} sent you a friend request") }
            if (asked.isNotEmpty() || accepted.isNotEmpty()) friendsVersion++
            Alerts.markSeen(app, ib)
            ib.invites.firstOrNull { it.id !in seenInvites }?.let { seenInvites.add(it.id); invite = it }
            if (on("draw")) try {
                val ri = game.roomInvites(); roomInvites = ri
                ri.firstOrNull { it.id !in seenRooms }?.let { seenRooms.add(it.id); roomInvite = it }
                drawTurns = game.drawList().filter { it.myTurn }
            } catch (_: Exception) { }
            if (on("hum")) try { humWaiting = game.humList().waiting } catch (_: Exception) { }
            if (on("words")) try {
                val pi = game.playInvites(); playInvites = pi
                pi.firstOrNull { it.id !in seenPlays }?.let { seenPlays.add(it.id); playInvite = it }
            } catch (_: Exception) { }
            if (on("mind")) try { mindWaiting = game.mindList().filter { it.state == "open" && !it.answered } } catch (_: Exception) { }
            if (on("cards")) try { cardWaiting = game.cardList().filter { it.optString("status") == "playing" && it.optBoolean("my_turn") } } catch (_: Exception) { }
            if (on("maths")) try {
                mathWaiting = game.mathList()?.optJSONArray("games")?.let { a -> (0 until a.length()).map { a.getJSONObject(it) } }.orEmpty().filter { it.optBoolean("my_turn") }
            } catch (_: Exception) { }
        } catch (_: Exception) { }
    }

    fun loadAll() = scope.launch {
        launch { try { config = game.config() } catch (_: Exception) { } }
        launch { CrashLog.sendPending(app, api) }
        if (!api.signedIn) { signedIn = false; ready = true; return@launch }
        // open straight away with what we had last time; fresh data replaces it a moment later
        if (profile == null) game.cachedMe()?.let { cached -> profile = cached; game.cachedTopics()?.let { topics = it }; ready = true }
        coroutineScope { launch { refreshProfile() }; launch { refreshTopics() }; launch { refreshInbox() } }
        ready = true
        checkWhatsNew()
        if (profile != null) {
            syncLang()
            Push.register(app)
            Alerts.onPushInApp = { scope.launch { refreshInbox() } }
        }
    }
    fun retry() { offline = false; ready = false; loadAll() }

    /** after an update, people who already played see what changed (new players don't need a changelog) */
    private fun checkWhatsNew() {
        val prof = profile ?: return
        if (prefs.getString("whats_new", null) == WHATS_NEW_ID) return
        prefs.edit().putString("whats_new", WHATS_NEW_ID).apply()
        if (prof.played > 0) showWhatsNew = true
    }
    fun onSignedIn() { signedIn = true; ready = false; resetTo(Route.Home); prefs.edit().putString("whats_new", WHATS_NEW_ID).apply(); loadAll() }
    fun signOut() {
        profile = null; signedIn = false; game.clearCache(); resetTo(Route.Home)
        scope.launch { Push.forget(app, api); api.signOut() }      // this phone stops getting that account's notifications
    }

    // inbox while the app is open (friend requests, live invites, challenge results)
    private var poller: Job? = null
    fun startPolling() { poller?.cancel(); poller = scope.launch { while (isActive) { delay(8000); if (signedIn && profile != null) refreshInbox() } } }
    fun stopPolling() { poller?.cancel() }

    // a challenge link that arrived before sign-in
    var pendingChallenge: String? = null
    var pendingCouple = false
    var pendingAdd: String? = null
    /** an "add me" link (https://…/two-minds/add/?c=CODE or twominds://add?c=CODE): new players claim it (both get the heart frame), others send a friend request */
    fun addFromLink(code: String) = launch {
        val p = profile ?: return@launch
        val fresh = !p.invited && try { java.time.Duration.between(io.github.dante3750.twominds.screens.parseTs(p.createdAt), java.time.Instant.now()).toDays() < 7 } catch (_: Exception) { false }
        val r = if (fresh) game.claimInvite(code).let { if (it == "ok") "accepted" else game.friendRequest(code) } else game.friendRequest(code)
        toast(mapOf("sent" to "Request sent", "accepted" to "You are friends now!", "already" to "Already friends", "pending" to "Request already sent", "self" to "That's your own link", "not_found" to "That link didn't match anyone")[r] ?: r)
        friendsVersion++; resetTo(Route.Friends)
    }
    var linkError by mutableStateOf<String?>(null)
    fun openLink(text: String?) {
        if (text == Alerts.COUPLE_LINK) { if (profile != null) go(Route.Couple) else pendingCouple = true; return }
        if (text == Alerts.FRIENDS_LINK) { if (profile != null) resetTo(Route.Friends); return }
        if (text != null && text.startsWith("twominds://chat")) {
            val u = android.net.Uri.parse(text); val id = u.getQueryParameter("u"); val n = u.getQueryParameter("n") ?: ""
            if (profile != null && id != null) { resetTo(Route.Friends); go(Route.Chat(id, n)) }; return
        }
        if (text == Alerts.DRAW_LINK) { if (profile != null) { resetTo(Route.Home); go(Route.Draw) }; return }
        if (text != null && text.startsWith(io.github.dante3750.twominds.data.LINK)) {
            launch {
                try { if (api.signInFromLink(text)) onSignedIn() } catch (e: ApiException) { linkError = e.message }
            }
            return
        }
        val add = text?.let { Regex("(?:/add/?|twominds://add/?)\\?c=([A-Za-z0-9]{4,16})").find(it)?.groupValues?.get(1) }
        if (add != null) { if (profile == null) pendingAdd = add else addFromLink(add); return }
        val id = text?.let { Regex("[?&#]m=([0-9a-fA-F-]{36})").find(it)?.groupValues?.get(1) } ?: return
        if (profile == null) pendingChallenge = id else go(Route.Challenge(id))
    }
}
