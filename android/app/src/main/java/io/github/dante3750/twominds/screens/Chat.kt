package io.github.dante3750.twominds.screens

import androidx.compose.foundation.background
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.dante3750.twominds.LocalApp
import io.github.dante3750.twominds.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import org.json.JSONObject

/** the only things you can send: friendly quick phrases (no free text, so the chat can't be used to hurt anyone).
 *  They must match the list on the server; each shows in the reader's own language. */
val PHRASES = listOf(
    "Hi! 👋", "Good game!", "Your turn! ⏰", "Rematch?", "Well played 👏", "Ha ha 😂", "Wow! 😮", "Thank you!",
    "Good luck! 🍀", "One more game?", "Busy now, later!", "Miss you ❤️", "Good morning ☀️", "Good night 🌙",
    "Ready to play?", "You are too good! 🔥", "Oops! 🙈", "See you soon!",
)

/** a simple chat with one friend: their messages on the left, yours on the right, checked every few seconds */
@Composable
fun ChatScreen(id: String, name: String) {
    val s = LocalApp.current; val p = pal
    var msgs by remember { mutableStateOf<List<JSONObject>?>(null) }
    var sending by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    val list = rememberLazyListState()
    LaunchedEffect(id) {
        while (isActive) {
            try { val m = s.game.msgThread(id); if (m.size != msgs?.size) msgs = m; err = null } catch (e: Exception) { if (msgs == null) err = s.errorText(e) }
            delay(s.poll(3000))
        }
    }
    LaunchedEffect(msgs?.size) { msgs?.let { if (it.isNotEmpty()) list.animateScrollToItem(it.lastIndex) } }
    fun send(t: String) {
        if (sending) return
        sending = true
        s.launch {
            try { val m = s.game.msgSend(id, t); msgs = msgs.orEmpty() + m; Sfx.play("tap"); Sfx.buzz("light") } catch (e: Exception) { s.toast(s.errorText(e)) }
            sending = false
        }
    }
    Column(Modifier.fillMaxSize().background(p.bg).windowInsetsPadding(WindowInsets.systemBars)) {
        Box(Modifier.padding(horizontal = 16.dp)) {
            TopBar(name, tr("Quick messages between friends")) {
                // report or block right from the chat
                val who = io.github.dante3750.twominds.data.Card(id, "", name, "#ff6b5a", null, 0)
                IconBtn("more", tr("More for {0}").replace("{0}", name)) {
                    s.sheet = {
                        H2(name)
                        Btn("Report", Modifier.fillMaxWidth(), icon = "flagx") { s.sheet = { ReportSheet(who) } }
                        Btn("Block", Modifier.fillMaxWidth(), kind = "danger", icon = "block") { s.sheet = { BlockSheet(who) } }
                        Btn("Cancel", Modifier.fillMaxWidth(), kind = "ghost") { s.sheet = null }
                    }
                }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                err != null -> Box(Modifier.padding(16.dp)) { ErrorBox(err!!) { err = null } }
                msgs == null -> Box(Modifier.padding(16.dp)) { Skeleton() }
                msgs!!.isEmpty() -> Box(Modifier.padding(16.dp)) { EmptyState("chat", tr("Say hi to {0}").replace("{0}", name), tr("Pick a message below to send it.")) }
                else -> LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(msgs!!, key = { it.optLong("id") }) { m ->
                        val mine = m.optBoolean("mine")
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
                            Column(Modifier.widthIn(max = 280.dp).clip(RoundedCornerShape(18.dp, 18.dp, if (mine) 4.dp else 18.dp, if (mine) 18.dp else 4.dp))
                                .background(if (mine) BLUE else p.s2).padding(horizontal = 14.dp, vertical = 9.dp)) {
                                Txt(tr(m.optString("body")), size = 15.sp, color = if (mine) Color.White else p.ink, raw = true)
                                Txt(m.optString("at").let { a -> if (a.length >= 16) timeOf(a) else "" } + if (mine && m.optBoolean("seen")) " · " + tr("Seen") else "",
                                    size = 10.5.sp, color = if (mine) Color.White.copy(alpha = 0.75f) else p.muted, raw = true)
                            }
                        }
                    }
                }
            }
        }
        // pick a message: a scrollable tray of quick phrases
        Column(Modifier.fillMaxWidth().background(p.s1).padding(vertical = 10.dp)) {
            Small("Tap to send", Modifier.padding(horizontal = 16.dp))
            Spacer(Modifier.height(6.dp))
            PHRASES.chunked((PHRASES.size + 2) / 3).forEach { row ->
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { ph ->
                        Box(Modifier.clip(RoundedCornerShape(50)).background(p.s2).press(label = ph, enabled = !sending) { send(ph) }.padding(horizontal = 14.dp, vertical = 9.dp).testTag("phrase")) {
                            Txt(tr(ph), size = 14.sp, weight = FontWeight.Medium, raw = true)
                        }
                    }
                }
            }
        }
        }
    }
}

/** "2026-12-24T07:21:03.12+00:00" → local "12:51" */
private fun timeOf(iso: String): String = try {
    java.time.OffsetDateTime.parse(iso).atZoneSameInstant(java.time.ZoneId.systemDefault()).toLocalTime().let { "%d:%02d".format(it.hour, it.minute) }
} catch (_: Exception) { "" }
