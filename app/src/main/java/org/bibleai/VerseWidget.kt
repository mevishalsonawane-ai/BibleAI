package org.bibleai

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import java.time.LocalDate
import java.util.concurrent.Executors

/** Home-screen widget: today's verse in the reader's language. Tapping it opens the chapter. */
class VerseWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        executor.execute {
            try { render(context, manager, ids) }
            catch (e: Exception) { android.util.Log.w("VerseWidget", "Widget update failed", e) }
            finally { pending.finish() }
        }
    }

    companion object {
        private val executor = Executors.newSingleThreadExecutor()

        /** Re-renders every placed widget, e.g. after the reader changes language. */
        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, VerseWidget::class.java))
            if (ids.isNotEmpty()) executor.execute { runCatching { render(context, manager, ids) } }
        }

        private fun render(context: Context, manager: AppWidgetManager, ids: IntArray) {
            val prefs = context.getSharedPreferences(PREFS, 0)
            val store = ScriptureStore(context)
            val edition = defaultEdition(store.editions, prefs.getString(CONTENT_LANGUAGE, null), prefs.getString("edition", null)) ?: return
            val ref = dailyReference(LocalDate.now().toEpochDay())
            val book = ref.substringBefore(" ")
            val chapter = ref.substringAfter(" ").substringBefore(":").toInt()
            val rows = store.chapter(edition, book, chapter).filter { overlaps(it.verse, ref.substringAfter(":")) }
            val text = rows.joinToString(" ") { it.text }
            val open = Intent(context, MainActivity::class.java).setAction(DAILY_LINK)
                .putExtra("reading", rows.firstOrNull()?.key ?: ref).putExtra("edition", edition.id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            val tap = PendingIntent.getActivity(context, 21, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val views = RemoteViews(context.packageName, R.layout.widget_verse).apply {
                setTextViewText(R.id.widget_text, text.ifBlank { context.getString(R.string.widget_loading) })
                setTextViewText(R.id.widget_reference, "${edition.books[book]?.first ?: book} $chapter:${ref.substringAfter(":")}")
                setOnClickPendingIntent(R.id.widget_root, tap)
            }
            ids.forEach { manager.updateAppWidget(it, views) }
        }
    }
}
