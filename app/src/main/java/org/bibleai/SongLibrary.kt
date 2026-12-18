package org.bibleai

import android.content.SharedPreferences
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun SongsScreen(prefs: SharedPreferences, catalog: Map<String, WorshipSong>, languages: List<Edition>, defaultLanguage: String,
                onCatalogChanged: () -> Unit, openSong: (String) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable(defaultLanguage) { mutableStateOf(defaultLanguage) }
    var onlyFavorites by rememberSaveable { mutableStateOf(false) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var favorites by remember(catalog) { mutableStateOf(prefs.getStringSet("favorite-songs", emptySet()).orEmpty().toSet()) }

    OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true, shape = MaterialTheme.shapes.extraLarge,
        leadingIcon = { Icon(Icons.Outlined.Search, null) }, placeholder = { Text(t("Search titles and lyrics, any script")) })
    LazyRow(Modifier.padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item { FilterChip(onlyFavorites, { onlyFavorites = !onlyFavorites }, label = { Text(t("Saved")) },
            leadingIcon = { Icon(if (onlyFavorites) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder, null, Modifier.size(18.dp)) }) }
        item { FilterChip(filter == "all", { filter = "all" }, label = { Text(t("All languages")) }) }
        items(languages, key = { it.languageTag }) { lang ->
            FilterChip(filter == lang.languageTag, { filter = lang.languageTag },
                label = { Text(lang.language, fontFamily = contentFont(lang.languageTag)) })
        }
    }
    val results = catalog.values.filter { (!onlyFavorites || it.id in favorites) && (filter == "all" || it.languageTag == filter) && it.matches(query) }
        .sortedWith(compareBy({ !it.personal }, { it.title }))
    if (results.isEmpty()) EmptyState(if (onlyFavorites) t("No saved songs here") else t("No songs found"),
        if (onlyFavorites) t("Tap the heart on a song to keep it here.") else t("Try another spelling, or add the song yourself.")) {
        OutlinedButton(onClick = { adding = true }) { Text(t("Add a song")) }
    }
    results.forEach { song ->
        val saved = song.id in favorites
        NavRow(song.title, listOfNotNull(languages.find { it.languageTag == song.languageTag }?.language,
            if (song.personal) t("Added by you") else null).joinToString(" · "),
            titleStyle = MaterialTheme.typography.titleMedium.copy(fontFamily = contentFont(song.languageTag)),
            trailing = {
                IconButton(onClick = {
                    favorites = if (saved) favorites - song.id else favorites + song.id
                    prefs.edit().putStringSet("favorite-songs", favorites).apply()
                }) { Icon(if (saved) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder, songSaveLabel(song.title, saved),
                    tint = if (saved) LocalHarmony.current.lamp else MaterialTheme.colorScheme.outline) }
            }) { openSong(song.id) }
    }
    if (results.isNotEmpty()) TextButton(onClick = { adding = true }, modifier = Modifier.padding(top = 8.dp)) {
        Icon(Icons.Outlined.Add, null); Spacer(Modifier.width(6.dp)); Text(t("Add a song"))
    }
    Text(t("The library includes public-domain hymns and short original refrains. Add the songs your church sings; they stay on this phone."),
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 12.dp))
    if (adding) PersonalSongEditor(null, catalog, languages, if (filter == "all") defaultLanguage else filter, { adding = false }) { song ->
        val saved = savePersonalSong(prefs, song); adding = false; onCatalogChanged(); openSong(saved.id)
    }
}

/** The lyric display modes, as stored in preferences ("lyrics"). Labels are translated separately. */
val lyricModes = listOf("Original", "Roman", "Both")

@Composable
fun LyricsScreen(prefs: SharedPreferences, catalog: Map<String, WorshipSong>, id: String, languages: List<Edition>,
                 onCatalogChanged: () -> Unit, onDeleted: () -> Unit, show: String = "") {
    val song = catalog[id] ?: catalog.values.firstOrNull { it.title == id }
    if (song == null) { EmptyState(t("This song is no longer in your library"), t("It may have been deleted on this phone.")); return }
    var mode by rememberSaveable { mutableStateOf(prefs.getString("lyrics", "Both")?.takeIf { it in lyricModes } ?: "Both") }
    var presenting by rememberSaveable(song.id) { mutableStateOf(show == "present") }
    var editing by rememberSaveable(song.id) { mutableStateOf(false) }
    var confirmDelete by rememberSaveable(song.id) { mutableStateOf(false) }
    var added by remember(song.id) { mutableStateOf(songInDraft(prefs, song.id)) }
    val offerUndo = LocalUndo.current

    Text(song.title, style = MaterialTheme.typography.headlineMedium, fontFamily = contentFont(song.languageTag))
    if (song.credit.isNotBlank()) Text(song.credit, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    // mode holds the English key; compare against the keys, not the translated labels.
    if (song.roman != null) Segments(listOf(t("Original"), t("Roman"), t("Both")), lyricModes.indexOf(mode),
        Modifier.padding(top = 16.dp)) { i -> mode = lyricModes[i]; prefs.edit().putString("lyrics", mode).apply() }
    Text(song.lyrics(mode), style = readingStyle(if (mode == "Roman" && song.roman != null) "en" else song.languageTag, 20),
        modifier = Modifier.padding(vertical = 20.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Button(onClick = { presenting = true }) { Text(t("Present")) }
        OutlinedButton(enabled = !added, onClick = { addSongToDraft(prefs, song); added = true }) { Text(if (added) t("Added to service") else t("Add to service")) }
    }
    if (song.personal) Row(Modifier.padding(top = 8.dp)) {
        TextButton(onClick = { editing = true }) { Text(t("Edit")) }
        TextButton(onClick = { confirmDelete = true }) { Text(t("Delete")) }
    }
    if (presenting) WorshipDisplay(prefs, song, mode) { presenting = false }
    if (editing) PersonalSongEditor(song, catalog, languages, song.languageTag, { editing = false }) { updated ->
        savePersonalSong(prefs, updated); editing = false; onCatalogChanged()
    }
    if (confirmDelete) AlertDialog(onDismissRequest = { confirmDelete = false }, title = { Text(t("Delete “{0}”?", song.title)) },
        text = { Text(t("This removes the song from this phone. Services that list it will show its title only.")) },
        confirmButton = { TextButton(onClick = {
            val wasFavorite = song.id in prefs.getStringSet("favorite-songs", emptySet()).orEmpty()
            deletePersonalSong(prefs, song.id); confirmDelete = false; onCatalogChanged(); onDeleted()
            // The saved copy keeps its id, so services that list the song find it again, and its ♥ comes back with it.
            offerUndo(t("Song deleted")) {
                savePersonalSong(prefs, song)
                prefs.edit().putStringSet("favorite-songs",
                    favoritesAfterUndo(prefs.getStringSet("favorite-songs", emptySet()).orEmpty().toSet(), song.id, wasFavorite)).apply()
            }
        }) { Text(t("Delete song")) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(t("Keep song")) } })
}

/** What TalkBack says for a song's ♥ button: the song's name, so a list of buttons is not all "Save song". */
fun songSaveLabel(title: String, saved: Boolean): String =
    if (saved) t("Remove “{0}” from saved", title) else t("Save “{0}”", title)
