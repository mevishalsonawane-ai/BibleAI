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
import androidx.compose.ui.text.font.FontFamily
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
fun OfflineReader(store: ScriptureStore, editions: List<Edition>, initial: String) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("bible_preferences", 0) }
    var editionId by rememberSaveable { mutableStateOf(prefs.getString("edition", null) ?: editions.first().id) }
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
    var font by remember { mutableIntStateOf(prefs.getInt("reader-size", 20).coerceIn(16,32)) }
    var bookmarks by remember(ed.id) {
        mutableStateOf(prefs.getStringSet("marks-${ed.id}", emptySet()).orEmpty().toSet())
    }
    fun go(key: String) {
        book = key.substringBefore(" ")
        chapter = key.substringAfter(" ").substringBefore(":").toInt()
        label = key.substringAfter(":")
        panel = ""
    }
    val result = scriptureResult(ed.id, book, chapter) { store.chapter(ed, book, chapter) }
    val rows = result?.getOrNull().orEmpty()
    val selected = rows.find { it.verse == label } ?: rows.firstOrNull()
    val state = rememberLazyListState()
    LaunchedEffect(ed.id, selected?.key) {
        if (selected != null) {
            prefs.edit().putString("edition", ed.id).putString("position-${ed.id}", selected.key).apply()
            state.scrollToItem((rows.indexOf(selected) - 1).coerceAtLeast(0))
        }
    }
    Text("${ed.language} · ${ed.title} · ${ed.canon}", style = MaterialTheme.typography.labelMedium)
    Row {
        TextButton(onClick = { panel = "Navigate" }) { Text("${ed.books.getValue(book).first} $chapter:${selected?.verse ?: label} ▾") }
        TextButton(onClick = { panel = "Search" }) { Text("Search") }
        TextButton(onClick = { panel = "Tools" }) { Text("Tools") }
    }
    when {
        result == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
        result.isFailure -> Text("This edition could not be opened. Check device storage and reopen the reader.")
        else -> LazyColumn(state = state, modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(rows, key = { it.key }) { row ->
                Surface(shape = MaterialTheme.shapes.medium,
                    color = if (row == selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface) {
                    Text("${row.verse}   ${row.text}", Modifier.fillMaxWidth().clickable { label = row.verse }.padding(12.dp),
                        fontFamily = FontFamily.Serif, fontSize = font.sp, lineHeight = (font + 8).sp)
                }
            }
            item { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(enabled = chapter > 1, onClick = { chapter--; label = "1" }) { Text("Previous chapter") }
                TextButton(enabled = chapter < chapterCount, onClick = { chapter++; label = "1" }) { Text("Next chapter") }
            } }
        }
    }
    if (panel.isNotEmpty()) AlertDialog(onDismissRequest = { panel = "" }, title = { Text(panel) },
        confirmButton = { TextButton(onClick = { panel = "" }) { Text("Done") } },
        text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            when (panel) {
                "Navigate" -> {
                    val names = editions.map { "${it.language} · ${it.canon}" }
                    Choice("Edition", names, names[editions.indexOf(ed)]) { editionId = editions[it].id }
                    if (ed.language != "English") Text("Catholic edition unavailable in this language.")
                    val codes = ed.books.keys.toList()
                    val english = editions.first().books
                    var filter by remember { mutableStateOf("") }
                    OutlinedTextField(filter, { filter = it }, label = { Text("Find book") }, singleLine = true)
                    val found = codes.filter { ed.books.getValue(it).first.contains(filter,true) ||
                        english[it]?.first?.contains(filter,true) == true || it.contains(filter,true) }
                    Choice("Book", found.map { ed.books.getValue(it).first }, ed.books.getValue(book).first) {
                        go("${found[it]} 1:1"); panel = "Navigate"
                    }
                    Choice("Chapter", (1..chapterCount).map { it.toString() }, chapter.toString()) {
                        chapter = it + 1; label = "1"
                    }
                    Choice("Verse", rows.map { it.verse }, selected?.verse ?: label) { go(rows[it].key) }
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
                                    TextButton(onClick = { go(hit.key) }) { Text("${hit.key}  ${hit.text.take(120)}") }
                                }
                            }
                        }
                    }
                }
                "Tools" -> {
                    if (selected != null) {
                        val key = selected.key
                        TextButton(onClick = {
                            bookmarks = if (key in bookmarks) bookmarks - key else bookmarks + key
                            prefs.edit().putStringSet("marks-${ed.id}", bookmarks).apply()
                        }) { Text(if (key in bookmarks) "Remove bookmark" else "Bookmark $key") }
                        TextButton(onClick = {
                            context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                                .putExtra(Intent.EXTRA_TEXT, "${selected.text}\n$key · ${ed.title} (${ed.language})"), null))
                        }) { Text("Share verse") }
                    }
                    Choice("Text size", (16..32 step 2).map { it.toString() }, font.toString()) {
                        font = 16 + it * 2; prefs.edit().putInt("reader-size", font).apply()
                    }
                    TextButton(onClick = { panel = "Edition credits" }) { Text("Edition credits") }
                    Text("Bookmarks in this edition")
                    bookmarks.sorted().forEach { key -> TextButton(onClick = { go(key) }) { Text(key) } }
                }
                "Edition credits" -> Text(remember(ed) { store.notice(ed) })
            }
        } })
}
