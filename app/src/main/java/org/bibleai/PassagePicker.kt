package org.bibleai

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog

data class TypedReference(val book: String, val chapter: Int, val verse: Int)

fun typedReference(input: String, edition: Edition, english: Edition): TypedReference? {
    val match = Regex("""^(.+?)\s+(\p{Nd}+)\s*:\s*(\p{Nd}+)$""").matchEntire(input.trim()) ?: return null
    val book = edition.books.keys.find {
        listOfNotNull(it, edition.books[it]?.first, english.books[it]?.first)
            .any { alias -> alias.equals(match.groupValues[1].trim(), true) }
    } ?: return null
    val chapter = match.groupValues[2].toIntOrNull() ?: return null
    val verse = match.groupValues[3].toIntOrNull() ?: return null
    return if (chapter in 1..edition.books.getValue(book).second && verse > 0)
        TypedReference(book, chapter, verse) else null
}

@Composable
fun PassagePicker(store: ScriptureStore, ed: Edition, english: Edition, currentBook: String,
                  currentChapter: Int, currentVerse: String, recent: List<String>, close: () -> Unit, go: (String) -> Unit) {
    var stage by rememberSaveable { mutableIntStateOf(0) }
    var book by rememberSaveable { mutableStateOf(currentBook) }
    var chapter by rememberSaveable { mutableIntStateOf(currentChapter) }
    var query by rememberSaveable { mutableStateOf("") }
    val direct = typedReference(query, ed, english)
    Dialog(onDismissRequest = close) {
        Surface(shape = MaterialTheme.shapes.extraLarge) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(t("Go to passage"), style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = close) { Text(t("Close")) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("Book", "Chapter", "Verse").forEachIndexed { i, title ->
                        FilterChip(selected = stage == i, onClick = { stage = i }, label = { Text(t(title)) })
                    }
                }
                if (stage == 0) {
                    OutlinedTextField(query, { query = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                        label = { Text(t("Book or reference")) }, placeholder = { Text(t("John 3:16")) })
                } else Text(if (stage == 1) ed.books.getValue(book).first else "${ed.books.getValue(book).first} $chapter",
                    fontFamily = contentFont(ed.languageTag))
                if (stage == 0 && query.isEmpty() && recent.isNotEmpty()) {
                    Text(t("Recently opened"), style = MaterialTheme.typography.labelLarge)
                    androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(recent.size) { index ->
                            val ref = recent[index]
                            val name = ed.books[ref.substringBefore(' ')]?.first
                            if (name != null) AssistChip(onClick = { go(ref) },
                                label = { Text("$name ${ref.substringAfter(' ')}", fontFamily = contentFont(ed.languageTag)) })
                        }
                    }
                }
                if (stage == 0 && direct != null) {
                    val result = scriptureResult(ed.id, direct.book, direct.chapter) { store.chapter(ed, direct.book, direct.chapter) }
                    val verse = result?.getOrNull()?.find { overlaps(it.verse, direct.verse.toString()) }
                    if (verse != null) Button(onClick = { go(verse.key) }) { Text(t("Open {0} {1}:{2}", ed.books.getValue(direct.book).first, direct.chapter, verse.verse)) }
                    else Text(if (result == null) t("Finding verse…") else t("Verse unavailable in this edition."))
                } else {
                    val result = if (stage == 2) scriptureResult(ed.id, book, chapter) { store.chapter(ed, book, chapter) } else null
                    val keys = when (stage) {
                        0 -> ed.books.keys.filter { code -> listOfNotNull(code, ed.books[code]?.first, english.books[code]?.first)
                            .any { it.contains(query.trim(), true) } }
                        1 -> (1..ed.books.getValue(book).second).map { it.toString() }
                        else -> result?.getOrNull().orEmpty().map { it.verse }
                    }
                    if (keys.isEmpty()) Text(when {
                        stage == 0 -> t("No matching book")
                        result == null -> t("Opening chapter…")
                        else -> t("Chapter unavailable")
                    })
                    key(stage, book, chapter, query) {
                        LazyVerticalGrid(columns = GridCells.Fixed(if (stage == 0) 2 else 4),
                            modifier = Modifier.fillMaxWidth().heightIn(max = 312.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            items(keys, key = { it }) { value ->
                                val chosen = when (stage) {
                                    0 -> value == currentBook
                                    1 -> book == currentBook && value == currentChapter.toString()
                                    else -> book == currentBook && chapter == currentChapter && value == currentVerse
                                }
                                Surface(onClick = {
                                    when (stage) {
                                        0 -> { if (book != value) chapter = 1; book = value; stage = 1 }
                                        1 -> { chapter = value.toInt(); stage = 2 }
                                        else -> go("$book $chapter:$value")
                                    }
                                }, shape = MaterialTheme.shapes.medium, color = if (chosen) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh) {
                                    Box(Modifier.heightIn(min = 48.dp).padding(6.dp), contentAlignment = androidx.compose.ui.Alignment.Center) {
                                        Text(if (stage == 0) ed.books.getValue(value).first else value, fontFamily = contentFont(ed.languageTag))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
