package org.bibleai

import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private fun topicsFor(tag: String) = when (tag) {
    "mr" -> listOf("प्रीती", "शांती", "विश्वास", "क्षमा")
    "hi" -> listOf("प्रेम", "शान्ति", "विश्वास", "क्षमा")
    "ta" -> listOf("அன்பு", "சமாதானம்", "விசுவாசம்", "மன்னிப்பு")
    "te" -> listOf("ప్రేమ", "సమాధానం", "విశ్వాసం", "క్షమాపణ")
    "ml" -> listOf("സ്നേഹം", "സമാധാനം", "വിശ്വാസം", "ക്ഷമ")
    "gu" -> listOf("પ્રેમ", "શાંતિ", "વિશ્વાસ", "ક્ષમા")
    "kn" -> listOf("ಪ್ರೀತಿ", "ಶಾಂತಿ", "ನಂಬಿಕೆ", "ಕ್ಷಮೆ")
    else -> listOf("Love", "Peace", "Faith", "Forgiveness")
}

@Composable
fun StudyScreen(store: ScriptureStore, edition: Edition, editions: List<Edition>, read: (Passage, Edition) -> Unit) {
    val context = LocalContext.current
    var input by rememberSaveable { mutableStateOf("") }
    var asked by rememberSaveable(edition.id) { mutableStateOf("") }
    var answer by rememberSaveable(edition.id, asked) { mutableStateOf("") }
    // Whether [answer] is complete (or was stopped by the reader). A generation cut off by turning the phone or
    // leaving the screen is not: it starts again instead of passing off half an answer as the whole.
    var finished by rememberSaveable(edition.id, asked) { mutableStateOf(false) }
    var failure by remember(edition.id, asked) { mutableStateOf<String?>(null) }
    var generating by remember { mutableStateOf(false) }
    var job by remember { mutableStateOf<Job?>(null) }
    var modelReady by remember { mutableStateOf(LocalModel.installed(context)) }

    Text(if (modelReady) t("Ask a question or enter a few words. Divine Harmony finds the passages in your {0} Bible and writes a short answer from them, on this phone.", edition.language)
        else t("Ask a question or enter a few words. Divine Harmony finds the passages in your {0} Bible.", edition.language),
        style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    OutlinedTextField(input, { input = it }, Modifier.fillMaxWidth().padding(top = 14.dp), minLines = 2,
        label = { Text(t("Your question")) }, textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = contentFont(edition.languageTag)),
        trailingIcon = {
            IconButton(enabled = studyTerms(input).isNotEmpty() && !generating, onClick = { asked = input.trim() }) {
                Icon(Icons.AutoMirrored.Outlined.Send, t("Ask"))
            }
        })
    LazyRow(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(topicsFor(edition.languageTag)) { topic ->
            SuggestionChip(onClick = { input = topic; asked = topic }, label = { Text(topic, fontFamily = contentFont(edition.languageTag)) })
        }
    }

    if (asked.isNotEmpty()) {
        val result = scriptureResult(edition.id, asked) { store.study(edition, asked) }
        val passages = result?.getOrNull().orEmpty()

        if (modelReady && LocalModel.supportedDevice && result?.isSuccess == true && passages.isNotEmpty()) {
            LaunchedEffect(edition.id, asked) {
                if (!needsAnswer(finished)) return@LaunchedEffect
                answer = ""
                generating = true
                job = launch {
                    try {
                        LocalModel.answer(context, studyPrompt(asked, edition.language, passages) { edition.books[it]?.first ?: it })
                            .collect { answer = it }
                        finished = true
                    } catch (e: CancellationException) { throw e }
                    catch (e: Throwable) { failure = t("The study model could not run: {0}. The passages below are still accurate.", e.message ?: e.javaClass.simpleName) }
                    finally { generating = false }
                }
            }
            SectionTitle(t("Answer"))
            Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    when {
                        failure != null -> Row(verticalAlignment = Alignment.Top) {
                            Icon(Icons.Outlined.ErrorOutline, null, tint = MaterialTheme.colorScheme.error); Spacer(Modifier.width(8.dp)); Text(failure!!)
                        }
                        answer.isEmpty() -> Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp); Spacer(Modifier.width(10.dp))
                            Text(t("Reading {0} passages…", passages.size), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        else -> Text(answer, style = MaterialTheme.typography.bodyLarge.copy(fontFamily = contentFont(edition.languageTag)))
                    }
                    if (generating && answer.isNotEmpty()) TextButton(onClick = { finished = true; job?.cancel() }) { Text(t("Stop")) }
                    val cites = citationsIn(answer, passages)
                    if (!generating && cites.any { !it.verified }) Text(
                        t("Not among the passages found, so check before relying on it: ") + cites.filter { !it.verified }.joinToString { it.code },
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    Text(t("Written on this phone by a language model. It can be wrong; the passages are the authority."),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        SectionTitle(t("Passages"))
        when {
            result == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
            result.isFailure -> Text(t("This Bible could not be searched."))
            passages.isEmpty() -> EmptyState(t("No passages matched"), t("Use a word that appears in the {0} Bible, like one of the topics above.", edition.language))
            else -> passages.forEach { row ->
                Surface(onClick = { read(row, edition) }, color = androidx.compose.ui.graphics.Color.Transparent, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(vertical = 10.dp)) {
                        Text("${edition.books[row.book]?.first} ${row.chapter}:${row.verse}", style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.tertiary, fontFamily = contentFont(edition.languageTag))
                        Text(row.text, style = readingStyle(edition.languageTag, 17))
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }

    SectionTitle(t("Browse by topic"))
    TopicBrowser(store, edition, read)

    SectionTitle(t("Study model"))
    ModelSetup(onChanged = { modelReady = LocalModel.installed(context); answer = ""; finished = false })
}

/** Import, inspect or remove the optional on-device model. Also used from Settings. */
@Composable
fun ModelSetup(onChanged: () -> Unit = {}) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var installed by remember { mutableStateOf(LocalModel.installed(context)) }
    var copied by remember { mutableLongStateOf(-1L) }
    var error by remember { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            error = null; copied = 0
            try { LocalModel.import(context, uri) { copied = it }; installed = true; onChanged() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { error = modelImportMessage(e) }
            finally { copied = -1 }
        }
    }
    when {
        !LocalModel.supportedDevice -> Text(t("Written answers need a phone with a 64-bit ARM processor. Passage search works on every phone."),
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        copied >= 0 -> Column { LinearProgressIndicator(Modifier.fillMaxWidth()); Text(t("Copying model · {0}", Formatter.formatShortFileSize(context, copied))) }
        installed -> {
            Text(t("Model installed · {0}. Answers are written on this phone; nothing is sent anywhere.", Formatter.formatShortFileSize(context, LocalModel.file(context).length())),
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { picker.launch(arrayOf("*/*")) }) { Text(t("Replace model")) }
                TextButton(onClick = { scope.launch { LocalModel.remove(context); installed = false; onChanged() } }) { Text(t("Remove model")) }
            }
        }
        else -> {
            Text(t("Add a LiteRT-LM model to get written answers. On this phone, download a small instruction-tuned model in .litertlm format (for example Gemma 3 1B IT from huggingface.co/litert-community), then choose the file. It needs about 1 GB of free space and works offline afterwards."), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(onClick = { picker.launch(arrayOf("*/*")) }, modifier = Modifier.padding(top = 8.dp)) { Text(t("Choose model file")) }
        }
    }
    error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
}
