package org.bibleai

import android.content.SharedPreferences
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject

data class ServiceItem(val title: String, val person: String = "", val target: String = "",
                       val key: String = "", val edition: String = "")

internal val startingService = listOf(ServiceItem("Opening prayer"),
    ServiceItem("Psalm 23:1", target = "Scripture", key = "PSA 23:1", edition = "engwebp"),
    ServiceItem("Amazing Grace", target = "Lyrics", key = "Amazing Grace"))

internal fun encode(items: List<ServiceItem>): String = JSONArray().apply {
    for (item in items) put(JSONObject().put("title", item.title).put("person", item.person)
        .put("target", item.target).put("key", item.key).put("edition", item.edition))
}.toString()

/**
 * A saved service list and whether part of it could not be read. A damaged list (a hand-edited or damaged copy)
 * must not close the Church screen, so an unreadable item is left out and an unreadable list reads as empty.
 */
fun decodeItems(json: String?): Pair<List<ServiceItem>, Boolean> {
    if (json.isNullOrBlank()) return emptyList<ServiceItem>() to false
    val array = runCatching { JSONArray(json) }.getOrNull() ?: return emptyList<ServiceItem>() to true
    val items = (0 until array.length()).mapNotNull { i -> runCatching {
        val obj = array.getJSONObject(i)
        ServiceItem(obj.getString("title"), obj.optString("person"), obj.optString("target"), obj.optString("key"), obj.optString("edition"))
    }.getOrNull() }
    return items to (items.size != array.length())
}

/** The saved list under [key], or null when there is none (or none of it could be read). What could not be read is kept aside. */
internal fun loadItems(prefs: SharedPreferences, key: String): List<ServiceItem>? {
    val json = runCatching { prefs.getString(key, null) }.getOrNull() ?: return null
    val (items, damaged) = decodeItems(json)
    if (damaged) keepDamaged(prefs, key, json)
    return items.takeUnless { damaged && it.isEmpty() }
}

fun appendReading(prefs: SharedPreferences, edition: Edition, verse: Passage) {
    val items = loadItems(prefs, "service-draft") ?: startingService
    val title = "${edition.books.getValue(verse.book).first} ${verse.chapter}:${verse.verse}"
    val reading = ServiceItem(title, target = "Scripture", key = verse.key, edition = edition.id)
    prefs.edit().putString("service-draft", encode(items + reading)).apply()
}

/** True when the service being planned already lists this song. */
fun songInService(items: List<ServiceItem>, id: String) = items.any { it.target == "Lyrics" && it.key == id }

fun songInDraft(prefs: SharedPreferences, id: String): Boolean =
    songInService(loadItems(prefs, "service-draft") ?: startingService, id)

