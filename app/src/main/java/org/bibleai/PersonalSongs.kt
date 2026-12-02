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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val PERSONAL_SONGS = "personal-songs-v1"

fun readSongLibrary(prefs: SharedPreferences): Map<String,WorshipSong> {
    val entries = JSONObject(prefs.getString(PERSONAL_SONGS,"{}") ?: "{}")
    return songs + entries.keys().asSequence().associateWith { title ->
        val row = entries.getJSONObject(title)
        WorshipSong(title,row.optString("alias",title),row.getString("lyrics"),
            row.optString("roman").takeIf { it.isNotBlank() },row.getString("credit"),row.getString("language"))
    }
}

fun savePersonalSong(prefs: SharedPreferences, song: WorshipSong) {
    require(song.title !in songs)
    val entries = JSONObject(prefs.getString(PERSONAL_SONGS,"{}") ?: "{}")
    entries.put(song.title,JSONObject().put("alias",song.alias).put("lyrics",song.original)
        .put("roman",song.roman.orEmpty()).put("credit",song.credit).put("language",song.languageTag))
    prefs.edit().putString(PERSONAL_SONGS,entries.toString()).apply()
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
    val duplicate = existing == null && catalog.keys.any { it.equals(title.trim(), ignoreCase=true) }
    val aligned = alignedLyrics(original,roman)
    AlertDialog(onDismissRequest=close,title={Text(if(existing==null) "Add your song" else "Edit your song")},text={
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Choice("Language",languages.map { it.language },languages.find { it.languageTag==language }?.language ?: language) { language=languages[it].languageTag }
            OutlinedTextField(title,{title=it.take(100)},enabled=existing==null,singleLine=true,label={Text("Song title")},isError=duplicate)
            if(duplicate) Text("A song with this title already exists.")
            OutlinedTextField(original,{original=it.take(24000)},enabled=!busy,label={Text("Original lyrics")},maxLines=7)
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
                            notice="Review the suggested pronunciation before saving."
                        } catch (_: IllegalArgumentException) { notice="Roman suggestions are unavailable. You can enter lyrics below." }
                        finally { busy=false }
                    }
                }) {Text(if(busy) "Preparing…" else "Suggest Roman lyrics")}
            }
            if(notice.isNotEmpty()) Text(notice)
            OutlinedTextField(roman,{roman=it.take(48000)},enabled=!busy,label={Text("Roman lyrics (optional)")},isError=!aligned,maxLines=7)
            if(!aligned) Text("Match each original line and blank stanza break.")
            OutlinedTextField(credit,{credit=it.take(240)},label={Text("Writer or source (optional)")})
        }
    }, confirmButton={Button(enabled=!busy && aligned && !duplicate && title.isNotBlank() && original.isNotBlank(),onClick={
        save(WorshipSong(title.trim(),title.trim(),original.trim(),roman.trim().ifEmpty { null },credit.trim(),language))
    }){Text("Save song")}}, dismissButton={TextButton(onClick=close){Text("Cancel")}})
}
