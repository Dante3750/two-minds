package io.github.dante3750.twominds.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.dante3750.twominds.Alerts
import io.github.dante3750.twominds.LocalApp
import io.github.dante3750.twominds.Logo
import io.github.dante3750.twominds.Route
import io.github.dante3750.twominds.data.*
import io.github.dante3750.twominds.ui.*
import kotlinx.coroutines.launch

/** Bump when a release has something worth telling people about; they see [WHATS_NEW] once after updating. */
const val WHATS_NEW_ID = "1.1"
val WHATS_NEW = listOf(
    "globe" to "Play in English, हिन्दी or മലയാളം",
    "mail" to "Sign up with a 6-digit email code",
    "user" to "Continue with Google",
    "zap" to "Quick match always finds an opponent",
    "gear" to "New Settings: notifications, text size and more",
    "block" to "Block or report a player from their profile",
)

// ================================================================ the settings page
@Composable
fun SettingsScreen() {
    val s = LocalApp.current; val p = pal; val ctx = LocalContext.current
    val prof = s.profile
    Page {
        TopBar("Settings")

        if (prof?.guest == true) {
            KeepGuestCard()
            Group("Account") {
                SetRow("logout", "Leave guest account", "Sign in with email or Google instead", last = true) { s.sheet = { LeaveGuestSheet() } }
            }
        }
        else Group("Account") {
            // your name first; the sign-in email is just a small line under it
            SetRow("user", prof?.card?.name ?: "", s.api.email ?: "", raw = true) { s.sheet = { EditProfileSheet() } }
            SetRow("at", "@" + (prof?.card?.username ?: ""), "Change your username (once a month)", raw = true) { s.sheet = { ChangeUsernameSheet() } }
            SetRow("lock", "Change password", "We email you a code first") { s.sheet = { ChangePasswordSheet() } }
            SetRow("logout", "Sign out", last = true) { s.signOut() }
        }

        Group("Language") {
            Box(Modifier.padding(horizontal = 10.dp, vertical = 4.dp)) { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { LangSeg() } }
            if (Lang.lang != "en") ToggleRow("book", "Questions in my language", "Where we have them; the rest stay in English", s.qLang, last = true) { s.qLang = it; s.syncLang() }
        }

        Group("Look") {
            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ThemePicker()
                Seg("Text size", listOf("Normal", "Large", "Larger").mapIndexed { i, n -> n to (s.textSize == i) }) { s.textSize = it; s.saveSettings() }
            }
            ToggleRow("eye", "Reduce animations", "Fewer moving effects", s.reduceMotion) { s.reduceMotion = it; s.saveSettings() }
            ToggleRow("check", "Colour-blind friendly", "Right answers in blue, wrong in orange", s.colorSafe, last = true) { s.colorSafe = it; s.saveSettings() }
        }

        Group("Game") {
            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Seg("Answer time", listOf("10 seconds" to !s.relaxed, "15 seconds" to s.relaxed)) { s.relaxed = it == 1; s.saveSettings() }
                Seg("Practice bot", listOf("Easy", "Normal", "Hard").mapIndexed { i, n -> n to (s.bot == i) }) { s.bot = it; s.saveSettings() }
            }
        }

        Group("Sound & vibration") {
            ToggleRow("music", "Sounds", null, s.sound) { s.sound = it; s.saveSettings() }
            ToggleRow("zap", "Vibration", null, s.vibrate) { s.vibrate = it; s.saveSettings() }
            Column(Modifier.padding(10.dp)) { Seg("Volume", listOf("Low", "Medium", "High").mapIndexed { i, n -> n to (s.volume == i) }) { s.volume = it; s.saveSettings(); Sfx.play("tap") } }
        }

        Group("Card games") {
            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Small("Card back")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CARD_BACKS.forEach { b ->
                        Box(Modifier.press(label = b) { s.cardBack = b; s.saveSettings() }.border(if (s.cardBack == b) 3.dp else 0.dp, if (s.cardBack == b) BLUE else Color.Transparent, RoundedCornerShape(8.dp)).padding(3.dp)) {
                            CardBackImage(b, 40.dp)
                        }
                    }
                }
            }
            ToggleRow("search", "Bigger cards", "Easier to read", s.bigCards, last = true) { s.bigCards = it; s.saveSettings() }
        }

        Group("Notifications") {
            ToggleRow("bell", "Notifications", "On this phone", s.notify, last = !s.notify) { s.notify = it; s.saveSettings() }
            if (s.notify) {
                listOf(
                    Triple("challenges", "Challenges", "When a friend challenges you"),
                    Triple("results", "Challenge results", "When someone plays your challenge"),
                    Triple("friends", "Friend requests", null),
                    Triple("partner", "Partner", "Love notes and your daily questions"),
                    Triple("streak", "Streak reminder", "An evening nudge before a streak ends"),
                ).forEach { (k, t, sub) ->
                    ToggleRow(null, t, sub, s.notifyTypes[k] != false) { s.notifyTypes[k] = it; s.saveSettings() }
                }
                ToggleRow("moon", "Quiet hours", "Nothing from 11pm to 8am", s.quiet) { s.quiet = it; s.saveSettings() }
                Column(Modifier.padding(10.dp)) {
                    val hours = listOf(-1, 9, 13, 19, 21)
                    Seg("Daily reminder", listOf("Off", "9 am", "1 pm", "7 pm", "9 pm").mapIndexed { i, n -> n to (s.remindHour == hours[i]) }) { s.remindHour = hours[it]; s.saveSettings() }
                }
            }
        }

        Group("Data") {
            ToggleRow("wifi", "Data saver", "Checks for updates less often", s.dataSaver) { s.dataSaver = it; s.saveSettings() }
            SetRow("download", "Download my data", "Your profile and stats, as a file", last = true) { exportData(ctx, s) }
        }

        Group("Help & feedback") {
            SetRow("flagx", "Report a problem", "Something broken or confusing") { s.sheet = { FeedbackSheet("bug") } }
            SetRow("bulb", "Send an idea", "What would make the game better?") { s.sheet = { FeedbackSheet("idea") } }
            if (s.on("suggest")) SetRow("pen", "Suggest a question", "Good ones join the game for everyone") { s.go(Route.Suggest) }
            SetRow("star", "Rate Two Minds", "On Google Play", last = true) { openStore(ctx) }
        }

        Group("Privacy & safety") {
            SetRow("block", "Blocked and muted") { s.go(Route.Blocked) }
            SetRow("download", "Download my data", "Your profile, friends, matches and notes as a file") { exportMyData(ctx, s) }
            SetRow("eye", "Privacy policy", "What we keep, who sees it, your choices") { s.go(Route.Privacy) }
            SetRow("users", "Community rules", "How we keep Two Minds friendly", last = true) { s.go(Route.Rules) }
        }

        Group("About") {
            SetRow("info", "What's new") { s.sheet = { WhatsNewSheet() } }
            SetRow("download", "Version ${AppInfo.versionName}", if (s.canUpdate) "An update is available" else "You have the latest version", last = true) {
                if (s.canUpdate) openUpdate(ctx) else s.toast("You have the latest version")
            }
        }

        if (prof?.isAdmin == true) Group("Admin") {
            SetRow("inbox", "Admin inbox", "Feedback, reports and crashes") { s.go(Route.AdminInbox) }
            SetRow("check", "Review questions", last = true) { s.go(Route.Admin) }
        }

        Btn("Delete my account", Modifier.fillMaxWidth(), kind = "danger", icon = "close") { s.sheet = { DeleteAccountSheet() } }
        Small("Questions include ones from Open Trivia DB (CC BY-SA 4.0) and The Trivia API (CC BY-NC 4.0).", Modifier.fillMaxWidth(), align = TextAlign.Center)
    }
}

