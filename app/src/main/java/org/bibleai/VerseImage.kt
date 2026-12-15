package org.bibleai

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import java.io.File

/** Card styles for shared verse images. Each keeps the hymnal look: one colour field and the brass lamp. */
enum class CardStyle(val label: String, val background: Int, val text: Int, val accent: Int) {
    INDIGO("Indigo", 0xFF1C2B5A.toInt(), 0xFFF3F1EA.toInt(), 0xFFC98A2B.toInt()),
    LIMEWASH("Limewash", 0xFFF6F7F3.toInt(), 0xFF1A2140.toInt(), 0xFFC98A2B.toInt()),
    PEACOCK("Peacock", 0xFF0E4F4F.toInt(), 0xFFF3F1EA.toInt(), 0xFFE8B45E.toInt()),
}

fun contentFontRes(languageTag: String?): Int = when (languageTag) {
    "hi", "mr" -> R.font.noto_devanagari
    "ta" -> R.font.noto_tamil
    "te" -> R.font.noto_telugu
    "ml" -> R.font.noto_malayalam
    "gu" -> R.font.noto_gujarati
    "kn" -> R.font.noto_kannada
    else -> R.font.noto_latin
}

object VerseImage {
    private const val W = 1080
    private const val H = 1350

    fun render(context: Context, text: String, reference: String, edition: String, languageTag: String, style: CardStyle): Bitmap {
        val bitmap = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(style.background)
        val scripture = if (languageTag == "en") Typeface.create(Typeface.SERIF, Typeface.NORMAL) else context.resources.getFont(contentFontRes(languageTag))
        val ui = context.resources.getFont(R.font.noto_latin)

        val left = 150f; val right = W - 110f; val width = (right - left).toInt()
        val body = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = style.text; typeface = scripture }
        // Largest size that fits the text block.
        var size = 76f
        var layout: StaticLayout
        while (true) {
            body.textSize = size
            layout = StaticLayout.Builder.obtain(text, 0, text.length, body, width)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(0f, if (languageTag == "en") 1.25f else 1.35f).build()
            if (layout.height <= 780 || size <= 34f) break
            size -= 3f
        }
        val ref = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = style.accent; typeface = if (languageTag == "en") ui else scripture; textSize = 44f }
        val refLayout = StaticLayout.Builder.obtain(reference, 0, reference.length, ref, width).build()
        val blockHeight = layout.height + 56 + refLayout.height
        val top = ((H - blockHeight) / 2f).coerceAtLeast(150f)

        // The lamp: a brass rule the height of the verse.
        canvas.drawRoundRect(RectF(left - 52f, top + 8f, left - 42f, top + layout.height - 8f), 5f, 5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = style.accent })
        canvas.save(); canvas.translate(left, top); layout.draw(canvas); canvas.restore()
        canvas.save(); canvas.translate(left, top + layout.height + 56); refLayout.draw(canvas); canvas.restore()

        val foot = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = style.text; alpha = 150; typeface = ui; textSize = 30f }
        canvas.drawText("$edition · Divine Harmony", left, H - 90f, foot)
        return bitmap
    }

    /** Writes the card to the share cache and opens the system share sheet. */
    fun share(context: Context, bitmap: Bitmap, caption: String) {
        val dir = File(context.cacheDir, "share").apply { mkdirs() }
        val file = File(dir, "verse.png")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val uri = FileProvider.getUriForFile(context, context.packageName + ".share", file)
        val send = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_TEXT, caption).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
