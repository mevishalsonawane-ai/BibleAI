package org.bibleai

import android.content.SharedPreferences
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject

data class ServiceItem(val title: String, val person: String = "", val target: String = "",
                       val key: String = "", val edition: String = "")

private val startingService = listOf(ServiceItem("Opening prayer"),
    ServiceItem("Psalm 23:1", target = "Scripture", key = "PSA 23:1", edition = "engwebp"),
    ServiceItem("Amazing Grace", target = "Lyrics", key = "Amazing Grace"))

fun visibleService(role: Role, draft: List<ServiceItem>, published: List<ServiceItem>?) =
    if (canPublish(role)) draft else published.orEmpty()

private fun encode(items: List<ServiceItem>): String = JSONArray().apply {
    for (item in items) put(JSONObject().put("title", item.title).put("person", item.person)
        .put("target", item.target).put("key", item.key).put("edition", item.edition))
}.toString()

private fun loadItems(prefs: SharedPreferences, key: String): List<ServiceItem>? {
    val json = prefs.getString(key, null) ?: return null
    val array = JSONArray(json)
    return (0 until array.length()).map {
        val obj = array.getJSONObject(it)
        ServiceItem(obj.getString("title"), obj.optString("person"), obj.optString("target"),
            obj.optString("key"), obj.optString("edition"))
    }
}

fun appendReading(prefs: SharedPreferences, role: Role, edition: Edition, verse: Passage) {
    if (!canPublish(role)) return
    val items = loadItems(prefs, "service-draft") ?: startingService
    val title = "${edition.books.getValue(verse.book).first} ${verse.chapter}:${verse.verse}"
    val reading = ServiceItem(title, target = "Scripture", key = verse.key, edition = edition.id)
    prefs.edit().putString("service-draft", encode(items + reading)).apply()
}

fun addSongToDraft(prefs: SharedPreferences, role: Role, title: String) {
    if (!canPublish(role) || title !in songs) return
    val items = loadItems(prefs, "service-draft") ?: startingService
    prefs.edit().putString("service-draft", encode(items + ServiceItem(title, target = "Lyrics", key = title))).apply()
}

