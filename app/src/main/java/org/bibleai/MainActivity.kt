package org.bibleai
import android.os.Bundle
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.Alignment
class MainActivity: ComponentActivity(){
 override fun onCreate(savedInstanceState:Bundle?){ super.onCreate(savedInstanceState); setContent { BibleApp() } }
}
val songs=mapOf("Amazing Grace" to "Amazing grace! How sweet the sound\nThat saved a wretch like me!\nI once was lost, but now am found,\nWas blind, but now I see.", "प्रभु येशू (sample)" to "प्रभु येशू तेरा धन्यवाद\n\nPrabhu Yeshu tera dhanyavaad")
enum class Role { ADMIN, CONTRIBUTOR, MEMBER }
fun canAddMember(role:Role)=role==Role.ADMIN
fun canPublish(role:Role)=role!=Role.MEMBER
@Composable fun BibleApp(){
 val prefs=LocalContext.current.getSharedPreferences("bible_preferences",0)
 val context = LocalContext.current.applicationContext
 val store = remember { ScriptureStore(context) }
 val catalog = scriptureResult(store) { store.editions }
 val editions = catalog?.getOrNull().orEmpty()
 val currentEdition = editions.find { it.id == prefs.getString("edition", null) } ?: editions.firstOrNull()
 val day = LocalDate.now().toEpochDay()
 val dailyRef = listOf("PSA 23:1","PHP 4:13","LUK 1:37","PSA 23:4","JHN 3:16","MAT 5:9","GEN 1:1")[Math.floorMod(day,7L).toInt()]
 val daily = scriptureResult(currentEdition, day) {
     currentEdition?.let { ed -> store.chapter(ed, dailyRef.substringBefore(" "), dailyRef.substringAfter(" ").substringBefore(":").toInt())
         .firstOrNull { it.verse == dailyRef.substringAfter(":") } }
 }?.getOrNull()
 var page by rememberSaveable { mutableStateOf("Home") }; var previous by rememberSaveable { mutableStateOf("Home") }; var query by remember { mutableStateOf("") }; var selected by rememberSaveable { mutableStateOf("") }; var dark by rememberSaveable { mutableStateOf(prefs.getBoolean("dark",false)) }; var lyricMode by rememberSaveable { mutableStateOf(prefs.getString("lyrics","Both") ?: "Both") }; var published by remember { mutableStateOf(false) }; var role by remember { mutableStateOf(Role.ADMIN) }; var member by remember { mutableStateOf("") }; val members=remember { mutableStateListOf<String>() }; var person by remember { mutableStateOf("") }; var activity by remember { mutableStateOf("") }; val items=remember { mutableStateListOf<Pair<String,String>>() }
 LaunchedEffect(dark,lyricMode){prefs.edit().putBoolean("dark",dark).putString("lyrics",lyricMode).apply()}
 androidx.activity.compose.BackHandler(enabled=page!="Home") { page=previous; previous="Home" }
 fun open(target:String,key:String=""){previous=page;page=target;selected=key;query=""}
 MaterialTheme(colorScheme=if(dark) darkColorScheme(primary=Color(0xFFE5C78D),onPrimary=Color(0xFF111C2C),background=Color(0xFF111C2C),surface=Color(0xFF111C2C),surfaceVariant=Color(0xFF1E2D40)) else lightColorScheme(primary=Color(0xFF795B2C),background=Color(0xFFF8F5EE),surface=Color(0xFFF8F5EE),surfaceVariant=Color(0xFFEBE5D8))) { Surface(modifier=Modifier.fillMaxSize()){ Column(Modifier.safeDrawingPadding().padding(20.dp).then(if(page=="Bible"||page=="Scripture") Modifier.fillMaxSize() else Modifier.verticalScroll(rememberScrollState())),verticalArrangement=Arrangement.spacedBy(12.dp)){
 Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text("Bible AI",style=MaterialTheme.typography.headlineLarge,color=MaterialTheme.colorScheme.primary,modifier=Modifier.weight(1f)); TextButton(onClick={dark=!dark}){Text(if(dark) "Light" else "Dark")}}; if(page!="Home") TextButton(onClick={page=previous;previous="Home"}){Text("Back")}; Text(page,style=MaterialTheme.typography.headlineSmall)
 when(page){
 "Home"->{
 Text("Walk in faith.",style=MaterialTheme.typography.headlineMedium,fontFamily=FontFamily.Serif)
 Text("Grow in faith, every day.",style=MaterialTheme.typography.bodyMedium)
 Card(colors=CardDefaults.cardColors(containerColor=if(dark) Color(0xFF263B50) else Color(0xFF263D35),contentColor=Color(0xFFFFF4DE)),shape=RoundedCornerShape(24.dp),modifier=Modifier.fillMaxWidth()){ Column(Modifier.padding(24.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){Text("VERSE OF THE DAY",color=Color(0xFFE5C78D));Text(daily?.text ?: if (catalog?.isFailure == true) "Scripture unavailable" else "Opening scripture…",style=MaterialTheme.typography.headlineMedium,fontFamily=FontFamily.Serif);Text(if(daily == null || currentEdition == null) "" else "${currentEdition.books[daily.book]?.first} ${daily.chapter}:${daily.verse} · ${currentEdition.language}");OutlinedButton(enabled=daily != null,onClick={open("Scripture",dailyRef)},colors=ButtonDefaults.outlinedButtonColors(contentColor=Color(0xFFE5C78D))){Text("Read verse")}} }
 ElevatedCard(onClick={open("Church Service")},modifier=Modifier.fillMaxWidth()){Column(Modifier.padding(18.dp)){Text("CHURCH SERVICE",color=MaterialTheme.colorScheme.primary);Text("Sunday Worship",style=MaterialTheme.typography.titleLarge);Text("View order of service")}}
 Text("Explore",style=MaterialTheme.typography.titleLarge)
 listOf("Bible","Songs","AI Study","Groups","Church Service","Settings").chunked(2).forEach{pair->Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp)){pair.forEach{label->ElevatedCard(onClick={open(label)},modifier=Modifier.weight(1f)){Column(Modifier.padding(20.dp)){Text(when(label){"Bible"->"✦";"Songs"->"♫";"AI Study"->"✧";else->"·"},style=MaterialTheme.typography.headlineMedium,color=MaterialTheme.colorScheme.primary);Text(label,style=MaterialTheme.typography.titleMedium)}}}}}
 }
 "Bible","Scripture"->{ if(editions.isNotEmpty()) OfflineReader(store, editions, if(page=="Scripture") selected else "") else Text(if(catalog?.isFailure == true) "Could not open scripture catalog" else "Opening scripture…") }
 "Songs"->{ OutlinedTextField(query,{query=it},label={Text("Search")}); songs.filter{it.key.contains(query,true)||it.value.contains(query,true)}.forEach{(k,_)->TextButton(onClick={open("Lyrics",k)}){Text(k)}} }
 "Lyrics"->{Text(selected);Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){listOf("Original","Roman","Both").forEach{mode->FilterChip(selected=lyricMode==mode,onClick={lyricMode=mode},label={Text(mode)})}};val raw=songs[selected].orEmpty();Text(if(selected=="Amazing Grace"||lyricMode=="Both") raw else if(lyricMode=="Original") raw.substringBefore("\n\n") else raw.substringAfter("\n\n"),style=MaterialTheme.typography.titleLarge)}
 "Church Service"->{Text("Sunday worship • local demo"); if(published||canPublish(role)){Text("Opening prayer");TextButton(onClick={open("Scripture","PSA 23:1")}){Text("Reading: Psalm 23:1")};TextButton(onClick={open("Lyrics","Amazing Grace")}){Text("Hymn: Amazing Grace")};items.forEach{Text("${it.first} — ${it.second}")}} else Text("No published service"); if(canPublish(role)){OutlinedTextField(activity,{activity=it},label={Text("Activity")});OutlinedTextField(person,{person=it},label={Text("Assigned person")});Button(onClick={items.add(activity to person);activity="";person="";published=false},enabled=activity.isNotBlank()){Text("Add activity")};Button(onClick={published=true}){Text("Publish locally")}};Text(if(published) "Published (device only)" else "Draft")}
 "Groups"->{Text("Private group prototype • local only");Text("Preview role: $role");Role.entries.forEach{TextButton(onClick={role=it}){Text(it.name)}};members.forEach{Text(it)};if(canAddMember(role)){OutlinedTextField(member,{member=it},label={Text("Member name")});Button(onClick={members.add(member);member=""},enabled=member.isNotBlank()){Text("Add local member")}}}
 "AI Study"->{Text("Optional offline AI engine");Text("No model is bundled or automatically downloaded. Model integration is pending.")}
 "Settings"->{Row{Text("Dark theme");Switch(dark,{dark=it})};Text("Offline scripture: English, Marathi, Hindi, Tamil, Telugu, Malayalam, Gujarati and Kannada. English includes Protestant and Catholic editions.")}
 }
 } } }
}
