package io.github.dante3750.twominds.data

import org.json.JSONArray
import org.json.JSONObject

// ---------------------------------------------------------------- models (what the server sends)
data class Card(val id: String, val username: String, val name: String, val color: String, val frame: String?, val xp: Int,
                val league: Int = 0, val best: String? = null, val streak: Int = 0)
data class Player(val card: Card, val seat: Int, val state: String, val score: Int, val result: String?, val xpGained: Int)
/** A bot, or (replay = true) a real player's recorded game played back. */
data class BotInfo(val name: String, val level: Int, val lv: Int, val replay: Boolean = false, val xp: Int = 0,
                   val color: String? = null, val frame: String? = null, val username: String? = null)
data class Match(
    val id: String, val mode: String, val topic: String, val timeMs: Int, val status: String, val host: String,
    val practice: Boolean, val createdAt: String, val bot: BotInfo?, val players: List<Player>,
) {
    fun player(id: String?) = players.firstOrNull { it.card.id == id }
}
data class Round(val round: Int, val q: String, val options: List<String>, val timeMs: Int, val bonus: Boolean, val topic: String, val isNew: Boolean, val ghostMs: Int?)
data class Pick(val option: Int, val ms: Int, val points: Int, val user: String? = null)
data class Answer(val round: Int, val right: Int, val you: Pick, val total: Int, val opp: Pick?)
data class TopicStat(val xp: Int, val played: Int, val won: Int, val best: Int)
data class Profile(
    val card: Card, val code: String, val played: Int, val won: Int, val lost: Int, val drawn: Int, val correct: Int, val answered: Int,
    val bestScore: Int, val streakCur: Int, val streakBest: Int, val streakDay: String?, val seasonPts: Int, val badges: List<String>,
    val isAdmin: Boolean, val weekPoints: Int, val weekGames: Int, val topics: Map<String, TopicStat>,
    val guest: Boolean = false, val freezeReady: Boolean = true, val freezeUsed: String? = null, val invited: Boolean = false, val createdAt: String = "",
    val notesOff: Boolean = false,
)
data class Friend(val card: Card, val accepted: Boolean, val incoming: Boolean, val week: Int, val lastSeen: String)
data class Topic(val id: String, val name: String, val icon: String, val color: String, val category: String)
data class Count(val total: Int, val fresh: Int, val new: Int)
data class ChallengeResult(val match: String, val topic: String, val myScore: Int, val player: Card, val score: Int)
data class InboxNote(val id: Long, val from: Card, val body: String)
data class Inbox(val requests: Int, val invites: List<Match>, val challenges: List<Match>, val results: List<ChallengeResult>,
                 val notes: List<InboxNote> = emptyList(), val partnerWaiting: Boolean = false,
                 val requestFrom: List<Card> = emptyList(), val accepted: List<Card> = emptyList())
data class Prompt(val q: String, val options: List<String>)
data class Reveal(val mySelf: List<Int>, val myGuess: List<Int>, val theirSelf: List<Int>, val theirGuess: List<Int>)
data class CoupleDay(val prompts: List<Prompt>, val answered: Boolean, val partnerAnswered: Boolean, val reveal: Reveal?)
data class Note(val id: Long, val mine: Boolean, val body: String, val at: String)
data class Couple(val partner: Card?, val picked: Card?, val pickedMe: List<Card>, val streak: Int, val best: Int, val days: Int,
                  val matched: Int, val asked: Int, val today: CoupleDay?, val notes: List<Note>)
data class BoardRow(val card: Card, val points: Int, val games: Int, val best: Int, val me: Boolean)
data class DetailPick(val choice: Int, val text: String?, val points: Int)
data class DetailRound(val round: Int, val q: String, val a: String, val picks: Map<String, DetailPick>, val bot: DetailPick?)
// Draw & Guess
data class DrawLast(val result: String, val byMe: Boolean, val word: String, val tries: Int)
data class DrawCard(val id: String, val friend: Card, val state: String, val streak: Int, val best: Int, val turns: Int, val myTurn: Boolean, val iDraw: Boolean, val last: DrawLast?)
data class DrawWord(val id: Int, val level: Int, val word: String)
/** one pen stroke on a 1000 x 1000 board: colour, width, and x,y pairs */
data class Stroke(val color: String, val width: Int, val pts: List<Int>)
data class DrawTurn(val id: Long, val strokes: List<Stroke>, val tiles: List<String>, val size: Int, val level: Int, val tries: Int, val from: Card, val game: DrawCard)
data class DrawGuess(val right: Boolean, val tries: Int, val word: String?, val xp: Int, val game: DrawCard?)
fun drawCard(o: JSONObject) = DrawCard(o.getString("id"), card(o.getJSONObject("friend")), o.optString("state"), o.optInt("streak"), o.optInt("best"), o.optInt("turns"),
    o.optBoolean("my_turn"), o.optBoolean("i_draw"),
    o.optJSONObject("last")?.let { DrawLast(it.optString("result"), it.optBoolean("by_me"), it.optString("word"), it.optInt("tries")) })
fun strokesToJson(list: List<Stroke>) = JSONArray().apply { list.forEach { st -> put(JSONObject().put("c", st.color).put("w", st.width).put("p", JSONArray(st.pts))) } }
fun strokesOf(a: JSONArray?) = a.list { o -> val p = o.optJSONArray("p"); Stroke(o.optString("c", "#1F1B16"), o.optInt("w", 10), if (p == null) emptyList() else (0 until p.length()).map { p.optInt(it) }) }

