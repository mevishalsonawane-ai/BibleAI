package org.bibleai

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject

const val PREFS = "bible_preferences"
private const val FORMAT = "divine-harmony-backup"

/**
 * Everything a reader creates lives in [PREFS]: notes, highlights, bookmarks, reading progress,
 * plans, personal songs and service plans. Church account credentials are kept in a separate
 * file and never exported. A backup is a small JSON document the reader saves wherever they like.
 */
fun encodeBackup(values: Map<String, *>, exportedAt: Long, appVersion: String): String {
    val prefs = JSONObject()
    values.toSortedMap().forEach { (key, value) ->
        val entry = when (value) {
            is String -> JSONObject().put("t", "s").put("v", value)
            is Boolean -> JSONObject().put("t", "b").put("v", value)
            is Int -> JSONObject().put("t", "i").put("v", value)
            is Long -> JSONObject().put("t", "l").put("v", value)
            is Float -> JSONObject().put("t", "f").put("v", value.toDouble())
            is Set<*> -> JSONObject().put("t", "ss").put("v", JSONArray(value.filterIsInstance<String>().sorted()))
            else -> null
        }
        if (entry != null) prefs.put(key, entry)
    }
    return JSONObject().put("format", FORMAT).put("version", 1).put("exportedAt", exportedAt)
        .put("app", appVersion).put("prefs", prefs).toString(2)
}

class BackupException(message: String) : Exception(message)

/** Backups are a few hundred kilobytes; a much larger file is not a backup (and reading it whole could run out of memory). */
const val MAX_BACKUP_BYTES = 16 * 1024 * 1024

/** What a saved copy holds: its entries, and when it was saved (null for a copy without a date). */
class BackupContents(val values: Map<String, Any>, val exportedAt: Long?)

/**
 * The type each setting is read as. A copy (hand-edited, or damaged) holding another type for one of them
 * would close the app every time that setting is read, so such an entry is left out of a restore.
 * Keys not listed here are kept as they are.
 */
fun expectedBackupType(key: String): String? = when {
    key in setOf("reader-size", "reminder-time", "church-tab", "service-step", PRESENT_SIZE, "launches") -> "i"
    key in setOf("reminders", REMINDER_PLAN, SEARCH_PHRASE, SEARCH_WHOLE, CHURCH_NOTIFY, "dark") -> "b"
    key.startsWith("plan-started-") -> "l"
    key in setOf("read-days", "favorite-songs", "praying-posts", "service-templates") ||
        listOf("marks-", "highlights-", "hlc-", "plan-completed-").any { key.startsWith(it) } -> "ss"
    key in setOf(MEMORY, PRAYERS, PERSONAL_SONGS, PRACTICE_RESULTS, "service-draft", "service-published", "theme", CONTENT_LANGUAGE,
        "edition", "second-edition", ACTIVE_PLAN, RECENT_SEARCHES, "lyrics", Ui.PREF) ||
        listOf("note-", "position-", "recent-", "service-template-", "damaged-").any { key.startsWith(it) } -> "s"
    else -> null
}

fun decodeBackup(text: String): Map<String, Any> = readBackup(text).values

fun readBackup(text: String): BackupContents {
    val root = try { JSONObject(text) } catch (e: Exception) { throw BackupException(t("This file is not a Divine Harmony backup.")) }
    if (root.optString("format") != FORMAT) throw BackupException(t("This file is not a Divine Harmony backup."))
    if (root.optInt("version") != 1) throw BackupException(t("This backup was made by a newer version of Divine Harmony. Update the app, then restore."))
    // A damaged or hand-edited copy must give a plain message, not a raw parser error.
    try {
        val prefs = root.getJSONObject("prefs")
        val values = prefs.keys().asSequence().mapNotNull { key ->
            val entry = prefs.getJSONObject(key)
            val type = entry.getString("t")
            if (expectedBackupType(key)?.let { it != type } == true) return@mapNotNull null
            key to when (type) {
                "s" -> entry.getString("v")
                "b" -> entry.getBoolean("v")
                "i" -> entry.getInt("v")
                "l" -> entry.getLong("v")
                "f" -> entry.getDouble("v").toFloat()
                "ss" -> entry.getJSONArray("v").let { a -> (0 until a.length()).map { a.getString(it) }.toSet() }
                else -> throw BackupException(t("This backup is damaged and could not be restored."))
            }
        }.toMap()
        return BackupContents(values, root.optLong("exportedAt", 0L).takeIf { it > 0 })
    } catch (e: org.json.JSONException) { throw BackupException(t("This backup is damaged and could not be restored.")) }
}

