package org.bibleai

import android.content.Intent
import android.content.SharedPreferences
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Composable
fun NotesScreen(prefs: SharedPreferences, editions: List<Edition>, dataVersion: Int, open: (String, String) -> Unit) {
    val context = LocalContext.current
    var kind by rememberSaveable { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    val all = remember(dataVersion) { libraryEntries(prefs.all) }
    val byId = editions.associateBy { it.id }
    fun name(e: LibraryEntry): String {
        val ed = byId[e.edition]
        return "${ed?.books?.get(e.book)?.first ?: e.book} ${e.chapter}:${e.verse}"
    }
    val kinds = listOf(EntryKind.NOTE, EntryKind.HIGHLIGHT, EntryKind.BOOKMARK)
    val counts = kinds.map { k -> all.count { it.kind == k } }
    Segments(listOf(t("Notes {0}", counts[0]), t("Highlights {0}", counts[1]), t("Bookmarks {0}", counts[2])), kind) { kind = it }
    OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().padding(top = 12.dp), singleLine = true,
        leadingIcon = { Icon(Icons.Outlined.Search, null) }, placeholder = { Text(t("Search by book or note text")) }, shape = MaterialTheme.shapes.extraLarge)
    val shown = all.filter { it.kind == kinds[kind] && (query.isBlank() || name(it).contains(query.trim(), true) || it.note.contains(query.trim(), true) || it.ref.contains(query.trim(), true)) }
    if (shown.isEmpty()) EmptyState(when (kinds[kind]) {
        EntryKind.NOTE -> t("No notes yet"); EntryKind.HIGHLIGHT -> t("No highlights yet"); EntryKind.BOOKMARK -> t("No bookmarks yet") },
        if (query.isNotBlank()) t("Nothing matches “{0}”.", query) else t("In the Bible, tap a verse to highlight it, bookmark it or write a note."))
    val extras = LocalHarmony.current
    shown.forEach { e ->
        val ed = byId[e.edition]
        NavRow(name(e), when (e.kind) {
            EntryKind.NOTE -> e.note.take(160)
            else -> listOfNotNull(ed?.language, ed?.let(::editionLabel)).joinToString(" · ")
        }, titleStyle = MaterialTheme.typography.titleMedium.copy(fontFamily = contentFont(ed?.languageTag)),
            trailing = if (e.kind == EntryKind.HIGHLIGHT) ({
                Box(Modifier.size(18.dp).background(extras.highlights[e.colour], CircleShape))
            }) else null) { open(e.ref, e.edition) }
    }
    if (kinds[kind] == EntryKind.NOTE && counts[0] > 0) OutlinedButton(modifier = Modifier.padding(top = 12.dp), onClick = {
        val text = notesAsText(all, ::name)
        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, t("My Bible notes")).putExtra(Intent.EXTRA_TEXT, text), null))
    }) { Text(t("Share all notes as text")) }
}