// leagues, reactions, recap
data class LeagueRow(val card: Card, val points: Int, val me: Boolean)
data class League(val joined: Boolean, val tier: Int, val ends: String, val up: Int, val down: Int, val rows: List<LeagueRow>)
data class Recap(val year: Int, val partner: Card, val games: Int, val myWins: Int, val theirWins: Int, val draws: Int, val topTopic: String?, val days: Int,
                 val streakBest: Int, val matchPct: Int, val notesMe: Int, val notesThem: Int, val drawings: Int)
/** the seven leagues, bottom to top */
val LEAGUES = listOf("Pebble" to "#9AA4AE", "Pearl" to "#C9B8A6", "Jade" to "#00A67E", "Sapphire" to "#1D6FF0", "Ruby" to "#E0245E", "Amethyst" to "#7856FF", "Obsidian" to "#0F1419")

// live Draw & Guess
data class RoomChat(val id: Long, val mine: Boolean, val body: String?, val right: Boolean)
data class Room(val id: String, val state: String, val round: Int, val iDraw: Boolean, val friend: Card, val mePts: Int, val friendPts: Int, val leftMs: Int?,
                val word: String?, val size: Int, val level: Int, val solvedMs: Int?, val friendHere: Boolean, val chat: List<RoomChat>, val strokes: List<Stroke>?,
                val hint: List<String> = emptyList())
data class RoomInvite(val id: String, val from: Card)
fun room(o: JSONObject) = Room(o.getString("id"), o.optString("state"), o.optInt("round"), o.optBoolean("i_draw"), card(o.getJSONObject("friend")),
    o.optInt("me_pts"), o.optInt("friend_pts"), if (o.isNull("left_ms")) null else o.optInt("left_ms"), o.str("word"), o.optInt("size"), o.optInt("level"),
    if (o.isNull("solved_ms")) null else o.optInt("solved_ms"), o.optBoolean("friend_here"),
    o.optJSONArray("chat").list { RoomChat(it.optLong("id"), it.optBoolean("mine"), it.str("body"), it.optBoolean("right")) },
    if (o.has("strokes")) strokesOf(o.optJSONArray("strokes")) else null,
    o.optJSONArray("hint").let { a -> if (a == null) emptyList() else (0 until a.length()).map { a.optString(it) } })

data class Submission(val id: Long, val topic: String, val q: String, val a: String, val w: List<String>, val by: Card)

private fun JSONObject.str(k: String): String? = if (isNull(k)) null else optString(k)
private fun <T> JSONArray?.list(f: (JSONObject) -> T): List<T> = if (this == null) emptyList() else (0 until length()).map { f(getJSONObject(it)) }
private fun JSONArray?.strings(): List<String> = if (this == null) emptyList() else (0 until length()).map { getString(it) }

data class PlayMove(val id: Long, val mine: Boolean, val body: String?, val ok: Boolean)
data class PlayRoom(val id: String, val kind: String, val state: String, val friend: Card, val myTurn: Boolean, val leftMs: Int?, val turns: Int,
                    val myLives: Int, val theirLives: Int, val won: Boolean?, val friendHere: Boolean, val need: String?, val moves: List<PlayMove>)
data class PlayInvite(val id: String, val kind: String, val from: Card)
fun playRoom(o: JSONObject) = PlayRoom(o.getString("id"), o.optString("kind"), o.optString("state"), card(o.getJSONObject("friend")), o.optBoolean("my_turn"),
    if (o.isNull("left_ms")) null else o.optInt("left_ms"), o.optInt("turns"), o.optInt("my_lives"), o.optInt("their_lives"),
    if (o.isNull("won")) null else o.optBoolean("won"), o.optBoolean("friend_here"), o.optString("need").takeIf { !o.isNull("need") && it.isNotBlank() },
    o.optJSONArray("moves").list { PlayMove(it.getLong("id"), it.optBoolean("mine"), if (it.isNull("body")) null else it.optString("body"), it.optBoolean("ok", true)) })
data class MindGame(val id: String, val state: String, val friend: Card, val matched: Int, val hits: List<Int>, val answered: Boolean, val theyAnswered: Boolean,
                    val prompts: List<String>, val mine: List<String>?, val theirs: List<String>?)
private fun strs(a: JSONArray?) = a?.let { x -> (0 until x.length()).map { x.optString(it) } }
fun mindGame(o: JSONObject) = MindGame(o.getString("id"), o.optString("state"), card(o.getJSONObject("friend")), o.optInt("matched"),
    o.optJSONArray("hits")?.let { a -> (0 until a.length()).map { a.optInt(it) } } ?: emptyList(), o.optBoolean("answered"), o.optBoolean("they_answered"),
    strs(o.optJSONArray("prompts")) ?: emptyList(), strs(o.optJSONArray("mine")), strs(o.optJSONArray("theirs")))
