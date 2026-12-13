package io.github.dante3750.twominds.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import io.github.dante3750.twominds.LocalApp
import io.github.dante3750.twominds.Route
import io.github.dante3750.twominds.data.*
import io.github.dante3750.twominds.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

internal val HUM_COLOR = Color(0xFF7856FF)
private const val MAX_MS = 15_000

/** A short recording on the phone: AAC in an .m4a file in the cache, small enough to send as text */
private class HumRecorder(private val ctx: Context) {
    val file = java.io.File(ctx.cacheDir, "hum.m4a")
    private var rec: MediaRecorder? = null
    private var started = 0L
    fun start() {
        file.delete()
        rec = (if (Build.VERSION.SDK_INT >= 31) MediaRecorder(ctx) else @Suppress("DEPRECATION") MediaRecorder()).apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            setAudioChannels(1); setAudioSamplingRate(22050); setAudioEncodingBitRate(32000)
            setOutputFile(file.absolutePath); prepare(); start()
        }
        started = System.currentTimeMillis()
    }
    /** stops and returns how long it was, in ms (0 if it failed) */
    fun stop(): Int {
        val r = rec ?: return 0; rec = null
        return try { r.stop(); r.release(); (System.currentTimeMillis() - started).toInt().coerceAtMost(MAX_MS) } catch (_: Exception) { r.release(); file.delete(); 0 }
    }
    fun release() { try { rec?.release() } catch (_: Exception) { }; rec = null }
}

/** plays an .m4a file; one at a time */
private class Player {
    private var mp: MediaPlayer? = null
    fun play(f: java.io.File, done: () -> Unit) {
        stop()
        mp = try { MediaPlayer().apply { setDataSource(f.absolutePath); setOnCompletionListener { done() }; prepare(); start() } } catch (_: Exception) { done(); null }
    }
    fun stop() { try { mp?.release() } catch (_: Exception) { }; mp = null }
}

