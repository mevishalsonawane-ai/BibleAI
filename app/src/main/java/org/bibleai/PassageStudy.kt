package org.bibleai

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable

private val filler = setOf("what","does","the","say","about","bible","how","why","who","is","are","do","can","i","a","an","of","to","in","and","me","my","it")

fun studyTerms(query: String): List<String> = Regex("[\\p{L}\\p{M}\\p{N}]+")
    .findAll(query.lowercase()).map { it.value }.filter { it !in filler }
    .distinct().take(8).toList()

@Composable
fun PassageStudy(store: ScriptureStore, edition: Edition, read: (Passage) -> Unit) {
    var input by rememberSaveable { mutableStateOf("") }
    var submitted by rememberSaveable(edition.id) { mutableStateOf("") }
    Text("Find study passages", style = MaterialTheme.typography.titleLarge)
    Text("Search ${edition.title} (${edition.language}) with words in that language. Results are verses ranked by matching terms. No model download is required.")
    OutlinedTextField(input, { input = it }, label = { Text("Question or keywords") })
    Button(onClick = { submitted = input.trim() }, enabled = studyTerms(input).isNotEmpty()) { Text("Find passages") }
    if (submitted.isNotEmpty()) {
        val result = scriptureResult(edition.id, submitted) { store.study(edition, submitted) }
        when {
            result == null -> Text("Searching scripture…")
            result.isFailure -> Text("Could not open this edition.")
            result.getOrThrow().isEmpty() -> Text("No passages matched. Try a word from this edition.")
            else -> result.getOrThrow().forEach { row ->
                TextButton(onClick = { read(row) }) { Text("${edition.books.getValue(row.book).first} ${row.chapter}:${row.verse}") }
                Text(row.text, fontFamily = contentFont(edition.languageTag))
            }
        }
    }
}
