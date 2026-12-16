package org.bibleai

import android.content.SharedPreferences
import java.util.Locale

/**
 * Interface translation. Every user-facing string goes through [t] with its English text as the key;
 * placeholders are {0}, {1}… A missing translation falls back to English, and a unit test fails the
 * build if any key used in the code lacks a Hindi or Marathi entry.
 */
object Ui {
    /** "en", "hi" or "mr". Set once per composition by the app shell, and by receivers from preferences. */
    @Volatile var language: String = "en"
    val locale: Locale get() = when (language) { "hi" -> Locale("hi", "IN"); "mr" -> Locale("mr", "IN"); else -> Locale.getDefault() }

    val supported = listOf("en", "hi", "mr")
    const val PREF = "ui-language"

    /** "auto" follows the Bible language when the interface is available in it. */
    fun resolve(choice: String?, contentLanguage: String?): String = when {
        choice in supported -> choice!!
        contentLanguage in supported -> contentLanguage!!
        else -> "en"
    }

    fun resolve(prefs: SharedPreferences) = resolve(prefs.getString(PREF, "auto"), prefs.getString(CONTENT_LANGUAGE, null))
}

private val tables: Map<String, Map<String, String>> = mapOf("hi" to hindi, "mr" to marathi)

fun translate(language: String, en: String, vararg args: Any?): String {
    var out = tables[language]?.get(en) ?: en
    args.forEachIndexed { i, a -> out = out.replace("{$i}", a?.toString().orEmpty()) }
    return out
}

fun t(en: String, vararg args: Any?): String = translate(Ui.language, en, *args)