@Composable
private fun Group(title: String, content: @Composable ColumnScope.() -> Unit) {
    val p = pal; val shape = RoundedCornerShape(22.dp)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Label(title, Modifier.padding(start = 6.dp))
        Column(Modifier.fillMaxWidth().clip(shape).background(p.s1).border(OUTLINE, p.line2, shape).padding(6.dp), content = content)
    }
}

@Composable
private fun RowShell(icon: String?, title: String, sub: String?, raw: Boolean, last: Boolean, onClick: (() -> Unit)?, right: @Composable () -> Unit) {
    val p = pal
    Column {
        Row(Modifier.fillMaxWidth().then(if (onClick != null) Modifier.press(label = if (raw) null else title, onClick = onClick) else Modifier)
            .heightIn(min = 52.dp).padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (icon != null) Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(p.s2), contentAlignment = Alignment.Center) { Icon(icon, 18.dp, p.ink2) }
            Column(Modifier.weight(1f)) {
                Txt(title, size = 14.5.sp, weight = FontWeight.Medium, lines = 1, raw = raw)
                if (sub != null) Txt(sub, size = 12.sp, color = p.muted, lines = 2)
            }
            right()
        }
        if (!last) Box(Modifier.fillMaxWidth().padding(start = if (icon != null) 56.dp else 10.dp, end = 10.dp).height(1.dp).background(p.line))
    }
}

