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
    private val PAPER = 0xFFF4EEE1.toInt(); private val INK = 0xFF1D1B16.toInt(); private val CARD = 0xFFFFFCF5.toInt()
    private val TOMATO = 0xFFE4572E.toInt(); private val ULTRA = 0xFF2F4BC9.toInt(); private val MUTED = 0xFF6B6457.toInt()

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
        val serif = ResourcesCompat.getFont(ctx, R.font.fraunces_black) ?: Typeface.SERIF
        val semi = ResourcesCompat.getFont(ctx, R.font.fraunces_semibold) ?: Typeface.SERIF
        val hand = ResourcesCompat.getFont(ctx, R.font.caveat_bold) ?: Typeface.DEFAULT_BOLD
        val sans = ResourcesCompat.getFont(ctx, R.font.lexend_medium) ?: Typeface.DEFAULT
        val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888); val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        fun text(s: String, x: Float, y: Float, size: Float, tf: Typeface, color: Int, align: Paint.Align = Paint.Align.CENTER) {
            p.reset(); p.isAntiAlias = true; p.typeface = tf; p.textSize = size; p.color = color; p.textAlign = align; c.drawText(s, x, y, p)
        }
        fun fit(s: String, max: Float, size: Float, tf: Typeface): Float { p.typeface = tf; var sz = size; p.textSize = sz; while (p.measureText(s) > max && sz > 24f) { sz -= 2f; p.textSize = sz }; return sz }

        // dotted paper
        c.drawColor(PAPER)
        p.color = 0x241D1B16; var y = 27f
        while (y < H) { var x = 27f; while (x < W) { c.drawCircle(x, y, 3f, p); x += 54f }; y += 54f }

        // logo: Two Minds + two dots
        text("Two Minds", W / 2f - 22f, 140f, 84f, serif, INK)
        p.reset(); p.isAntiAlias = true
        p.typeface = serif; p.textSize = 84f; val lw = p.measureText("Two Minds")
        val dx = W / 2f - 22f + lw / 2 + 26f
        p.style = Paint.Style.FILL; p.color = TOMATO; c.drawCircle(dx, 124f, 13f, p); p.color = ULTRA; c.drawCircle(dx + 32f, 124f, 13f, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = 3f; p.color = INK; c.drawCircle(dx, 124f, 13f, p); c.drawCircle(dx + 32f, 124f, 13f, p)

        // topic pill
        val tName = tr(topic); val tc = col(topicColor, TOMATO)
        p.reset(); p.isAntiAlias = true; p.typeface = sans; p.textSize = 40f
        val pw = p.measureText(tName) + 70f; val pill = RectF(W / 2f - pw / 2, 190f, W / 2f + pw / 2, 258f)
        p.color = (tc and 0x00FFFFFF) or 0x40000000; c.drawRoundRect(pill, 34f, 34f, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = 4f; p.color = INK; c.drawRoundRect(pill, 34f, 34f, p)
        text(tName, W / 2f, 238f, 40f, sans, INK)

        // the verdict, handwritten and a little tilted
        val head = tr(when (verdict) { "w" -> "I won!"; "l" -> "So close…"; else -> "A draw!" })
        c.save(); c.rotate(-4f, W / 2f, 370f)
        text(head, W / 2f, 400f, fit(head, 900f, 150f, hand), hand, if (verdict == "w") TOMATO else INK)
        c.restore()

        // the score card: ink outline with a solid edge underneath, like a sticker on the page
        val card = RectF(90f, 480f, W - 90f, 1010f)
        p.reset(); p.isAntiAlias = true; p.color = INK; c.drawRoundRect(RectF(card.left + 14f, card.top + 14f, card.right + 14f, card.bottom + 14f), 52f, 52f, p)
        p.color = CARD; c.drawRoundRect(card, 52f, 52f, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = 7f; p.color = INK; c.drawRoundRect(card, 52f, 52f, p)

        fun side(cx: Float, s: Side, lead: Boolean, accent: Int) {
            val cy = 640f; val r = 92f
            p.reset(); p.isAntiAlias = true; p.color = col(s.color, accent); c.drawCircle(cx, cy, r, p)
            p.style = Paint.Style.STROKE; p.strokeWidth = 7f; p.color = INK; c.drawCircle(cx, cy, r, p)
            text(initial(s.name), cx, cy + 34f, 96f, serif, 0xFFFFFFFF.toInt())
            text(s.name, cx, cy + 170f, fit(s.name, 360f, 46f, sans), sans, INK)
            text("${s.score}", cx, cy + 320f, 150f, serif, if (lead) accent else INK)
        }
        side(W * 0.30f, me, me.score > them.score, TOMATO)
        side(W * 0.70f, them, them.score > me.score, ULTRA)
        // "vs" stamp between them
        c.save(); c.rotate(-8f, W / 2f, 650f)
        val vs = RectF(W / 2f - 62f, 600f, W / 2f + 62f, 690f)
        p.reset(); p.isAntiAlias = true; p.color = TOMATO; c.drawRoundRect(vs, 22f, 22f, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = 6f; p.color = INK; c.drawRoundRect(vs, 22f, 22f, p)
        text("vs", W / 2f, 668f, 66f, serif, 0xFFFFFFFF.toInt())
        c.restore()

        // the dare and the link
        val dare = tr(when (verdict) { "w" -> "Can you beat me?"; "l" -> "Think you can do better?"; else -> "Your turn!" })
        text(dare, W / 2f, 1130f, fit(dare, 920f, 64f, semi), semi, INK)
        val l = link.removePrefix("https://")
        text(l, W / 2f, 1210f, fit(l, 940f, 36f, sans), sans, MUTED)
        text(tr("Free on Google Play · English · हिन्दी · മലയാളം"), W / 2f, 1290f, fit(tr("Free on Google Play · English · हिन्दी · മലയാളം"), 940f, 32f, sans), sans, MUTED)
        return bmp
    }

    /** the Play Store page, for results that aren't a challenge link */
    val PLAY = AppInfo.PLAY_URL
}
