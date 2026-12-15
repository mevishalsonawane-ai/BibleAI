package org.bibleai

import android.content.Intent
import android.content.SharedPreferences
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.VolunteerActivism
import androidx.compose.material.icons.automirrored.outlined.EventNote
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

@Composable
fun ChurchScreen(prefs: SharedPreferences, catalog: Map<String, WorshipSong>, store: ScriptureStore, edition: Edition?,
                 editions: List<Edition>, open: (String, String, String) -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(prefs.getInt("church-tab", 0).coerceIn(0, 1)) }
    Segments(listOf("Service plan", "My church"), tab, Modifier.padding(bottom = 16.dp)) { tab = it; prefs.edit().putInt("church-tab", it).apply() }
    if (tab == 0) LocalService(prefs, catalog, store, edition, editions.firstOrNull()) { item ->
        open(if (item.target == "Lyrics") Route.LYRICS else Route.SCRIPTURE, item.key, item.edition)
    } else ChurchGroups(prefs) { item -> open(if (item.target == "Lyrics") Route.LYRICS else Route.SCRIPTURE, item.key, item.edition) }
}

/** Runs a church-server call, reporting failures in the screen's own words. */
private class Busy {
    var running by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
}

@Composable
private fun ChurchGroups(prefs: SharedPreferences, openItem: (ServiceItem) -> Unit) {
    val context = LocalContext.current
    val client = remember { ChurchClient(context) }
    val scope = rememberCoroutineScope()
    val busy = remember { Busy() }
    var signedIn by remember { mutableStateOf(client.signedIn) }
    var groups by remember { mutableStateOf<List<ChurchGroup>?>(null) }
    var selectedId by rememberSaveable { mutableLongStateOf(-1L) }
    var refresh by remember { mutableIntStateOf(0) }
    fun act(block: suspend () -> Unit): Any = scope.launch {
        busy.running = true; busy.error = null
        try { block() } catch (e: CancellationException) { throw e }
        catch (e: ChurchException) { busy.error = e.message } catch (e: Exception) { busy.error = "Something went wrong: ${e.message}" }
        finally { busy.running = false }
    }
    LaunchedEffect(signedIn, refresh) { if (signedIn) act { groups = client.groups() } }

    if (!signedIn) { ConnectChurch(client, busy, ::act) { signedIn = true }; return }

    if (busy.running) LinearProgressIndicator(Modifier.fillMaxWidth().padding(bottom = 8.dp))
    busy.error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(bottom = 8.dp)) }
    val list = groups.orEmpty()
    val group = list.firstOrNull { it.id == selectedId } ?: list.firstOrNull()

    if (groups != null && list.isEmpty()) {
        Text("You’re signed in as ${client.name}. Join your church with the code an admin gave you, or start a new group for your church.",
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (list.size > 1) Choice("Church", list.map { it.name }, group?.name.orEmpty()) { selectedId = list[it].id }

    if (group != null) {
        Text(group.name, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 4.dp))
        Text(when { !group.active -> "Waiting for an admin to approve you"; group.admin -> "You are an admin"
            group.canPublish -> "You can publish to this church"; else -> "Member" },
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (!group.active) {
            Text("You’ll see announcements and service orders here once you’re approved.", modifier = Modifier.padding(vertical = 12.dp))
            OutlinedButton(onClick = { refresh++ }) { Text("Check again") }
        } else ChurchGroupDetail(prefs, client, group, busy, ::act, openItem)
    }

    SectionTitle("Join or start a church")
    JoinOrCreate(client, busy, ::act) { joined -> selectedId = joined.id; refresh++ }
    TextButton(onClick = { client.signOut(); signedIn = false; groups = null }, modifier = Modifier.padding(top = 16.dp)) {
        Text("Sign out of ${client.server?.removePrefix("https://")}")
    }
}

@Composable
private fun ConnectChurch(client: ChurchClient, busy: Busy, act: (suspend () -> Unit) -> Any, done: () -> Unit) {
    var server by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    Text("Your church’s private group", style = MaterialTheme.typography.headlineSmall)
    Text("Receive announcements and follow the order of service your pastor publishes. Your Bible, notes and songs stay on this phone either way.",
        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp, bottom = 14.dp))
    OutlinedTextField(server, { server = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Church server address") },
        placeholder = { Text("church.example.org") })
    OutlinedTextField(name, { name = it.take(80) }, Modifier.fillMaxWidth().padding(top = 8.dp), singleLine = true, label = { Text("Your name, as your church knows you") })
    busy.error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp)) }
    Button(enabled = !busy.running && server.isNotBlank() && name.isNotBlank(), modifier = Modifier.padding(top = 12.dp),
        onClick = { act { client.connect(server, name); done() } }) { Text(if (busy.running) "Connecting…" else "Connect") }
    Text("Ask your church office for the address. Churches can run their own server; see server/README.md in the project.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 12.dp))
}