@Composable
fun SetRow(icon: String?, title: String, sub: String? = null, raw: Boolean = false, last: Boolean = false, onClick: (() -> Unit)? = null) =
    RowShell(icon, title, sub, raw, last, onClick) { if (onClick != null) Icon("next", 18.dp, pal.muted) }

@Composable
fun ToggleRow(icon: String?, title: String, sub: String?, on: Boolean, last: Boolean = false, onChange: (Boolean) -> Unit) =
    RowShell(icon, title, sub, false, last, { onChange(!on) }) { Switch(on) }

@Composable
fun Switch(on: Boolean) {
    val p = pal
    Box(Modifier.size(48.dp, 28.dp).clip(CircleShape).background(if (on) p.good else p.s3).border(OUTLINE, p.line2, CircleShape).padding(3.dp)) {
        Box(Modifier.align(if (on) Alignment.CenterEnd else Alignment.CenterStart).size(22.dp).clip(CircleShape).background(p.s1).border(OUTLINE, p.line2, CircleShape))
    }
}

/** Leaving a guest account deletes it (there's no way back in to a guest), so ask first */
@Composable
fun LeaveGuestSheet() {
    val s = LocalApp.current; var busy by remember { mutableStateOf(false) }
    H2("Leave without saving?")
    Small("A guest account can't be opened again once you leave, so its levels, friends and history will be deleted. To keep them, add your email first.")
    Btn("Delete and leave", Modifier.fillMaxWidth(), kind = "danger", busy = busy) {
        busy = true
        s.launch { try { s.game.deleteAccount() } catch (_: Exception) { }; s.sheet = null; s.signOut() }
    }
    Btn("Keep playing", Modifier.fillMaxWidth(), kind = "ghost") { s.sheet = null }
}

/** A guest keeps their account by adding an email: a 6-digit code, then a password for next time. */
@Composable
fun KeepGuestCard() {
    val s = LocalApp.current; val p = pal
    var email by remember { mutableStateOf("") }; var code by remember { mutableStateOf("") }; var pass by remember { mutableStateOf("") }
    var step by remember { mutableIntStateOf(0) }; var busy by remember { mutableStateOf(false) }; var msg by remember { mutableStateOf<String?>(null) }
    fun run(block: suspend () -> Unit) = s.launch { busy = true; msg = null; try { block() } catch (e: Exception) { msg = e.message } finally { busy = false } }
    CardBox(border = p.gold) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { Icon("user", 22.dp, p.goldText); H2("You're playing as a guest") }
        Small("Add your email to keep your levels, friends and history, and to sign in on another phone. If you sign out or uninstall, a guest account is gone.")
        if (step == 0) {
            Field(email, { email = it.trim() }, "you@example.com", keyboard = androidx.compose.ui.text.input.KeyboardType.Email, tag = "keep-email")
            Btn("Send me a code", Modifier.fillMaxWidth(), kind = "cta", busy = busy, enabled = email.contains("@")) { run { s.api.keepGuestEmail(email.lowercase()); step = 1 } }
        } else {
            Small(tr("We sent a 6-digit code to {0}.").replace("{0}", email))
            Field(code, { code = it.filter { c -> c.isDigit() }.take(8) }, "6-digit code", keyboard = androidx.compose.ui.text.input.KeyboardType.Number, tag = "keep-code")
            Field(pass, { pass = it }, "Choose a password (8+ characters)", keyboard = androidx.compose.ui.text.input.KeyboardType.Password, password = true, tag = "keep-pass")
            Btn("Keep my account", Modifier.fillMaxWidth(), kind = "cta", busy = busy, enabled = code.length >= 6 && pass.length >= 8) {
                run { s.api.keepGuestConfirm(email.lowercase(), code, pass); s.refreshProfile(); s.toast("Saved! Your account is yours to keep 🎉") }
            }
            Txt("Use a different email", Modifier.press(label = "Use a different email") { step = 0; code = "" }.padding(6.dp), 13.sp, color = p.goldText)
        }
        msg?.let { Txt(it, size = 13.sp, color = p.bad) }
    }
}

