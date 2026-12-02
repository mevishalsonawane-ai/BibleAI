package org.bibleai

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.security.KeyPair

@Composable
fun GroupChatScreen(group: MembershipCode, member: ChatMember, keys: KeyPair, approvedNames: List<String>, close: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("group-chat", 0) }
    val draftKey = "draft-" + group.group
    val history = remember(group.group) { ChatHistory(context) }
    DisposableEffect(history) { onDispose { history.close() } }
    var revision by remember { mutableIntStateOf(0) }
    val posts = remember(revision) { chatPosts(history.events(group.group), group.signer) }
    val shared = remember(revision) { history.shared(group.group) }
    var draft by remember { mutableStateOf(prefs.getString(draftKey, "").orEmpty()) }
    fun change(value: String) { draft = value.take(3500); prefs.edit().putString(draftKey,draft).apply() }
    var reply by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf("") }
    var screen by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<ChatPost?>(null) }
    var query by remember { mutableStateOf("") }
    var starsOnly by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val admin = group.signer == member.key
    val list = rememberLazyListState()
    val language = context.getSharedPreferences("bible_preferences",0).getString(CONTENT_LANGUAGE,"en")
    fun appendDraft(value: String) { change(listOf(draft.trimEnd(),value).filter { it.isNotEmpty() }.joinToString("\n")) }
    fun send(kind: ChatKind, target: String = "", body: String = "", media: ByteArray = byteArrayOf()): Boolean {
        return try {
            history.save(ChatEvent.create(group, member, keys, kind, target, body, media), false)
            revision++; true
        } catch (_: Exception) { error = "Could not save this message on your phone."; false }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) runCatching { chatPhoto(context, uri) }.onSuccess {
            if (send(ChatKind.PHOTO, reply, "Photo", it)) reply = ""
        }.onFailure { error = "Couldn't open that photo. Choose a smaller image." }
    }
    val visible = posts.filter { (!starsOnly || prefs.getBoolean(it.event.id,false)) && (if (it.removed) "Message removed" else it.text).contains(query, true) }
    LaunchedEffect(posts.size) { if (visible.isNotEmpty() && query.isEmpty() && !starsOnly) list.scrollToItem(visible.lastIndex) }
    Dialog(close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(horizontal = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = close) { Text("Back") }
                    Column(Modifier.weight(1f)) {
                        Text(group.value, style = MaterialTheme.typography.titleMedium)
                        Text("Offline group chat", style = MaterialTheme.typography.labelSmall)
                    }
                    TextButton(onClick = { screen = "nearby" }) { Text("Exchange") }
                    TextButton(onClick = { screen = "menu" }) { Text("More") }
                }
                if (screen == "search" || query.isNotEmpty()) OutlinedTextField(query, {query=it}, singleLine=true, label={Text("Search messages")}, trailingIcon={TextButton(onClick={query="";screen=""}){Text("Close")}})
                if (starsOnly) TextButton(onClick={starsOnly=false}){Text("Starred messages · Show all")}
                posts.lastOrNull { it.pinned && !it.removed }?.let { Text("Pinned · " + it.text.lineSequence().first().take(90), style=MaterialTheme.typography.labelMedium) }
                LazyColumn(Modifier.weight(1f).fillMaxWidth(), state=list, verticalArrangement=Arrangement.spacedBy(8.dp), contentPadding=PaddingValues(vertical=8.dp)) {
                    if (visible.isEmpty()) item { Text(if (posts.isEmpty()) "Start the conversation. Tap Exchange to share with nearby members." else "No matching messages.") }
                    items(visible, key={it.event.id}) { post ->
                        val event = post.event
                        val mine = event.member.key == member.key
                        Box(Modifier.fillMaxWidth(),contentAlignment=if(mine) Alignment.CenterEnd else Alignment.CenterStart) {
                            Surface(onClick={selected=post}, shape=MaterialTheme.shapes.medium, color=if(mine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant) {
                                Column(Modifier.widthIn(max=295.dp).padding(12.dp)) {
                                    Text(if(mine) "You" else event.member.name(group), style=MaterialTheme.typography.labelMedium)
                                    if (!post.removed) posts.find { it.event.id == event.target }?.let { Text("↪ "+(if(it.removed) "Message removed" else it.text.take(50)),style=MaterialTheme.typography.labelSmall) }
                                    when {
                                        post.removed -> Text("Message removed")
                                        event.kind == ChatKind.POLL -> {
                                            Text(post.text.substringBefore('\n'))
                                            post.text.lines().drop(1).forEachIndexed { i, option ->
                                                TextButton(onClick={send(ChatKind.VOTE,event.id,i.toString())}) {
                                                    Text((if(post.votes[member.key]==i) "✓ " else "") + option + " · " + post.votes.values.count { it==i })
                                                }
                                            }
                                        }
                                        event.kind == ChatKind.PHOTO -> {
                                            val image = remember(event.id) {
                                                val media = ChatEvent.parse(history.wire(group.group,event.id)).media
                                                val opt = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                                                BitmapFactory.decodeByteArray(media,0,media.size,opt)
                                                if(opt.outWidth in 1..1500 && opt.outHeight in 1..1500) BitmapFactory.decodeByteArray(media,0,media.size)?.asImageBitmap() else null
                                            }
                                            if(image!=null) Image(image,"Group photo",Modifier.heightIn(max=240.dp)) else Text("Photo unavailable")
                                        }
                                        else -> Text((if(event.kind==ChatKind.ANNOUNCEMENT) "Announcement · " else "")+post.text)
                                    }
                                    if (!post.removed && post.reactions.isNotEmpty()) Text(post.reactions.values.groupingBy {it}.eachCount().entries.joinToString("  "){"${it.key} ${it.value}"})
                                    val stamp = android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date(event.time))
                                    Text(stamp + if(mine && event.id in shared) " · Exchanged" else if(mine) " · On this phone" else "",style=MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
                if(reply.isNotEmpty() || editing.isNotEmpty()) TextButton(onClick={reply="";editing="";change("")}){Text(if(editing.isNotEmpty()) "Editing · Cancel" else "Replying · Cancel")}
                Row(verticalAlignment=Alignment.CenterVertically) {
                    TextButton(onClick={screen="add"}){Text("+",style=MaterialTheme.typography.titleLarge)}
                    OutlinedTextField(draft,::change,Modifier.weight(1f),placeholder={Text("Message")},maxLines=4)
                    TextButton(enabled=draft.isNotBlank(),onClick={
                        if(send(if(editing.isEmpty()) ChatKind.TEXT else ChatKind.EDIT,editing.ifEmpty { reply },draft.trim())) {
                            change("");reply="";editing=""
                        }
                    }){Text("Send")}
                }
            }
        }
    }
    if(screen=="nearby") ChatNearbyUi(group,member,keys,{screen=""},{revision++})
    if(screen=="menu") OptionSheet("Conversation",mapOf("" to listOf("Search","Starred messages","Group info")),{screen=""}) {
        when(it) { "Search" -> screen="search"; "Starred messages" -> {starsOnly=true;screen=""}; else -> screen="info" }
    }
    if(screen=="info") AlertDialog(onDismissRequest={screen=""}, title={Text(group.value)},text={Text("Your role · "+(if(admin) "Administrator" else "Approved member")+"\n\nMembers known on this phone\n"+(listOf("Group admin")+approvedNames+posts.map { it.event.member.name(group) }).distinct().joinToString("\n")+"\n\nMessages are stored on this phone. Exchange shares this group's history with a nearby approved member.")},confirmButton={TextButton(onClick={screen=""}){Text("Done")}})
    if(screen=="add") OptionSheet("Add to chat",mapOf("" to (listOf("Photo","Bible verse","Worship song","Poll") + if(admin) listOf("Announcement") else emptyList())),{screen=""}) {
        if(it=="Photo"){screen="";picker.launch("image/*")} else screen=it
    }
    if(screen=="Worship song") {
        val catalog = songs.values.groupBy { if (it.languageTag == language) "Default language" else "Other languages" }.toSortedMap()
        OptionSheet("Choose a worship song",catalog.mapValues { (_, entries) -> entries.map { it.title } },{screen=""}) { name ->
            songs[name]?.let { appendDraft(it.title+"\n"+it.original+"\n"+it.credit) }; screen=""
        }
    }
    if(screen=="Bible verse") {
        val store = remember { ScriptureStore(context.applicationContext) }
        val editions = remember { store.editions }
        val edition = defaultEdition(editions,language,null)
        if(edition!=null) PassagePicker(store,edition,editions.first(),edition.books.keys.first(),1,"",emptyList(),{screen=""}) { reference ->
            val book = reference.substringBefore(' ')
            val chapter = reference.substringAfter(' ').substringBefore(':').toInt()
            runCatching { store.chapter(edition,book,chapter).first { it.key == reference } }.onSuccess {
                appendDraft(it.text+"\n"+edition.books.getValue(book).first+" "+it.chapter+":"+it.verse+" · "+edition.title)
            }.onFailure { error="Could not open this verse." }
            screen=""
        }
    }
    if(screen=="Poll" || screen=="Announcement") {
        var body by remember(screen) { mutableStateOf("") }
        var options by remember(screen) { mutableStateOf("") }
        val poll=screen=="Poll"
        val choices=options.lines().map { it.trim() }.filter { it.isNotEmpty() }
        AlertDialog(onDismissRequest={screen=""},title={Text(if(poll) "Create poll" else "Post announcement")},text={
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(body,{body=it.take(240)},singleLine=poll,label={Text(if(poll) "Question" else "Announcement")})
                if(poll) OutlinedTextField(options,{options=it.take(1000)},label={Text("2–5 choices, one per line")})
            }
        },confirmButton={Button(enabled=body.isNotBlank() && (!poll || choices.size in 2..5),onClick={
            if(send(if(poll) ChatKind.POLL else ChatKind.ANNOUNCEMENT,body=if(poll) (listOf(body.trim())+choices).joinToString("\n") else body.trim())) screen=""
        }){Text("Post")}},dismissButton={TextButton(onClick={screen=""}){Text("Cancel")}})
    }
    selected?.let { post ->
        val id=post.event.id
        val mine=post.event.member.key==member.key
        val starred=prefs.getBoolean(id,false)
        val actions=buildList {
            if(!post.removed) { add("Reply");addAll(listOf("❤️","🙏","👍"));if(mine && post.event.kind==ChatKind.TEXT)add("Edit")
                if(admin)add(if(post.pinned)"Unpin" else "Pin");if(mine || admin)add("Remove") }
            add(if(starred)"Unstar" else "Star")
        }
        OptionSheet("Message options",mapOf("" to actions),{selected=null}) { action ->
            selected=null
            when(action) {
                "Reply"->{editing="";reply=id}
                "Edit"->{reply="";editing=id;change(post.text)}
                "Pin","Unpin"->send(ChatKind.PIN,id)
                "Remove"->{screen="remove:$id"}
                "Star","Unstar"->{prefs.edit().putBoolean(id,!starred).apply();revision++}
                else->send(ChatKind.REACTION,id,if(post.reactions[member.key]==action) "" else action)
            }
        }
    }
    if(screen.startsWith("remove:")) AlertDialog(onDismissRequest={screen=""},title={Text("Remove this message?")},text={Text("Other members will see the removal after exchange.")},confirmButton={TextButton(onClick={send(ChatKind.REMOVE,screen.substringAfter(':'));screen=""}){Text("Remove")}},dismissButton={TextButton(onClick={screen=""}){Text("Cancel")}})
    if(error.isNotEmpty()) AlertDialog(onDismissRequest={error=""},text={Text(error)},confirmButton={TextButton(onClick={error=""}){Text("OK")}})
}