data class HumSong(val id: Int, val title: String, val film: String, val level: Int)
data class HumWaiting(val id: Long, val from: Card, val ms: Int, val at: String)
data class HumSent(val id: Long, val to: Card, val title: String, val state: String, val at: String)
data class HumScore(val friend: Card, val mine: Int, val theirs: Int)
data class HumList(val waiting: List<HumWaiting>, val sent: List<HumSent>, val score: List<HumScore>)
data class HumTurn(val id: Long, val from: Card, val audio: String?, val ms: Int, val state: String, val choices: List<HumSong>)
data class HumResult(val right: Boolean, val title: String, val film: String)
data class FeedItem(val who: Card, val topic: String, val mode: String, val kind: String, val score: Int, val at: String)
fun card(o: JSONObject) = Card(o.getString("id"), o.optString("username"), o.optString("name"), o.optString("color", "#ff6b5a"), o.str("frame"), o.optInt("xp"),
    o.optInt("league", o.optInt("league_tier", 0)), o.str("best") ?: o.str("best_badge"), o.optInt("streak"))
fun match(o: JSONObject) = Match(
    o.getString("id"), o.getString("mode"), o.getString("topic"), o.optInt("time_ms", 10000), o.getString("status"), o.getString("host"),
    o.optBoolean("practice"), o.optString("created_at"),
    o.optJSONObject("bot")?.let { BotInfo(it.getString("name"), it.optInt("level"), it.optInt("lv"), it.optBoolean("replay"), it.optInt("xp"),
        it.optString("color").ifBlank { null }, it.optString("frame").ifBlank { null }, it.optString("username").ifBlank { null }) },
    o.optJSONArray("players").list { Player(card(it), it.optInt("seat"), it.optString("state"), it.optInt("score"), it.str("result"), it.optInt("xp_gained")) },
)
private fun pick(o: JSONObject?) = o?.let { Pick(it.optInt("option", -1), it.optInt("ms"), it.optInt("points"), it.str("user")) }

/** Typed calls to the game's server functions. */
class Game(val api: Api) {
    /** the last profile and topic list we loaded, so the app can open straight away next time */
    var cache: android.content.SharedPreferences? = null
    fun cachedMe(): Profile? = try { cache?.getString("me", null)?.let { parseMe(JSONObject(it)) } } catch (_: Exception) { null }
    fun cachedTopics(): List<Topic>? = try { cache?.getString("topics", null)?.let { parseTopics(JSONArray(it)) } } catch (_: Exception) { null }
    fun clearCache() { cache?.edit()?.clear()?.apply() }
    private fun parseTopics(a: JSONArray): List<Topic> = a.list { Topic(it.getString("id"), it.getString("name"), it.getString("icon"), io.github.dante3750.twominds.ui.ACCENT_HEX, it.getString("category")) }
    private fun args(vararg p: Pair<String, Any?>) = JSONObject().apply { p.forEach { (k, v) -> put(k, v ?: JSONObject.NULL) } }

    suspend fun topics(): List<Topic> { val a = api.select("topics?select=*&order=position"); cache?.edit()?.putString("topics", a.toString())?.apply(); return parseTopics(a) }
    suspend fun counts(): Map<String, Count> {
        val o = api.rpc("topic_counts") as? JSONObject ?: return emptyMap()
        return o.keys().asSequence().associateWith { k -> o.getJSONObject(k).let { Count(it.optInt("total"), it.optInt("fresh"), it.optInt("new")) } }
    }
    suspend fun createProfile(username: String, name: String, color: String) { api.rpc("create_profile", args("p_username" to username, "p_name" to name, "p_color" to color)) }
    suspend fun updateProfile(name: String? = null, color: String? = null, frame: String? = null) { api.rpc("update_profile", args("p_name" to name, "p_color" to color, "p_frame" to frame)) }
    suspend fun me(): Profile? {
        val o = api.rpc("my_profile") as? JSONObject ?: return null
        cache?.edit()?.putString("me", o.toString())?.apply()
        return parseMe(o)
    }
    private fun parseMe(o: JSONObject): Profile {
        val t = o.optJSONObject("topics") ?: JSONObject()
        return Profile(
            card(o), o.optString("code"), o.optInt("played"), o.optInt("won"), o.optInt("lost"), o.optInt("drawn"), o.optInt("correct"), o.optInt("answered"),
            o.optInt("best_score"), o.optInt("streak_cur"), o.optInt("streak_best"), o.str("streak_day"), o.optInt("season_pts"), o.optJSONArray("badges").strings(),
            o.optBoolean("is_admin"), o.optJSONObject("week")?.optInt("points") ?: 0, o.optJSONObject("week")?.optInt("games") ?: 0,
            t.keys().asSequence().associateWith { k -> t.getJSONObject(k).let { TopicStat(it.optInt("xp"), it.optInt("played"), it.optInt("won"), it.optInt("best")) } },
            o.optBoolean("guest"), o.optBoolean("freeze_ready", true), o.str("freeze_used"), !o.isNull("invited_by") && o.has("invited_by"), o.optString("created_at"),
            o.optBoolean("notes_off"),
        )
    }
    suspend fun friends(): List<Friend> = (api.rpc("friends_list") as? JSONArray).list { Friend(card(it), it.optString("status") == "accepted", it.optBoolean("incoming"), it.optInt("week"), it.optString("last_seen")) }
    suspend fun friendRequest(who: String): String = api.rpc("friend_request", args("p_who" to who)) as? String ?: "sent"
    suspend fun friendRespond(id: String, accept: Boolean) { api.rpc("friend_respond", args("p_other" to id, "p_accept" to accept)) }
    suspend fun friendRemove(id: String) { api.rpc("friend_remove", args("p_other" to id)) }
    suspend fun msgSend(to: String, body: String): JSONObject = api.rpc("msg_send", args("p_to" to to, "p_body" to body)) as JSONObject
    suspend fun msgThread(other: String): List<JSONObject> = (api.rpc("msg_thread", args("p_other" to other)) as? JSONArray).list { it }
    suspend fun msgUnread(): Map<String, Int> = (api.rpc("msg_unread") as? JSONObject)?.let { o -> o.keys().asSequence().associateWith { o.optInt(it) } } ?: emptyMap()
    suspend fun suggestedFriends(): List<Card> = (api.rpc("suggested_friends") as? JSONArray).list { card(it) }

