package org.bibleai

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun <T> scriptureResult(vararg keys: Any?, fetch: () -> T): Result<T>? {
    var result by remember(*keys) { mutableStateOf<Result<T>?>(null) }
    LaunchedEffect(*keys) {
        result = try { Result.success(withContext(Dispatchers.IO) { fetch() }) }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) { Result.failure(e) }
    }
    return result
}

@Composable
fun Choice(label: String, options: List<String>, current: String, choose: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }) { Text("$label · $current") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEachIndexed { i, name ->
                DropdownMenuItem(text = { Text(name) }, onClick = { open = false; choose(i) })
            }
        }
    }
}

@Composable
fun OfflineReader(store: ScriptureStore, editions: List<Edition>, initial: String, linkedEdition: String = "") {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("bible_preferences", 0) }
    var editionId by rememberSaveable { mutableStateOf(linkedEdition.takeIf { id -> editions.any { it.id == id } } ?: prefs.getString("edition", null) ?: editions.first().id) }
    val ed = editions.firstOrNull { it.id == editionId } ?: editions.first()
    val saved = initial.ifBlank { prefs.getString("position-${ed.id}", "") ?: "" }
    var book by rememberSaveable(ed.id) { mutableStateOf(saved.substringBefore(" ").takeIf { it in ed.books } ?: "GEN") }
    val chapterCount = ed.books.getValue(book).second
    var chapter by rememberSaveable(ed.id) {
        mutableIntStateOf((saved.substringAfter(" ").substringBefore(":").toIntOrNull() ?: 1).coerceIn(1,chapterCount))
    }
    var label by rememberSaveable(ed.id) { mutableStateOf(saved.substringAfter(":", "1")) }
    var panel by rememberSaveable { mutableStateOf("") }
    var query by rememberSaveable { mutableStateOf("") }
    var search by rememberSaveable(ed.id) { mutableStateOf("") }
    var font by remember { mutableIntStateOf(prefs.getInt("reader-size", 18).coerceIn(16,32)) }
    var bookmarks by remember(ed.id) {
        mutableStateOf(prefs.getStringSet("marks-${ed.id}", emptySet()).orEmpty().toSet())
    }
    var highlights by remember(ed.id) {
        mutableStateOf(prefs.getStringSet("highlights-${ed.id}", emptySet()).orEmpty().toSet())
    }
    var recent by remember(ed.id) {
        mutableStateOf(prefs.getString("recent-${ed.id}", "").orEmpty().lines().filter { it.isNotBlank() })
    }
    fun go(key: String) {
        recent = (listOf(key) + recent).distinct().take(6)
        prefs.edit().putString("recent-${ed.id}", recent.joinToString("\n")).apply()
        book = key.substringBefore(" ")
        chapter = key.substringAfter(" ").substringBefore(":").toInt()
        label = key.substringAfter(":")
        panel = ""
    }
    val result = scriptureResult(ed.id, book, chapter) { store.chapter(ed, book, chapter) }
    val rows = result?.getOrNull().orEmpty()
    val selected = rows.find { it.verse == label } ?: rows.find { overlaps(it.verse,label) } ?: rows.firstOrNull()
    val state = rememberLazyListState()
    LaunchedEffect(ed.id, selected?.key) {
        if (selected != null) {
            prefs.edit().putString("position-${ed.id}", selected.key).apply()
            state.scrollToItem((rows.indexOf(selected) - 1).coerceAtLeast(0))
        }
    }
    TextButton(onClick = { panel = "Edition" }) { Text("${ed.language} · ${ed.title} · ${ed.canon} ▾", style = MaterialTheme.typography.labelLarge) }
    Row {
        FilledTonalButton(onClick = { panel = "Navigate" }) { Text("${ed.books.getValue(book).first} $chapter:${selected?.verse ?: label} ▾", fontFamily = contentFont(ed.languageTag)) }
        TextButton(onClick = { panel = "Search" }) { Text("Search") }
        TextButton(onClick = { panel = "Tools" }) { Text("Tools") }
    }
    when {
        result == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
        result.isFailure -> Text("This edition could not be opened. Check device storage and reopen the reader.")
        else -> LazyColumn(state = state, modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(rows, key = { it.key }) { row ->
                Surface(shape = MaterialTheme.shapes.medium,
                    color = if (row == selected || overlaps(row.verse,label)) MaterialTheme.colorScheme.primaryContainer else if (row.key in highlights) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surface) {
                    Text("${row.verse}   ${row.text}", Modifier.fillMaxWidth().clickable { label = row.verse; panel = "Verse actions" }.padding(12.dp),
                        fontFamily = contentFont(ed.languageTag), fontSize = font.sp, lineHeight = (font * 1.55f).sp)
                }
            }
            item { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(enabled = chapter > 1, onClick = { chapter--; label = "1" }) { Text("Previous chapter") }
                TextButton(enabled = chapter < chapterCount, onClick = { chapter++; label = "1" }) { Text("Next chapter") }
            } }
        }
    }
    if (panel == "Navigate") {
        PassagePicker(store, ed, editions.first(), book, chapter, selected?.verse ?: label, recent, { panel = "" }, ::go)
    } else if (panel.isNotEmpty()) AlertDialog(onDismissRequest = { panel = "" }, title = { Text(panel) },
        confirmButton = { TextButton(onClick = { panel = "" }) { Text("Done") } },
        text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            when (panel) {
                "Edition" -> {
                    val names = editions.map { "${it.language} · ${it.canon}" }
                    Choice("Edition", names, names[editions.indexOf(ed)]) { index ->
                        val chosen = editions[index]
                        editionId = chosen.id
                        if (chosen.languageTag == prefs.getString(CONTENT_LANGUAGE, null)) {
                            prefs.edit().putString("edition", chosen.id).apply()
                        }
                    }
                    if (ed.language != "English") Text("Catholic edition unavailable in this language.")
                }
                "Search" -> {
                    OutlinedTextField(query, { query = it }, label = { Text("Verse text in this edition") })
                    Button(enabled = query.isNotBlank(), onClick = { search = query.trim() }) { Text("Find verses") }
                    if (search.isNotEmpty()) {
                        val matches = scriptureResult(ed.id, search) { store.search(ed, search) }
                        when {
                            matches == null -> Text("Searching…")
                            matches.isFailure -> Text("Search unavailable")
                            else -> {
                                val hits = matches.getOrThrow()
                                Text(if (hits.isEmpty()) "No matching verses" else "Showing ${hits.size} results (up to 50)")
                                hits.forEach { hit ->
                                    TextButton(onClick = { go(hit.key) }) { Text("${hit.key}  ${hit.text.take(120)}", fontFamily = contentFont(ed.languageTag)) }
                                }
                            }
                        }
                    }
                }
                "Tools", "Verse actions" -> {
                    if (selected != null) {
                        val related = companionsFor(selected)
                        if(related.isNotEmpty()) {
                            Text("Related readings",style=MaterialTheme.typography.labelLarge)
                            related.forEach { ref -> TextButton(onClick={go(ref)}) {
                                Text(ed.books[ref.substringBefore(" ")]?.first.orEmpty()+" "+ref.substringAfter(" "))
                            } }
                        }
                        val key = selected.key
                        var added by remember(key, ed.id) { mutableStateOf(false) }
                        TextButton(enabled = !added, onClick = {
                            appendReading(prefs, ed, selected); added = true
                        }) { Text(if (added) "Added to service draft" else "Add reading to service") }
                        TextButton(onClick = {
                            bookmarks = if (key in bookmarks) bookmarks - key else bookmarks + key
                            prefs.edit().putStringSet("marks-${ed.id}", bookmarks).apply()
                        }) { Text(if (key in bookmarks) "Remove bookmark" else "Bookmark $key") }
                        TextButton(onClick = {
                            highlights = if (key in highlights) highlights - key else highlights + key
                            prefs.edit().putStringSet("highlights-${ed.id}", highlights).apply()
                        }) { Text(if (key in highlights) "Remove highlight" else "Highlight verse") }
                        TextButton(onClick = { panel = "Listen" }) { Text("Listen to passage") }
                        TextButton(onClick = { panel = "Practice verse" }) { Text("Practice from memory") }
                        TextButton(onClick = { panel = "Verse note" }) { Text("Personal note") }
                        TextButton(onClick = { panel = "Parallel reading" }) { Text("Compare editions") }
                        TextButton(onClick = {
                            context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                                .putExtra(Intent.EXTRA_TEXT, "${selected.text}\n$key · ${ed.title} (${ed.language})"), null))
                        }) { Text("Share verse") }
                    }
                    if (panel == "Tools") {
                    Choice("Text size", (16..32 step 2).map { it.toString() }, font.toString()) {
                        font = 16 + it * 2; prefs.edit().putInt("reader-size", font).apply()
                    }
                    TextButton(onClick = { panel = "My notes" }) { Text("My notes in this edition") }
                    TextButton(onClick = { panel = "Edition credits" }) { Text("Edition credits") }
                    Text("Bookmarks in this edition")
                    bookmarks.sorted().forEach { key -> TextButton(onClick = { go(key) }) { Text(key) } }
                }
                    }
                "Listen" -> if (selected!=null) ListenToPassage(ed,rows,selected)
                "Practice verse" -> if (selected != null) {
                    var revealed by rememberSaveable(ed.id, selected.key) { mutableStateOf(false) }
                    Text("${ed.books.getValue(book).first} $chapter:${selected.verse}")
                    if (revealed) Text(selected.text, fontFamily=contentFont(ed.languageTag))
                    else Text("Say the verse from memory, then check the wording.")
                    Button(onClick={ revealed = !revealed }) { Text(if(revealed) "Practice again" else "Reveal verse") }
                }
                "My notes" -> {
                    val prefix = "note-${ed.id}-"
                    val notes = prefs.all.filter { (key,value) -> key.startsWith(prefix) && value is String && value.isNotBlank() }
                    if(notes.isEmpty()) Text("Tap a verse and choose Personal note to add a note.")
                    notes.toSortedMap().forEach { (key,value) ->
                        val ref = key.removePrefix(prefix)
                        TextButton(onClick={go(ref); panel="Verse note"}) { Text(ref+" · "+value.toString().take(80)) }
                    }
                }
                "Verse note" -> if (selected != null) {
                    val key = "note-${ed.id}-${selected.key}"
                    var note by rememberSaveable(key) { mutableStateOf(prefs.getString(key, "") ?: "") }
                    OutlinedTextField(note, { note = it }, label = { Text("Note on ${selected.key}") })
                    Button(onClick = {
                        prefs.edit().apply { if (note.isBlank()) remove(key) else putString(key, note) }.apply()
                        panel = ""
                    }) { Text("Save note") }
                }
                "Parallel reading" -> if (selected != null) {
                    val alternatives = editions.filter { it.id != ed.id }
                    var index by remember(ed.id) { mutableIntStateOf(0) }
                    val other = alternatives[index]
                    val names = alternatives.map { "${it.language} · ${it.canon}" }
                    Text("${selected.key} · ${ed.language}")
                    Text(selected.text, fontFamily = contentFont(ed.languageTag))
                    Choice("Compare", names, names[index]) { index = it }
                    val parallel = scriptureResult(other.id, selected.key) {
                        store.chapter(other, book, chapter).filter { overlaps(it.verse, selected.verse) }
                    }
                    when {
                        parallel == null -> Text("Opening edition…")
                        parallel.isFailure -> Text("Edition unavailable")
                        parallel.getOrThrow().isEmpty() -> Text("This reference is unavailable in this edition.")
                        else -> parallel.getOrThrow().forEach { Text("${it.verse}  ${it.text}", fontFamily = contentFont(other.languageTag)) }
                    }
                    Text("References follow each edition’s numbering.")
                }
                "Edition credits" -> Text(remember(ed) { store.notice(ed) })
            }
        } })
}

fun overlaps(first: String, second: String): Boolean {
    fun bounds(label: String): IntRange {
        val start = label.substringBefore('-').toIntOrNull() ?: return IntRange.EMPTY
        val end = label.substringAfter('-', label).toIntOrNull() ?: return IntRange.EMPTY
        return start..end
    }
    val a = bounds(first)
    val b = bounds(second)
    return !a.isEmpty() && !b.isEmpty() && a.first <= b.last && b.first <= a.last
}
