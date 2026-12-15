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

fun decodeBackup(text: String): Map<String, Any> {
    val root = try { JSONObject(text) } catch (e: Exception) { throw BackupException("This file is not a Divine Harmony backup.") }
    if (root.optString("format") != FORMAT) throw BackupException("This file is not a Divine Harmony backup.")
    if (root.optInt("version") != 1) throw BackupException("This backup was made by a newer version of Divine Harmony. Update the app, then restore.")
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
            else -> throw BackupException("This backup contains an unknown value for $key.")
        }
    }
}

object Backup {
    fun export(context: Context, uri: Uri): Int {
        val values = context.getSharedPreferences(PREFS, 0).all
        val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""
        context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(encodeBackup(values, System.currentTimeMillis(), version).toByteArray()) }
            ?: throw BackupException("Could not write to the chosen location.")
        return values.size
    }

    /** Replaces local data with the backup. Returns the number of restored entries. */
    fun restore(context: Context, uri: Uri): Int {
        val text = context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
            ?: throw BackupException("Could not open the chosen file.")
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
        if (!editor.commit()) throw BackupException("Could not save the restored data.")
        return values.size
    }
}