@Composable
fun ThemePicker() {
    val s = LocalApp.current; val p = pal
    Small("Theme")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        // Auto follows the phone; Light and Dark stay put
        val auto = Palette("system", "Auto", s.systemDark, THEMES[0].bg, THEMES[0].bg2, THEMES[0].s1, THEMES[0].s2, THEMES[0].s3, THEMES[0].ink, THEMES[0].ink2, THEMES[0].muted,
            THEMES[0].line, THEMES[0].line2, THEMES[1].bg, THEMES[0].p2, THEMES[0].gold, THEMES[0].goldInk, THEMES[0].goldText, THEMES[0].good, THEMES[0].bad, THEMES[0].scrim)
        (listOf(auto) + THEMES).forEach { th ->
            val on = s.theme == th.id; val shape = RoundedCornerShape(16.dp)
            Column(Modifier.weight(1f).press(label = th.name) { s.theme = th.id; s.saveSettings() }.clip(shape).background(p.s1).border(if (on) 2.5.dp else OUTLINE, if (on) p.gold else p.outline, shape).padding(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(th.bg).border(OUTLINE, p.line2, RoundedCornerShape(12.dp))) {
                    Box(Modifier.align(Alignment.BottomStart).padding(5.dp).size(15.dp).clip(CircleShape).background(th.p1))
                    Box(Modifier.align(Alignment.TopEnd).padding(5.dp).size(15.dp).clip(CircleShape).background(th.p2))
                }
                Txt(th.name, size = 11.5.sp, weight = FontWeight.Medium, color = p.ink2, lines = 1)
            }
        }
    }
}

fun openStore(ctx: Context) {
    try { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    catch (_: Exception) { openUrl(ctx, AppInfo.PLAY_URL) }
}
/** Play installs update from Play; a downloaded APK updates from the website */
fun openUpdate(ctx: Context) = if (AppInfo.fromPlay(ctx)) openStore(ctx) else openUrl(ctx, AppInfo.APK_URL)

// ================================================================ sheets
@Composable
fun FeedbackSheet(kind: String, shot: android.graphics.Bitmap? = null) {
    val s = LocalApp.current; val p = pal
    var k by remember { mutableStateOf(kind) }
    var body by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var withShot by remember { mutableStateOf(shot != null) }
    H2(if (k == "bug") "Report a problem" else "Send an idea")
    Seg("About", listOf("Problem" to (k == "bug"), "Idea" to (k == "idea"), "Other" to (k == "other"))) { k = listOf("bug", "idea", "other")[it] }
    Field(body, { body = it.take(2000) }, if (k == "bug") "What happened? What did you expect?" else "Tell us your idea", tag = "feedback", multi = true)
    if (shot != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        androidx.compose.foundation.Image(shot.asImageBitmap(), contentDescription = "Screenshot", modifier = Modifier.height(120.dp).clip(RoundedCornerShape(10.dp)))
        Column(Modifier.weight(1f)) {
            Txt("Screenshot attached", weight = FontWeight.SemiBold)
            Small("Taken when you shook the phone. Check nothing private is on it.")
            ToggleLine("Send the screenshot", withShot) { withShot = it }
        }
    }
    Small("Your app version and phone model are sent with it, so we can fix things faster.")
    Btn("Send", Modifier.fillMaxWidth(), kind = "cta", busy = busy, enabled = body.isNotBlank()) {
        busy = true
        s.launch {
            try {
                if (shot != null && withShot) s.game.sendFeedbackShot(k, body.trim(), shotText(shot)) else s.game.sendFeedback(k, body.trim())
                s.sheet = null; s.toast("Thanks! We read every message.")
            } catch (e: Exception) { s.toast(s.errorText(e)) } finally { busy = false }
        }
    }
}

@Composable
private fun ToggleLine(label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.press(label = label) { onChange(!on) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Switch(on); Txt(label, size = 13.sp)
    }
}

/** a small JPEG, as text, so it fits in the feedback row */
private fun shotText(b: android.graphics.Bitmap): String {
    val w = 540; val h = (b.height * w.toFloat() / b.width).toInt().coerceAtLeast(1)
    val small = android.graphics.Bitmap.createScaledBitmap(b, w, h, true)
    val out = java.io.ByteArrayOutputStream(); small.compress(android.graphics.Bitmap.CompressFormat.JPEG, 55, out)
    return android.util.Base64.encodeToString(out.toByteArray(), android.util.Base64.NO_WRAP)
}

@Composable
fun ChangePasswordSheet() {
    val s = LocalApp.current; val p = pal
    val email = s.api.email ?: ""
    var step by remember { mutableStateOf(0) }
    var code by remember { mutableStateOf("") }; var pass by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }; var msg by remember { mutableStateOf<String?>(null) }
    fun run(block: suspend () -> Unit) { busy = true; msg = null; s.scope.launch { try { block() } catch (e: ApiException) { msg = e.message } finally { busy = false } } }
    H2("Change password")
    if (step == 0) {
        Small("We'll email a 6-digit code to $email. If you signed up with Google, this sets a password too.")
        Btn("Send the code", Modifier.fillMaxWidth(), kind = "cta", busy = busy) { run { s.api.recover(email); step = 1 } }
    } else {
        Small("Type the code from the email and your new password (8 or more characters).")
        Field(code, { code = it.filter { c -> c.isDigit() }.take(8) }, "6-digit code", keyboard = KeyboardType.Number, tag = "code")
        Field(pass, { pass = it }, "New password", keyboard = KeyboardType.Password, tag = "new-password", password = true)
        Btn("Save new password", Modifier.fillMaxWidth(), kind = "cta", busy = busy, enabled = code.length >= 6 && pass.length >= 8) {
            run { s.api.resetWithCode(email, code, pass); s.sheet = null; s.toast("Password changed") }
        }
    }
    msg?.let { Txt(it, size = 13.sp, color = p.bad) }
}

