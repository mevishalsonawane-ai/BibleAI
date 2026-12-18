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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

@Composable
fun ChurchScreen(prefs: SharedPreferences, catalog: Map<String, WorshipSong>, store: ScriptureStore, edition: Edition?,
                 editions: List<Edition>, show: String = "", open: (String, String, String) -> Unit) {
    // A church news notification opens "My church".
    var tab by rememberSaveable { mutableIntStateOf(if (show == "groups" || show == "event" || show == "prayer") 1 else prefs.getInt("church-tab", 0).coerceIn(0, 1)) }
    Segments(listOf(t("Service plan"), t("My church")), tab, Modifier.padding(bottom = 16.dp)) { tab = it; prefs.edit().putInt("church-tab", it).apply() }
    if (tab == 0) LocalService(prefs, catalog, store, edition, editions.firstOrNull(), show) { item ->
        open(if (item.target == "Lyrics") Route.LYRICS else Route.SCRIPTURE, item.key, item.edition)
    } else ChurchGroups(prefs, show) { item -> open(if (item.target == "Lyrics") Route.LYRICS else Route.SCRIPTURE, item.key, item.edition) }
}

/** A question asked before something that cannot be undone, with the button that does it. */
private class Confirm(val question: String, val action: String, val run: () -> Unit)

/** Runs a church-server call, reporting failures in the screen's own words. */
private class Busy {
    var running by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
}

@Composable
private fun ChurchGroups(prefs: SharedPreferences, show: String, openItem: (ServiceItem) -> Unit) {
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
        catch (e: ChurchException) { busy.error = e.message }
        // An answer that is not the church server's JSON (a proxy page, a different service at that address).
        catch (e: org.json.JSONException) { busy.error = t("This address is not a Divine Harmony church server.") }
        catch (e: Exception) { busy.error = t("Something went wrong: {0}", e.message) }
        finally { busy.running = false }
    }
    LaunchedEffect(signedIn, refresh) { if (signedIn) act { groups = client.groups() } }

    if (!signedIn) { ConnectChurch(client, busy, ::act) { signedIn = true }; return }

    if (busy.running) LinearProgressIndicator(Modifier.fillMaxWidth().padding(bottom = 8.dp))
    busy.error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(bottom = 8.dp)) }
    val list = groups.orEmpty()
    val group = list.firstOrNull { it.id == selectedId } ?: list.firstOrNull()

    if (groups != null && list.isEmpty()) {
        Text(t("You’re signed in as {0}. Join your church with the code an admin gave you, or start a new group for your church.", client.name),
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (list.size > 1) Choice(t("Church"), list.map { it.name }, group?.name.orEmpty()) { selectedId = list[it].id }

    if (group != null) {
        Text(group.name, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 4.dp))
        Text(when { !group.active -> t("Waiting for an admin to approve you"); group.admin -> t("You are an admin")
            group.canPublish -> t("You can publish to this church"); else -> t("Member") },
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (!group.active) {
            Text(t("You’ll see announcements and service orders here once you’re approved."), modifier = Modifier.padding(vertical = 12.dp))
            OutlinedButton(onClick = { refresh++ }) { Text(t("Check again")) }
        } else ChurchGroupDetail(prefs, client, group, busy, ::act, show, openItem) {
            // Left the church, or no longer in it: show the churches the reader is still in.
            selectedId = -1L; refresh++; clearChurchNotification(context)
        }
    }

    SectionTitle(t("Join or start a church"))
    JoinOrCreate(client, busy, ::act) { joined -> selectedId = joined.id; refresh++ }
    TextButton(onClick = { client.signOut(); signedIn = false; groups = null
        scope.launch(Dispatchers.IO) { scheduleChurchCheck(context) } }, modifier = Modifier.padding(top = 16.dp)) {
        Text(t("Sign out of {0}", client.server?.removePrefix("https://")))
    }
}

@Composable
private fun ConnectChurch(client: ChurchClient, busy: Busy, act: (suspend () -> Unit) -> Any, done: () -> Unit) {
    var server by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    Text(t("Your church’s private group"), style = MaterialTheme.typography.headlineSmall)
    Text(t("Receive announcements and follow the order of service your pastor publishes. Your Bible, notes and songs stay on this phone either way."),
        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp, bottom = 14.dp))
    OutlinedTextField(server, { server = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(t("Church server address")) },
        placeholder = { Text("church.example.org") })
    OutlinedTextField(name, { name = it.take(80) }, Modifier.fillMaxWidth().padding(top = 8.dp), singleLine = true, label = { Text(t("Your name, as your church knows you")) })
    busy.error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp)) }
    Button(enabled = !busy.running && server.isNotBlank() && name.isNotBlank(), modifier = Modifier.padding(top = 12.dp),
        onClick = { act { client.connect(server, name); done() } }) { Text(if (busy.running) t("Connecting…") else t("Connect")) }
    Text(t("Ask your church office for the address. Churches can run their own server; see server/README.md in the project."),
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 12.dp))
}