// ---------------------------------------------------------------------------------------------- the list
@Composable
fun HumHomeScreen() {
    val s = LocalApp.current; val p = pal
    var data by remember { mutableStateOf<HumList?>(null) }
    LaunchedEffect(Unit) { while (isActive) { data = try { s.game.humList() } catch (e: Exception) { data ?: HumList(emptyList(), emptyList(), emptyList()) }; delay(8000) } }
    Page(onRefresh = { data = s.game.humList() }) {
        TopBar("Hum & Guess", "Hum a song, they name it")
        GameRules("hum")
        val d = data ?: run { Skeleton(); return@Page }
        d.waiting.filter { "hum:${it.id}" !in s.inboxHidden }.forEach { w ->
            CardBox(pad = 12.dp, border = p.gold) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CardAvatar(w.from, 40.dp)
                    Column(Modifier.weight(1f)) {
                        Txt(tr("{0} hummed a song").replace("{0}", w.from.name), weight = FontWeight.Bold, lines = 1, raw = true)
                        Small(tr("{0} seconds · can you name it?").replace("{0}", "${(w.ms + 999) / 1000}"), color = p.goldText)
                    }
                    Btn("Listen", kind = "cta", icon = "play", height = 40.dp) { s.go(Route.HumGuess(w.id)) }
                    IconBtn("close", "Skip") {
                        val k = "hum:${w.id}"; s.inboxHidden.add(k)
                        s.withUndo(tr("Hum skipped"), onUndo = { s.inboxHidden.remove(k) }) { s.game.humSkip(w.id); data = s.game.humList(); s.refreshInbox(); s.inboxHidden.remove(k) }
                    }
                }
            }
        }
        Btn("Hum a song", Modifier.fillMaxWidth(), kind = "cta", icon = "mic") {
            s.sheet = { FriendPicker("Hum for…") { f -> s.sheet = null; s.go(Route.HumRecord(f)) } }
        }
        if (d.waiting.isEmpty() && d.sent.isEmpty()) Empty("music", "No hums yet", "Pick a song, hum it for up to 15 seconds (no words!), and your friend picks which song it was out of four.")
        if (d.score.isNotEmpty()) {
            SectionHead("Who names more")
            CardBox(pad = 10.dp) {
                d.score.forEach { r ->
                    Row(Modifier.fillMaxWidth().padding(6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CardAvatar(r.friend, 32.dp)
                        Txt(r.friend.name, Modifier.weight(1f), weight = FontWeight.SemiBold, lines = 1, raw = true)
                        Txt(tr("you {0} · {1} {2}").replace("{0}", "${r.mine}").replace("{1}", r.friend.name).replace("{2}", "${r.theirs}"), size = 13.sp, color = p.muted, raw = true)
                    }
                }
            }
        }
        if (d.sent.isNotEmpty()) {
            SectionHead("You hummed")
            d.sent.forEach { h ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(when (h.state) { "right" -> "check"; "wrong" -> "close"; else -> "clock" }, 18.dp, when (h.state) { "right" -> p.good; "wrong" -> p.bad; else -> p.muted })
                    Column(Modifier.weight(1f)) {
                        Txt(h.title, weight = FontWeight.SemiBold, lines = 1, raw = true)
                        Small(when (h.state) { "right" -> tr("{0} named it").replace("{0}", h.to.name); "wrong" -> tr("{0} missed it").replace("{0}", h.to.name); else -> tr("Waiting for {0}").replace("{0}", h.to.name) })
                    }
                    if (h.state == "sent") Txt(tr("Unsend"), Modifier.press(label = "Unsend") { s.launch { s.game.humUnsend(h.id); data = s.game.humList(); s.toast("Taken back") } }.padding(6.dp),
                        size = 13.sp, weight = FontWeight.SemiBold, color = p.bad, raw = true)
                    else Txt(ago(h.at), size = 12.sp, color = p.muted, raw = true)
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------- pick a song and record
@Composable
fun HumRecordScreen(friend: Card) {
    val s = LocalApp.current; val p = pal; val ctx = LocalContext.current
    var songs by remember { mutableStateOf<List<HumSong>?>(null) }
    var song by remember { mutableStateOf<HumSong?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    // songs in any of the three languages, whatever language the app is in
    val sp = remember { s.app.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE) }
    var lang by remember { mutableStateOf(sp.getString("hum_lang", null) ?: Lang.lang.let { if (it in listOf("hi", "ml")) it else "hi" }) }
    LaunchedEffect(reload, lang) { songs = null; songs = try { s.game.humOffer(lang) } catch (e: Exception) { s.toast(s.errorText(e)); emptyList() } }
    val rec = remember { HumRecorder(ctx) }; val player = remember { Player() }
    DisposableEffect(Unit) { onDispose { rec.release(); player.stop() } }
    var recording by remember { mutableStateOf(false) }
    var ms by remember { mutableIntStateOf(0) }
    var elapsed by remember { mutableIntStateOf(0) }
    var playing by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    fun stopRec() { if (recording) { ms = rec.stop(); recording = false; if (ms < 800) { ms = 0; s.toast("Too short, hold on a bit longer") } } }
    fun startRec() {
        player.stop(); playing = false
        try { rec.start(); recording = true; elapsed = 0; ms = 0 } catch (e: Exception) { s.toast("Couldn't use the microphone") }
    }
    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) startRec() else s.toast("Hum & Guess needs the microphone to record you") }
    LaunchedEffect(recording) {
        while (recording) { delay(100); elapsed += 100; if (elapsed >= MAX_MS) stopRec() }
    }

    Page {
        TopBar(tr("Hum for {0}").replace("{0}", friend.name), if (song == null) "Pick a song" else "No words, just the tune")
        val sg = song
        if (sg == null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("hi" to "Hindi", "ml" to "Malayalam", "en" to "English").forEach { (c, n) -> Chip(n, active = lang == c) { lang = c; sp.edit().putString("hum_lang", c).apply() } }
            }
            val list = songs ?: run { Skeleton(); return@Page }
            list.forEach { o ->
                CardBox(pad = 14.dp) {
                    Row(Modifier.press(label = o.title) { song = o }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.size(40.dp).clip(CircleShape).background(HUM_COLOR.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) { Icon("music", 20.dp, HUM_COLOR) }
                        Column(Modifier.weight(1f)) { Txt(o.title, weight = FontWeight.Bold, raw = true); Small(o.film, lines = 1) }
                        Small(listOf("", "Easy", "Medium", "Hard")[o.level.coerceIn(0, 3)])
                    }
                }
            }
            Btn("Other songs", Modifier.fillMaxWidth(), kind = "ghost", icon = "shuffle") { songs = null; reload++ }
            return@Page
        }
        CardBox {
            Small("Your song")
            Txt(sg.title, size = 22.sp, weight = FontWeight.ExtraBold, raw = true)
            Small(sg.film)
        }
        // the big record button: tap to start, tap again to stop (stops by itself at 15s)
        Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val shape = CircleShape
            Box(Modifier.size(120.dp).clip(shape).background(if (recording) p.bad else HUM_COLOR).testTag("record")
                .press(label = if (recording) "Stop" else "Record") {
                    if (recording) stopRec()
                    else if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) startRec()
                    else askMic.launch(Manifest.permission.RECORD_AUDIO)
                }, contentAlignment = Alignment.Center) {
                Icon(if (recording) "stop" else "mic", 44.dp, Color.White, 2.2f)
            }
            Txt(when {
                recording -> "${elapsed / 1000}s / 15s"
                ms > 0 -> tr("{0}s recorded").replace("{0}", "${(ms + 500) / 1000}")
                else -> tr("Tap to record")
            }, size = 15.sp, weight = FontWeight.SemiBold, color = if (recording) p.bad else p.muted, raw = true)
            if (recording) Box(Modifier.fillMaxWidth(0.7f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(p.line)) {
                Box(Modifier.fillMaxWidth(elapsed / MAX_MS.toFloat()).fillMaxHeight().background(p.bad))
            }
        }
        if (ms > 0 && !recording) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Btn(if (playing) "Stop" else "Play it back", Modifier.weight(1f), icon = if (playing) "stop" else "play") {
                    if (playing) { player.stop(); playing = false } else { playing = true; player.play(rec.file) { playing = false } }
                }
                Btn("Again", Modifier.weight(1f), kind = "ghost", icon = "repeat") { ms = 0 }
            }
            Btn(tr("Send to {0}").replace("{0}", friend.name), Modifier.fillMaxWidth(), kind = "cta", icon = "send", busy = busy) {
                busy = true; player.stop()
                s.launch {
                    try {
                        val b64 = Base64.encodeToString(rec.file.readBytes(), Base64.NO_WRAP)
                        s.game.humSend(friend.id, sg.id, b64, ms)
                        s.toast(tr("Sent! {0} gets 4 songs to choose from").replace("{0}", friend.name)); s.back()
                    } catch (e: Exception) { s.toast(s.errorText(e)) } finally { busy = false }
                }
            }
        }
        Small("Hum or whistle the tune. Singing the words makes it too easy!")
    }
}

