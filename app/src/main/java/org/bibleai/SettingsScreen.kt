package org.bibleai

import android.content.SharedPreferences
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(prefs: SharedPreferences, edition: Edition?, languages: List<Edition>, themeMode: ThemeMode, uiChoice: String,
                   dataVersion: Int = 0, show: String = "", setUiLanguage: (String) -> Unit,
                   setTheme: (ThemeMode) -> Unit, chooseLanguage: () -> Unit, onRestored: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    // A chosen copy is read and checked first, and shown, before anything on this phone is replaced.
    var confirmRestore by remember { mutableStateOf<BackupContents?>(null) }
    var reading by remember { mutableStateOf(false) }
    if (show == "restore-preview") LaunchedEffect(Unit) {
        // For the smoke test's screenshot: what a copy of this phone's data would hold.
        confirmRestore = withContext(Dispatchers.IO) { BackupContents(readBackup(encodeBackup(prefs.all, System.currentTimeMillis(), "")).values, System.currentTimeMillis()) }
    }

    NavRow(t("Bible and song language"), edition?.language ?: t("Choose a language"), Icons.Outlined.Translate) { chooseLanguage() }

    SectionTitle(t("App language"))
    val uiOptions = listOf("auto", "en", "hi", "mr")
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(t("Match Bible"), "English", "हिन्दी", "मराठी").forEachIndexed { i, label ->
            FilterChip(uiOptions[i] == uiChoice || (i == 0 && uiChoice !in uiOptions), { setUiLanguage(uiOptions[i]) }, label = { Text(label) })
        }
    }
    Text(t("Menus, buttons and messages. The Bible and songs keep their own language."), style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))

    SectionTitle(t("Appearance"))
    Segments(listOf(t("System"), t("Light"), t("Dark")), themeMode.ordinal) { setTheme(ThemeMode.entries[it]) }
    var size by remember(dataVersion) { mutableIntStateOf(runCatching { prefs.getInt("reader-size", 20) }.getOrDefault(20).coerceIn(16, 32)) }
    Text(t("Bible text size"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 16.dp))
    Slider(size.toFloat(), { size = kotlin.math.round(it).toInt() }, valueRange = 16f..32f, steps = 15,
        onValueChangeFinished = { prefs.edit().putInt("reader-size", size).apply() })
    Text(if (edition?.languageTag == "en" || edition == null) t("The LORD is my shepherd") else edition.books["PSA"]?.first.orEmpty() + " 23",
        style = readingStyle(edition?.languageTag, size))

    SectionTitle(t("Daily verse"))
    ReminderSettings(dataVersion)

    SectionTitle(t("Your notes and highlights"))
    Text(t("Bookmarks, highlights, notes, reading plans, your songs and service plans are kept on this phone and included in Android’s backup. Save a copy to move them to another phone yourself."), color = MaterialTheme.colorScheme.onSurfaceVariant)
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            message = try { val n = withContext(Dispatchers.IO) { Backup.export(context, uri) }; t("Saved a copy with {0} items.", n) }
            catch (e: Exception) { backupFailure(e, t("The copy could not be saved.")) }
        }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            reading = true
            try { confirmRestore = withContext(Dispatchers.IO) { Backup.read(context, uri) }; message = null }
            catch (e: Exception) { message = backupFailure(e, t("The copy could not be restored.")) }
            reading = false
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 10.dp)) {
        Button(onClick = { exporter.launch("divine-harmony-${LocalDate.now()}.json") }) { Text(t("Save a copy")) }
        OutlinedButton(enabled = !reading, onClick = { importer.launch(arrayOf("application/json", "text/plain", "*/*")) }) { Text(t("Restore from a copy")) }
    }
    message?.let { Text(it, modifier = Modifier.padding(top = 8.dp)) }
    confirmRestore?.let { copy ->
        val rows = remember(copy) { backupSummaryRows(backupSummary(copy.values)) }
        AlertDialog(onDismissRequest = { confirmRestore = null }, title = { Text(t("Replace what’s on this phone?")) },
            text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                copy.exportedAt?.let { at ->
                    Text(t("Copy saved on {0}", java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT, Ui.locale)
                        .format(java.util.Date(at))), style = MaterialTheme.typography.titleSmall)
                }
                if (rows.isEmpty()) Text(t("This copy holds settings only: no notes, plans, prayers or songs."))
                else {
                    Text(t("This copy holds:"))
                    rows.forEach { (label, count) ->
                        // Read as one line by TalkBack: "Notes, 12".
                        Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
                            Text(label, Modifier.weight(1f)); Text("$count", style = MaterialTheme.typography.titleSmall)
                        }
                    }
                }
                Text(t("Restoring replaces this phone’s bookmarks, notes, plans, songs and settings with the ones in the copy."),
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
            } },
            confirmButton = { TextButton(onClick = {
                confirmRestore = null
                scope.launch {
                    message = try { val n = withContext(Dispatchers.IO) { Backup.replaceWith(context, copy.values) }; onRestored(); t("Restored {0} items.", n) }
                    catch (e: Exception) { backupFailure(e, t("The copy could not be restored.")) }
                }
            }) { Text(t("Restore")) } },
            dismissButton = { TextButton(onClick = { confirmRestore = null }) { Text(t("Cancel")) } })
    }

    SectionTitle(t("Study model"))
    ModelSetup()

    SectionTitle(t("About"))
    Text(t("Divine Harmony {0}. Bibles: World English Bible (public domain) and the Indian Revised Version by Bridge Connectivity Solutions (CC BY-SA 4.0), from eBible.org. Fonts: Noto, SIL Open Font License. Open Bible → Reading tools for each Bible’s full notice.",
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()),
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