@Composable
private fun JoinOrCreate(client: ChurchClient, busy: Busy, act: (suspend () -> Unit) -> Any, joined: (ChurchGroup) -> Unit) {
    var code by rememberSaveable { mutableStateOf("") }
    var newName by rememberSaveable { mutableStateOf("") }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(code, { code = it.uppercase().take(12) }, Modifier.weight(1f), singleLine = true, label = { Text(t("Invite code")) },
            textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace))
        Button(enabled = !busy.running && code.length >= 8, onClick = { act { joined(client.join(code)); code = "" } }) { Text(t("Join")) }
    }
    var creationCode by rememberSaveable { mutableStateOf("") }
    OutlinedTextField(newName, { newName = it.take(80) }, Modifier.fillMaxWidth().padding(top = 8.dp), singleLine = true, label = { Text(t("New church group name")) })
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(creationCode, { creationCode = it.take(80) }, Modifier.weight(1f), singleLine = true,
            label = { Text(t("Creation code, if your server needs one")) })
        OutlinedButton(enabled = !busy.running && newName.isNotBlank(), onClick = { act { joined(client.createGroup(newName, creationCode)); newName = "" } }) { Text(t("Start")) }
    }

}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChurchGroupDetail(prefs: SharedPreferences, client: ChurchClient, group: ChurchGroup, busy: Busy,
                              act: (suspend () -> Unit) -> Any, show: String, openItem: (ServiceItem) -> Unit, left: () -> Unit) {
    val context = LocalContext.current
    var posts by remember(group.id) { mutableStateOf<List<ChurchPost>>(emptyList()) }
    var members by remember(group.id) { mutableStateOf<List<ChurchMember>>(emptyList()) }
    var reload by remember { mutableIntStateOf(0) }
    var invite by remember(group.id) { mutableStateOf<ChurchInvite?>(null) }
    var composing by rememberSaveable { mutableStateOf<String?>(null) }
    var viewing by remember { mutableStateOf<ChurchPost?>(null) }
    var following by remember { mutableStateOf<ChurchPost?>(null) }
    // Deleting a post, removing someone and leaving the church cannot be undone, so each asks first.
    var confirm by remember { mutableStateOf<Confirm?>(null) }
    val praying = remember { mutableStateOf(prefs.getStringSet("praying-posts", emptySet()).orEmpty()) }
    fun respond(post: ChurchPost, on: Boolean) {
        val before = posts
        posts = replacePost(posts, withResponse(post, on)); viewing = viewing?.let { if (it.id == post.id) withResponse(it, on) else it }
        act {
            try {
                val updated = client.respond(group.id, post.id, on)
                posts = replacePost(posts, updated); viewing = viewing?.let { if (it.id == updated.id) updated else it }
            } catch (e: Exception) { posts = before; viewing = viewing?.let { v -> before.firstOrNull { it.id == v.id } ?: v }; throw e }
        }
    }
    // Posts newer than this were unread when the screen opened; they are marked "New" while it stays open.
    val seenAtOpen = remember(group.id) { client.seenPost }
    // A link (show = "event" or "prayer") opens the newest post of that kind once the posts arrive.
    var opened by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(group.id, reload) { act {
        posts = try { client.posts(group.id) } catch (e: ChurchException) { if (e.status == 404) left(); throw e }
        client.markSeen(posts); clearChurchNotification(context); members = client.members(group.id)
        // Prayers marked "I will pray" on this phone before the server counted them are counted once, then forgotten here.
        val carry = prayersToCarryOver(posts, praying.value)
        if (carry.isNotEmpty()) {
            carry.forEach { posts = replacePost(posts, client.respond(group.id, it.id, true)) }
            praying.value = praying.value - carry.map { "${it.id}" }.toSet()
            prefs.edit().putStringSet("praying-posts", praying.value).apply()
        }
        if (!opened && (show == "event" || show == "prayer")) { opened = true; viewing = posts.firstOrNull { it.kind == show } }
    } }

    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 14.dp)) {
        if (group.canPublish) {
            Button(onClick = { composing = "announcement" }) { Text(t("Announce")) }
            OutlinedButton(onClick = { composing = "event" }) { Text(t("Add an event")) }
            val draft = loadItems(prefs, "service-published") ?: loadItems(prefs, "service-draft") ?: startingService
            OutlinedButton(enabled = draft != null && !busy.running, onClick = { act {
                client.publish(group.id, "service", t("Order of service · {0}", DateFormat.getDateInstance(DateFormat.MEDIUM, Ui.locale).format(Date())), encode(draft))
                reload++
            } }) { Text(t("Share service plan")) }
        }
        OutlinedButton(onClick = { composing = "prayer" }) { Text(t("Ask for prayer")) }
    }

    SectionTitle(t("From your church"))
    ChurchNewsSwitch()
    if (posts.isEmpty() && !busy.running) Text(t("Nothing posted yet."), color = MaterialTheme.colorScheme.onSurfaceVariant)
    posts.forEach { post ->
        val event = if (post.kind == "event") decodeEvent(post.body) else null
        val detail = when (post.kind) {
            "service" -> t("Service order from {0}", post.author)
            "event" -> listOfNotNull(event?.let { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, Ui.locale).format(Date(it.startsAt)) },
                event?.place?.takeIf { it.isNotBlank() }).joinToString(" · ") +
                post.responses?.let { responseSummary("event", it, post.mine) }?.let { "\n$it" }.orEmpty()
            "prayer" -> t("Prayer request from {0}", post.author) + when {
                takesResponses(post) -> responseSummary("prayer", post.responses ?: 0, post.mine)?.let { "\n$it" }.orEmpty()
                "${post.id}" in praying.value -> t(" · you are praying")
                else -> "" }
            else -> post.body.take(160) + " — ${post.author}"
        }
        val fresh = seenAtOpen >= 0 && post.id > seenAtOpen && post.authorId != client.userId
        NavRow(post.title, if (fresh) t("New · {0}", detail) else detail, when (post.kind) {
            "service" -> Icons.AutoMirrored.Outlined.EventNote; "event" -> Icons.Outlined.Event
            "prayer" -> Icons.Outlined.VolunteerActivism; else -> Icons.Outlined.Campaign },
            trailing = if (group.admin || post.authorId == client.userId) ({
                TextButton(onClick = { confirm = Confirm(t("Delete “{0}” for everyone in {1}?", post.title, group.name), t("Delete")) {
                    act { client.deletePost(group.id, post.id); reload++ } } },
                    modifier = Modifier.semantics { contentDescription = t("Delete {0}", post.title) }) { Text(t("Delete")) }
            }) else null) { if (post.kind == "service") following = post else viewing = post }
    }

    viewing?.let { post ->
        val event = if (post.kind == "event") decodeEvent(post.body) else null
        Sheet(post.title, { viewing = null }) {
            if (event != null) {
                Text(DateFormat.getDateTimeInstance(DateFormat.FULL, DateFormat.SHORT, Ui.locale).format(Date(event.startsAt)), style = MaterialTheme.typography.titleMedium)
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
                }) { Text(t("Add to my calendar")) }
            } else Text(post.body.ifBlank { " " }, style = MaterialTheme.typography.bodyLarge)
            Text(t("Posted by {0} · {1}", post.author, DateFormat.getDateInstance(DateFormat.MEDIUM, Ui.locale).format(Date(post.createdAt))),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
            if (takesResponses(post)) {
                responseSummary(post.kind, post.responses ?: 0, post.mine)?.let {
                    Text(it, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.tertiary, modifier = Modifier.padding(top = 12.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite })
                }
                val label = responseAction(post.kind, post.mine)
                if (post.mine) OutlinedButton(enabled = !busy.running, modifier = Modifier.padding(top = 8.dp), onClick = { respond(post, false) }) { Text(label) }
                else FilledTonalButton(enabled = !busy.running, modifier = Modifier.padding(top = 8.dp), onClick = { respond(post, true) }) { Text(label) }
            } else if (post.kind == "prayer") {
                val mine = "${post.id}" in praying.value
                FilledTonalButton(enabled = !mine, modifier = Modifier.padding(top = 8.dp), onClick = {
                    praying.value = praying.value + "${post.id}"
                    prefs.edit().putStringSet("praying-posts", praying.value).apply()
                }) { Text(if (mine) t("You are praying for this") else t("I will pray")) }
            }
        }
    }

    following?.let { post ->
        val items = remember(post.id) { runCatching { decodeService(post.body) }.getOrDefault(emptyList()) }
        Sheet(post.title, { following = null }) {
            items.forEachIndexed { i, item ->
                Row(Modifier.height(IntrinsicSize.Min).padding(vertical = 6.dp)) {
                    Text("${i + 1}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.tertiary, modifier = Modifier.widthIn(min = 28.dp).padding(end = 4.dp))
                    Column(Modifier.weight(1f)) {
                        Text(t(item.title), style = MaterialTheme.typography.titleMedium)
                        if (item.person.isNotBlank()) Text(item.person, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (item.target.isNotEmpty()) TextButton(onClick = { following = null; openItem(item) }) { Text(t("Open")) }
                }
            }
            OutlinedButton(onClick = { prefs.edit().putString("service-draft", post.body).apply(); following = null }) { Text(t("Copy to my service plan")) }
        }
    }

    SectionTitle(t("People"), action = if (group.admin) ({
        TextButton(onClick = { act { invite = client.invite(group.id) } }) { Icon(Icons.Outlined.PersonAdd, null); Spacer(Modifier.width(6.dp)); Text(t("Invite")) }
    }) else null)
    invite?.let { inv ->
        Surface(color = MaterialTheme.colorScheme.tertiaryContainer, shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
            Column(Modifier.padding(16.dp)) {
                Text(inv.code, style = MaterialTheme.typography.headlineMedium.copy(fontFamily = FontFamily.Monospace))
                Text(t("Valid until {0}. People who use it wait for your approval.", DateFormat.getDateInstance(DateFormat.MEDIUM, Ui.locale).format(Date(inv.expiresAt))))
                TextButton(onClick = {
                    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,
                        t("Join {0} in Divine Harmony.\nServer: {1}\nInvite code: {2}", group.name, client.server, inv.code)), null))
                }) { Text(t("Share invite")) }
            }
        }
    }
    members.sortedBy { it.status != "PENDING" }.forEach { m ->
        var menu by remember(m.userId) { mutableStateOf(false) }
        NavRow(m.name, if (m.status == "PENDING") t("Asked to join") else roleLabel(m.role),
            trailing = when {
                group.admin && m.status == "PENDING" -> ({
                    Row { TextButton(onClick = { act { client.approve(group.id, m.userId); reload++ } }) { Text(t("Approve")) }
                        TextButton(onClick = { act { client.remove(group.id, m.userId); reload++ } }) { Text(t("Decline")) } }
                })
                group.admin && m.userId != client.userId -> ({
                    Box {
                        TextButton(onClick = { menu = true }) { Text(t("Change")) }
                        DropdownMenu(menu, { menu = false }) {
                            listOf("ADMIN" to t("Make admin"), "CONTRIBUTOR" to t("Can publish"), "MEMBER" to t("Member only")).forEach { (role, label) ->
                                DropdownMenuItem(text = { Text(label) }, enabled = role != m.role,
                                    onClick = { menu = false; act { client.setRole(group.id, m.userId, role); reload++ } })
                            }
                            DropdownMenuItem(text = { Text(t("Remove from church")) }, onClick = { menu = false
                                confirm = Confirm(t("Remove {0} from {1}? They will need a new invite to join again.", m.name, group.name), t("Remove")) {
                                    act { client.remove(group.id, m.userId); reload++ } } })
                        }
                    }
                })
                else -> ({})
            }) {}
    }
    if (!group.admin) TextButton(onClick = { confirm = Confirm(t("Leave {0}? You will need a new invite to join again.", group.name), t("Leave")) {
        act { client.leave(group.id); left() } } }, modifier = Modifier.padding(top = 8.dp)) {
        Text(t("Leave {0}", group.name))
    }
    confirm?.let { c ->
        AlertDialog(onDismissRequest = { confirm = null }, text = { Text(c.question, style = MaterialTheme.typography.bodyLarge) },
            confirmButton = { TextButton(onClick = { confirm = null; c.run() }) { Text(c.action) } },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text(t("Cancel")) } })
    }

    composing?.let { kind ->
        var title by rememberSaveable(kind) { mutableStateOf("") }
        var body by rememberSaveable(kind) { mutableStateOf("") }
        var place by rememberSaveable(kind) { mutableStateOf("") }
        var startsAt by rememberSaveable(kind) { mutableLongStateOf(nextSunday10am()) }
        val heading = when (kind) { "event" -> t("Add an event"); "prayer" -> t("Ask for prayer"); else -> t("Post an announcement") }
        Sheet(heading, { composing = null }) {
            OutlinedTextField(title, { title = it.take(140) }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text(when (kind) { "event" -> t("Event name"); "prayer" -> t("What should we pray for?"); else -> t("Title") }) })
            if (kind == "event") {
                val cal = java.util.Calendar.getInstance().apply { timeInMillis = startsAt }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        android.app.DatePickerDialog(context, { _, y, m, d -> startsAt = cal.apply { set(y, m, d) }.timeInMillis },
                            cal.get(java.util.Calendar.YEAR), cal.get(java.util.Calendar.MONTH), cal.get(java.util.Calendar.DAY_OF_MONTH)).show()
                    }) { Text(DateFormat.getDateInstance(DateFormat.MEDIUM, Ui.locale).format(Date(startsAt))) }
                    OutlinedButton(onClick = {
                        android.app.TimePickerDialog(context, { _, h, min -> startsAt = cal.apply { set(java.util.Calendar.HOUR_OF_DAY, h); set(java.util.Calendar.MINUTE, min) }.timeInMillis },
                            cal.get(java.util.Calendar.HOUR_OF_DAY), cal.get(java.util.Calendar.MINUTE), android.text.format.DateFormat.is24HourFormat(context)).show()
                    }) { Text(DateFormat.getTimeInstance(DateFormat.SHORT, Ui.locale).format(Date(startsAt))) }
                }
                OutlinedTextField(place, { place = it.take(140) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(t("Place (optional)")) })
            }
            OutlinedTextField(body, { body = it.take(4000) }, Modifier.fillMaxWidth().heightIn(min = 120.dp),
                label = { Text(if (kind == "prayer") t("Details (optional)") else t("Message")) })
            if (kind == "prayer") Text(t("Everyone in {0} will see this.", group.name), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(enabled = title.isNotBlank() && !busy.running, onClick = { act {
                client.publish(group.id, kind, title, if (kind == "event") encodeEvent(ChurchEvent(startsAt, place.trim(), body.trim())) else body)
                composing = null; reload++
            } }) { Text(when (kind) { "event" -> t("Add event"); "prayer" -> t("Ask {0} to pray", group.name); else -> t("Post to {0}", group.name) }) }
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
