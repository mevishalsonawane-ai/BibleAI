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

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(prefs: SharedPreferences, edition: Edition?, languages: List<Edition>, themeMode: ThemeMode, uiChoice: String,
                   setUiLanguage: (String) -> Unit,
                   setTheme: (ThemeMode) -> Unit, chooseLanguage: () -> Unit, onRestored: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    var confirmRestore by remember { mutableStateOf<android.net.Uri?>(null) }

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
    var size by remember { mutableIntStateOf(prefs.getInt("reader-size", 20)) }
    Text(t("Bible text size"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 16.dp))
    Slider(size.toFloat(), { size = kotlin.math.round(it).toInt() }, valueRange = 16f..32f, steps = 15,
        onValueChangeFinished = { prefs.edit().putInt("reader-size", size).apply() })
    Text(if (edition?.languageTag == "en" || edition == null) t("The LORD is my shepherd") else edition.books["PSA"]?.first.orEmpty() + " 23",
        style = readingStyle(edition?.languageTag, size))

    SectionTitle(t("Daily verse"))
    ReminderSettings()

    SectionTitle(t("Your notes and highlights"))
    Text(t("Bookmarks, highlights, notes, reading plans, your songs and service plans are kept on this phone and included in Android’s backup. Save a copy to move them to another phone yourself."), color = MaterialTheme.colorScheme.onSurfaceVariant)
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            message = try { val n = withContext(Dispatchers.IO) { Backup.export(context, uri) }; t("Saved a copy with {0} items.", n) }
            catch (e: Exception) { backupFailure(e, t("The copy could not be saved.")) }
        }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> confirmRestore = uri }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 10.dp)) {
        Button(onClick = { exporter.launch("divine-harmony-${LocalDate.now()}.json") }) { Text(t("Save a copy")) }
        OutlinedButton(onClick = { importer.launch(arrayOf("application/json", "text/plain", "*/*")) }) { Text(t("Restore from a copy")) }
    }
    message?.let { Text(it, modifier = Modifier.padding(top = 8.dp)) }
    confirmRestore?.let { uri ->
        AlertDialog(onDismissRequest = { confirmRestore = null }, title = { Text(t("Replace what’s on this phone?")) },
            text = { Text(t("Restoring replaces this phone’s bookmarks, notes, plans, songs and settings with the ones in the copy.")) },
            confirmButton = { TextButton(onClick = {
                confirmRestore = null
                scope.launch {
                    message = try { val n = withContext(Dispatchers.IO) { Backup.restore(context, uri) }; onRestored(); t("Restored {0} items.", n) }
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
