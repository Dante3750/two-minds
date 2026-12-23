package io.github.dante3750.twominds.screens

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.dante3750.twominds.LocalApp
import io.github.dante3750.twominds.Route
import io.github.dante3750.twominds.ui.*
import org.json.JSONArray
import org.json.JSONObject

/** questions you starred during a match, kept on this phone to look at again */
object Saved {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("saved_questions", Context.MODE_PRIVATE)
    fun all(ctx: Context): List<JSONObject> = JSONArray(prefs(ctx).getString("list", "[]")).let { a -> (0 until a.length()).map { a.getJSONObject(it) } }
    fun has(ctx: Context, q: String) = all(ctx).any { it.optString("q") == q }
    private fun save(ctx: Context, l: List<JSONObject>) = prefs(ctx).edit().putString("list", JSONArray(l.take(300)).toString()).apply()
    /** returns whether it is saved now */
    fun toggle(ctx: Context, q: String, answer: String, topic: String): Boolean {
        val l = all(ctx)
        return if (l.any { it.optString("q") == q }) { save(ctx, l.filter { it.optString("q") != q }); false }
        else { save(ctx, listOf(JSONObject().put("q", q).put("a", answer).put("t", topic).put("at", System.currentTimeMillis())) + l); true }
    }
}

@Composable
fun SavedScreen() {
    val s = LocalApp.current; val p = pal
    var list by remember { mutableStateOf(Saved.all(s.app)) }
    var shown by remember { mutableStateOf(setOf<String>()) }
    Page {
        TopBar("Saved questions", "Tap one to show the answer")
        if (list.isEmpty()) EmptyState("star", "Nothing saved yet", "During a match, tap \"Save this question\" after answering to keep it here.", "Play a game") { s.go(Route.Topics) }
        list.forEach { o ->
            val q = o.optString("q"); val open = q in shown
            CardBox(Modifier.press(label = q) { shown = if (open) shown - q else shown + q }, pad = 14.dp) {
                Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TopicBadge(s.topic(o.optString("t")), 30.dp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Txt(q, size = 15.sp, weight = FontWeight.SemiBold, raw = true)
                        if (open) Txt("✓ " + o.optString("a"), size = 14.sp, weight = FontWeight.Bold, color = p.good, raw = true)
                        else Small("Show answer")
                    }
                    IconBtn("close", tr("Remove")) { Saved.toggle(s.app, q, "", ""); list = Saved.all(s.app) }
                }
            }
        }
    }
}