@Composable
fun ChangeUsernameSheet() {
    val s = LocalApp.current; val p = pal
    var name by remember { mutableStateOf(s.profile?.card?.username ?: "") }
    var busy by remember { mutableStateOf(false) }; var msg by remember { mutableStateOf<String?>(null) }
    H2("Change username")
    Small("3 to 16 letters, numbers or _. Friends find you by it, and you can change it once a month.")
    Field(name, { name = it.lowercase().filter { c -> c.isLetterOrDigit() || c == '_' }.take(16); msg = null }, "username", tag = "new-username")
    Btn("Save", Modifier.fillMaxWidth(), kind = "cta", busy = busy, enabled = name.length >= 3 && name != s.profile?.card?.username) {
        busy = true
        s.launch {
            try {
                when (val r = s.game.changeUsername(name)) {
                    "ok" -> { s.refreshProfile(); s.sheet = null; s.toast(tr("You're @{0} now").replace("{0}", name)) }
                    "taken" -> msg = tr("Someone already has that one")
                    "too_soon" -> msg = tr("You changed it less than a month ago")
                    else -> msg = tr("Use 3 to 16 letters, numbers or _")
                }
            } catch (e: Exception) { msg = s.errorText(e) } finally { busy = false }
        }
    }
    msg?.let { Txt(it, size = 13.sp, color = p.bad, raw = true) }
}