    suspend fun startMatch(mode: String, topic: String, opponent: String? = null, bot: Int = 1, timeMs: Int = 10000, rematch: String? = null) =
        match(api.rpc("start_match", args("p_mode" to mode, "p_topic" to topic, "p_opponent" to opponent, "p_bot_level" to bot, "p_time_ms" to timeMs, "p_rematch" to rematch)) as JSONObject)
    suspend fun join(id: String) = match(api.rpc("join_match", args("p_match" to id)) as JSONObject)
    suspend fun leave(id: String) { api.rpc("leave_match", args("p_match" to id)) }
    suspend fun get(id: String) = match(api.rpc("get_match", args("p_match" to id)) as JSONObject)
    suspend fun round(id: String, r: Int): Round {
        val o = api.rpc("get_round", args("p_match" to id, "p_round" to r)) as JSONObject
        return Round(o.getInt("round"), o.getString("q"), o.getJSONArray("options").strings(), o.optInt("time_ms", 10000), o.optBoolean("bonus"), o.optString("topic"), o.optBoolean("new"), if (o.isNull("ghost_ms")) null else o.optInt("ghost_ms"))
    }
    suspend fun answer(id: String, r: Int, option: Int, ms: Int): Answer {
        val o = api.rpc("submit_answer", args("p_match" to id, "p_round" to r, "p_option" to option, "p_ms" to ms)) as JSONObject
        val y = o.getJSONObject("you")
        return Answer(o.getInt("round"), o.getInt("right"), Pick(y.optInt("option", -1), y.optInt("ms"), y.optInt("points")), y.optInt("total"), pick(o.optJSONObject("opp")))
    }
    suspend fun roundResult(id: String, r: Int): Pick? = pick(api.rpc("round_result", args("p_match" to id, "p_round" to r)) as? JSONObject)
    suspend fun oppAnswered(id: String, r: Int): Boolean = api.rpc("opp_answered", args("p_match" to id, "p_round" to r)) == true
    suspend fun finish(id: String, quit: Boolean = false) = match(api.rpc("finish_match", args("p_match" to id, "p_quit" to quit)) as JSONObject)
    suspend fun quick(topic: String, timeMs: Int): Match? = (api.rpc("quick_match", args("p_topic" to topic, "p_time_ms" to timeMs)) as? JSONObject)?.let { match(it) }
    suspend fun cancelQuick() { api.rpc("cancel_quick") }
    /** A real player's recorded game on this topic, or null if there isn't one yet. */
    suspend fun replay(topic: String, timeMs: Int): Match? = (api.rpc("replay_match", args("p_topic" to topic, "p_time_ms" to timeMs)) as? JSONObject)?.let { match(it) }
    suspend fun history(): List<Match> = (api.rpc("my_history", args("p_limit" to 40, "p_before" to null)) as? JSONArray).list { match(it) }
    suspend fun h2h(other: String): Triple<Int, Int, Int> { val o = api.rpc("head_to_head", args("p_other" to other)) as JSONObject; return Triple(o.optInt("w"), o.optInt("l"), o.optInt("d")) }
    suspend fun inbox(): Inbox {
        val o = api.rpc("my_inbox") as JSONObject
        return Inbox(o.optInt("requests"), o.optJSONArray("invites").list { match(it) }, o.optJSONArray("challenges").list { match(it) },
            o.optJSONArray("results").list { ChallengeResult(it.getString("match"), it.optString("topic"), it.optInt("my_score"), card(it.getJSONObject("player")), it.optInt("score")) },
            o.optJSONArray("notes").list { InboxNote(it.optLong("id"), card(it.getJSONObject("from")), it.optString("body")) },
            o.optBoolean("partner_waiting"),
            o.optJSONArray("request_from").list { card(it) }, o.optJSONArray("accepted").list { card(it) })
    }

