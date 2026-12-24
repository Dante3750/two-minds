package io.github.dante3750.twominds.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.dante3750.twominds.LocalApp
import io.github.dante3750.twominds.Logo
import io.github.dante3750.twominds.data.ApiException
import io.github.dante3750.twominds.data.COLORS
import io.github.dante3750.twominds.ui.*
import kotlinx.coroutines.launch

private val EMAIL_RE = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")

@Composable
fun SignInScreen() {
    val s = LocalApp.current; val p = pal; val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf(s.api.email ?: "") }
    var password by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var step by remember { mutableStateOf("main") }          // main · confirm · reset
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    val addr = email.trim().lowercase()
    val ok = EMAIL_RE.matches(addr) && password.length >= 6

    fun run(block: suspend () -> Unit) = scope.launch {
        busy = true; msg = null
        try { block() } catch (e: ApiException) { msg = e.message }
        busy = false
    }
    fun go() = run {
        if (s.api.signInWithPassword(addr, password)) s.onSignedIn()
        else { step = "confirm"; code = ""; info = null }
    }

    Page {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { LangButton() }
        Spacer(Modifier.height(8.dp))
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Logo(big = true)
            Txt("Head-to-head trivia. Same question, ten seconds, the fastest right answer wins.", color = p.ink2, align = TextAlign.Center, lineHeight = 22.sp)
        }
        if (!s.api.configured) CardBox { Small("This build isn't connected to the game server yet.") }
        when (step) {
            "confirm" -> CardBox {
                H2("Check your email")
                Small("We sent a 6-digit code to $addr. Type it here to finish creating your account.")
                Field(code, { code = it.filter { c -> c.isDigit() }.take(8) }, "6-digit code", keyboard = KeyboardType.Number, tag = "code",
                    onDone = { if (code.length >= 6) run { s.api.confirmWithCode(addr, code); s.onSignedIn() } })
                Btn("Confirm", Modifier.fillMaxWidth(), kind = "cta", busy = busy, enabled = code.length >= 6) {
                    run { s.api.confirmWithCode(addr, code); s.onSignedIn() }
                }
                CodeLinks(
                    onResend = { run { s.api.resendSignupCode(addr); info = "New code sent. Use the newest email." } },
                    onBack = { step = "main"; msg = null; info = null })
                msg?.let { Txt(it, size = 13.sp, color = p.bad) }
                info?.let { Txt(it, size = 13.sp, color = p.good) }
            }
            "reset" -> CardBox {
                H2("Set a new password")
                Small("We sent a 6-digit code to $addr. Type it with your new password.")
                Field(code, { code = it.filter { c -> c.isDigit() }.take(8) }, "6-digit code", keyboard = KeyboardType.Number, tag = "code")
                Field(newPassword, { newPassword = it }, "New password (8+ characters)", keyboard = KeyboardType.Password, password = true, tag = "newpassword",
                    onDone = { if (code.length >= 6 && newPassword.length >= 8) run { s.api.resetWithCode(addr, code, newPassword); s.onSignedIn() } })
                Btn("Save and sign in", Modifier.fillMaxWidth(), kind = "cta", busy = busy, enabled = code.length >= 6 && newPassword.length >= 8) {
                    run { s.api.resetWithCode(addr, code, newPassword); s.onSignedIn() }
                }
                CodeLinks(
                    onResend = { run { s.api.recover(addr); info = "New code sent. Use the newest email." } },
                    onBack = { step = "main"; msg = null; info = null })
                msg?.let { Txt(it, size = 13.sp, color = p.bad) }
                info?.let { Txt(it, size = 13.sp, color = p.good) }
            }
            else -> CardBox {
                if (s.api.googleReady && s.on("google")) {
                    val ctx = androidx.compose.ui.platform.LocalContext.current
                    GoogleButton(busy) { run { if (io.github.dante3750.twominds.data.googleSignIn(ctx, s.api)) s.onSignedIn() } }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f).height(1.dp).background(p.line))
                        Txt("or with email", Modifier.padding(horizontal = 10.dp), 12.sp, color = p.muted)
                        Box(Modifier.weight(1f).height(1.dp).background(p.line))
                    }
                }
                Label("Your email")
                Field(email, { email = it }, "you@example.com", keyboard = KeyboardType.Email, tag = "email")
                Label("Password")
                Field(password, { password = it }, "8+ characters for a new account", keyboard = KeyboardType.Password, password = true, onDone = { if (ok) go() }, tag = "password")
                Small("New here? This creates your account. Already have one? This signs you in.")
                Btn("Continue", Modifier.fillMaxWidth(), kind = "cta", busy = busy, enabled = ok) { go() }
                Txt("Forgot password?", Modifier.align(Alignment.CenterHorizontally).press(label = "Forgot password") {
                    if (!EMAIL_RE.matches(addr)) { msg = "Type your email first, then tap Forgot password."; return@press }
                    run { s.api.recover(addr); step = "reset"; code = ""; newPassword = ""; info = null }
                }.padding(8.dp), 13.sp, color = p.goldText)
                (msg ?: s.linkError)?.let { Txt(it, size = 13.sp, color = p.bad) }
            }
        }
        if (step == "main" && s.on("guest")) Btn("Just try it first: play as a guest", Modifier.fillMaxWidth(), kind = "ghost", busy = busy) {
            run { s.api.signInAsGuest(); s.onSignedIn() }
        }
        Small("Your account keeps your friends, levels and history on any phone.", Modifier.fillMaxWidth(), align = TextAlign.Center)
    }
}