@Composable
private fun JoinOrCreate(client: ChurchClient, busy: Busy, act: (suspend () -> Unit) -> Any, joined: (ChurchGroup) -> Unit) {
    var code by rememberSaveable { mutableStateOf("") }
    var newName by rememberSaveable { mutableStateOf("") }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(code, { code = it.uppercase().take(12) }, Modifier.weight(1f), singleLine = true, label = { Text("Invite code") },
            textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace))
        Button(enabled = !busy.running && code.length >= 8, onClick = { act { joined(client.join(code)); code = "" } }) { Text("Join") }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
        OutlinedTextField(newName, { newName = it.take(80) }, Modifier.weight(1f), singleLine = true, label = { Text("New church group name") })
        OutlinedButton(enabled = !busy.running && newName.isNotBlank(), onClick = { act { joined(client.createGroup(newName)); newName = "" } }) { Text("Start") }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChurchGroupDetail(prefs: SharedPreferences, client: ChurchClient, group: ChurchGroup, busy: Busy,
                              act: (suspend () -> Unit) -> Any, openItem: (ServiceItem) -> Unit) {
    val context = LocalContext.current
    var posts by remember(group.id) { mutableStateOf<List<ChurchPost>>(emptyList()) }
    var members by remember(group.id) { mutableStateOf<List<ChurchMember>>(emptyList()) }
    var reload by remember { mutableIntStateOf(0) }
    var invite by remember(group.id) { mutableStateOf<ChurchInvite?>(null) }
    var composing by rememberSaveable { mutableStateOf<String?>(null) }
    var viewing by remember { mutableStateOf<ChurchPost?>(null) }
    var following by remember { mutableStateOf<ChurchPost?>(null) }
    LaunchedEffect(group.id, reload) { act { posts = client.posts(group.id); members = client.members(group.id) } }

    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 14.dp)) {
        if (group.canPublish) {
            Button(onClick = { composing = "announcement" }) { Text("Announce") }
            OutlinedButton(onClick = { composing = "event" }) { Text("Add an event") }
            val draft = loadItems(prefs, "service-published") ?: loadItems(prefs, "service-draft") ?: startingService
            OutlinedButton(enabled = draft != null && !busy.running, onClick = { act {
                client.publish(group.id, "service", "Order of service · " + DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date()), encode(draft!!))
                reload++
            } }) { Text("Share service plan") }
        }
        OutlinedButton(onClick = { composing = "prayer" }) { Text("Ask for prayer") }
    }

    SectionTitle("From your church")
    if (posts.isEmpty() && !busy.running) Text("Nothing posted yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
    val praying = remember { mutableStateOf(prefs.getStringSet("praying-posts", emptySet()).orEmpty()) }
    posts.forEach { post ->
        val event = if (post.kind == "event") decodeEvent(post.body) else null
        val detail = when (post.kind) {
            "service" -> "Service order from ${post.author}"
            "event" -> listOfNotNull(event?.let { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(it.startsAt)) },
                event?.place?.takeIf { it.isNotBlank() }).joinToString(" · ")
            "prayer" -> "Prayer request from ${post.author}" + if ("${post.id}" in praying.value) " · you are praying" else ""
            else -> post.body.take(160) + " — ${post.author}"
        }
        NavRow(post.title, detail, when (post.kind) {
            "service" -> Icons.AutoMirrored.Outlined.EventNote; "event" -> Icons.Outlined.Event
            "prayer" -> Icons.Outlined.VolunteerActivism; else -> Icons.Outlined.Campaign },
            trailing = if (group.admin || post.authorId == client.userId) ({
                TextButton(onClick = { act { client.deletePost(group.id, post.id); reload++ } }) { Text("Delete") }
            }) else null) { if (post.kind == "service") following = post else viewing = post }
    }

    viewing?.let { post ->
        val event = if (post.kind == "event") decodeEvent(post.body) else null
        Sheet(post.title, { viewing = null }) {
            if (event != null) {
                Text(DateFormat.getDateTimeInstance(DateFormat.FULL, DateFormat.SHORT).format(Date(event.startsAt)), style = MaterialTheme.typography.titleMedium)
                if (event.place.isNotBlank()) Text(event.place, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (event.details.isNotBlank()) Text(event.details, modifier = Modifier.padding(top = 8.dp))
                Button(modifier = Modifier.padding(top = 12.dp), onClick = {
                    val insert = Intent(Intent.ACTION_INSERT).setData(android.provider.CalendarContract.Events.CONTENT_URI)
                        .putExtra(android.provider.CalendarContract.EXTRA_EVENT_BEGIN_TIME, event.startsAt)
                        .putExtra(android.provider.CalendarContract.EXTRA_EVENT_END_TIME, event.startsAt + 2 * 3_600_000L)
                        .putExtra(android.provider.CalendarContract.Events.TITLE, post.title)
                        .putExtra(android.provider.CalendarContract.Events.EVENT_LOCATION, event.place)
                        .putExtra(android.provider.CalendarContract.Events.DESCRIPTION, "${group.name}\n${event.details}".trim())
                    runCatching { context.startActivity(insert) }
                }) { Text("Add to my calendar") }
            } else Text(post.body.ifBlank { " " }, style = MaterialTheme.typography.bodyLarge)
            Text("Posted by ${post.author} · ${DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(post.createdAt))}",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
            if (post.kind == "prayer") {
                val mine = "${post.id}" in praying.value
                FilledTonalButton(enabled = !mine, modifier = Modifier.padding(top = 8.dp), onClick = {
                    praying.value = praying.value + "${post.id}"
                    prefs.edit().putStringSet("praying-posts", praying.value).apply()
                }) { Text(if (mine) "You are praying for this" else "I will pray") }
            }
        }
    }

    following?.let { post ->
        val items = remember(post.id) { runCatching { decodeService(post.body) }.getOrDefault(emptyList()) }
        Sheet(post.title, { following = null }) {
            items.forEachIndexed { i, item ->
                Row(Modifier.height(IntrinsicSize.Min).padding(vertical = 6.dp)) {
                    Text("${i + 1}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.tertiary, modifier = Modifier.width(28.dp))
                    Column(Modifier.weight(1f)) {
                        Text(item.title, style = MaterialTheme.typography.titleMedium)
                        if (item.person.isNotBlank()) Text(item.person, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (item.target.isNotEmpty()) TextButton(onClick = { following = null; openItem(item) }) { Text("Open") }
                }
            }
            OutlinedButton(onClick = { prefs.edit().putString("service-draft", post.body).apply(); following = null }) { Text("Copy to my service plan") }
        }
    }

    SectionTitle("People", action = if (group.admin) ({
        TextButton(onClick = { act { invite = client.invite(group.id) } }) { Icon(Icons.Outlined.PersonAdd, null); Spacer(Modifier.width(6.dp)); Text("Invite") }
    }) else null)
    invite?.let { inv ->
        Surface(color = MaterialTheme.colorScheme.tertiaryContainer, shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
            Column(Modifier.padding(16.dp)) {
                Text(inv.code, style = MaterialTheme.typography.headlineMedium.copy(fontFamily = FontFamily.Monospace))
                Text("Valid until ${DateFormat.getDateInstance().format(Date(inv.expiresAt))}. People who use it wait for your approval.")
                TextButton(onClick = {
                    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,
                        "Join ${group.name} in Divine Harmony.\nServer: ${client.server}\nInvite code: ${inv.code}"), null))
                }) { Text("Share invite") }
            }
        }
    }
    members.sortedBy { it.status != "PENDING" }.forEach { m ->
        var menu by remember(m.userId) { mutableStateOf(false) }
        NavRow(m.name, if (m.status == "PENDING") "Asked to join" else m.role.lowercase().replaceFirstChar { it.uppercase() },
            trailing = when {
                group.admin && m.status == "PENDING" -> ({
                    Row { TextButton(onClick = { act { client.approve(group.id, m.userId); reload++ } }) { Text("Approve") }
                        TextButton(onClick = { act { client.remove(group.id, m.userId); reload++ } }) { Text("Decline") } }
                })
                group.admin && m.userId != client.userId -> ({
                    Box {
                        TextButton(onClick = { menu = true }) { Text("Change") }
                        DropdownMenu(menu, { menu = false }) {
                            listOf("ADMIN" to "Make admin", "CONTRIBUTOR" to "Can publish", "MEMBER" to "Member only").forEach { (role, label) ->
                                DropdownMenuItem(text = { Text(label) }, enabled = role != m.role,
                                    onClick = { menu = false; act { client.setRole(group.id, m.userId, role); reload++ } })
                            }
                            DropdownMenuItem(text = { Text("Remove from church") }, onClick = { menu = false; act { client.remove(group.id, m.userId); reload++ } })
                        }
                    }
                })
                else -> ({})
            }) {}
    }
    if (!group.admin) TextButton(onClick = { act { client.remove(group.id, client.userId); reload++ } }, modifier = Modifier.padding(top = 8.dp)) {
        Text("Leave ${group.name}")
    }

    composing?.let { kind ->
        var title by rememberSaveable(kind) { mutableStateOf("") }
        var body by rememberSaveable(kind) { mutableStateOf("") }
        var place by rememberSaveable(kind) { mutableStateOf("") }
        var startsAt by rememberSaveable(kind) { mutableLongStateOf(nextSunday10am()) }
        val heading = when (kind) { "event" -> "Add an event"; "prayer" -> "Ask for prayer"; else -> "Post an announcement" }
        Sheet(heading, { composing = null }) {
            OutlinedTextField(title, { title = it.take(140) }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text(when (kind) { "event" -> "Event name"; "prayer" -> "What should we pray for?"; else -> "Title" }) })
            if (kind == "event") {
                val cal = java.util.Calendar.getInstance().apply { timeInMillis = startsAt }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        android.app.DatePickerDialog(context, { _, y, m, d -> startsAt = cal.apply { set(y, m, d) }.timeInMillis },
                            cal.get(java.util.Calendar.YEAR), cal.get(java.util.Calendar.MONTH), cal.get(java.util.Calendar.DAY_OF_MONTH)).show()
                    }) { Text(DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(startsAt))) }
                    OutlinedButton(onClick = {
                        android.app.TimePickerDialog(context, { _, h, min -> startsAt = cal.apply { set(java.util.Calendar.HOUR_OF_DAY, h); set(java.util.Calendar.MINUTE, min) }.timeInMillis },
                            cal.get(java.util.Calendar.HOUR_OF_DAY), cal.get(java.util.Calendar.MINUTE), android.text.format.DateFormat.is24HourFormat(context)).show()
                    }) { Text(DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(startsAt))) }
                }
                OutlinedTextField(place, { place = it.take(140) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Place (optional)") })
            }
            OutlinedTextField(body, { body = it.take(4000) }, Modifier.fillMaxWidth().heightIn(min = 120.dp),
                label = { Text(if (kind == "prayer") "Details (optional)" else "Message") })
            if (kind == "prayer") Text("Everyone in ${group.name} will see this.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(enabled = title.isNotBlank() && !busy.running, onClick = { act {
                client.publish(group.id, kind, title, if (kind == "event") encodeEvent(ChurchEvent(startsAt, place.trim(), body.trim())) else body)
                composing = null; reload++
            } }) { Text(when (kind) { "event" -> "Add event"; "prayer" -> "Ask ${group.name} to pray"; else -> "Post to ${group.name}" }) }
        }
    }
}

fun nextSunday10am(now: java.util.Calendar = java.util.Calendar.getInstance()): Long = (now.clone() as java.util.Calendar).apply {
    add(java.util.Calendar.DAY_OF_YEAR, ((java.util.Calendar.SUNDAY - get(java.util.Calendar.DAY_OF_WEEK) + 7) % 7).let { if (it == 0) 7 else it })
    set(java.util.Calendar.HOUR_OF_DAY, 10); set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
}.timeInMillis

fun decodeService(json: String): List<ServiceItem> {
    val array = org.json.JSONArray(json)
    return (0 until array.length()).map {
        val o = array.getJSONObject(it)
        ServiceItem(o.getString("title"), o.optString("person"), o.optString("target"), o.optString("key"), o.optString("edition"))
    }
}
