package org.bibleai

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable

@Composable
fun SongLibrary(
    languages: List<Edition>,
    defaultLanguage: String,
    query: String,
    updateQuery: (String) -> Unit,
    openSong: (String) -> Unit,
) {
    var filter by rememberSaveable(defaultLanguage) { mutableStateOf(defaultLanguage) }
    val tags = languages.map { it.languageTag } + "all"
    val labels = languages.map { it.language } + "All languages"
    val selected = tags.indexOf(filter).takeIf { it >= 0 } ?: tags.lastIndex
    Choice("Song language", labels, labels[selected]) { filter = tags[it] }
    OutlinedTextField(query, updateQuery, label = { Text("Search songs") })
    val results = songs.values.filter { (filter == "all" || it.languageTag == filter) && it.matches(query) }
    if (results.isEmpty()) Text("No songs found.")
    results.forEach { song -> TextButton(onClick = { openSong(song.title) }) { Text(song.title, fontFamily = contentFont(song.languageTag)) } }
}
