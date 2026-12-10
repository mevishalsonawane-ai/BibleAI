package org.bibleai

import androidx.compose.material3.*
import androidx.compose.foundation.layout.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable

@Composable
fun SongLibrary(
    catalog: Map<String,WorshipSong>,
    addSong: () -> Unit,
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
    val prefs = LocalContext.current.getSharedPreferences("bible_preferences", 0)
    var favorites by remember { mutableStateOf(prefs.getStringSet("favorite-songs", emptySet()).orEmpty().toSet()) }
    var onlyFavorites by rememberSaveable { mutableStateOf(false) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(!onlyFavorites, { onlyFavorites = false }, label = { Text("Library") })
        FilterChip(onlyFavorites, { onlyFavorites = true }, label = { Text("Favorites") })
    }
    OutlinedButton(onClick=addSong,enabled=languages.isNotEmpty()){Text("Add your song")}
    val results = catalog.values.filter { !onlyFavorites || it.title in favorites }.filter { (filter == "all" || it.languageTag == filter) && it.matches(query) }
    if (results.isEmpty()) Text(if (onlyFavorites) "No favorite songs match this selection." else "No songs found.")
    results.forEach { song ->
        ElevatedCard(onClick = { openSong(song.title) }, modifier = Modifier.fillMaxWidth()) {
            ListItem(headlineContent = { Text(song.title, fontFamily = contentFont(song.languageTag)) },
                supportingContent = { Text(languages.find { it.languageTag == song.languageTag }?.language.orEmpty()) },
                trailingContent = {
                    val saved = song.title in favorites
                    TextButton(onClick = {
                        favorites = if (saved) favorites - song.title else favorites + song.title
                        prefs.edit().putStringSet("favorite-songs", favorites).apply()
                    }) { Text(if (saved) "Unsave" else "Save") }
                })
        }
    }
}
