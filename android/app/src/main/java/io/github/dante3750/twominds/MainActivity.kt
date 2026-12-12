package io.github.dante3750.twominds

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import android.graphics.Color as AColor
import io.github.dante3750.twominds.ui.Sfx

class MainActivity : ComponentActivity(), android.hardware.SensorEventListener {
    private lateinit var state: AppState
    private var lastShake = 0L

    // shake the phone: report a problem with a screenshot of what's on screen
    override fun onSensorChanged(e: android.hardware.SensorEvent) {
        val (x, y, z) = Triple(e.values[0] / 9.81f, e.values[1] / 9.81f, e.values[2] / 9.81f)
        if (Math.sqrt((x * x + y * y + z * z).toDouble()) < 2.7) return
        val now = System.currentTimeMillis(); if (now - lastShake < 4000) return; lastShake = now
        if (!state.signedIn || state.sheet != null) return
        val v = window.decorView
        if (v.width == 0 || v.height == 0) return
        val bmp = android.graphics.Bitmap.createBitmap(v.width, v.height, android.graphics.Bitmap.Config.ARGB_8888)
        try {
            android.view.PixelCopy.request(window, bmp, { r ->
                state.sheet = { io.github.dante3750.twominds.screens.FeedbackSheet("bug", if (r == android.view.PixelCopy.SUCCESS) bmp else null) }
            }, android.os.Handler(mainLooper))
        } catch (_: Exception) { state.sheet = { io.github.dante3750.twominds.screens.FeedbackSheet("bug") } }
    }
    override fun onAccuracyChanged(s: android.hardware.Sensor?, a: Int) {}
    private val sensors get() = getSystemService(SENSOR_SERVICE) as android.hardware.SensorManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Sfx.init(this)
        state = (application as? TwoMindsApp)?.state ?: AppState(this)
        setContent {
            val s = remember { state }
            val sysDark = androidx.compose.foundation.isSystemInDarkTheme()
            SideEffect { s.systemDark = sysDark }
            LaunchedEffect(s.theme, sysDark) {
                val light = !s.palette.dark
                enableEdgeToEdge(
                    if (light) SystemBarStyle.light(AColor.TRANSPARENT, AColor.TRANSPARENT) else SystemBarStyle.dark(AColor.TRANSPARENT),
                    if (light) SystemBarStyle.light(AColor.TRANSPARENT, AColor.TRANSPARENT) else SystemBarStyle.dark(AColor.TRANSPARENT),
                )
            }
            App(s)
        }
        linkFrom(intent)
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); linkFrom(intent) }

    private fun linkFrom(i: Intent?) {
        val text = when (i?.action) {
            Intent.ACTION_VIEW -> i.dataString
            Intent.ACTION_SEND -> i.getStringExtra(Intent.EXTRA_TEXT)
            else -> null
        }
        state.openLink(text)
    }

    override fun onResume() {
        super.onResume()
        sensors.getDefaultSensor(android.hardware.Sensor.TYPE_ACCELEROMETER)?.let { sensors.registerListener(this, it, android.hardware.SensorManager.SENSOR_DELAY_UI) }
        Alerts.foreground = true; state.startPolling(); if (state.signedIn) state.launch { state.refreshInbox() } }
    override fun onPause() { super.onPause(); sensors.unregisterListener(this); Alerts.foreground = false; state.stopPolling() }
}

/** Keeps the app state across screen rotations / activity restarts. */
class TwoMindsApp : android.app.Application() {
    val state by lazy { AppState(this) }
    override fun onCreate() { super.onCreate(); io.github.dante3750.twominds.data.CrashLog.install(this); Alerts.schedule(this) }
}