// ---------------------------------------------------------------------------------------------- listen and guess
@Composable
fun HumGuessScreen(id: Long) {
    val s = LocalApp.current; val p = pal; val ctx = LocalContext.current
    var t by remember { mutableStateOf<HumTurn?>(null) }
    val player = remember { Player() }
    var playing by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<HumResult?>(null) }
    var picked by remember { mutableStateOf<Int?>(null) }
    val file = remember { java.io.File(ctx.cacheDir, "hum-in.m4a") }
    DisposableEffect(Unit) { onDispose { player.stop() } }
    LaunchedEffect(id) {
        try {
            val h = s.game.humOpen(id) ?: run { s.toast("That hum is gone"); s.back(); return@LaunchedEffect }
            h.audio?.let { file.writeBytes(Base64.decode(it, Base64.DEFAULT)) }
            t = h
            if (h.audio != null) { playing = true; player.play(file) { playing = false } }
        } catch (e: Exception) { s.toast(s.errorText(e)) }
    }
    Page {
        val h = t ?: run { TopBar("Hum & Guess"); Skeleton(); return@Page }
        TopBar("Name that song", tr("hummed by {0}").replace("{0}", h.from.name))
        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(104.dp).clip(CircleShape).background(HUM_COLOR.copy(alpha = if (playing) 1f else 0.85f))
                .press(label = if (playing) "Stop" else "Play") { if (playing) { player.stop(); playing = false } else { playing = true; player.play(file) { playing = false } } },
                contentAlignment = Alignment.Center) { Icon(if (playing) "stop" else "play", 40.dp, Color.White, 2.2f) }
            Small(if (playing) "Playing…" else "Tap to listen again")
        }
        val r = result
        h.choices.forEach { c ->
            val isRight = r != null && c.title == r.title
            val isMine = picked == c.id
            val shape = RoundedCornerShape(16.dp)
            Row(Modifier.fillMaxWidth().press(enabled = r == null && picked == null, label = c.title) {
                picked = c.id
                s.launch {
                    try { result = s.game.humGuess(id, c.id); player.stop(); playing = false; if (result?.right == true) { Sfx.play("win"); Sfx.buzz("medium") } else Sfx.play("wrong") }
                    catch (e: Exception) { picked = null; s.toast(s.errorText(e)) }
                }
            }.clip(shape).background(when { isRight -> p.good.copy(alpha = 0.14f); r != null && isMine -> p.bad.copy(alpha = 0.12f); else -> p.s1 })
                .border(if (isRight || (r != null && isMine)) 2.dp else OUTLINE, when { isRight -> p.good; r != null && isMine -> p.bad; else -> p.line2 }, shape).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) { Txt(c.title, weight = FontWeight.Bold, raw = true); Small(c.film, lines = 1) }
                if (isRight) Icon("check", 20.dp, p.good) else if (r != null && isMine) Icon("close", 20.dp, p.bad)
            }
        }
        if (r != null) {
            CardBox(border = if (r.right) p.good else null) {
                Txt(if (r.right) tr("You got it! +15 XP for you both") else tr("It was {0}").replace("{0}", r.title), size = 17.sp, weight = FontWeight.Bold,
                    color = if (r.right) p.good else p.ink, raw = true)
                Btn(tr("Hum one back for {0}").replace("{0}", h.from.name), Modifier.fillMaxWidth(), kind = "cta", icon = "mic") { s.replace(Route.HumRecord(h.from)) }
                Btn("Hum for someone else", Modifier.fillMaxWidth(), icon = "users") { s.sheet = { FriendPicker("Hum for…") { f -> s.sheet = null; s.replace(Route.HumRecord(f)) } } }
            }
        }
    }
}
