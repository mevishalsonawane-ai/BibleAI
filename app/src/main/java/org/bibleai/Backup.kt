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

fun decodeBackup(text: String): Map<String, Any> {
    val root = try { JSONObject(text) } catch (e: Exception) { throw BackupException(t("This file is not a Divine Harmony backup.")) }
    if (root.optString("format") != FORMAT) throw BackupException(t("This file is not a Divine Harmony backup."))
    if (root.optInt("version") != 1) throw BackupException(t("This backup was made by a newer version of Divine Harmony. Update the app, then restore."))
    // A damaged or hand-edited copy must give a plain message, not a raw parser error.
    try {
        val prefs = root.getJSONObject("prefs")
        return prefs.keys().asSequence().associateWith { key ->
            val entry = prefs.getJSONObject(key)
            when (entry.getString("t")) {
                "s" -> entry.getString("v")
                "b" -> entry.getBoolean("v")
                "i" -> entry.getInt("v")
                "l" -> entry.getLong("v")
                "f" -> entry.getDouble("v").toFloat()
                "ss" -> entry.getJSONArray("v").let { a -> (0 until a.length()).map { a.getString(it) }.toSet() }
                else -> throw BackupException(t("This backup is damaged and could not be restored."))
            }
        }
    } catch (e: org.json.JSONException) { throw BackupException(t("This backup is damaged and could not be restored.")) }
}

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

    /** Replaces local data with the backup. Returns the number of restored entries. */
    fun restore(context: Context, uri: Uri): Int {
        val text = context.contentResolver.openInputStream(uri)?.use { readBackupText(it) }
            ?: throw BackupException(t("Could not open the chosen file."))
        val values = decodeBackup(text)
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
        return values.size
    }
}