/** Google's look: white button, the four-colour G. */
@Composable
private fun GoogleButton(busy: Boolean, onClick: () -> Unit) {
    val sh = androidx.compose.foundation.shape.RoundedCornerShape(16.dp)
    Row(Modifier.fillMaxWidth().height(52.dp).press(label = "Continue with Google") { if (!busy) onClick() }.clip(sh).background(Color.White).border(OUTLINE, pal.line2, sh),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(20.dp)) {
            val w = size.width; val st = androidx.compose.ui.graphics.drawscope.Stroke(w * 0.2f)
            val r = androidx.compose.ui.geometry.Size(w * 0.8f, w * 0.8f); val tl = Offset(w * 0.1f, w * 0.1f)
            drawArc(Color(0xFFEA4335), 200f, 110f, false, tl, r, style = st)
            drawArc(Color(0xFFFBBC05), 130f, 70f, false, tl, r, style = st)
            drawArc(Color(0xFF34A853), 40f, 90f, false, tl, r, style = st)
            drawArc(Color(0xFF4285F4), -15f, 55f, false, tl, r, style = st)
            drawRect(Color(0xFF4285F4), Offset(w * 0.5f, w * 0.42f), androidx.compose.ui.geometry.Size(w * 0.45f, w * 0.16f))
        }
        Spacer(Modifier.width(10.dp))
        Txt("Continue with Google", size = 16.sp, weight = androidx.compose.ui.text.font.FontWeight.SemiBold, color = Color(0xFF1F1F1F))
    }
}

@Composable
private fun CodeLinks(onResend: () -> Unit, onBack: () -> Unit) {
    val p = pal
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Txt("Send a new code", Modifier.press(label = "Send a new code") { onResend() }.padding(8.dp), 13.sp, color = p.goldText)
        Txt("Change email", Modifier.press(label = "Change email") { onBack() }.padding(8.dp), 13.sp, color = p.ink2)
    }
    Small("Can't find it? Check spam. It comes from Two Minds.")
}

@Composable
fun SetupScreen() {
    val s = LocalApp.current; val p = pal; val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var user by remember { mutableStateOf("") }
    var touched by remember { mutableStateOf(false) }
    var color by remember { mutableStateOf(COLORS.random()) }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }
    var invite by remember { mutableStateOf("") }
    var agreed by remember { mutableStateOf(false) }
    val suggested = java.text.Normalizer.normalize(name.lowercase(), java.text.Normalizer.Form.NFKD).filter { it in 'a'..'z' || it in '0'..'9' || it == '_' }.take(12)
    val username = if (touched) user else suggested
    val valid = name.isNotBlank() && !name.contains("@") && Regex("^[a-z0-9_]{3,16}$").matches(username)

    Page {
        Spacer(Modifier.height(30.dp))
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Avatar(name.ifBlank { "?" }, color, 96.dp)
            H1(if (name.isNotBlank()) "Hi, ${name.trim()}!" else "What should we call you?", align = TextAlign.Center)
            Small(s.api.email ?: "")
        }
        CardBox {
            Label("Your name"); Field(name, { name = it.take(24) }, "Your first name", tag = "name")
            if (name.contains("@")) Small("That looks like an email. Use your name, so friends know it's you.", color = pal.bad)
            Label("Username")
            Field("@$username", { v -> touched = true; user = v.removePrefix("@").lowercase().filter { it in 'a'..'z' || it in '0'..'9' || it == '_' }.take(16) }, "@username", tag = "username")
            Small("Friends find you by this. 3 to 16 letters, numbers or _.")
            Label("Your colour")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                COLORS.forEach { c ->
                    Box(Modifier.size(34.dp).press(label = "Colour $c") { color = c }.clip(CircleShape).background(hex(c)).then(if (c == color) Modifier.border(3.dp, p.ink, CircleShape) else Modifier),
                        contentAlignment = Alignment.Center) { if (c == color) Icon("check", 16.dp, Color(0xFF140D1F), 3f) }
                }
            }
            Label("Friend's code (optional)")
            Field(invite, { invite = it.take(16) }, "e.g. ABC 123", tag = "invite")
            Small("Got a code from a friend? You'll be friends straight away and you both get the heart frame.")
            msg?.let { Txt(it, size = 13.sp, color = p.bad) }
            // you agree to the community rules before making anything others can see
            Row(Modifier.fillMaxWidth().press(label = "I agree to the Community rules") { agreed = !agreed }.testTag("agree"), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(24.dp).clip(RoundedCornerShape(7.dp)).background(if (agreed) BLUE else p.s2).border(1.5.dp, if (agreed) BLUE else p.line2, RoundedCornerShape(7.dp)), contentAlignment = Alignment.Center) {
                    if (agreed) Icon("check", 15.dp, Color.White, 3f)
                }
                Txt("I agree to the Community rules", Modifier.weight(1f), size = 14.sp)
                Txt("Read", Modifier.press(label = "Read the Community rules") { s.sheet = { RulesText() } }.padding(6.dp), size = 14.sp, weight = FontWeight.SemiBold, color = BLUE)
            }
            Btn("Start playing", Modifier.fillMaxWidth(), kind = "cta", busy = busy, enabled = valid && agreed) {
                scope.launch {
                    busy = true; msg = null
                    try {
                        s.game.createProfile(username, name.trim(), color)
                        s.app.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE).edit().putBoolean("rules_ok", true).apply()
                        if (invite.isNotBlank()) { val r = try { s.game.claimInvite(invite) } catch (_: Exception) { "" }; if (r == "ok") s.toast("You're friends now, and you both got the heart frame ❤️") else s.toast("That friend code didn't work. You can add them on the Friends tab.") }
                        s.refreshProfile(); s.refreshTopics()
                    }
                    catch (e: ApiException) {
                        val m = e.message ?: ""
                        if (m.contains("taken")) { msg = "@$username is taken. Try another."; touched = true; user = username + (10..99).random() } else msg = m
                    }
                    busy = false
                }
            }
        }
    }
}
