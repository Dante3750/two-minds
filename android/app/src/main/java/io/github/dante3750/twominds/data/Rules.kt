package io.github.dante3750.twominds.data

// Same rules as the original game, so levels and titles feel familiar.
const val ROUNDS = 7

data class Level(val lv: Int, val into: Int, val need: Int) { val pct get() = into.toFloat() / need }

fun levelOf(xp: Int): Level {
    var lv = 1; var need = 150; var left = maxOf(0, xp)
    while (left >= need) { left -= need; lv++; need = Math.round(need * 1.18).toInt() }
    return Level(lv, left, need)
}
fun overallLevel(xp: Int) = levelOf(xp / 3)

val TITLES = listOf(1 to "Rookie", 3 to "Quizzer", 6 to "Brainiac", 10 to "Mastermind", 15 to "Genius", 22 to "Legend", 30 to "Grandmaster")
val TOPIC_TITLES = listOf(1 to "Novice", 5 to "Apprentice", 10 to "Expert", 15 to "Master", 20 to "Legend")
fun titleFor(lv: Int, table: List<Pair<Int, String>> = TITLES) = table.last { lv >= it.first }.second

data class Tier(val id: String, val name: String, val from: Int, val color: String)
val TIERS = listOf(Tier("bronze", "Bronze", 0, "#d08a5b"), Tier("silver", "Silver", 400, "#9fabc2"), Tier("gold", "Gold", 1200, "#f2b51d"), Tier("plat", "Platinum", 2500, "#4fc9bd"), Tier("diamond", "Diamond", 4500, "#8aa5ff"))
fun tierOf(pts: Int) = TIERS.last { pts >= it.from }

val COLORS = listOf("#ff6b5a", "#38d6ff", "#ffc53d", "#3ddc84", "#c77dff", "#ff8fa3", "#f4a259", "#8f96ff")

data class Badge(val id: String, val name: String, val text: String, val icon: String) {
    /** each badge has its own two-colour medal */
    val colors: Pair<Long, Long> get() = BADGE_COLORS[id] ?: (0xFFFFC53DL to 0xFFF59E0BL)
    /** how hard it is to get: decides the emblem (hexagon → shield → wings → crown) */
    val rarity: String get() = when (id) {
        "streak30", "festive26", "t_gold" -> "legendary"
        "t_silver", "score140", "topics12", "streak7", "picasso", "songbird", "art_duo", "in_sync" -> "epic"
        "t_bronze", "card_win10", "card_kinds5", "win10", "streak3", "perfect", "ldw", "live_win", "sharp_eye", "good_ear" -> "rare"
        else -> "common"
    }
}
private val BADGE_COLORS = mapOf(
    "first_win" to (0xFFFFD54FL to 0xFFF59E0BL), "win10" to (0xFF7DD3FCL to 0xFF2563EBL), "streak3" to (0xFFFDE68AL to 0xFFD97706L),
    "perfect" to (0xFF6EE7B7L to 0xFF059669L), "score140" to (0xFFFCA5A5L to 0xFFDC2626L), "draw" to (0xFFC4B5FDL to 0xFF7C3AEDL),
    "topics5" to (0xFF5EEAD4L to 0xFF0D9488L), "topics12" to (0xFF93C5FDL to 0xFF1D4ED8L), "daily1" to (0xFFFDE047L to 0xFFEA580CL),
    "streak7" to (0xFFFDBA74L to 0xFFEA580CL), "streak30" to (0xFFFB7185L to 0xFFBE123CL), "ldw" to (0xFF67E8F9L to 0xFF0891B2L),
    "live_win" to (0xFFA5B4FCL to 0xFF4338CAL), "squad" to (0xFFF9A8D4L to 0xFFDB2777L), "picasso" to (0xFFFCD34DL to 0xFFE11D48L),
    "sharp_eye" to (0xFF86EFACL to 0xFF15803DL), "art_duo" to (0xFFFDBA74L to 0xFFC2410CL), "songbird" to (0xFFD8B4FEL to 0xFF7E22CEL),
    "good_ear" to (0xFFA78BFAL to 0xFF5B21B6L), "in_sync" to (0xFFF9A8D4L to 0xFFBE185DL), "festive26" to (0xFFBAE6FDL to 0xFF0284C7L),
    "card_win" to (0xFF93C5FDL to 0xFF1D4ED8L), "card_win10" to (0xFFFCA5A5L to 0xFFB91C1CL), "card_kinds5" to (0xFFFDE68AL to 0xFFB45309L),
    "t_gold" to (0xFFFFE082L to 0xFFB8860BL), "t_silver" to (0xFFF1F5F9L to 0xFF64748BL), "t_bronze" to (0xFFFCD9B6L to 0xFF9A5A32L),
)
val BADGES = listOf(
    Badge("first_win", "First win", "Win any match", "trophy"), Badge("win10", "On a roll", "Win 10 matches", "zap"),
    Badge("streak3", "Hat-trick", "Win 3 in a row", "crown"), Badge("perfect", "Flawless", "7 of 7 correct", "check"),
    Badge("score140", "Speed demon", "Score 140+ in a match", "rocket"), Badge("draw", "Perfect balance", "Draw a match", "scale"),
    Badge("topics5", "Explorer", "Play 5 topics", "globe"), Badge("topics12", "Globetrotter", "Play 12 topics", "flag"),
    Badge("daily1", "Early bird", "Finish a Daily Duel", "sun"), Badge("streak7", "Week of fire", "Play 7 days in a row", "flame"),
    Badge("streak30", "Unstoppable", "Play 30 days in a row", "flame"), Badge("ldw", "Long-distance win", "Win a challenge link", "send"),
    Badge("live_win", "Face to face", "Win a live match", "users"),
    Badge("squad", "Better together", "Join with a friend's code (unlocks the heart frame)", "heart"),
    Badge("picasso", "Picasso", "10 of your drawings guessed", "palette"), Badge("sharp_eye", "Sharp eye", "Guess 10 drawings", "eye"),
    Badge("art_duo", "Art duo", "A Draw & Guess streak of 5", "pen"), Badge("songbird", "Songbird", "10 of your hums named", "music"),
    Badge("good_ear", "Good ear", "Name 10 hums", "mic"), Badge("in_sync", "In sync", "A 7-day couple streak", "hearts"),
    Badge("festive26", "Winter Fest 2026", "Play 5 matches during Winter Fest", "snow"),
    Badge("t_gold", "Tournament champion", "Win a weekend tournament", "crown"), Badge("t_silver", "Tournament runner-up", "Finish 2nd in a weekend tournament", "trophy"),
    Badge("t_bronze", "Tournament podium", "Finish 3rd in a weekend tournament", "trophy"),
    Badge("card_win", "Card shark", "Win a card game", "starf"), Badge("card_win10", "High roller", "Win 10 card games", "crown"),
    Badge("card_kinds5", "Card master", "Win 5 different card games", "award"),
)

fun initial(name: String): String {
    val t = name.trim(); if (t.isEmpty()) return "?"
    val end = t.offsetByCodePoints(0, 1)
    return t.substring(0, end).uppercase()
}