    // ---------- couple
    private fun ints(a: JSONArray?) = if (a == null) emptyList() else (0 until a.length()).map { a.optInt(it) }
    private fun couple(o: JSONObject) = Couple(
        o.optJSONObject("partner")?.let { card(it) }, o.optJSONObject("picked")?.let { card(it) }, o.optJSONArray("picked_me").list { card(it) },
        o.optInt("streak"), o.optInt("best"), o.optInt("days"), o.optInt("matched"), o.optInt("asked"),
        o.optJSONObject("today")?.let { t ->
            CoupleDay(t.optJSONArray("prompts").list { Prompt(it.optString("q"), it.optJSONArray("o").strings()) }, t.optBoolean("answered"), t.optBoolean("partner_answered"),
                t.optJSONObject("reveal")?.let { r -> Reveal(ints(r.optJSONArray("my_self")), ints(r.optJSONArray("my_guess")), ints(r.optJSONArray("their_self")), ints(r.optJSONArray("their_guess"))) })
        },
        o.optJSONArray("notes").list { Note(it.optLong("id"), it.optBoolean("mine"), it.optString("body"), it.optString("at")) })
    suspend fun couple(): Couple = couple(api.rpc("my_couple") as JSONObject)
    suspend fun setPartner(id: String?): Couple = couple(api.rpc("set_partner", args("p_user" to id)) as JSONObject)
    suspend fun coupleAnswer(self: List<Int>, guess: List<Int>): Couple =
        couple(api.rpc("couple_answer", args("p_self" to JSONArray(self), "p_guess" to JSONArray(guess))) as JSONObject)
    suspend fun sendNote(body: String, match: String? = null): Couple = couple(api.rpc("send_note", args("p_body" to body, "p_match" to match)) as JSONObject)
    suspend fun readNotes() { api.rpc("read_notes") }
    suspend fun deleteAccount() { api.rpc("delete_account") }
    suspend fun weekly(scope: String): List<BoardRow> = (api.rpc("weekly_board", args("p_scope" to scope)) as? JSONArray).list { BoardRow(card(it), it.optInt("points"), it.optInt("games"), 0, it.optBoolean("me")) }
    suspend fun topicBoard(topic: String, scope: String): List<BoardRow> = (api.rpc("topic_board", args("p_topic" to topic, "p_scope" to scope)) as? JSONArray).list { BoardRow(card(it), it.optInt("xp"), it.optInt("played"), it.optInt("best"), it.optBoolean("me")) }
    suspend fun detail(id: String): Pair<Match, List<DetailRound>> {
        val o = api.rpc("match_detail", args("p_match" to id)) as JSONObject
        val rounds = o.optJSONArray("rounds").list { r ->
            val p = r.optJSONObject("picks") ?: JSONObject()
            DetailRound(r.optInt("round"), r.optString("q"), r.optString("a"),
                p.keys().asSequence().associateWith { k -> p.getJSONObject(k).let { DetailPick(it.optInt("choice", -1), it.str("text"), it.optInt("points")) } },
                r.optJSONObject("bot")?.let { DetailPick(it.optInt("choice", -1), it.str("text"), it.optInt("points")) })
        }
        return match(o) to rounds
    }
    suspend fun profileOf(id: String): JSONObject? = api.select("profiles?id=eq.$id&select=id,username,name,color,frame,xp,played,won,lost,drawn,best_score,streak_best,badges,created_at,league_tier,best_badge").optJSONObject(0)
    suspend fun suggest(topic: String, q: String, a: String, w: List<String>) { api.rpc("suggest_question", args("p_topic" to topic, "p_q" to q, "p_a" to a, "p_w" to JSONArray(w))) }
    suspend fun reviewQueue(): List<Submission> = (api.rpc("review_queue") as? JSONArray).list { Submission(it.getLong("id"), it.optString("topic_id"), it.optString("q"), it.optString("a"), it.optJSONArray("w").strings(), card(it.getJSONObject("by"))) }
    suspend fun review(id: Long, approve: Boolean) { api.rpc("review_submission", args("p_id" to id, "p_approve" to approve)) }
    suspend fun report(match: String, round: Int, reason: String) { api.rpc("report_question", args("p_match" to match, "p_round" to round, "p_reason" to reason)) }

    // ---------------------------------------------------------------- app health and safety
    suspend fun drawList(): List<DrawCard> = (api.rpc("draw_list") as? JSONArray).list { drawCard(it) }
    suspend fun drawOpen(friend: String): DrawCard = drawCard(api.rpc("draw_open", args("p_friend" to friend)) as JSONObject)
    suspend fun drawOffer(game: String): List<DrawWord> = (api.rpc("draw_offer", args("p_game" to game)) as? JSONArray).list { DrawWord(it.getInt("id"), it.optInt("level"), it.optString("word")) }
    suspend fun drawSend(game: String, word: Int, strokes: List<Stroke>): DrawCard =
        drawCard(api.rpc("draw_send", args("p_game" to game, "p_word" to word, "p_strokes" to strokesToJson(strokes))) as JSONObject)
    suspend fun drawTurn(game: String): DrawTurn {
        val o = api.rpc("draw_turn", args("p_game" to game)) as JSONObject
        return DrawTurn(o.optLong("turn"), strokesOf(o.optJSONArray("strokes")), o.optJSONArray("tiles").strings(), o.optInt("size"), o.optInt("level"), o.optInt("tries"),
            card(o.getJSONObject("from")), drawCard(o.getJSONObject("game")))
    }
    suspend fun drawGuess(game: String, guess: String): DrawGuess {
        val o = api.rpc("draw_guess", args("p_game" to game, "p_guess" to guess)) as JSONObject
        return DrawGuess(o.optBoolean("right"), o.optInt("tries"), o.str("word"), o.optInt("xp"), o.optJSONObject("game")?.let { drawCard(it) })
    }
    suspend fun drawPass(game: String): Pair<String, DrawCard> { val o = api.rpc("draw_pass", args("p_game" to game)) as JSONObject; return o.optString("word") to drawCard(o.getJSONObject("game")) }
    suspend fun drawReport(game: String, block: Boolean): DrawCard = drawCard(api.rpc("draw_report", args("p_game" to game, "p_block" to block)) as JSONObject)