fun addSongToDraft(prefs: SharedPreferences, song: WorshipSong) {
    val title = song.title
    val items = loadItems(prefs, "service-draft") ?: startingService
    if (songInService(items, song.id)) return // a second tap on a revisited song must not list it twice
    prefs.edit().putString("service-draft", encode(items + ServiceItem(title, target = "Lyrics", key = song.id))).apply()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LocalService(prefs: SharedPreferences, catalog: Map<String,WorshipSong>, store: ScriptureStore, edition: Edition?, english: Edition?,
                 show: String = "", open: (ServiceItem) -> Unit) {
    var draft by remember { mutableStateOf(loadItems(prefs, "service-draft") ?: startingService) }
    var published by remember { mutableStateOf(loadItems(prefs, "service-published")) }
    var title by rememberSaveable { mutableStateOf("") }
    var person by rememberSaveable { mutableStateOf("") }
    var editing by rememberSaveable { mutableIntStateOf(-1) }
    fun save(next: List<ServiceItem>) {
        prefs.edit().putString("service-draft", encode(next)).apply()
        draft = next
        editing = -1; title = ""; person = ""
    }
    var sheet by rememberSaveable { mutableStateOf("") }
    var rangeStart by rememberSaveable { mutableStateOf("") }
    var outline by rememberSaveable { mutableStateOf("") }
    fun edit(index: Int, value: String = "") {
        editing = index
        title = draft.getOrNull(index)?.title ?: value
        person = draft.getOrNull(index)?.person.orEmpty()
        sheet = "edit"
    }
    Text(when { published == null -> t("{0} parts · not shared yet", draft.size)
        draft != published -> t("{0} parts · changes not published", draft.size); else -> t("{0} parts · published on this phone", draft.size) },
        style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { sheet = "activities" }) { Text(t("Add a part")) }
        OutlinedButton(onClick = { sheet = "outlines" }) { Text(t("Start from an outline")) }
    }
    val templatesKey = "service-templates"
    var templates by remember { mutableStateOf(prefs.getStringSet(templatesKey,emptySet()).orEmpty().toSortedSet().toSet()) }
    var templateName by rememberSaveable { mutableStateOf("") }
    TextButton(onClick={ sheet="templates" }) { Text(t("Saved services")) }
    // Every song in the service, presented back to back (the published order, or the draft before publishing).
    val setSongs = serviceSongs(serviceToPresent(published, draft), catalog)
    var presentingSet by rememberSaveable { mutableStateOf(show == "present-set") }
    if (presentingSet && setSongs.isNotEmpty()) WorshipDisplay(prefs, setSongs,
        prefs.getString("lyrics", "Both")?.takeIf { it in lyricModes } ?: "Both") { presentingSet = false }
    val order = published.orEmpty()
    var following by rememberSaveable { mutableStateOf(false) }
    // Following the service and presenting its songs sit side by side, wrapping when the labels are long.
    if (setSongs.isNotEmpty() || (order.isNotEmpty() && !following)) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (order.isNotEmpty() && !following) FilledTonalButton(onClick = { following = true }) { Text(t("Follow the service")) }
        if (setSongs.isNotEmpty()) OutlinedButton(onClick = { presentingSet = true }) {
            Text(if (setSongs.size == 1) t("Present the song") else t("Present all {0} songs", setSongs.size))
        }
    }
    if (order.isNotEmpty()) {
        var step by remember(order) { mutableIntStateOf(prefs.getInt("service-step", 0).coerceIn(order.indices)) }
        if (following) {
            val current = order[step]
            Surface(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceContainerLow, shape = MaterialTheme.shapes.large) {
                Row(Modifier.height(IntrinsicSize.Min).padding(16.dp)) { LampBar(width = 4.dp)
                Column(Modifier.padding(start = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(t("Part {0} of {1}", step + 1, order.size), color = MaterialTheme.colorScheme.tertiary, style = MaterialTheme.typography.labelLarge)
                    Text(current.title, style = MaterialTheme.typography.headlineSmall)
                    if (current.person.isNotBlank()) Text(current.person)
                    if (current.target.isNotEmpty()) TextButton(onClick = { open(current) }) {
                        Text(if (current.target == "Lyrics") t("Open lyrics") else t("Open reading"))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(enabled = step > 0, onClick = { step--; prefs.edit().putInt("service-step", step).apply() }) { Text(t("Previous")) }
                        Button(onClick = {
                            if (step == order.lastIndex) { following = false; step = 0 } else step++
                            prefs.edit().putInt("service-step", step).apply()
                        }) { Text(if (step == order.lastIndex) t("Finish") else t("Next")) }
                    }
                    TextButton(onClick = { following = false }) { Text(t("Close")) }
                }}
            }
        }
    }
    draft.forEachIndexed { index, item ->
        var menu by remember { mutableStateOf(false) }
        Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(vertical = 6.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text((index + 1).toString(), Modifier.widthIn(min = 30.dp).padding(end = 4.dp), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.tertiary)
            Column(Modifier.weight(1f).then(if (item.target.isEmpty()) Modifier else Modifier.clickable { open(item) })) {
                Text(t(item.title), style = MaterialTheme.typography.titleMedium,
                    color = if (item.target.isEmpty()) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary)
                val detail = listOfNotNull(item.person.takeIf { it.isNotEmpty() }?.let { t(it) },
                    when (item.target) { "Lyrics" -> t("Song"); "Scripture" -> t("Reading"); else -> null }).joinToString(" · ")
                if (detail.isNotEmpty()) Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(androidx.compose.material.icons.Icons.Filled.MoreVert, t("Change {0}", t(item.title))) }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem(text = { Text(t("Rename or assign")) }, onClick = { menu = false; edit(index) })
                    for ((name, step) in listOf(t("Move up") to -1, t("Move down") to 1)) {
                        DropdownMenuItem(text = { Text(name) }, enabled = index + step in draft.indices,
                            onClick = { menu = false; save(moveActivity(draft, index, step)) })
                    }
                    DropdownMenuItem(text = { Text(t("Remove")) }, onClick = { menu = false; editing = index; sheet = "remove" })
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
    Button(enabled = draft != published && draft.isNotEmpty(), onClick = {
        val change = prefs.edit()
        published?.let { previous ->
            val base = t("Published {0}", java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT, Ui.locale).format(java.util.Date()))
            val name = generateSequence(base) { it + " (copy)" }.first { it !in templates }
            templates = templates + name
            change.putString("service-template-$name",encode(previous)).putStringSet(templatesKey,templates)
        }
        change.putString("service-published", encode(draft)).putInt("service-step", 0).apply()
        published = draft.toList()
    }, modifier = Modifier.padding(top = 16.dp)) { Text(t("Publish")) }
    when (sheet) {
        "templates" -> AlertDialog(onDismissRequest={sheet=""}, title={Text(t("Saved services"))},
            text={ Column(Modifier.verticalScroll(rememberScrollState())) {
                if (templates.isEmpty()) Text(t("Save a copy of a service to reuse its activities and assignments."))
                templates.sorted().forEach { name -> TextButton(onClick={templateName=name; sheet="use-template"}) { Text(name) } }
            } }, confirmButton={Button(enabled=draft.isNotEmpty(),onClick={templateName="";sheet="save-template"}){Text(t("Save current draft"))}},
            dismissButton={TextButton(onClick={sheet=""}){Text(t("Close"))}})
        "save-template" -> AlertDialog(onDismissRequest={sheet="templates"},title={Text(t("Name this service"))},
            text={OutlinedTextField(templateName,{templateName=it.take(80)},singleLine=true,label={Text(t("Service name"))},isError=templateName.trim() in templates)},
            confirmButton={Button(enabled=templateName.isNotBlank() && templateName.trim() !in templates,onClick={
                val name=templateName.trim()
                val next=templates+name
                prefs.edit().putString("service-template-$name",encode(draft)).putStringSet(templatesKey,next).apply()
                templates=next;sheet="templates"
            }){Text(t("Save copy"))}},dismissButton={TextButton(onClick={sheet="templates"}){Text(t("Cancel"))}})
        "use-template" -> AlertDialog(onDismissRequest={sheet="templates"},title={Text(templateName)},
            text={Column {
                Text(t("Append these activities, or start a new draft from this copy."))
                TextButton(onClick={sheet="replace-draft"}) { Text(t("Start a new draft")) }
            }},
            confirmButton={Button(onClick={save(draft+loadItems(prefs,"service-template-$templateName").orEmpty());sheet=""}){Text(t("Append activities"))}},
            dismissButton={TextButton(onClick={sheet="templates"}){Text(t("Back"))}})
        "replace-draft" -> AlertDialog(onDismissRequest={sheet="templates"},title={Text(t("Start from {0}?", templateName))},
            text={Text(t("This replaces the current draft. Your published service and saved copies stay available."))},
            confirmButton={Button(onClick={
                loadItems(prefs,"service-template-$templateName")?.let(::save); sheet=""
            }){Text(t("Use saved copy"))}},dismissButton={TextButton(onClick={sheet="templates"}){Text(t("Cancel"))}})
        "activities" -> OptionSheet(t("Add to the service"), linkedMapOf("Link content" to
            (listOf("Choose a song") + if (edition != null) listOf("Choose a Bible passage") else emptyList())) +
            serviceActivities + mapOf("Other" to listOf("Custom activity")), { sheet = "" }) { choice ->
            when (choice) {
                "Choose a song" -> sheet = "songs"
                "Choose a Bible passage" -> sheet = "passage"
                "Custom activity" -> edit(-1)
                else -> { save(draft + ServiceItem(choice)); sheet = "" }
            }
        }
        "songs" -> OptionSheet(t("Choose a song"), catalog.values.groupBy { it.languageTag }.mapValues {
            it.value.map { song -> song.title }
        }, { sheet = "" }) { title -> val song = catalog.values.first { it.title == title }
            save(draft + ServiceItem(song.title, target = "Lyrics", key = song.id)); sheet = "" }
        "passage" -> if (edition != null && english != null) PassagePicker(store, edition, english, "GEN", 1, "1", emptyList(), { sheet = "" }) { key ->
            rangeStart = key
            sheet = "reading-end"
        }
        "reading-end" -> if(edition!=null) {
            val book=rangeStart.substringBefore(" ")
            val chapter=rangeStart.substringAfter(" ").substringBefore(":").toInt()
            val start=rangeStart.substringAfter(":")
            val result=scriptureResult(edition.id,book,chapter){store.chapter(edition,book,chapter)}
            val choices=result?.getOrNull().orEmpty().dropWhile { it.verse!=start }
            fun addReading(end:String) {
                val range=if(end==start) start else start.substringBefore("-")+"-"+end.substringAfterLast("-")
                val ref="$book $chapter:$range"
                save(draft+ServiceItem("${edition.books.getValue(book).first} $chapter:$range",target="Scripture",key=ref,edition=edition.id))
                sheet=""
            }
            AlertDialog(onDismissRequest={sheet=""},title={Text(t("End of reading"))},text={
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(t("First verse · {0} {1}:{2}", edition.books.getValue(book).first, chapter, start))
                    if(result?.isFailure==true) Text(t("Could not open this chapter."))
                    choices.drop(1).forEach { row -> TextButton(onClick={addReading(row.verse)}){Text(t("Through {0} · {1}", row.verse, row.text.take(48)))} }
                }
            },confirmButton={Button(onClick={addReading(start)}){Text(t("Use single verse"))}},dismissButton={TextButton(onClick={sheet="passage"}){Text(t("Back"))}})
        }
        "outlines" -> OptionSheet(t("Service outlines"), mapOf("" to serviceOutlines.keys.toList()), { sheet = "" }) {
            outline = it; sheet = "preview"
        }
        "preview" -> AlertDialog(onDismissRequest = { sheet = "" }, title = { Text(t(outline)) },
            text = { Text(serviceOutlines.getValue(outline).mapIndexed { index, name -> "${index + 1}. ${t(name)}" }.joinToString("\n")) },
            confirmButton = { Button(onClick = { save(draft + serviceOutlines.getValue(outline).map { ServiceItem(it) }); sheet = "" }) { Text(t("Append to draft")) } },
            dismissButton = { TextButton(onClick = { sheet = "outlines" }) { Text(t("Back")) } })
        "edit" -> AlertDialog(onDismissRequest = { sheet = "" }, title = { Text(if (editing < 0) t("Custom activity") else t("Edit activity")) },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text(t("Activity")) })
                OutlinedButton(onClick = { sheet = "assign" }) { Text(person.ifBlank { t("Assign someone") }) }
                OutlinedTextField(person, { person = it }, label = { Text(t("Name or role (optional)")) })
            } }, confirmButton = { Button(enabled = title.isNotBlank(), onClick = {
                val item = (draft.getOrNull(editing) ?: ServiceItem("")).copy(title = title.trim(), person = person.trim())
                save(if (editing in draft.indices) draft.toMutableList().also { it[editing] = item } else draft + item)
                sheet = ""
            }) { Text(t("Save")) } }, dismissButton = { TextButton(onClick = { sheet = "" }) { Text(t("Cancel")) } })
        "assign" -> OptionSheet(t("Assign activity"), mapOf("" to assignmentChoices(draft)),
            { sheet = "edit" }) { person = it; sheet = "edit" }
        "remove" -> AlertDialog(onDismissRequest = { sheet = "" }, title = { Text(t("Remove {0}?", draft.getOrNull(editing)?.title.orEmpty())) },
            confirmButton = { TextButton(onClick = { save(draft.filterIndexed { i, _ -> i != editing }); sheet = "" }) { Text(t("Remove")) } },
            dismissButton = { TextButton(onClick = { sheet = "" }) { Text(t("Keep activity")) } })
    }
}
