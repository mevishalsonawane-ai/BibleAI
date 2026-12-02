package org.bibleai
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
enum class Role { ADMIN, CONTRIBUTOR, MEMBER }
fun canAddMember(role:Role)=role==Role.ADMIN
fun canPublish(role:Role)=role!=Role.MEMBER
@Composable fun BibleApp(link: String = "", linkedEdition: String = ""){
 val prefs=LocalContext.current.getSharedPreferences("bible_preferences",0)
 val context = LocalContext.current.applicationContext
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
 var page by rememberSaveable { mutableStateOf(if(link.isEmpty()) "Home" else "Scripture") }; var previous by rememberSaveable { mutableStateOf("Home") }; var query by remember { mutableStateOf("") }; var selected by rememberSaveable { mutableStateOf(link) }; var notificationEdition by rememberSaveable { mutableStateOf(linkedEdition) }; var dark by rememberSaveable { mutableStateOf(prefs.getBoolean("dark",true)) }; var lyricMode by rememberSaveable { mutableStateOf(prefs.getString("lyrics","Both")?.takeIf { it in listOf("Original","Roman","Both") } ?: "Both") }; var role by rememberSaveable { mutableStateOf(Role.ADMIN) }; var member by remember { mutableStateOf("") }; var members by remember { mutableStateOf(prefs.getStringSet("local-members",emptySet()).orEmpty().toSet()) }
 fun saveMembers(next:Set<String>) { members=next; prefs.edit().putStringSet("local-members",next).apply() }
 LaunchedEffect(dark,lyricMode){prefs.edit().putBoolean("dark",dark).putString("lyrics",lyricMode).apply()}
 androidx.activity.compose.BackHandler(enabled=page!="Home") { page=previous; previous="Home" }
 fun open(target:String,key:String=""){notificationEdition="";previous=page;page=target;selected=key;query=""}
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
 Surface(modifier=Modifier.fillMaxSize()){ Column(Modifier.safeDrawingPadding().padding(20.dp).then(if(page=="Bible"||page=="Scripture") Modifier.fillMaxSize() else Modifier.verticalScroll(rememberScrollState())),verticalArrangement=Arrangement.spacedBy(12.dp)){
 Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text(stringResource(R.string.app_name),fontFamily=FontFamily.Serif,style=MaterialTheme.typography.headlineLarge,color=MaterialTheme.colorScheme.primary,modifier=Modifier.weight(1f)); TextButton(onClick={dark=!dark}){Text(if(dark) "Light" else "Dark")}}; if(page!="Home") TextButton(onClick={page=previous;previous="Home"}){Text("Back")}; Text(page,style=MaterialTheme.typography.headlineSmall)
 when(page){
 "Home"->{
 HarmonyBanner()
 Card(colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.primaryContainer,contentColor=MaterialTheme.colorScheme.onPrimaryContainer),shape=RoundedCornerShape(24.dp),modifier=Modifier.fillMaxWidth()){ Column(Modifier.padding(24.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){Text("Verse of the day", style = MaterialTheme.typography.labelLarge);Text(daily?.text ?: if (catalog?.isFailure == true || dailyResult?.isFailure == true) "Scripture unavailable" else "Opening scripture…",style=HarmonyReadingText,fontFamily=contentFont(currentEdition?.languageTag));Text(if(daily == null || currentEdition == null) "" else "${currentEdition.books[daily.book]?.first} ${daily.chapter}:${daily.verse} · ${currentEdition.language}");OutlinedButton(enabled=daily != null,onClick={open("Scripture",dailyRef)},colors=ButtonDefaults.outlinedButtonColors(contentColor=MaterialTheme.colorScheme.onPrimaryContainer)){Text("Read verse")}} }
 ElevatedCard(onClick={open("Church Service")},modifier=Modifier.fillMaxWidth()){Column(Modifier.padding(18.dp)){Text("CHURCH SERVICE",color=MaterialTheme.colorScheme.primary);Text("Sunday Worship",style=MaterialTheme.typography.titleLarge);Text("View order of service")}}
 Text("Explore",style=MaterialTheme.typography.titleLarge)
 listOf("Bible","Songs","AI Study","Groups","Church Service","Settings").chunked(2).forEach{pair->Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp)){pair.forEach{label->ElevatedCard(onClick={open(label)},modifier=Modifier.weight(1f)){Column(Modifier.padding(20.dp)){Text(when(label){"Bible"->"✦";"Songs"->"♫";"AI Study"->"✧";else->"·"},style=MaterialTheme.typography.headlineMedium,color=MaterialTheme.colorScheme.primary);Text(label,style=MaterialTheme.typography.titleMedium)}}}}}
 }
 "Bible","Scripture"->{ if(editions.isNotEmpty()) OfflineReader(store, editions, if(page=="Scripture") selected else "", notificationEdition.ifBlank { currentEdition?.id.orEmpty() },role) else Text(if(catalog?.isFailure == true) "Could not open scripture catalog" else "Opening scripture…") }
 "Songs"-> SongLibrary(languages, contentLanguage?.languageTag ?: "en", query, { query=it }) {
     open("Lyrics",it)
 }
 "Lyrics"-> songs[selected]?.let { song ->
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
     Text(song.credit)
 }
 "Church Service"-> LocalService(prefs,role) { item -> open(item.target,item.key); notificationEdition=item.edition }
 "Groups"->{Text("Private group prototype • local only");Text("Preview role: $role");Role.entries.forEach{TextButton(onClick={role=it}){Text(it.name)}};members.sorted().forEach{ name -> Row { Text(name); if(canAddMember(role)) TextButton(onClick={saveMembers(members-name)}){Text("Remove")} } };if(canAddMember(role)){OutlinedTextField(member,{member=it},label={Text("Member name")});Button(onClick={saveMembers(members+member.trim());member=""},enabled=member.isNotBlank()){Text("Add local member")}}}
 "AI Study"-> if(currentEdition!=null) PassageStudy(store,currentEdition) { row -> open("Scripture",row.key);notificationEdition=currentEdition.id } else Text("Opening scripture…")
 "Settings"->{
     OutlinedButton(onClick = { choosingLanguage = true }, enabled = languages.isNotEmpty()) {
         Text("Content language · ${contentLanguage?.language ?: "Choose language"}")
     }
     ReminderSettings();Row{Text("Dark theme");Switch(dark,{dark=it})};Text("Offline scripture: English, Marathi, Hindi, Tamil, Telugu, Malayalam, Gujarati and Kannada. English includes Protestant and Catholic editions.")}
 }
 } } }
}
