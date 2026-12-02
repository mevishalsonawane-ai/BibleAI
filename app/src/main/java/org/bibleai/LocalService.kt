package org.bibleai

import android.content.SharedPreferences
import androidx.compose.foundation.layout.*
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

@Composable
fun LocalService(prefs: SharedPreferences, role: Role, open: (ServiceItem) -> Unit) {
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
    Text("Sunday worship · on this device", style = MaterialTheme.typography.titleLarge)
    Text(when {
        !editor && published == null -> "No published service"
        !editor || draft == published -> "Published"
        else -> "Draft"
    })
    visibleService(role, draft, published).forEachIndexed { index, item ->
        Card(modifier = Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp)) {
            if (item.target.isEmpty()) Text(item.title) else TextButton(onClick = { open(item) }) { Text(item.title) }
            if (item.person.isNotEmpty()) Text(item.person)
            if (editor) {
                Row {
                    TextButton(onClick = { editing = index; title = item.title; person = item.person }) { Text("Edit") }
                    TextButton(enabled = index > 0, onClick = {
                        save(draft.toMutableList().also { it.add(index - 1, it.removeAt(index)) })
                    }) { Text("Earlier") }
                    TextButton(onClick = { save(draft.filterIndexed { i, _ -> i != index }) }) { Text("Remove") }
                }
            }
        } }
    }
    if (editor) {
        OutlinedTextField(title, { title = it }, label = { Text("Activity") })
        OutlinedTextField(person, { person = it }, label = { Text("Assigned person") })
        Button(enabled = title.isNotBlank(), onClick = {
            val item = (draft.getOrNull(editing) ?: ServiceItem("")).copy(title=title.trim(), person=person.trim())
            save(if (editing in draft.indices) draft.toMutableList().also { it[editing] = item } else draft + item)
        }) { Text(if (editing in draft.indices) "Save changes" else "Add activity") }
        Choice("Add song", songs.keys.toList(), "Select song") {
            val song = songs.keys.elementAt(it)
            save(draft + ServiceItem(song, target = "Lyrics", key = song))
        }
        Text("Add scripture from the reader’s Tools menu.")
        Button(enabled = draft != published && draft.isNotEmpty(), onClick = {
            prefs.edit().putString("service-published", encode(draft)).apply()
            published = draft.toList()
        }) { Text("Publish locally") }
    }
}