/** What a copy holds, counted the way the reader thinks of it; shown before a restore replaces this phone's data. */
data class BackupSummary(val notes: Int, val highlights: Int, val bookmarks: Int, val plans: Int, val memoryVerses: Int,
                         val prayers: Int, val songs: Int, val serviceItems: Int) {
    val isEmpty get() = notes + highlights + bookmarks + plans + memoryVerses + prayers + songs + serviceItems == 0
}

fun backupSummary(values: Map<String, *>): BackupSummary {
    val entries = libraryEntries(values)
    return BackupSummary(
        notes = entries.count { it.kind == EntryKind.NOTE },
        highlights = entries.count { it.kind == EntryKind.HIGHLIGHT },
        bookmarks = entries.count { it.kind == EntryKind.BOOKMARK },
        plans = values.count { (k, v) -> k.startsWith("plan-completed-") && v is Set<*> && v.isNotEmpty() },
        memoryVerses = decodeCards(values[MEMORY] as? String).size,
        prayers = decodePrayers(values[PRAYERS] as? String).size,
        songs = parsePersonalSongs(values[PERSONAL_SONGS] as? String).size,
        serviceItems = decodeItems(values["service-draft"] as? String).first.size)
}

/** The rows of the summary that are not zero, as (label, count), in the order the app's screens come. */
fun backupSummaryRows(s: BackupSummary): List<Pair<String, Int>> = listOf(
    t("Notes") to s.notes, t("Highlights") to s.highlights, t("Bookmarks") to s.bookmarks, t("Reading plans started") to s.plans,
    t("Memory verses") to s.memoryVerses, t("Prayers") to s.prayers, t("Your songs") to s.songs, t("Service plan items") to s.serviceItems,
).filter { it.second > 0 }

/** Reads at most [limit] bytes; a longer stream is not a backup. */
fun readBackupText(input: java.io.InputStream, limit: Int = MAX_BACKUP_BYTES): String {
    val out = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(64 * 1024)
    while (true) {
        val n = input.read(buffer)
        if (n < 0) break
        if (out.size() + n > limit) throw BackupException(t("This file is not a Divine Harmony backup."))
        out.write(buffer, 0, n)
    }
    return out.toString(Charsets.UTF_8.name())
}

/** The message shown when saving or restoring fails: our own plain message, or a general one (never a raw system error). */
fun backupFailure(e: Exception, general: String): String = (e as? BackupException)?.message ?: general

object Backup {
    fun export(context: Context, uri: Uri): Int {
        val values = context.getSharedPreferences(PREFS, 0).all
        val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""
        val bytes = encodeBackup(values, System.currentTimeMillis(), version).toByteArray()
        // Some storage providers (cloud drives) don't offer "wt"; plain "w" also starts a new document there.
        val out = runCatching { context.contentResolver.openOutputStream(uri, "wt") }.getOrNull()
            ?: context.contentResolver.openOutputStream(uri, "w")
            ?: throw BackupException(t("Could not write to the chosen location."))
        out.use { it.write(bytes) }
        return values.size
    }

    /** Reads and checks a saved copy without changing anything, so the reader can see what it holds first. */
    fun read(context: Context, uri: Uri): BackupContents =
        context.contentResolver.openInputStream(uri)?.use { readBackup(readBackupText(it)) }
            ?: throw BackupException(t("Could not open the chosen file."))

    /** Replaces local data with the backup. Returns the number of restored entries. */
    fun restore(context: Context, uri: Uri): Int = replaceWith(context, read(context, uri).values)

    /** Replaces local data with [values] from a copy, in one commit, and sets the daily verse alarm to match. */
    fun replaceWith(context: Context, values: Map<String, Any>): Int {
        val editor = context.getSharedPreferences(PREFS, 0).edit().clear()
        values.forEach { (key, value) ->
            when (value) {
                is String -> editor.putString(key, value)
                is Boolean -> editor.putBoolean(key, value)
                is Int -> editor.putInt(key, value)
                is Long -> editor.putLong(key, value)
                is Float -> editor.putFloat(key, value)
                is Set<*> -> editor.putStringSet(key, value.filterIsInstance<String>().toSet())
            }
        }
        if (!editor.commit()) throw BackupException(t("Could not save the restored data."))
        // The copy may turn the daily verse on or off, or change its time.
        runCatching { scheduleReminder(context) }
        return values.size
    }
}