    suspend fun roomInvite(friend: String) = room(api.rpc("room_invite", args("p_friend" to friend)) as JSONObject)
    suspend fun roomInvites(): List<RoomInvite> = (api.rpc("room_invites") as? JSONArray).list { RoomInvite(it.getString("id"), card(it.getJSONObject("from"))) }
    suspend fun roomJoin(id: String) = room(api.rpc("room_join", args("p_room" to id)) as JSONObject)
    suspend fun roomState(id: String) = room(api.rpc("room_state", args("p_room" to id)) as JSONObject)
    suspend fun roomOffer(id: String): List<DrawWord> = (api.rpc("room_offer", args("p_room" to id)) as? JSONArray).list { DrawWord(it.getInt("id"), it.optInt("level"), it.optString("word")) }
    suspend fun roomPick(id: String, word: Int) = room(api.rpc("room_pick", args("p_room" to id, "p_word" to word)) as JSONObject)
    suspend fun roomStrokes(id: String, strokes: List<Stroke>) { api.rpc("room_strokes", args("p_room" to id, "p_strokes" to strokesToJson(strokes))) }
    suspend fun roomGuess(id: String, text: String) = room(api.rpc("room_guess", args("p_room" to id, "p_text" to text)) as JSONObject)
    suspend fun roomNext(id: String) = room(api.rpc("room_next", args("p_room" to id)) as JSONObject)
    suspend fun roomLeave(id: String) { api.rpc("room_leave", args("p_room" to id)) }
    suspend fun roomDecline(id: String) { api.rpc("room_decline", args("p_room" to id)) }
    suspend fun drawEnd(game: String) { api.rpc("draw_end", args("p_game" to game)) }

    suspend fun league(): League {
        val o = api.rpc("league") as JSONObject
        return League(o.optBoolean("joined"), o.optInt("tier"), o.optString("ends"), o.optInt("up"), o.optInt("down"),
            o.optJSONArray("rows").list { LeagueRow(card(it.getJSONObject("player")), it.optInt("points"), it.optBoolean("me")) })
    }
    suspend fun react(match: String, emoji: String) { api.rpc("react", args("p_match" to match, "p_emoji" to emoji)) }
    /** reactions from the other player after [after]: (id, emoji) */
    suspend fun reactions(match: String, after: Long): List<Pair<Long, String>> =
        (api.rpc("reactions", args("p_match" to match, "p_after" to after)) as? JSONArray).list { it.getLong("id") to it.optString("emoji") }
    suspend fun recap(): Recap? {
        val o = api.rpc("couple_recap", args("p_year" to null)) as? JSONObject ?: return null
        return Recap(o.optInt("year"), card(o.getJSONObject("partner")), o.optInt("games"), o.optInt("my_wins"), o.optInt("their_wins"), o.optInt("draws"),
            o.str("top_topic"), o.optInt("days"), o.optInt("streak_best"), o.optInt("match_pct"), o.optInt("notes_me"), o.optInt("notes_them"), o.optInt("drawings"))
    }
    /** where my Daily Duel score ranks today: (rank, of) */
    suspend fun dailyRank(match: String): Pair<Int, Int>? = (api.rpc("daily_rank", args("p_match" to match)) as? JSONObject)?.let { it.optInt("rank") to it.optInt("of") }
    suspend fun claimInvite(code: String): String = api.rpc("claim_invite", args("p_code" to code)) as? String ?: ""

