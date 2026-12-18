package org.bibleai

import android.content.SharedPreferences
import android.os.Build
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import org.json.JSONObject
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val LEGACY_SONGS = "personal-songs-v1"
const val PERSONAL_SONGS = "personal-songs-v2"
const val PERSONAL_PREFIX = "personal-"

private fun songFrom(id: String, row: JSONObject) = WorshipSong(row.getString("title"), row.optString("alias", row.getString("title")),
    row.getString("lyrics"), row.optString("roman").takeIf { it.isNotBlank() }, row.optString("credit"), row.getString("language"), id)

private fun songJson(song: WorshipSong) = JSONObject().put("title", song.title).put("alias", song.alias).put("lyrics", song.original)
    .put("roman", song.roman.orEmpty()).put("credit", song.credit).put("language", song.languageTag)

/**
 * Version 1 stored personal songs keyed by title, so a second song with the same title replaced the first.
 * Version 2 keys each song by a generated id. Migration keeps every v1 song.
 */
fun migratePersonalSongs(legacy: String?, current: String?, newId: () -> String): String? {
    if (legacy == null) return null
    val out = JSONObject(current ?: "{}")
    val old = JSONObject(legacy)
    old.keys().forEach { title -> out.put(PERSONAL_PREFIX + newId(), old.getJSONObject(title).put("title", title)) }
    return out.toString()
}

fun readSongLibrary(prefs: SharedPreferences): Map<String,WorshipSong> {
    // A damaged copy of either version is left in place rather than stopping the app from opening.
    runCatching { migratePersonalSongs(prefs.getString(LEGACY_SONGS, null), prefs.getString(PERSONAL_SONGS, null)) { UUID.randomUUID().toString() } }
        .getOrNull()?.let { prefs.edit().putString(PERSONAL_SONGS, it).remove(LEGACY_SONGS).apply() }
    val catalog = songs + parsePersonalSongs(prefs.getString(PERSONAL_SONGS, null))
    val favorites = prefs.getStringSet("favorite-songs", emptySet()).orEmpty()
    val repaired = repairFavorites(favorites, catalog)
    if (repaired != favorites) prefs.edit().putStringSet("favorite-songs", repaired).apply()
    return catalog
}

/**
 * The reader's own songs. A damaged entry (for example from a hand-edited or partly restored copy) is
 * skipped instead of stopping the app from opening; the other songs still load.
 */
fun parsePersonalSongs(json: String?): Map<String, WorshipSong> {
    val entries = try { JSONObject(json ?: "{}") } catch (_: org.json.JSONException) { return emptyMap() }
    return entries.keys().asSequence().mapNotNull { id ->
        try { id to songFrom(id, entries.getJSONObject(id)) }
        catch (_: org.json.JSONException) { null }
        catch (_: IllegalArgumentException) { null }
    }.toMap()
}

/** Saved songs used to be stored by title; point each title at the song's id, and drop songs that no longer exist. */
fun repairFavorites(favorites: Set<String>, catalog: Map<String, WorshipSong>): Set<String> =
    favorites.mapNotNull { key -> if (key in catalog) key else catalog.values.firstOrNull { it.title == key }?.id }.toSet()

private fun personalEntries(prefs: SharedPreferences): JSONObject =
    try { JSONObject(prefs.getString(PERSONAL_SONGS, "{}") ?: "{}") } catch (_: org.json.JSONException) { JSONObject() }

fun savePersonalSong(prefs: SharedPreferences, song: WorshipSong): WorshipSong {
    val saved = if (song.personal) song else song.copy(id = PERSONAL_PREFIX + UUID.randomUUID())
    val entries = personalEntries(prefs)
    entries.put(saved.id, songJson(saved))
    prefs.edit().putString(PERSONAL_SONGS,entries.toString()).apply()
    return saved
}

/** The saved songs after Undo brings back song [id]: its ♥ comes back too if it had one (deleting drops it). */
fun favoritesAfterUndo(current: Set<String>, id: String, wasFavorite: Boolean): Set<String> =
    if (wasFavorite) current + id else current

fun deletePersonalSong(prefs: SharedPreferences, id: String) {
    val entries = personalEntries(prefs)
    entries.remove(id)
    prefs.edit().putString(PERSONAL_SONGS, entries.toString()).apply()
}

fun alignedLyrics(original: String, roman: String): Boolean {
    if (roman.isBlank()) return true
    val left = original.trim().lines()
    val right = roman.trim().lines()
    return left.size == right.size && left.zip(right).all { (a,b) -> a.isBlank() == b.isBlank() }
}

@Composable
fun PersonalSongEditor(existing: WorshipSong?, catalog: Map<String,WorshipSong>, languages: List<Edition>,
                       defaultLanguage: String, close: () -> Unit, save: (WorshipSong) -> Unit) {
    var title by rememberSaveable { mutableStateOf(existing?.title.orEmpty()) }
    var original by rememberSaveable { mutableStateOf(existing?.original.orEmpty()) }
    var roman by rememberSaveable { mutableStateOf(existing?.roman.orEmpty()) }
    var credit by rememberSaveable { mutableStateOf(existing?.credit.orEmpty()) }
    var language by rememberSaveable { mutableStateOf(existing?.languageTag ?: defaultLanguage) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val duplicate = catalog.values.any { it.id != existing?.id && it.title.equals(title.trim(), ignoreCase=true) }
    val aligned = alignedLyrics(original,roman)
    AlertDialog(onDismissRequest=close,title={Text(if(existing==null) t("Add your song") else t("Edit your song"))},text={
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Choice(t("Language"),languages.map { it.language },languages.find { it.languageTag==language }?.language ?: language) { language=languages[it].languageTag }
            OutlinedTextField(title,{title=it.take(100)},singleLine=true,label={Text(t("Song title"))})
            if(duplicate) Text(t("Another song has this title. Both will be kept."), style=MaterialTheme.typography.bodySmall)
            OutlinedTextField(original,{original=it.take(24000)},enabled=!busy,label={Text(t("Original lyrics"))},maxLines=7)
            if(Build.VERSION.SDK_INT>=29 && language!="en") {
                TextButton(enabled=original.isNotBlank() && roman.isBlank() && !busy,onClick={
                    busy=true
                    scope.launch {
                        try {
                            val input=original.trim()
                            roman=withContext(Dispatchers.Default) {
                                val converter=android.icu.text.Transliterator.getInstance("Any-Latin")
                                input.lines().joinToString("\n") { converter.transliterate(it) }
                            }
                            notice=t("Review the suggested pronunciation before saving.")
                        } catch (_: IllegalArgumentException) { notice=t("Roman suggestions are unavailable. You can enter lyrics below.") }
                        finally { busy=false }
                    }
                }) {Text(if(busy) t("Preparing…") else t("Suggest Roman lyrics"))}
            }
            if(notice.isNotEmpty()) Text(notice)
            OutlinedTextField(roman,{roman=it.take(48000)},enabled=!busy,label={Text(t("Roman lyrics (optional)"))},isError=!aligned,maxLines=7)
            if(!aligned) Text(t("Match each original line and blank stanza break."))
            OutlinedTextField(credit,{credit=it.take(240)},label={Text(t("Writer or source (optional)"))})
        }
    }, confirmButton={Button(enabled=!busy && aligned && title.isNotBlank() && original.isNotBlank(),onClick={
        save(WorshipSong(title.trim(),title.trim(),original.trim(),roman.trim().ifEmpty { null },credit.trim(),language,existing?.id ?: ""))
    }){Text(t("Save song"))}}, dismissButton={TextButton(onClick=close){Text(t("Cancel"))}})
}
