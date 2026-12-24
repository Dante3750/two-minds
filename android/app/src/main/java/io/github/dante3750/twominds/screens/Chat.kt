package io.github.dante3750.twominds.screens

import androidx.compose.foundation.background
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

/** a simple chat with one friend: their messages on the left, yours on the right, checked every few seconds */
@Composable
fun ChatScreen(id: String, name: String) {
    val s = LocalApp.current; val p = pal
    var msgs by remember { mutableStateOf<List<JSONObject>?>(null) }
    var text by remember { mutableStateOf("") }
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
    fun send() {
        val t = text.trim(); if (t.isEmpty() || sending) return
        sending = true
        s.launch {
            try { val m = s.game.msgSend(id, t); msgs = msgs.orEmpty() + m; text = ""; Sfx.play("tap") } catch (e: Exception) { s.toast(s.errorText(e)) }
            sending = false
        }
    }
    Column(Modifier.fillMaxSize().background(p.bg).windowInsetsPadding(WindowInsets.systemBars).imePadding()) {
        Box(Modifier.padding(horizontal = 16.dp)) { TopBar(name, tr("Messages are kept between you two")) }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                err != null -> Box(Modifier.padding(16.dp)) { ErrorBox(err!!) { err = null } }
                msgs == null -> Box(Modifier.padding(16.dp)) { Skeleton() }
                msgs!!.isEmpty() -> Box(Modifier.padding(16.dp)) { EmptyState("chat", tr("Say hi to {0}").replace("{0}", name), tr("Messages are only between friends.")) }
                else -> LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(msgs!!, key = { it.optLong("id") }) { m ->
                        val mine = m.optBoolean("mine")
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
                            Column(Modifier.widthIn(max = 280.dp).clip(RoundedCornerShape(18.dp, 18.dp, if (mine) 4.dp else 18.dp, if (mine) 18.dp else 4.dp))
                                .background(if (mine) BLUE else p.s2).padding(horizontal = 14.dp, vertical = 9.dp)) {
                                Txt(m.optString("body"), size = 15.sp, color = if (mine) Color.White else p.ink, raw = true)
                                Txt(m.optString("at").let { a -> if (a.length >= 16) timeOf(a) else "" } + if (mine && m.optBoolean("seen")) " · " + tr("Seen") else "",
                                    size = 10.5.sp, color = if (mine) Color.White.copy(alpha = 0.75f) else p.muted, raw = true)
                            }
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) { Field(text, { if (it.length <= 500) text = it }, tr("Message {0}").replace("{0}", name), tag = "chat-input", onDone = { send() }, keepFocus = true) }
            Box(Modifier.size(46.dp).clip(CircleShape).background(if (text.isBlank()) p.s2 else BLUE).press(label = "Send") { send() }.testTag("chat-send"), contentAlignment = Alignment.Center) {
                Icon("send", 20.dp, if (text.isBlank()) p.muted else Color.White)
            }
        }
    }
}

/** "2026-12-24T07:21:03.12+00:00" → local "12:51" */
private fun timeOf(iso: String): String = try {
    java.time.OffsetDateTime.parse(iso).atZoneSameInstant(java.time.ZoneId.systemDefault()).toLocalTime().let { "%d:%02d".format(it.hour, it.minute) }
} catch (_: Exception) { "" }
