package io.github.dante3750.twominds.data

import android.content.Context
import android.os.Build
import io.github.dante3750.twominds.BuildConfig
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Settings the server can change without an app update (public.get_config):
 *  - minVersion: older versions must update before playing
 *  - latestVersion: older versions get a gentle "update available" banner
 *  - notice: a banner for everyone, per language
 *  - off: features switched off for now
 */
data class AppConfig(val minVersion: Int = 0, val latestVersion: Int = 0, val notice: Map<String, String> = emptyMap(), val off: Set<String> = emptySet()) {
    fun noticeFor(lang: String) = notice[lang] ?: notice["en"]
    companion object {
        fun from(o: JSONObject?): AppConfig {
            if (o == null) return AppConfig()
            val n = o.optJSONObject("notice")
            val off = o.optJSONArray("off") ?: JSONArray()
            return AppConfig(
                o.optInt("min_version"), o.optInt("latest_version"),
                n?.keys()?.asSequence()?.associateWith { n.optString(it) }?.filterValues { it.isNotBlank() } ?: emptyMap(),
                (0 until off.length()).map { off.optString(it) }.toSet(),
            )
        }
    }
}

object AppInfo {
    val versionCode get() = BuildConfig.VERSION_CODE
    val versionName: String get() = BuildConfig.VERSION_NAME
    val device: String get() = "${Build.MANUFACTURER} ${Build.MODEL}".trim()
    val android: String get() = "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
    const val PLAY_URL = "https://play.google.com/store/apps/details?id=io.github.dante3750.twominds"
    const val APK_URL = "https://github.com/Dante3750/two-minds/releases/latest"

    /** true when Google Play installed the app (then updates come from Play; otherwise from the website) */
    fun fromPlay(ctx: Context): Boolean = try {
        val installer = if (Build.VERSION.SDK_INT >= 30) ctx.packageManager.getInstallSourceInfo(ctx.packageName).installingPackageName
        else @Suppress("DEPRECATION") ctx.packageManager.getInstallerPackageName(ctx.packageName)
        installer == "com.android.vending"
    } catch (_: Exception) { false }
}

/**
 * Crash reports without any extra service: a crash writes its stack trace to a file before the app closes,
 * and the next start sends it to the server (public.report_crash), then deletes it.
 */
object CrashLog {
    private var installed = false
    private fun file(ctx: Context) = File(ctx.filesDir, "last_crash.txt")

    fun install(ctx: Context) {
        if (installed) return; installed = true
        val app = ctx.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            try {
                val text = buildString {
                    append(e.toString().take(300)).append('\n')
                    append("thread: ").append(thread.name).append('\n')
                    append(e.stackTraceToString().lines().drop(1).take(60).joinToString("\n"))
                }
                file(app).writeText(text)
            } catch (_: Throwable) { }
            previous?.uncaughtException(thread, e)
        }
    }

    /** Sends a crash saved by the last run, if any. Safe to call at every start. */
    suspend fun sendPending(ctx: Context, api: Api) {
        val f = file(ctx)
        if (!f.exists()) return
        val stack = try { f.readText() } catch (_: Exception) { "" }
        try {
            api.rpc("report_crash", JSONObject().put("p_version", "${AppInfo.versionName} (${AppInfo.versionCode})")
                .put("p_device", AppInfo.device).put("p_android", AppInfo.android).put("p_stack", stack))
            f.delete()
        } catch (e: ApiException) {
            if (e.code != "network") f.delete()      // keep it for later only when we were offline
        }
    }
}
