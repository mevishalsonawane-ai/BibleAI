package org.bibleai
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import android.os.Bundle
import androidx.compose.ui.platform.LocalContext
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.Alignment
class MainActivity: ComponentActivity(){
 override fun onCreate(savedInstanceState:Bundle?){ super.onCreate(savedInstanceState); val linked = intent.action == DAILY_LINK
     setContent { BibleApp(if(linked) intent.getStringExtra("reading").orEmpty() else "",
         if(linked) intent.getStringExtra("edition").orEmpty() else "") } }
}
@Composable fun BibleApp(link: String = "", linkedEdition: String = ""){
 val prefs=LocalContext.current.getSharedPreferences("bible_preferences",0)
 val context = LocalContext.current.applicationContext
 var songCatalog by remember { mutableStateOf(readSongLibrary(prefs)) }
 var editSong by rememberSaveable { mutableStateOf<String?>(null) }
 val store = remember { ScriptureStore(context) }
 val catalog = scriptureResult(store) { store.editions }
 val editions = catalog?.getOrNull().orEmpty()
 val languages = editions.distinctBy { it.languageTag }
 var language by rememberSaveable { mutableStateOf(prefs.getString(CONTENT_LANGUAGE, null)) }
 var choosingLanguage by rememberSaveable { mutableStateOf(false) }
 val currentEdition = defaultEdition(editions, language, prefs.getString("edition", null))
 val contentLanguage = languages.find { it.languageTag == language }
 val needsLanguage = contentLanguage == null
 val day = LocalDate.now().toEpochDay()
 val dailyRef = dailyReference(day)
 val dailyResult = scriptureResult(currentEdition, day) {
     currentEdition?.let { ed -> store.chapter(ed, dailyRef.substringBefore(" "), dailyRef.substringAfter(" ").substringBefore(":").toInt())
         .firstOrNull { it.verse == dailyRef.substringAfter(":") } }
 }
 val daily = dailyResult?.getOrNull()
 var page by rememberSaveable { mutableStateOf(if(link.isEmpty()) "Home" else "Scripture") }; var history by rememberSaveable { mutableStateOf(arrayOf("Home")) }; var query by remember { mutableStateOf("") }; var selected by rememberSaveable { mutableStateOf(link) }; var notificationEdition by rememberSaveable { mutableStateOf(linkedEdition) }; var dark by rememberSaveable { mutableStateOf(prefs.getBoolean("dark",false)) }; var lyricMode by rememberSaveable { mutableStateOf(prefs.getString("lyrics","Both")?.takeIf { it in listOf("Original","Roman","Both") } ?: "Both") }
 LaunchedEffect(dark,lyricMode){prefs.edit().putBoolean("dark",dark).putString("lyrics",lyricMode).apply()}
 val serviceState = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
 val tabs = listOf("Home", "Bible", "Songs", "More")
 val destinations = tabs + listOf("Church Service", "Reading plans", "AI Study", "Settings", "Scripture", "Lyrics")
 LaunchedEffect(Unit) {
     history = history.filter { it in destinations }.toTypedArray()
     if (page !in destinations) page = "Home"
 }
 fun back() {
     page = history.lastOrNull() ?: "Home"
     history = history.dropLast(1).toTypedArray()
 }
 androidx.activity.compose.BackHandler(enabled = page != "Home") { back() }
 fun open(target: String, key: String = "") {
     history = history + page
     page = target
     selected = key
     notificationEdition = ""
     query = ""
 }
 fun switchTab(target: String) {
     if (page == target) return
     open(target)
     history = if (target == "Home") emptyArray() else arrayOf("Home")
 }
 MaterialTheme(colorScheme = if (dark) HarmonyDark else HarmonyLight, typography = HarmonyTypography) {
 if (languages.isNotEmpty() && (needsLanguage || choosingLanguage)) {
     ContentLanguageDialog(languages, currentEdition?.languageTag ?: "en", needsLanguage,
         onDismiss = { choosingLanguage = false },
         onSave = { tag ->
             prefs.edit().putString(CONTENT_LANGUAGE, tag).apply()
             language = tag
             choosingLanguage = false
         })
 }
 if (editSong != null) PersonalSongEditor(songCatalog[editSong],songCatalog,languages,contentLanguage?.languageTag ?: "en",{editSong=null}) { saved ->
     savePersonalSong(prefs,saved)
     songCatalog=readSongLibrary(prefs)
     editSong=null
     if(page!="Lyrics") open("Lyrics",saved.title)
 }
 val activeTab = when (page) {
     "Scripture" -> if (history.lastOrNull() == "Church Service") "More" else "Bible"
     "Lyrics" -> if (history.lastOrNull() == "Church Service") "More" else "Songs"
     in tabs -> page
     else -> "More"
 }
 Scaffold(modifier = Modifier.safeDrawingPadding(), contentWindowInsets = WindowInsets(0,0,0,0),
     bottomBar = {
         NavigationBar(windowInsets = WindowInsets(0,0,0,0)) {
             val icons = listOf(R.drawable.nav_home, R.drawable.nav_bible, R.drawable.nav_songs, R.drawable.nav_more)
             tabs.forEachIndexed { index, tab ->
                 NavigationBarItem(selected = tab == activeTab, onClick = { switchTab(tab) },
                     icon = { Icon(painterResource(icons[index]), contentDescription = null) }, label = { Text(tab) })
             }
         }
     }) { padding ->
 Column(Modifier.padding(padding).padding(horizontal = 16.dp).fillMaxSize()
     .then(if (page == "Bible" || page == "Scripture") Modifier else Modifier.verticalScroll(key(page) { rememberScrollState() })),
     verticalArrangement = Arrangement.spacedBy(8.dp)) {
 Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
     if (page !in tabs) TextButton(onClick = ::back) { Text("Back") }
     Text(if (page == "Home") "Divine Harmony" else if (page == "Scripture") "Bible" else if (page == "AI Study") "Bible study" else page,
         style = MaterialTheme.typography.headlineLarge, fontFamily = FontFamily.Serif,
         modifier = Modifier.weight(1f).padding(vertical = 10.dp))
     if (page == "Home") TextButton(onClick = { open("Settings") }) { Text("Settings") }
 }
 when(page){
 "Home"->{
 val last = currentEdition?.let { prefs.getString("position-${it.id}", null) }
 val bookName = currentEdition?.books?.get(last?.substringBefore(" "))?.first
 Card(onClick = { switchTab("Bible") }, shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(contentColor = Color.White), modifier = Modifier.fillMaxWidth()) {
     Row(Modifier.fillMaxWidth().background(Brush.horizontalGradient(listOf(RoyalBlue, Color(0xFF305D74)))).padding(20.dp), verticalAlignment = Alignment.CenterVertically,
         horizontalArrangement = Arrangement.spacedBy(14.dp)) {
         androidx.compose.foundation.Image(painterResource(R.drawable.divine_harmony), null, Modifier.size(64.dp))
         Column {
             Text(if (bookName == null) "Open Bible" else "Continue reading", style = MaterialTheme.typography.titleLarge)
             Text(if (last != null && bookName != null) "$bookName ${last.substringAfter(" ")}" else currentEdition?.language.orEmpty(),
                 fontFamily = contentFont(currentEdition?.languageTag))
         }
     }
 }
 Card(colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.primaryContainer,contentColor=MaterialTheme.colorScheme.onPrimaryContainer),shape=RoundedCornerShape(24.dp),modifier=Modifier.fillMaxWidth()){ Column(Modifier.padding(24.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){Text("Verse of the day", style = MaterialTheme.typography.labelLarge);Text(daily?.text ?: if (catalog?.isFailure == true || dailyResult?.isFailure == true) "Scripture unavailable" else "Opening scripture…",style=HarmonyReadingText,fontFamily=contentFont(currentEdition?.languageTag));Text(if(daily == null || currentEdition == null) "" else "${currentEdition.books[daily.book]?.first} ${daily.chapter}:${daily.verse} · ${currentEdition.language}");OutlinedButton(enabled=daily != null,onClick={open("Scripture",dailyRef)},colors=ButtonDefaults.outlinedButtonColors(contentColor=MaterialTheme.colorScheme.onPrimaryContainer)){Text("Read verse")}
     if(daily!=null && currentEdition!=null) {
         val marksKey="marks-${currentEdition.id}"
         var marked by remember(daily.key,marksKey) { mutableStateOf(daily.key in prefs.getStringSet(marksKey,emptySet()).orEmpty()) }
         Row {
             TextButton(onClick={
                 val marks=prefs.getStringSet(marksKey,emptySet()).orEmpty()
                 marked=!marked
                 prefs.edit().putStringSet(marksKey,if(marked) marks+daily.key else marks-daily.key).apply()
             }){Text(if(marked) "Bookmarked" else "Bookmark")}
             TextButton(onClick={
                 val send=android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
                     .putExtra(android.content.Intent.EXTRA_TEXT,daily.text+"\n"+daily.key+" · "+currentEdition.title)
                 context.startActivity(android.content.Intent.createChooser(send,null).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
             }){Text("Share")}
         }
     }
 } }
 Text("Quick access", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 8.dp))
 listOf(
     Triple("Songs", "Find songs and display lyrics", R.drawable.nav_songs),
     Triple("Church Service", "Prepare an order of worship", R.drawable.nav_service),
     Triple("Reading plans", "Read a little each day", R.drawable.nav_bible),
     Triple("AI Study", "Find related Bible passages offline", R.drawable.nav_study)
 ).forEach { (destination, detail, icon) ->
     ElevatedCard(onClick = { if (destination in tabs) switchTab(destination) else open(destination) },
         modifier = Modifier.fillMaxWidth()) {
         ListItem(headlineContent = { Text(if (destination == "AI Study") "Bible study" else destination) },
             supportingContent = { Text(detail) },
             leadingContent = { Icon(painterResource(icon), null, Modifier.size(24.dp)) },
             trailingContent = { Text("›") })
     }
 }
 }
 "More" -> listOf(
     Triple("Church Service", "Plan or follow the order of worship", R.drawable.nav_service),
     Triple("Reading plans", "Choose a plan and track completed chapters", R.drawable.nav_bible),
     Triple("AI Study", "Explore topics in ${currentEdition?.language ?: "scripture"}", R.drawable.nav_study),
     Triple("Settings", "Language, reading size and reminders", R.drawable.nav_settings)
 ).forEach { (destination, detail, icon) ->
     ElevatedCard(onClick = { open(destination) }, modifier = Modifier.fillMaxWidth()) {
         ListItem(headlineContent = { Text(if (destination == "AI Study") "Bible study" else destination) }, supportingContent = { Text(detail) },
             leadingContent = { Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.secondaryContainer) {
                 Icon(painterResource(icon), null, Modifier.padding(10.dp).size(22.dp))
             } }, trailingContent = { Text("›") })
     }
 }
 "Bible","Scripture"->{ if(editions.isNotEmpty()) OfflineReader(store, editions, if(page=="Scripture") selected else "", notificationEdition.ifBlank { currentEdition?.id.orEmpty() }) else Text(if(catalog?.isFailure == true) "Could not open scripture catalog" else "Opening scripture…") }
 "Songs"-> SongLibrary(songCatalog,{editSong=""},languages, contentLanguage?.languageTag ?: "en", query, { query=it }) {
     open("Lyrics",it)
 }
 "Lyrics"-> songCatalog[selected]?.let { song ->
     Text(song.title, style = MaterialTheme.typography.titleLarge, fontFamily = contentFont(song.languageTag))
     if (song.roman != null) {
         Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
             listOf("Original", "Roman", "Both").forEach { mode ->
                 FilterChip(selected = lyricMode == mode, onClick = { lyricMode = mode }, label = { Text(mode) })
             }
         }
     }
     val lyricsLanguage = if (lyricMode == "Roman" && song.roman != null) "en" else song.languageTag
     Text(song.lyrics(lyricMode), style = HarmonyReadingText, fontFamily = contentFont(lyricsLanguage))
     if (song.credit.isNotBlank()) Text(song.credit)
     if (song.title !in songs) TextButton(onClick={editSong=song.title}) { Text("Edit lyrics") }
     var presenting by rememberSaveable(song.title) { mutableStateOf(false) }
     OutlinedButton(onClick = { presenting = true }) { Text("Present lyrics") }
     if (presenting) WorshipDisplay(song, lyricMode) { presenting = false }
         var added by remember(song.title) { mutableStateOf(false) }
         FilledTonalButton(enabled = !added, onClick = { addSongToDraft(prefs, song); added = true }) {
             Text(if (added) "Added to service draft" else "Add to service")
         }
 }
 "Church Service"-> serviceState.SaveableStateProvider("planner") { LocalService(prefs, songCatalog, store, currentEdition, editions.firstOrNull()) { item -> open(item.target,item.key); notificationEdition=item.edition } }
 "Reading plans" -> if (currentEdition != null) ReadingPlans(prefs,currentEdition) { ref -> open("Scripture",ref); notificationEdition=currentEdition.id } else Text("Opening scripture…")
 "AI Study"-> if(currentEdition!=null) PassageStudy(store,currentEdition) { row -> open("Scripture",row.key);notificationEdition=currentEdition.id } else Text("Opening scripture…")
 "Settings"->{
     OutlinedButton(onClick = { choosingLanguage = true }, enabled = languages.isNotEmpty()) {
         Text("Content language · ${contentLanguage?.language ?: "Choose language"}")
     }
     Text("Appearance", style = MaterialTheme.typography.titleMedium)
     Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
         FilterChip(!dark, { dark = false }, label = { Text("Light") })
         FilterChip(dark, { dark = true }, label = { Text("Dark") })
     }
     var size by remember { mutableIntStateOf(prefs.getInt("reader-size", 18)) }
     Choice("Bible text size", (16..32 step 2).map { it.toString() }, size.toString()) {
         size = 16 + it * 2; prefs.edit().putInt("reader-size", size).apply()
     }
     daily?.let { Text(it.text, fontSize = size.sp, lineHeight = (size * 1.55f).sp, fontFamily = contentFont(currentEdition?.languageTag)) }
     HorizontalDivider()
     ReminderSettings()}
 }
 } } }
}