/** Everything we keep about you, as a JSON file you can save or send anywhere */
fun exportMyData(ctx: Context, s: io.github.dante3750.twominds.AppState) = s.launch {
    val json = s.game.exportData()
    val dir = java.io.File(ctx.cacheDir, "share").apply { mkdirs() }
    val f = java.io.File(dir, "two-minds-my-data.json"); f.writeText(json)
    val uri = androidx.core.content.FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
    val send = Intent(Intent.ACTION_SEND).setType("application/json").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    ctx.startActivity(Intent.createChooser(send, tr("Save or send your data")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

@Composable
fun WhatsNewSheet() {
    val s = LocalApp.current; val p = pal
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Logo(); H2("What's new", align = TextAlign.Center); Small("Version ${AppInfo.versionName}", align = TextAlign.Center)
    }
    WHATS_NEW.forEach { (icon, text) ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(p.gold.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) { Icon(icon, 20.dp, p.gold) }
            Txt(text, Modifier.weight(1f), 14.5.sp)
        }
    }
    Btn("Got it", Modifier.fillMaxWidth(), kind = "cta") { s.sheet = null }
}

/** Small language button for the sign-in screen: people who don't read English must be able to switch first. */
@Composable
fun LangButton() {
    val s = LocalApp.current; val p = pal; val shape = RoundedCornerShape(999.dp)
    val name = when { Lang.hi -> "हिन्दी"; Lang.ml -> "മലയാളം"; else -> "English" }
    Row(Modifier.press(label = "Language") { s.sheet = { LangSheet() } }.clip(shape).background(p.s1).border(OUTLINE, p.line2, shape).padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon("globe", 18.dp, p.ink2); Txt(name, size = 13.5.sp, weight = FontWeight.Medium, raw = true)
    }
}

@Composable
private fun LangSheet() {
    val s = LocalApp.current; val p = pal
    H2("Language")
    listOf("en" to "English", "hi" to "हिन्दी", "ml" to "മലയാളം").forEach { (code, name) ->
        val on = Lang.lang == code; val shape = RoundedCornerShape(16.dp)
        Row(Modifier.fillMaxWidth().press(label = name) { Lang.set(s.app, code); s.syncLang(); s.sheet = null }.clip(shape).background(if (on) p.s3 else p.bg)
            .border(if (on) 2.5.dp else OUTLINE, if (on) p.gold else p.outline, shape).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Txt(name, Modifier.weight(1f), 17.sp, FontWeight.Medium, raw = true)
            if (on) Icon("check", 20.dp, p.gold)
        }
    }
}

// ================================================================ blocking and reporting
@Composable
fun BlockedScreen() {
    val s = LocalApp.current
    var list by remember { mutableStateOf<List<Card>?>(null) }
    var mutes by remember { mutableStateOf<List<Card>>(emptyList()) }
    LaunchedEffect(Unit) { list = try { s.game.blocks() } catch (e: Exception) { s.toast(s.errorText(e)); emptyList() }; mutes = try { s.game.myMutes() } catch (_: Exception) { emptyList() } }
    Page {
        TopBar("Blocked and muted")
        if (mutes.isNotEmpty()) {
            SectionHead("Muted")
            Small("Still friends, but no invites, challenges or notifications from them.")
            mutes.forEach { c ->
                CardBox {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CardAvatar(c, 40.dp)
                        Column(Modifier.weight(1f)) { Txt(c.name, weight = FontWeight.Bold, lines = 1, raw = true); Small("@${c.username}") }
                        Btn("Unmute", height = 40.dp) { s.launch { s.game.mute(c.id, false); mutes = mutes - c; s.toast(tr("Unmuted {0}").replace("{0}", c.name)) } }
                    }
                }
            }
            SectionHead("Blocked")
        }
        val l = list
        when {
            l == null -> Skeleton()
            l.isEmpty() -> Empty("block", "Nobody blocked", "Blocked players can't add you, challenge you or be matched with you.")
            else -> {
                Small("They can't add you, challenge you or be matched with you.")
                l.forEach { c ->
                    CardBox {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            CardAvatar(c, 40.dp)
                            Column(Modifier.weight(1f)) { Txt(c.name, weight = FontWeight.Bold, lines = 1, raw = true); Small("@${c.username}") }
                            Btn("Unblock", height = 40.dp) { s.launch { s.game.unblock(c.id); list = l - c; s.toast("Unblocked ${c.name}") } }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ReportSheet(c: Card, match: String? = null) {
    val s = LocalApp.current; val p = pal
    var reason by remember { mutableStateOf<String?>(null) }
    var note by remember { mutableStateOf("") }
    var block by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    H2("Report ${c.name}")
    Small("What's wrong? Reports are private: they won't know it was you.")
    listOf("name" to "Offensive name or picture", "rude" to "Rude or hurtful messages", "cheating" to "Cheating", "other" to "Something else").forEach { (k, t) ->
        val on = reason == k; val shape = RoundedCornerShape(14.dp)
        Row(Modifier.fillMaxWidth().press(label = t) { reason = k }.clip(shape).background(if (on) p.s3 else p.bg).border(1.dp, if (on) p.gold else p.line, shape).padding(14.dp),
            verticalAlignment = Alignment.CenterVertically) { Txt(t, Modifier.weight(1f), 14.5.sp); if (on) Icon("check", 18.dp, p.gold) }
    }
    Field(note, { note = it.take(300) }, "Anything else we should know? (optional)", tag = "report-note")
    ToggleRow("block", "Also block ${c.name}", null, block, last = true) { block = it }
    Btn("Send report", Modifier.fillMaxWidth(), kind = "cta", busy = busy, enabled = reason != null) {
        busy = true
        s.launch {
            try { s.game.reportPlayer(c.id, reason!!, note.trim().ifBlank { null }, match, block); s.sheet = null; s.toast(if (block) "Reported and blocked" else "Thanks, we'll take a look"); if (block) s.back() }
            finally { busy = false }
        }
    }
}

@Composable
fun BlockSheet(c: Card) {
    val s = LocalApp.current; var busy by remember { mutableStateOf(false) }
    H2("Block ${c.name}?")
    Small("They won't be able to add you, challenge you or be matched with you, and you'll stop being friends. They aren't told. You can unblock them in Settings.")
    Btn("Yes, block", Modifier.fillMaxWidth(), kind = "cta", color = pal.bad, busy = busy) {
        busy = true
        s.launch { try { s.game.block(c.id); s.sheet = null; s.toast("${c.name} is blocked"); s.back() } finally { busy = false } }
    }
    Btn("Cancel", Modifier.fillMaxWidth(), kind = "ghost") { s.sheet = null }
}

// ================================================================ full-screen states
@Composable
fun OfflineScreen() {
    val s = LocalApp.current; val p = pal
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(84.dp).clip(CircleShape).background(p.s1).border(OUTLINE, p.line2, CircleShape), contentAlignment = Alignment.Center) { Icon("wifi", 38.dp, p.muted) }
            H1("No internet", align = TextAlign.Center)
            Small("Two Minds needs the internet to play. Check your Wi-Fi or mobile data, then try again.", align = TextAlign.Center)
            Btn("Try again", Modifier.widthIn(min = 200.dp), kind = "cta", icon = "repeat") { s.retry() }
        }
    }
}

@Composable
fun UpdateScreen() {
    val p = pal; val ctx = LocalContext.current
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Logo(big = true)
            H1("Time to update", align = TextAlign.Center)
            Small("This version of Two Minds is too old to play. Update to keep your progress and friends: it takes a minute.", align = TextAlign.Center)
            Btn("Update now", Modifier.widthIn(min = 220.dp), kind = "cta", icon = "download") { openUpdate(ctx) }
            Small("Version ${AppInfo.versionName}", align = TextAlign.Center)
        }
    }
}

/** Top-of-home banners: a message from us (config notice) and "update available". */
@Composable
fun HomeBanners() {
    val s = LocalApp.current; val p = pal; val ctx = LocalContext.current
    s.config.noticeFor(Lang.lang)?.let { text ->
        val shape = RoundedCornerShape(18.dp)
        Row(Modifier.fillMaxWidth().clip(shape).background(p.gold.copy(alpha = 0.14f)).border(1.dp, p.gold.copy(alpha = 0.4f), shape).padding(14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon("info", 22.dp, p.gold); Txt(text, Modifier.weight(1f), 13.5.sp, raw = true)
        }
    }
    if (s.canUpdate && !s.updateDismissed) {
        val shape = RoundedCornerShape(18.dp)
        Row(Modifier.fillMaxWidth().clip(shape).background(p.s1).border(OUTLINE, p.line2, shape).padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.weight(1f).press(label = "Update available") { openUpdate(ctx) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon("download", 22.dp, p.good)
                Column { Txt("Update available", weight = FontWeight.Bold); Small("New features and fixes") }
            }
            Box(Modifier.size(40.dp).press(label = "Not now") { s.updateDismissed = true }, contentAlignment = Alignment.Center) { Icon("close", 18.dp, p.muted) }
        }
    }
}

// ================================================================ admin: feedback, reports, crashes
@Composable
fun AdminInboxScreen() {
    val s = LocalApp.current; val p = pal
    var data by remember { mutableStateOf<org.json.JSONObject?>(null) }
    var tab by remember { mutableStateOf(0) }
    suspend fun load() { data = try { s.game.adminInbox() } catch (e: Exception) { s.toast(s.errorText(e)); org.json.JSONObject() } }
    LaunchedEffect(Unit) { load() }
    Page {
        TopBar("Admin inbox")
        val d = data ?: run { Skeleton(); return@Page }
        fun arr(k: String) = d.optJSONArray(k)?.let { a -> (0 until a.length()).map { a.getJSONObject(it) } } ?: emptyList()
        val fb = arr("feedback"); val rp = arr("reports"); val cr = arr("crashes")
        Seg("Show", listOf("Feedback · ${fb.size}" to (tab == 0), "Reports · ${rp.size}" to (tab == 1), "Crashes · ${cr.size}" to (tab == 2))) { tab = it }
        when (tab) {
            0 -> if (fb.isEmpty()) Empty("inbox", "All read", "New feedback shows up here.") else fb.forEach { f ->
                CardBox {
                    Row { Pill(f.optString("kind"), null, if (f.optString("kind") == "bug") p.bad else p.good); Spacer(Modifier.weight(1f)); Small(f.optString("at").take(10)) }
                    Txt(f.optString("body"), raw = true)
                    Small("${f.optJSONObject("by")?.optString("name")} · ${f.optString("version")} · ${f.optString("device")}")
                    Btn("Done", height = 40.dp) { s.launch { s.game.adminClose("feedback", f.getLong("id")); load() } }
                }
            }
            1 -> if (rp.isEmpty()) Empty("check", "No reports", "Player reports show up here.") else rp.forEach { r ->
                val who = r.optJSONObject("player")
                CardBox {
                    Txt("@${who?.optString("username")} · ${r.optString("reason")}", weight = FontWeight.Bold, raw = true)
                    if (r.optString("note").isNotBlank() && !r.isNull("note")) Txt(r.optString("note"), raw = true)
                    Small("Reported by ${r.optJSONObject("by")?.optString("name")} · ${r.optInt("count")} people reported them")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (who != null) Btn("Profile", height = 40.dp) { s.go(Route.Player(who.getString("id"))) }
                        Btn("Done", height = 40.dp) { s.launch { s.game.adminClose("report", r.getLong("id")); load() } }
                    }
                }
            }
            else -> if (cr.isEmpty()) Empty("check", "No crashes", "Crashes from the last 30 days show up here.") else cr.forEach { c ->
                var open by remember { mutableStateOf(false) }
                CardBox(Modifier.press { open = !open }) {
                    Txt(c.optString("first"), weight = FontWeight.Bold, raw = true, lines = 3)
                    Small("${c.optInt("count")}× · ${c.optInt("users")} players · last ${c.optString("last").take(16).replace('T', ' ')} · ${c.optString("version")}")
                    if (open) Txt(c.optString("stack"), size = 11.sp, raw = true)
                }
            }
        }
    }
}

/** everything we keep about you, as a JSON file you can save or send anywhere */
fun exportData(ctx: android.content.Context, s: io.github.dante3750.twominds.AppState) {
    val p = s.profile ?: return
    val o = org.json.JSONObject()
        .put("name", p.card.name).put("username", p.card.username).put("friend_code", p.code).put("joined", p.createdAt)
        .put("played", p.played).put("won", p.won).put("lost", p.lost).put("drawn", p.drawn)
        .put("correct", p.correct).put("answered", p.answered).put("best_score", p.bestScore)
        .put("streak_now", p.streakCur).put("streak_best", p.streakBest).put("season_points", p.seasonPts)
        .put("badges", org.json.JSONArray(p.badges))
        .put("topics", org.json.JSONObject().apply { p.topics.forEach { (k, v) -> put(k, org.json.JSONObject().put("xp", v.xp).put("played", v.played).put("won", v.won).put("best", v.best)) } })
        .put("settings", org.json.JSONObject().put("theme", s.theme).put("language", Lang.lang).put("sound", s.sound).put("vibrate", s.vibrate))
    val dir = java.io.File(ctx.cacheDir, "share").apply { mkdirs() }
    val f = java.io.File(dir, "two-minds-my-data.json"); f.writeText(o.toString(2))
    val uri = androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
    ctx.startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND).setType("application/json")
        .putExtra(android.content.Intent.EXTRA_STREAM, uri).addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION), tr("Download my data")))
}