    /** the 50-50: positions (0..3) of the two wrong answers to hide */
    suspend fun fifty(match: String, round: Int): List<Int> {
        val o = api.rpc("use_fifty", args("p_match" to match, "p_round" to round)) as JSONObject
        val a = o.getJSONArray("hide"); return (0 until a.length()).map { a.getInt(it) }
    }
    /** a one-line fact about the round just answered, in my language (null when there isn't one) */
    suspend fun fact(match: String, round: Int): String? = (api.rpc("round_fact", args("p_match" to match, "p_round" to round)) as? String)?.takeIf { it.isNotBlank() }
    suspend fun setLang(lang: String) { api.rpc("set_lang", args("p_lang" to lang)) }
    suspend fun config(): AppConfig = AppConfig.from(api.rpc("get_config") as? JSONObject)
    suspend fun sendFeedback(kind: String, body: String) {
        api.rpc("send_feedback", args("p_kind" to kind, "p_body" to body, "p_version" to "${AppInfo.versionName} (${AppInfo.versionCode})", "p_device" to "${AppInfo.device} · Android ${AppInfo.android}"))
    }
    suspend fun block(user: String) { api.rpc("block_player", args("p_user" to user)) }
    suspend fun unblock(user: String) { api.rpc("unblock_player", args("p_user" to user)) }
    // saying no
    suspend fun mute(user: String, on: Boolean) { api.rpc("mute_player", args("p_user" to user, "p_on" to on)) }
    suspend fun friendFeed(): List<FeedItem> = (api.rpc("friend_feed") as? JSONArray).list {
        FeedItem(card(it.getJSONObject("who")), it.optString("topic"), it.optString("mode"), it.optString("kind"), it.optInt("score"), it.optString("at"))
    }
    /** ok · too_soon · taken · invalid */
    suspend fun changeUsername(name: String): String = api.rpc("change_username", args("p_username" to name)) as? String ?: ""
    suspend fun exportData(): String = (api.rpc("export_my_data") as? JSONObject)?.toString(2) ?: "{}"
    suspend fun setAnniversary(day: String?) { api.rpc("set_anniversary", args("p_day" to day)) }
    suspend fun myAnniversary(): String? = api.rpc("my_anniversary").let { if (it is String && it.isNotBlank()) it else null }
    suspend fun setDrawPack(pack: String) { api.rpc("set_draw_pack", args("p_pack" to pack)) }
    // 2.5: daily goal, your week, events, people you may know, feedback with a screenshot
    suspend fun myDay(): JSONObject? = api.rpc("my_day") as? JSONObject
    suspend fun myWrapped(): JSONObject? = api.rpc("my_wrapped") as? JSONObject
    suspend fun currentEvent(): JSONObject? = api.rpc("current_event") as? JSONObject
    // card games
    suspend fun cardNew(kind: String, friends: List<String>): JSONObject = api.rpc("card_new", args("p_kind" to kind, "p_friends" to JSONArray(friends))) as JSONObject
    suspend fun cardState(id: String): JSONObject? = api.rpc("card_state", args("p_id" to id)) as? JSONObject
    suspend fun cardMove(id: String, move: JSONObject): JSONObject = api.rpc("card_move", args("p_id" to id, "p_move" to move)) as JSONObject
    suspend fun cardTick(id: String): JSONObject? = api.rpc("card_tick", args("p_id" to id)) as? JSONObject
    suspend fun cardLeave(id: String) { api.rpc("card_leave", args("p_id" to id)) }
    suspend fun cardReact(id: String, emoji: String): String = api.rpc("card_react", args("p_id" to id, "p_emoji" to emoji)) as? String ?: ""
    suspend fun cardReacts(id: String, after: Long): List<JSONObject> = (api.rpc("card_reacts", args("p_id" to id, "p_after" to after)) as? JSONArray).list { it }
    suspend fun cardNudge(id: String): String = api.rpc("card_nudge", args("p_id" to id)) as? String ?: ""
    suspend fun cardList(): List<JSONObject> = (api.rpc("card_list") as? JSONArray).list { it }
    // Speed Maths
    suspend fun mathStart(friend: String?): JSONObject = api.rpc("math_start", args("p_friend" to friend)) as JSONObject
    suspend fun mathPlay(id: String): JSONObject = api.rpc("math_play", args("p_id" to id)) as JSONObject
    suspend fun mathFinish(id: String, answers: List<Int?>): JSONObject = api.rpc("math_finish", args("p_id" to id, "p_answers" to JSONArray(answers.map { it ?: JSONObject.NULL }))) as JSONObject
    suspend fun mathList(): JSONObject? = api.rpc("math_list") as? JSONObject
    suspend fun mathRemove(id: String) { api.rpc("math_remove", args("p_id" to id)) }
    // 2.6
    suspend fun buyFreeze(): JSONObject? = api.rpc("buy_freeze") as? JSONObject
    suspend fun myFrames(): JSONObject? = api.rpc("my_frames") as? JSONObject
    suspend fun recentFriends(): List<String> = (api.rpc("recent_friends") as? JSONArray).strings()
    suspend fun seasonResult(): JSONObject? = api.rpc("my_season_result") as? JSONObject
    suspend fun seasonResultSeen(season: String) { api.rpc("season_result_seen", args("p_season" to season)) }
    suspend fun dailyQuestion(): JSONObject? = api.rpc("daily_question") as? JSONObject
    suspend fun answerDailyQuestion(a: String): JSONObject? = api.rpc("answer_daily_question", args("p_answer" to a)) as? JSONObject
    suspend fun tournament(): JSONObject? = api.rpc("tournament") as? JSONObject
    suspend fun announcements(): List<JSONObject> = (api.rpc("announcements_now") as? JSONArray).list { it }
    suspend fun friendSuggestions(): List<Pair<Card, String>> = (api.rpc("friend_suggestions") as? JSONArray).list {
        card(it.getJSONObject("card")) to (if (it.optBoolean("recent")) "played" else "mutual:${it.optInt("mutual")}")
    }
    suspend fun sendFeedbackShot(kind: String, body: String, shot: String?) {
        api.rpc("send_feedback_shot", args("p_kind" to kind, "p_body" to body, "p_version" to "${AppInfo.versionName} (${AppInfo.versionCode})",
            "p_device" to "${AppInfo.device} · Android ${AppInfo.android}", "p_shot" to shot))
    }
    suspend fun adminHardQuestions(): JSONArray = api.rpc("admin_hard_questions") as? JSONArray ?: JSONArray()

    // profile tabs
    suspend fun profileGames(id: String): JSONObject? = api.rpc("profile_games", args("p_user" to id)) as? JSONObject
    suspend fun setShowcase(badges: List<String>) { api.rpc("set_showcase", args("p_badges" to JSONArray(badges))) }

