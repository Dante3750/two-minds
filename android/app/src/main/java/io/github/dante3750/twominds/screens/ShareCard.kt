package io.github.dante3750.twominds.screens

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import io.github.dante3750.twominds.R
import io.github.dante3750.twominds.data.AppInfo
import io.github.dante3750.twominds.data.initial
import io.github.dante3750.twominds.ui.tr
import java.io.File

/**
 * A result card to share (WhatsApp first): drawn on notebook paper like the app, 1080×1350 (a phone-friendly 4:5).
 * Words follow the app's language; the link opens the challenge (or the app on Google Play).
 */
object ShareCard {
    private const val W = 1080; private const val H = 1350
    private val PAPER = 0xFFFFFFFF.toInt(); private val INK = 0xFF0F1419.toInt(); private val CARD = 0xFFF7F9F9.toInt()
    private val TOMATO = 0xFFF4212E.toInt(); private val ULTRA = 0xFF7856FF.toInt(); private val MUTED = 0xFF536471.toInt(); private val BLUE = 0xFF1D9BF0.toInt()

    data class Side(val name: String, val color: String, val score: Int)

    /** verdict: w / l / d (from my side) */
    fun share(ctx: Context, me: Side, them: Side, topic: String, topicColor: String, verdict: String, link: String, whatsapp: Boolean) {
        val png = draw(ctx, me, them, topic, topicColor, verdict, link)
        val dir = File(ctx.cacheDir, "share").apply { mkdirs() }
        val f = File(dir, "two-minds-result.png"); f.outputStream().use { png.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
        val text = when (verdict) {
            "w" -> tr("I beat {0} {1}–{2} at {3} on Two Minds! Can you beat me?").fill(them.name, me.score, them.score, tr(topic))
            "l" -> tr("{0} beat me {1}–{2} at {3} on Two Minds. Think you can do better?").fill(them.name, them.score, me.score, tr(topic))
            else -> tr("{0} and I drew {1}–{2} at {3} on Two Minds. Your turn!").fill(them.name, me.score, them.score, tr(topic))
        } + "\n" + link
        val send = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).putExtra(Intent.EXTRA_TEXT, text)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val wa = Intent(send).setPackage("com.whatsapp")
        val target = if (whatsapp && wa.resolveActivity(ctx.packageManager) != null) wa else Intent.createChooser(send, tr("Send with"))
        ctx.startActivity(target.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun hasWhatsApp(ctx: Context) = Intent(Intent.ACTION_SEND).setType("image/png").setPackage("com.whatsapp").resolveActivity(ctx.packageManager) != null

    private fun String.fill(vararg a: Any) = a.foldIndexed(this) { i, s, v -> s.replace("{$i}", v.toString()) }
    private fun col(hex: String, fallback: Int) = try { android.graphics.Color.parseColor(hex) } catch (_: Exception) { fallback }

    fun draw(ctx: Context, me: Side, them: Side, topic: String, topicColor: String, verdict: String, link: String): Bitmap {
        val heavy = ResourcesCompat.getFont(ctx, R.font.inter_extrabold) ?: Typeface.DEFAULT_BOLD
        val bold = ResourcesCompat.getFont(ctx, R.font.inter_bold) ?: Typeface.DEFAULT_BOLD
        val sans = ResourcesCompat.getFont(ctx, R.font.inter_medium) ?: Typeface.DEFAULT
        val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888); val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        fun text(s: String, x: Float, y: Float, size: Float, tf: Typeface, color: Int, align: Paint.Align = Paint.Align.CENTER) {
            p.reset(); p.isAntiAlias = true; p.typeface = tf; p.textSize = size; p.color = color; p.textAlign = align; p.letterSpacing = -0.02f; c.drawText(s, x, y, p)
        }
        fun fit(s: String, max: Float, size: Float, tf: Typeface): Float { p.typeface = tf; var sz = size; p.textSize = sz; while (p.measureText(s) > max && sz > 24f) { sz -= 2f; p.textSize = sz }; return sz }

        c.drawColor(PAPER)

        // logo: the two-circles mark and the name
        p.reset(); p.isAntiAlias = true; p.typeface = heavy; p.textSize = 64f; p.letterSpacing = -0.02f
        val lw = p.measureText("Two Minds"); val markW = 74f; val gap = 22f
        val x0 = W / 2f - (markW + gap + lw) / 2
        p.color = TOMATO; c.drawCircle(x0 + 23f, 128f, 23f, p); p.color = ULTRA; p.alpha = 230; c.drawCircle(x0 + markW - 23f, 128f, 23f, p)
        text("Two Minds", x0 + markW + gap, 150f, 64f, heavy, INK, Paint.Align.LEFT)

        // topic pill
        val tName = tr(topic)
        p.reset(); p.isAntiAlias = true; p.typeface = sans; p.textSize = 36f
        val pw = p.measureText(tName) + 64f; val pill = RectF(W / 2f - pw / 2, 200f, W / 2f + pw / 2, 262f)
        p.color = CARD; c.drawRoundRect(pill, 31f, 31f, p)
        text(tName, W / 2f, 243f, 36f, sans, INK)

        // the verdict
        val head = tr(when (verdict) { "w" -> "I won!"; "l" -> "So close…"; else -> "A draw!" })
        text(head, W / 2f, 410f, fit(head, 900f, 120f, heavy), heavy, INK)

        // the score card
        val card = RectF(90f, 480f, W - 90f, 1010f)
        p.reset(); p.isAntiAlias = true; p.color = CARD; c.drawRoundRect(card, 48f, 48f, p)

        fun side(cx: Float, s: Side, lead: Boolean, accent: Int) {
            val cy = 640f; val r = 88f
            p.reset(); p.isAntiAlias = true; p.color = col(s.color, accent); c.drawCircle(cx, cy, r, p)
            text(initial(s.name), cx, cy + 32f, 88f, bold, 0xFFFFFFFF.toInt())
            text(s.name, cx, cy + 165f, fit(s.name, 360f, 44f, sans), sans, MUTED)
            text("${s.score}", cx, cy + 315f, 140f, heavy, if (lead) INK else MUTED)
        }
        side(W * 0.30f, me, me.score > them.score, TOMATO)
        side(W * 0.70f, them, them.score > me.score, ULTRA)
        text("vs", W / 2f, 660f, 44f, bold, MUTED)

        // the dare and the link
        val dare = tr(when (verdict) { "w" -> "Can you beat me?"; "l" -> "Think you can do better?"; else -> "Your turn!" })
        text(dare, W / 2f, 1130f, fit(dare, 920f, 60f, bold), bold, INK)
        val l = link.removePrefix("https://")
        text(l, W / 2f, 1205f, fit(l, 940f, 34f, sans), sans, BLUE)
        text(tr("Free on Google Play · English · हिन्दी · മലയാളം"), W / 2f, 1285f, fit(tr("Free on Google Play · English · हिन्दी · മലയാളം"), 940f, 30f, sans), sans, MUTED)
        return bmp
    }

    /** the Play Store page, for results that aren't a challenge link */
    val PLAY = AppInfo.PLAY_URL
}
