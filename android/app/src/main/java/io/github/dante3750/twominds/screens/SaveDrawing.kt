package io.github.dante3750.twominds.screens

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.os.Build
import android.provider.MediaStore
import io.github.dante3750.twominds.data.Stroke
import io.github.dante3750.twominds.ui.tr

/** A finished drawing as a picture: saved to the phone's Pictures/Two Minds folder (Android 10+), or shared on older phones. */
object SaveDrawing {
    private const val SIZE = 1080

    fun render(strokes: List<Stroke>, caption: String?): Bitmap {
        val bmp = Bitmap.createBitmap(SIZE, SIZE + if (caption != null) 140 else 0, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp); c.drawColor(android.graphics.Color.WHITE)
        val k = SIZE / 1000f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
        for (st in strokes) {
            if (st.pts.size < 2) continue
            paint.color = try { android.graphics.Color.parseColor(st.color) } catch (_: Exception) { android.graphics.Color.BLACK }
            paint.strokeWidth = st.width * k
            val n = st.pts.size / 2
            if (n == 1) { paint.style = Paint.Style.FILL; c.drawCircle(st.pts[0] * k, st.pts[1] * k, st.width * k / 2, paint); paint.style = Paint.Style.STROKE; continue }
            val path = Path().apply { moveTo(st.pts[0] * k, st.pts[1] * k); for (i in 1 until n) lineTo(st.pts[i * 2] * k, st.pts[i * 2 + 1] * k) }
            c.drawPath(path, paint)
        }
        if (caption != null) {
            val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF0F1419.toInt(); textSize = 54f; isFakeBoldText = true; textAlign = Paint.Align.CENTER }
            c.drawLine(0f, SIZE.toFloat(), SIZE.toFloat(), SIZE.toFloat(), Paint().apply { color = 0xFFEFF3F4.toInt(); strokeWidth = 3f })
            c.drawText(caption, SIZE / 2f, SIZE + 90f, tp)
        }
        return bmp
    }

    /** returns true when it landed in the gallery */
    fun save(ctx: Context, strokes: List<Stroke>, word: String?): Boolean {
        val bmp = render(strokes, word?.let { "$it · Two Minds" })
        val name = "two-minds-${System.currentTimeMillis()}.png"
        if (Build.VERSION.SDK_INT >= 29) {
            val v = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, name); put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Two Minds")
            }
            val uri = ctx.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v) ?: return false
            ctx.contentResolver.openOutputStream(uri)?.use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } ?: return false
            return true
        }
        val dir = java.io.File(ctx.cacheDir, "share").apply { mkdirs() }
        val f = java.io.File(dir, name); f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val uri = androidx.core.content.FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
        val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("image/png").putExtra(android.content.Intent.EXTRA_STREAM, uri)
            .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(android.content.Intent.createChooser(send, tr("Send with")).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
        return false
    }
}