    // live word games: word chain and one-line story
    suspend fun playInvite(friend: String, kind: String): PlayRoom = playRoom(api.rpc("play_invite", args("p_friend" to friend, "p_kind" to kind)) as JSONObject)
    suspend fun playInvites(): List<PlayInvite> = (api.rpc("play_invites") as? JSONArray).list { PlayInvite(it.getString("id"), it.optString("kind"), card(it.getJSONObject("from"))) }
    suspend fun playJoin(id: String): PlayRoom = playRoom(api.rpc("play_join", args("p_room" to id)) as JSONObject)
    suspend fun playDecline(id: String) { api.rpc("play_decline", args("p_room" to id)) }
    suspend fun playLeave(id: String) { api.rpc("play_leave", args("p_room" to id)) }
    suspend fun playState(id: String): PlayRoom = playRoom(api.rpc("play_state", args("p_room" to id)) as JSONObject)
    suspend fun playMove(id: String, text: String): PlayRoom = playRoom(api.rpc("play_move", args("p_room" to id, "p_text" to text)) as JSONObject)
    suspend fun playReject(id: String): PlayRoom = playRoom(api.rpc("play_reject", args("p_room" to id)) as JSONObject)

    // mind match
    suspend fun mindStart(friend: String): MindGame = mindGame(api.rpc("mind_start", args("p_friend" to friend)) as JSONObject)
    suspend fun mindList(): List<MindGame> = (api.rpc("mind_list") as? JSONArray).list { mindGame(it) }
    suspend fun mindOpen(id: String): MindGame? = (api.rpc("mind_open", args("p_game" to id)) as? JSONObject)?.let { mindGame(it) }
    suspend fun mindAnswer(id: String, answers: List<String>): MindGame = mindGame(api.rpc("mind_answer", args("p_game" to id, "p_answers" to JSONArray(answers))) as JSONObject)
    suspend fun mindClaim(id: String, index: Int): MindGame = mindGame(api.rpc("mind_claim", args("p_game" to id, "p_index" to index)) as JSONObject)

    suspend fun mindRemove(id: String) { api.rpc("mind_remove", args("p_game" to id)) }
    suspend fun humSkip(id: Long) { api.rpc("hum_skip", args("p_turn" to id)) }
    suspend fun humUnsend(id: Long) { api.rpc("hum_unsend", args("p_turn" to id)) }

    // hum & guess
    suspend fun humOffer(lang: String? = null): List<HumSong> = (api.rpc("hum_offer", args("p_lang" to lang)) as? JSONArray).list { HumSong(it.getInt("id"), it.optString("title"), it.optString("film"), it.optInt("level")) }
    suspend fun humSend(friend: String, song: Int, audio: String, ms: Int) { api.rpc("hum_send", args("p_friend" to friend, "p_song" to song, "p_audio" to audio, "p_ms" to ms)) }
    suspend fun humList(): HumList {
        val o = api.rpc("hum_list") as? JSONObject ?: return HumList(emptyList(), emptyList(), emptyList())
        return HumList(
            o.optJSONArray("waiting").list { HumWaiting(it.getLong("id"), card(it.getJSONObject("from")), it.optInt("ms"), it.optString("at")) },
            o.optJSONArray("sent").list { HumSent(it.getLong("id"), card(it.getJSONObject("to")), it.optString("title"), it.optString("state"), it.optString("at")) },
            o.optJSONArray("score").list { HumScore(card(it.getJSONObject("friend")), it.optInt("mine"), it.optInt("theirs")) })
    }
    suspend fun humOpen(id: Long): HumTurn? = (api.rpc("hum_open", args("p_turn" to id)) as? JSONObject)?.let { o ->
        HumTurn(o.getLong("id"), card(o.getJSONObject("from")), o.optString("audio").takeIf { it.isNotBlank() && it != "null" }, o.optInt("ms"), o.optString("state"),
            o.optJSONArray("choices").list { HumSong(it.getInt("id"), it.optString("title"), it.optString("film"), 0) })
    }
    suspend fun humGuess(id: Long, song: Int): HumResult = (api.rpc("hum_guess", args("p_turn" to id, "p_song" to song)) as JSONObject).let { HumResult(it.optBoolean("right"), it.optString("title"), it.optString("film")) }
    suspend fun myMutes(): List<Card> = (api.rpc("my_mutes") as? JSONArray).list { card(it) }
    suspend fun declineChallenge(match: String) { api.rpc("decline_challenge", args("p_match" to match)) }
    suspend fun hideMatch(match: String, hide: Boolean = true) { api.rpc("hide_match", args("p_match" to match, "p_hide" to hide)) }
    suspend fun deleteNote(id: Long) { api.rpc("delete_note", args("p_id" to id)) }
    suspend fun setNotesOff(off: Boolean) { api.rpc("set_notes_off", args("p_off" to off)) }
    suspend fun blocks(): List<Card> = (api.rpc("my_blocks") as? JSONArray).list { card(it) }
    suspend fun reportPlayer(user: String, reason: String, note: String?, match: String?, alsoBlock: Boolean) {
        api.rpc("report_player", args("p_user" to user, "p_reason" to reason, "p_note" to note, "p_match" to match, "p_block" to alsoBlock))
    }
    suspend fun adminInbox(): JSONObject = api.rpc("admin_inbox") as? JSONObject ?: JSONObject()
    suspend fun adminClose(kind: String, id: Long) { api.rpc("admin_close", args("p_kind" to kind, "p_id" to id)) }
}
