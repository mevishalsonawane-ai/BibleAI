package org.bibleai

import androidx.compose.material3.*
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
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
    OutlinedTextField(query, updateQuery, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("Search songs") })
    val results = songs.values.filter { (filter == "all" || it.languageTag == filter) && it.matches(query) }
    if (results.isEmpty()) Text("No songs found.")
    results.forEach { song ->
        ElevatedCard(onClick = { openSong(song.title) }, modifier = Modifier.fillMaxWidth()) {
            ListItem(headlineContent = { Text(song.title, fontFamily = contentFont(song.languageTag)) },
                supportingContent = { Text(languages.find { it.languageTag == song.languageTag }?.language.orEmpty()) },
                trailingContent = { Text("›") })
        }
    }
}
