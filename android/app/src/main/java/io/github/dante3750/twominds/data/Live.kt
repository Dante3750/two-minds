package io.github.dante3750.twominds.data

import kotlinx.coroutines.*
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject

/**
 * A Supabase Realtime "broadcast" channel over a websocket (the Phoenix protocol), no SDK.
 * Used by live Draw & Guess to push pen lines to the other phone as they're drawn. Nothing is stored; if the socket
 * can't connect, the screen falls back to the copy saved on the server, so this is best-effort by design.
 */
class LiveChannel(private val api: Api, private val name: String, private val onEvent: (String, JSONObject) -> Unit) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var ws: WebSocket? = null
    private var ref = 0
    @Volatile var joined = false; private set
    private val topic get() = "realtime:$name"
    private var closed = false

    fun open() {
        connect()
        // Phoenix wants a heartbeat about every 30 seconds
        scope.launch { while (isActive) { delay(25_000); ws?.send(JSONObject().put("topic", "phoenix").put("event", "heartbeat").put("payload", JSONObject()).put("ref", "${++ref}").toString()) } }
    }

    private fun connect() {
        scope.launch {
            val tok = try { api.bearer() } catch (_: Exception) { null }
            val url = api.url.replaceFirst("https://", "wss://").replaceFirst("http://", "ws://") + "/realtime/v1/websocket?apikey=${api.anonKey}&vsn=1.0.0"
            val req = try { Request.Builder().url(url).build() } catch (_: Exception) { return@launch }
            ws = api.webSocket(req, object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    val cfg = JSONObject().put("broadcast", JSONObject().put("self", false).put("ack", false))
                        .put("presence", JSONObject().put("key", "")).put("private", false)
                    val payload = JSONObject().put("config", cfg).apply { if (tok != null) put("access_token", tok) }
                    webSocket.send(msg("phx_join", payload, join = true))
                }
                override fun onMessage(webSocket: WebSocket, text: String) {
                    val o = try { JSONObject(text) } catch (_: Exception) { return }
                    when (o.optString("event")) {
                        "phx_reply" -> if (o.optString("topic") == topic && o.optJSONObject("payload")?.optString("status") == "ok") joined = true
                        "broadcast" -> {
                            val p = o.optJSONObject("payload") ?: return
                            val ev = p.optString("event"); val body = p.optJSONObject("payload") ?: JSONObject()
                            scope.launch { onEvent(ev, body) }
                        }
                    }
                }
                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) { joined = false; retry() }
                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) { joined = false }
            })
        }
    }

    private fun retry() { if (!closed) scope.launch { delay(3000); if (!closed && !joined) { ws?.cancel(); connect() } } }

    private fun msg(event: String, payload: JSONObject, join: Boolean = false) =
        JSONObject().put("topic", topic).put("event", event).put("payload", payload).put("ref", "${++ref}").put("join_ref", "1").toString()

    /** send to everyone else on the channel; quietly does nothing until joined */
    fun send(event: String, body: JSONObject) {
        if (!joined) return
        ws?.send(msg("broadcast", JSONObject().put("type", "broadcast").put("event", event).put("payload", body)))
    }

    fun close() { closed = true; joined = false; try { ws?.close(1000, null) } catch (_: Exception) { }; scope.cancel() }
}
