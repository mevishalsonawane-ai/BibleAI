package org.bibleai

import android.content.SharedPreferences
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

@Composable
fun SettingsScreen(prefs: SharedPreferences, edition: Edition?, languages: List<Edition>, themeMode: ThemeMode,
                   setTheme: (ThemeMode) -> Unit, chooseLanguage: () -> Unit, onRestored: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    var confirmRestore by remember { mutableStateOf<android.net.Uri?>(null) }

    NavRow("Bible and song language", edition?.language ?: "Choose a language", Icons.Outlined.Translate) { chooseLanguage() }

    SectionTitle("Appearance")
    Segments(listOf("System", "Light", "Dark"), themeMode.ordinal) { setTheme(ThemeMode.entries[it]) }
    var size by remember { mutableIntStateOf(prefs.getInt("reader-size", 20)) }
    Text("Bible text size", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 16.dp))
    Slider(size.toFloat(), { size = kotlin.math.round(it).toInt() }, valueRange = 16f..32f, steps = 15,
        onValueChangeFinished = { prefs.edit().putInt("reader-size", size).apply() })
    Text(if (edition?.languageTag == "en" || edition == null) "The LORD is my shepherd" else edition.books["PSA"]?.first.orEmpty() + " 23",
        style = readingStyle(edition?.languageTag, size))

    SectionTitle("Daily verse")
    ReminderSettings()

    SectionTitle("Your notes and highlights")
    Text("Bookmarks, highlights, notes, reading plans, your songs and service plans are kept on this phone and included in Android’s backup. " +
        "Save a copy to move them to another phone yourself.", color = MaterialTheme.colorScheme.onSurfaceVariant)
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            message = try { val n = withContext(Dispatchers.IO) { Backup.export(context, uri) }; "Saved a copy with $n items." }
            catch (e: Exception) { e.message ?: "The copy could not be saved." }
        }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> confirmRestore = uri }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 10.dp)) {
        Button(onClick = { exporter.launch("divine-harmony-${LocalDate.now()}.json") }) { Text("Save a copy") }
        OutlinedButton(onClick = { importer.launch(arrayOf("application/json", "text/plain", "*/*")) }) { Text("Restore from a copy") }
    }
    message?.let { Text(it, modifier = Modifier.padding(top = 8.dp)) }
    confirmRestore?.let { uri ->
        AlertDialog(onDismissRequest = { confirmRestore = null }, title = { Text("Replace what’s on this phone?") },
            text = { Text("Restoring replaces this phone’s bookmarks, notes, plans, songs and settings with the ones in the copy.") },
            confirmButton = { TextButton(onClick = {
                confirmRestore = null
                scope.launch {
                    message = try { val n = withContext(Dispatchers.IO) { Backup.restore(context, uri) }; onRestored(); "Restored $n items." }
                    catch (e: Exception) { e.message ?: "The copy could not be restored." }
                }
            }) { Text("Restore") } },
            dismissButton = { TextButton(onClick = { confirmRestore = null }) { Text("Cancel") } })
    }

    SectionTitle("Study model")
    ModelSetup()

    SectionTitle("About")
    Text("Divine Harmony ${runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()}. " +
        "Bibles: World English Bible (public domain) and the Indian Revised Version by Bridge Connectivity Solutions (CC BY-SA 4.0), from eBible.org. " +
        "Fonts: Noto, SIL Open Font License. Open Bible → Reading tools for each Bible’s full notice.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