@Composable
fun LocalService(prefs: SharedPreferences, role: Role, store: ScriptureStore, edition: Edition?, english: Edition?, open: (ServiceItem) -> Unit) {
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
    val editor = canPublish(role)
    var sheet by rememberSaveable { mutableStateOf("") }
    var outline by rememberSaveable { mutableStateOf("") }
    fun edit(index: Int, value: String = "") {
        editing = index
        title = draft.getOrNull(index)?.title ?: value
        person = draft.getOrNull(index)?.person.orEmpty()
        sheet = "edit"
    }
    val visible = visibleService(role, draft, published)
    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(contentColor = Color.White)) {
        Column(Modifier.fillMaxWidth().background(Brush.horizontalGradient(listOf(RoyalBlue, Color(0xFF305D74)))).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(if (editor) "Service planner" else "Order of worship", style = MaterialTheme.typography.headlineSmall)
            Text("${visible.size} activities · ${if (published == null) "Unpublished" else if (editor && draft != published) "Unpublished edits" else "Published"}",
                style = MaterialTheme.typography.bodyMedium)
        }
    }
    if (editor) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { sheet = "activities" }) { Text("Add activity") }
        OutlinedButton(onClick = { sheet = "outlines" }) { Text("Use outline") }
    }
    val order = published.orEmpty()
    if (order.isNotEmpty()) {
        var following by rememberSaveable { mutableStateOf(false) }
        var step by remember(order) { mutableIntStateOf(prefs.getInt("service-step", 0).coerceIn(order.indices)) }
        if (following) {
            val current = order[step]
            ElevatedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Published order · ${step + 1} of ${order.size}", color = MaterialTheme.colorScheme.primary)
                    Text(current.title, style = MaterialTheme.typography.headlineSmall)
                    if (current.person.isNotBlank()) Text(current.person)
                    if (current.target.isNotEmpty()) TextButton(onClick = { open(current) }) {
                        Text(if (current.target == "Lyrics") "Open lyrics" else "Open reading")
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(enabled = step > 0, onClick = { step--; prefs.edit().putInt("service-step", step).apply() }) { Text("Previous") }
                        Button(onClick = {
                            if (step == order.lastIndex) { following = false; step = 0 } else step++
                            prefs.edit().putInt("service-step", step).apply()
                        }) { Text(if (step == order.lastIndex) "Finish" else "Next") }
                    }
                    TextButton(onClick = { following = false }) { Text("Close guide") }
                }
            }
        } else FilledTonalButton(onClick = { following = true }) { Text("Follow published service") }
    }
    visible.forEachIndexed { index, item ->
        var menu by remember { mutableStateOf(false) }
        Card(Modifier.fillMaxWidth()) {
            Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.small) {
                    Text((index + 1).toString(), Modifier.padding(8.dp), style = MaterialTheme.typography.labelLarge)
                }
                Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                    if (item.target.isEmpty()) Text(item.title, style = MaterialTheme.typography.titleMedium)
                    else TextButton(onClick = { open(item) }) { Text(item.title) }
                    if (item.person.isNotEmpty()) Text(item.person, style = MaterialTheme.typography.labelLarge)
                }
                if (editor) Box {
                    TextButton(onClick = { menu = true }) { Text("Edit") }
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem(text = { Text("Edit or assign") }, onClick = { menu = false; edit(index) })
                        for ((name, step) in listOf("Move earlier" to -1, "Move later" to 1)) {
                            DropdownMenuItem(text = { Text(name) }, enabled = index + step in draft.indices,
                                onClick = { menu = false; save(moveActivity(draft, index, step)) })
                        }
                        DropdownMenuItem(text = { Text("Remove") }, onClick = { menu = false; editing = index; sheet = "remove" })
                    }
                }
            }
        }
    }
    if (visible.isEmpty() && !editor) Text("No published service")
    if (!editor) return
    Button(enabled = draft != published && draft.isNotEmpty(), onClick = {
        prefs.edit().putString("service-published", encode(draft)).putInt("service-step", 0).apply()
        published = draft.toList()
    }) { Text("Publish on this device") }
    when (sheet) {
        "activities" -> OptionSheet("Add to the service", linkedMapOf("Link content" to
            (listOf("Choose a song") + if (edition != null) listOf("Choose a Bible passage") else emptyList())) +
            serviceActivities + mapOf("Other" to listOf("Custom activity")), { sheet = "" }) { choice ->
            when (choice) {
                "Choose a song" -> sheet = "songs"
                "Choose a Bible passage" -> sheet = "passage"
                "Custom activity" -> edit(-1)
                else -> { save(draft + ServiceItem(choice)); sheet = "" }
            }
        }
        "songs" -> OptionSheet("Choose a song", songs.values.groupBy { it.languageTag }.mapValues {
            it.value.map { song -> song.title }
        }, { sheet = "" }) { song -> save(draft + ServiceItem(song, target = "Lyrics", key = song)); sheet = "" }
        "passage" -> if (edition != null && english != null) PassagePicker(store, edition, english, "GEN", 1, "1", emptyList(), { sheet = "" }) { key ->
            val name = edition.books.getValue(key.substringBefore(" ")).first
            save(draft + ServiceItem("$name ${key.substringAfter(" ")}", target = "Scripture", key = key, edition = edition.id))
            sheet = ""
        }
        "outlines" -> OptionSheet("Service outlines", mapOf("" to serviceOutlines.keys.toList()), { sheet = "" }) {
            outline = it; sheet = "preview"
        }
        "preview" -> AlertDialog(onDismissRequest = { sheet = "" }, title = { Text(outline) },
            text = { Text(serviceOutlines.getValue(outline).mapIndexed { index, name -> "${index + 1}. $name" }.joinToString("\n")) },
            confirmButton = { Button(onClick = { save(draft + serviceOutlines.getValue(outline).map { ServiceItem(it) }); sheet = "" }) { Text("Append to draft") } },
            dismissButton = { TextButton(onClick = { sheet = "outlines" }) { Text("Back") } })
        "edit" -> AlertDialog(onDismissRequest = { sheet = "" }, title = { Text(if (editing < 0) "Custom activity" else "Edit activity") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text("Activity") })
                OutlinedButton(onClick = { sheet = "assign" }) { Text(person.ifBlank { "Assign someone" }) }
                OutlinedTextField(person, { person = it }, label = { Text("Name or role (optional)") })
            } }, confirmButton = { Button(enabled = title.isNotBlank(), onClick = {
                val item = (draft.getOrNull(editing) ?: ServiceItem("")).copy(title = title.trim(), person = person.trim())
                save(if (editing in draft.indices) draft.toMutableList().also { it[editing] = item } else draft + item)
                sheet = ""
            }) { Text("Save") } }, dismissButton = { TextButton(onClick = { sheet = "" }) { Text("Cancel") } })
        "assign" -> OptionSheet("Assign activity", mapOf("" to assignmentChoices(prefs.getStringSet("local-members", emptySet()).orEmpty(), draft)),
            { sheet = "edit" }) { person = it; sheet = "edit" }
        "remove" -> AlertDialog(onDismissRequest = { sheet = "" }, title = { Text("Remove ${draft.getOrNull(editing)?.title.orEmpty()}?") },
            confirmButton = { TextButton(onClick = { save(draft.filterIndexed { i, _ -> i != editing }); sheet = "" }) { Text("Remove") } },
            dismissButton = { TextButton(onClick = { sheet = "" }) { Text("Keep activity") } })
    }
}
