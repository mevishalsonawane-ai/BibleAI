package org.bibleai

import androidx.compose.material3.*
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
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
    Text("${edition.language} · ${edition.title}", style = MaterialTheme.typography.labelLarge)
    val topics = when (edition.languageTag) {
        "mr" -> listOf("प्रीती", "शांती", "विश्वास")
        "hi" -> listOf("प्रेम", "शान्ति", "विश्वास")
        "ta" -> listOf("அன்பு", "சமாதானம்", "விசுவாசம்")
        "te" -> listOf("ప్రేమ", "సమాధానం", "విశ్వాసం")
        "ml" -> listOf("സ്നേഹം", "സമാധാനം", "വിശ്വാസം")
        "gu" -> listOf("પ્રેમ", "શાંતિ", "વિશ્વાસ")
        "kn" -> listOf("ಪ್ರೀತಿ", "ಶಾಂತಿ", "ನಂಬಿಕೆ")
        else -> listOf("Love", "Peace", "Faith")
    }
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        topics.forEach { topic -> SuggestionChip(onClick = { input = topic; submitted = topic }, label = { Text(topic, fontFamily = contentFont(edition.languageTag)) }) }
    }
    OutlinedTextField(input, { input = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Question or keywords") })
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
