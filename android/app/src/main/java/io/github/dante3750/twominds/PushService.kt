package io.github.dante3750.twominds

import android.content.Context
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import io.github.dante3750.twominds.data.Api
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONObject

/** Receives instant notifications from Firebase and keeps this phone's address up to date on the server. */
class PushService : FirebaseMessagingService() {
    override fun onMessageReceived(message: RemoteMessage) { Alerts.fromPush(applicationContext, message.data) }
    override fun onNewToken(token: String) { Push.save(applicationContext, token) }
}

object Push {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Call when signed in: tells the server where to send this phone's notifications. */
    fun register(ctx: Context) {
        try { FirebaseMessaging.getInstance().token.addOnSuccessListener { save(ctx.applicationContext, it) } } catch (_: Exception) { }
    }

    fun save(ctx: Context, token: String) {
        val p = ctx.getSharedPreferences("alerts", Context.MODE_PRIVATE)
        p.edit().putString("push_token", token).apply()
        scope.launch {
            val api = Api(ctx)
            if (!api.signedIn) return@launch
            try { api.rpc("save_push_token", JSONObject().put("p_token", token)) } catch (_: Exception) { }
        }
    }

    /** On sign-out: this phone stops getting that account's notifications. */
    suspend fun forget(ctx: Context, api: Api) {
        val t = ctx.getSharedPreferences("alerts", Context.MODE_PRIVATE).getString("push_token", null) ?: return
        try { api.rpc("drop_my_push_token", JSONObject().put("p_token", t)) } catch (_: Exception) { }
    }
}
