package io.github.dante3750.twominds.data

import android.content.Context
import io.github.dante3750.twominds.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

const val LINK = "twominds://login"
/** Email links land here first; the page hands the sign-in to the app (twominds://login?...). */
const val WEB_LOGIN = "https://dante3750.github.io/two-minds/login/"

class ApiException(message: String, val code: String? = null) : Exception(message)

/**
 * The whole server conversation: email-code sign-in (Supabase Auth) and the game's database functions
 * (Supabase REST "rpc"). Plain HTTPS + org.json, no SDK.
 */
class Api(context: Context) {
    val url = BuildConfig.SUPABASE_URL.trimEnd('/')
    private val key = BuildConfig.SUPABASE_ANON_KEY
    val configured get() = url.startsWith("http") && key.isNotBlank()

    private val prefs = context.getSharedPreferences("session", Context.MODE_PRIVATE)
    private val http = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS).callTimeout(30, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true).build()
    private val json = "application/json".toMediaType()
    private val refreshLock = Mutex()

    var userId: String? = prefs.getString("user", null); private set
    var email: String? = prefs.getString("email", null); private set
    private var access: String? = prefs.getString("access", null)
    private var refresh: String? = prefs.getString("refresh", null)
    private var expiresAt: Long = prefs.getLong("expires", 0)
    val signedIn get() = refresh != null && userId != null

    private fun save(o: JSONObject) {
        access = o.getString("access_token"); refresh = o.getString("refresh_token")
        expiresAt = System.currentTimeMillis() / 1000 + o.optLong("expires_in", 3600) - 60
        val user = o.optJSONObject("user")
        if (user != null) { userId = user.getString("id"); email = user.optString("email", email ?: "") }
        prefs.edit().putString("access", access).putString("refresh", refresh).putLong("expires", expiresAt)
            .putString("user", userId).putString("email", email).apply()
    }

    fun signOut() {
        access = null; refresh = null; userId = null; email = null
        prefs.edit().clear().apply()
    }

    // ---------- sign-in with a 6-digit email code
    // The email carries a sign-in link (and a 6-digit code when the project's email template includes one).
    // The link opens WEB_LOGIN, which passes the tokens to the app as twominds://login?access_token=...
    suspend fun sendCode(address: String) {
        post("/auth/v1/otp?redirect_to=" + java.net.URLEncoder.encode(WEB_LOGIN, "UTF-8"),
            JSONObject().put("email", address).put("create_user", true), auth = false)
    }

    /**
     * Email + password. Signs in, or creates the account if this email is new.
     * Returns true when signed in, false when a 6-digit code was emailed to confirm the address
     * (then call [confirmWithCode]).
     */
    suspend fun signInWithPassword(address: String, password: String): Boolean {
        val body = JSONObject().put("email", address).put("password", password)
        try {
            save(post("/auth/v1/token?grant_type=password", body, auth = false) as JSONObject); return true
        } catch (e: ApiException) {
            if (e.code == "email_not_confirmed") { resendSignupCode(address); return false }
            if (e.code != "invalid_credentials" && e.code != "400") throw e
        }
        if (password.length < 8) throw ApiException("Wrong password for this email (new accounts need at least 8 characters).")
        val o = try { post("/auth/v1/signup", body, auth = false) as JSONObject } catch (e: ApiException) {
            if (e.code == "user_already_exists" || e.code == "422" || e.message?.contains("already registered", true) == true)
                throw ApiException("Wrong password for this email.")
            if (e.code == "over_email_send_rate_limit" || e.code == "429")
                throw ApiException("Wrong password for this email. If this is a new account, too many people signed up just now, so try again in an hour.")
            throw e
        }
        // An existing account comes back with no identities: the password was wrong.
        val ids = o.optJSONObject("user")?.optJSONArray("identities") ?: o.optJSONArray("identities")
        if (!o.has("access_token") && ids != null && ids.length() == 0) throw ApiException("Wrong password for this email.")
        if (!o.has("access_token")) return false
        save(o); return true
    }

    val googleReady get() = BuildConfig.GOOGLE_CLIENT_ID.isNotBlank()

    /** Signs in (or creates the account) with a Google ID token from the phone's account picker. */
    suspend fun signInWithGoogle(idToken: String, rawNonce: String) {
        save(post("/auth/v1/token?grant_type=id_token",
            JSONObject().put("provider", "google").put("id_token", idToken).put("nonce", rawNonce), auth = false) as JSONObject)
    }

    /** A guest account (Supabase anonymous sign-in): play now, add an email later to keep it. */
    suspend fun signInAsGuest() {
        val o = try { post("/auth/v1/signup", JSONObject().put("data", JSONObject()), auth = false) as JSONObject } catch (e: ApiException) {
            throw ApiException("Guest play isn't available right now. Sign in with email or Google instead.")
        }
        save(o)
    }

    /** Keep a guest account: step 1 emails a 6-digit code to the new address. */
    suspend fun keepGuestEmail(address: String) {
        send("PUT", "/auth/v1/user", JSONObject().put("email", address))
    }
    /** Step 2: the code from that email, then the password for next time. */
    suspend fun keepGuestConfirm(address: String, code: String, password: String) {
        if (password.length < 8) throw ApiException("Use a password of at least 8 characters.")
        save(verify("email_change", address, code))
        send("PUT", "/auth/v1/user", JSONObject().put("password", password))
        email = address; prefs.edit().putString("email", address).apply()
    }

    /** Confirms a new account with the 6-digit code from the email, and signs in. */
    suspend fun confirmWithCode(address: String, code: String) {
        save(verify("signup", address, code))
    }

    suspend fun resendSignupCode(address: String) {
        post("/auth/v1/resend", JSONObject().put("type", "signup").put("email", address), auth = false)
    }

    /** Emails a 6-digit code (and a link, for older versions of the app) to set a new password. */
    suspend fun recover(address: String) {
        post("/auth/v1/recover?redirect_to=" + java.net.URLEncoder.encode(WEB_LOGIN, "UTF-8"), JSONObject().put("email", address), auth = false)
    }

    /** Checks the reset code, signs in, and sets the new password. */
    suspend fun resetWithCode(address: String, code: String, newPassword: String) {
        if (newPassword.length < 8) throw ApiException("Use a password of at least 8 characters.")
        save(verify("recovery", address, code))
        send("PUT", "/auth/v1/user", JSONObject().put("password", newPassword))
    }

    private suspend fun verify(type: String, address: String, code: String): JSONObject = try {
        post("/auth/v1/verify", JSONObject().put("type", type).put("email", address).put("token", code.filter { it.isDigit() }), auth = false) as JSONObject
    } catch (e: ApiException) {
        if (e.code == "otp_expired" || e.code == "403" || e.message?.contains("expired", true) == true || e.message?.contains("invalid", true) == true)
            throw ApiException("That code is wrong or has expired. Check the newest email, or tap Send a new code.")
        throw e
    }

    /** Finishes sign-in from the email link. Returns false if the link isn't a sign-in link. */
    suspend fun signInFromLink(link: String): Boolean {
        if (!link.startsWith(LINK)) return false
        val parts = link.substringAfter('#', link.substringAfter('?', "")).split('&')
            .mapNotNull { kv -> kv.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0] to java.net.URLDecoder.decode(it[1], "UTF-8") } }.toMap()
        parts["error_description"]?.let { throw ApiException(if (it.contains("expired", true) || it.contains("invalid", true)) "That sign-in link has expired. Ask for a new one." else it) }
        val at = parts["access_token"] ?: return false
        val rt = parts["refresh_token"] ?: return false
        val user = withContext(Dispatchers.IO) {
            val req = Request.Builder().url("$url/auth/v1/user").header("apikey", key).header("Authorization", "Bearer $at").get().build()
            parse(execute(req)) as JSONObject
        }
        save(JSONObject().put("access_token", at).put("refresh_token", rt)
            .put("expires_in", parts["expires_in"]?.toLongOrNull() ?: 3600).put("user", user))
        return true
    }

    suspend fun verifyCode(address: String, code: String) {
        val o = post("/auth/v1/verify", JSONObject().put("type", "email").put("email", address).put("token", code), auth = false) as JSONObject
        save(o)
    }

    /** for the live (websocket) channel */
    val anonKey get() = key
    suspend fun bearer(): String? = token()
    fun webSocket(req: Request, l: okhttp3.WebSocketListener): okhttp3.WebSocket = http.newBuilder().pingInterval(20, TimeUnit.SECONDS).build().newWebSocket(req, l)

    private suspend fun token(): String? {
        if (refresh == null) return null
        if (access != null && System.currentTimeMillis() / 1000 < expiresAt) return access
        return refreshLock.withLock {
            if (access != null && System.currentTimeMillis() / 1000 < expiresAt) return@withLock access
            try {
                val o = post("/auth/v1/token?grant_type=refresh_token", JSONObject().put("refresh_token", refresh), auth = false) as JSONObject
                save(o); access
            } catch (e: ApiException) {
                if (e.code == "400" || e.code == "401") signOut()       // the sign-in was revoked or expired
                throw e
            }
        }
    }

    // ---------- database functions
    suspend fun rpc(fn: String, args: JSONObject = JSONObject()): Any? = post("/rest/v1/rpc/$fn", args, auth = true)

    suspend fun select(path: String): JSONArray = withContext(Dispatchers.IO) {
        val req = Request.Builder().url("$url/rest/v1/$path").headers(true).get().build()
        parse(execute(req)) as? JSONArray ?: JSONArray()
    }

    private suspend fun send(method: String, path: String, body: JSONObject): Any? {
        val bearer = token()
        return withContext(Dispatchers.IO) {
            val req = Request.Builder().url(url + path).apply {
                header("apikey", key); header("Content-Type", "application/json")
                if (bearer != null) header("Authorization", "Bearer $bearer")
            }.method(method, body.toString().toRequestBody(json)).build()
            parse(execute(req))
        }
    }

    private suspend fun post(path: String, body: JSONObject, auth: Boolean): Any? {
        val bearer = if (auth) token() else null
        return withContext(Dispatchers.IO) {
            val req = Request.Builder().url(url + path).apply {
                header("apikey", key); header("Content-Type", "application/json")
                if (bearer != null) header("Authorization", "Bearer $bearer")
            }.post(body.toString().toRequestBody(json)).build()
            parse(execute(req))
        }
    }

    private suspend fun Request.Builder.headers(auth: Boolean): Request.Builder {
        header("apikey", key)
        (if (auth) token() else null)?.let { header("Authorization", "Bearer $it") }
        return this
    }

    private fun execute(req: Request): Pair<Int, String> {
        if (!configured) throw ApiException("This build isn't connected to the game server yet.")
        // a dropped connection gets one quiet retry before the player sees anything
        repeat(2) { attempt ->
            try {
                http.newCall(req).execute().use { r -> return r.code to (r.body?.string() ?: "") }
            } catch (e: IOException) {
                if (attempt == 0) Thread.sleep(700) else throw ApiException("Can't reach the server. Check your internet.", "network")
            }
        }
        throw ApiException("Can't reach the server. Check your internet.", "network")
    }

    private fun parse(res: Pair<Int, String>): Any? {
        val (code, text) = res
        if (code in 200..299) {
            val t = text.trim()
            return when {
                t.isEmpty() || t == "null" -> null
                t.startsWith("{") -> JSONObject(t)
                t.startsWith("[") -> JSONArray(t)
                else -> t.trim('"')
            }
        }
        val o = try { JSONObject(text) } catch (_: Exception) { JSONObject() }
        val msg = o.optString("message").ifBlank { o.optString("msg") }.ifBlank { o.optString("error_description") }.ifBlank { "Something went wrong ($code)" }
        throw ApiException(friendly(msg), o.optString("error_code").ifBlank { if (o.has("code")) o.optString("code") else code.toString() })
    }

    private fun friendly(m: String) = when {
        m.contains("Password should be", true) -> "Use a password of at least 6 characters."
        m.contains("rate limit", true) || m.contains("only request this after", true) -> "Too many emails sent from the app just now. Try again in an hour."
        m.contains("expired", true) || m.contains("invalid", true) && m.contains("otp", true) -> "That code didn't work. Check the newest email, or ask for a new code."
        else -> m
    }
}
