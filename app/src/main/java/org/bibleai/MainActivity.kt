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
val verses=linkedMapOf("Psalm 23:1" to "The LORD is my shepherd; I shall not want.", "Philippians 4:13" to "I can do all things through Christ which strengtheneth me.", "Luke 1:37" to "For with God nothing shall be impossible.")
val songs=mapOf("Amazing Grace" to "Amazing grace! How sweet the sound\nThat saved a wretch like me!\nI once was lost, but now am found,\nWas blind, but now I see.", "प्रभु येशू (sample)" to "प्रभु येशू तेरा धन्यवाद\n\nPrabhu Yeshu tera dhanyavaad")
enum class Role { ADMIN, CONTRIBUTOR, MEMBER }
fun canAddMember(role:Role)=role==Role.ADMIN
fun canPublish(role:Role)=role!=Role.MEMBER
@Composable fun BibleApp(){
 val prefs=LocalContext.current.getSharedPreferences("bible_preferences",0)
 var page by rememberSaveable { mutableStateOf("Home") }; var previous by remember { mutableStateOf("Home") }; var query by remember { mutableStateOf("") }; var selected by remember { mutableStateOf("") }; var dark by rememberSaveable { mutableStateOf(prefs.getBoolean("dark",false)) }; var lyricMode by rememberSaveable { mutableStateOf(prefs.getString("lyrics","Both") ?: "Both") }; var published by remember { mutableStateOf(false) }; var role by remember { mutableStateOf(Role.ADMIN) }; var member by remember { mutableStateOf("") }; val members=remember { mutableStateListOf<String>() }; var person by remember { mutableStateOf("") }; var activity by remember { mutableStateOf("") }; val items=remember { mutableStateListOf<Pair<String,String>>() }; val daily=verses.entries.elementAt(Math.floorMod(LocalDate.now().toEpochDay(),verses.size.toLong()).toInt())
 LaunchedEffect(dark,lyricMode){prefs.edit().putBoolean("dark",dark).putString("lyrics",lyricMode).apply()}
 fun open(target:String,key:String=""){previous=page;page=target;selected=key;query=""}
 MaterialTheme(colorScheme=if(dark) darkColorScheme(primary=Color(0xFFE5C78D),onPrimary=Color(0xFF111C2C),background=Color(0xFF111C2C),surface=Color(0xFF111C2C),surfaceVariant=Color(0xFF1E2D40)) else lightColorScheme(primary=Color(0xFF795B2C),background=Color(0xFFF8F5EE),surface=Color(0xFFF8F5EE),surfaceVariant=Color(0xFFEBE5D8))) { Surface(modifier=Modifier.fillMaxSize()){ Column(Modifier.safeDrawingPadding().padding(20.dp).then(if(page=="Bible"||page=="Scripture") Modifier.fillMaxSize() else Modifier.verticalScroll(rememberScrollState())),verticalArrangement=Arrangement.spacedBy(12.dp)){
 Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text("Bible AI",style=MaterialTheme.typography.headlineLarge,color=MaterialTheme.colorScheme.primary,modifier=Modifier.weight(1f)); TextButton(onClick={dark=!dark}){Text(if(dark) "Light" else "Dark")}}; if(page!="Home") TextButton(onClick={page=previous;previous="Home"}){Text("Back")}; Text(page,style=MaterialTheme.typography.headlineSmall)
 when(page){
 "Home"->{
 Text("Walk in faith.",style=MaterialTheme.typography.headlineMedium,fontFamily=FontFamily.Serif)
 Text("Grow in faith, every day.",style=MaterialTheme.typography.bodyMedium)
 Card(colors=CardDefaults.cardColors(containerColor=if(dark) Color(0xFF263B50) else Color(0xFF263D35),contentColor=Color(0xFFFFF4DE)),shape=RoundedCornerShape(24.dp),modifier=Modifier.fillMaxWidth()){ Column(Modifier.padding(24.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){Text("VERSE OF THE DAY",color=Color(0xFFE5C78D));Text(daily.value,style=MaterialTheme.typography.headlineMedium,fontFamily=FontFamily.Serif);Text(daily.key);OutlinedButton(onClick={open("Scripture",daily.key)},colors=ButtonDefaults.outlinedButtonColors(contentColor=Color(0xFFE5C78D))){Text("Read verse")}} }
 ElevatedCard(onClick={open("Church Service")},modifier=Modifier.fillMaxWidth()){Column(Modifier.padding(18.dp)){Text("CHURCH SERVICE",color=MaterialTheme.colorScheme.primary);Text("Sunday Worship",style=MaterialTheme.typography.titleLarge);Text("View order of service")}}
 Text("Explore",style=MaterialTheme.typography.titleLarge)
 listOf("Bible","Songs","AI Study","Groups","Church Service","Settings").chunked(2).forEach{pair->Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp)){pair.forEach{label->ElevatedCard(onClick={open(label)},modifier=Modifier.weight(1f)){Column(Modifier.padding(20.dp)){Text(when(label){"Bible"->"✦";"Songs"->"♫";"AI Study"->"✧";else->"·"},style=MaterialTheme.typography.headlineMedium,color=MaterialTheme.colorScheme.primary);Text(label,style=MaterialTheme.typography.titleMedium)}}}}}
 }
 "Bible","Scripture"->{ BibleReader(if(page=="Scripture") selected else "") }
 "Songs"->{ OutlinedTextField(query,{query=it},label={Text("Search")}); songs.filter{it.key.contains(query,true)||it.value.contains(query,true)}.forEach{(k,_)->TextButton(onClick={open("Lyrics",k)}){Text(k)}} }
 "Lyrics"->{Text(selected);Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){listOf("Original","Roman","Both").forEach{mode->FilterChip(selected=lyricMode==mode,onClick={lyricMode=mode},label={Text(mode)})}};val raw=songs[selected].orEmpty();Text(if(selected=="Amazing Grace"||lyricMode=="Both") raw else if(lyricMode=="Original") raw.substringBefore("\n\n") else raw.substringAfter("\n\n"),style=MaterialTheme.typography.titleLarge)}
 "Church Service"->{Text("Sunday worship • local demo"); if(published||canPublish(role)){Text("Opening prayer");TextButton(onClick={open("Scripture","Psalm 23:1")}){Text("Reading: Psalm 23:1")};TextButton(onClick={open("Lyrics","Amazing Grace")}){Text("Hymn: Amazing Grace")};items.forEach{Text("${it.first} — ${it.second}")}} else Text("No published service"); if(canPublish(role)){OutlinedTextField(activity,{activity=it},label={Text("Activity")});OutlinedTextField(person,{person=it},label={Text("Assigned person")});Button(onClick={items.add(activity to person);activity="";person="";published=false},enabled=activity.isNotBlank()){Text("Add activity")};Button(onClick={published=true}){Text("Publish locally")}};Text(if(published) "Published (device only)" else "Draft")}
 "Groups"->{Text("Private group prototype • local only");Text("Preview role: $role");Role.entries.forEach{TextButton(onClick={role=it}){Text(it.name)}};members.forEach{Text(it)};if(canAddMember(role)){OutlinedTextField(member,{member=it},label={Text("Member name")});Button(onClick={members.add(member);member=""},enabled=member.isNotBlank()){Text("Add local member")}}}
 "AI Study"->{Text("Optional offline AI engine");Text("No model is bundled or automatically downloaded. Model integration is pending.")}
 "Settings"->{Row{Text("Dark theme");Switch(dark,{dark=it})};Text("Planned languages: English, Marathi, Hindi, Tamil, Telugu, Malayalam, Gujarati, Kannada")}
 }
 } } }
}

private val readerVerses = verses + linkedMapOf(
 "Psalm 23:2" to "He maketh me to lie down in green pastures: he leadeth me beside the still waters.",
 "Psalm 23:3" to "He restoreth my soul: he leadeth me in the paths of righteousness for his name's sake.",
 "Psalm 23:4" to "Yea, though I walk through the valley of the shadow of death, I will fear no evil: for thou art with me; thy rod and thy staff they comfort me.",
 "Psalm 23:5" to "Thou preparest a table before me in the presence of mine enemies: thou anointest my head with oil; my cup runneth over.",
 "Psalm 23:6" to "Surely goodness and mercy shall follow me all the days of my life: and I will dwell in the house of the LORD for ever.",
 "Philippians 4:12" to "I know both how to be abased, and I know how to abound: every where and in all things I am instructed both to be full and to be hungry, both to abound and to suffer need.",
 "Philippians 4:14" to "Notwithstanding ye have well done, that ye did communicate with my affliction.",
 "Luke 1:36" to "And, behold, thy cousin Elisabeth, she hath also conceived a son in her old age: and this is the sixth month with her, who was called barren.",
 "Luke 1:38" to "And Mary said, Behold the handmaid of the Lord; be it unto me according to thy word. And the angel departed from her."
)
private fun bookOf(ref:String)=ref.substringBeforeLast(" ")
private fun chapterOf(ref:String)=ref.substringAfterLast(" ").substringBefore(":").toInt()
private fun verseOf(ref:String)=ref.substringAfterLast(":").toInt()
@Composable private fun ReaderSelector(label:String, options:List<String>, selected:String, onSelect:(String)->Unit){
 var expanded by remember { mutableStateOf(false) }
 Box { OutlinedButton(onClick={expanded=true}){Text("$label: $selected ▾")}; DropdownMenu(expanded=expanded,onDismissRequest={expanded=false}){options.forEach{option->DropdownMenuItem(text={Text(option)},onClick={expanded=false;onSelect(option)})}} }
}
@Composable private fun BibleReader(initial:String){
 val books=readerVerses.keys.map(::bookOf).distinct()
 val start=initial.takeIf{readerVerses.containsKey(it)} ?: "Psalm 23:1"
 var book by rememberSaveable(start){mutableStateOf(bookOf(start))}
 var chapter by rememberSaveable(start){mutableStateOf(chapterOf(start))}
 var verse by rememberSaveable(start){mutableStateOf(verseOf(start))}
 val chapters=readerVerses.keys.filter{bookOf(it)==book}.map(::chapterOf).distinct().sorted()
 val rows=readerVerses.entries.filter{bookOf(it.key)==book&&chapterOf(it.key)==chapter}.sortedBy{verseOf(it.key)}
 val state=rememberLazyListState()
 LaunchedEffect(book,chapter,verse){val index=rows.indexOfFirst{verseOf(it.key)==verse};if(index>=0) state.scrollToItem((index-1).coerceAtLeast(0))}
 Column(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(8.dp)){
 Text("KJV • Sample scripture data",style=MaterialTheme.typography.labelMedium)
 ReaderSelector("Book",books,book){b->book=b;chapter=readerVerses.keys.filter{bookOf(it)==b}.minOf(::chapterOf);verse=readerVerses.keys.filter{bookOf(it)==b&&chapterOf(it)==chapter}.minOf(::verseOf)}
 Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
 ReaderSelector("Chapter",chapters.map{it.toString()},chapter.toString()){n->chapter=n.toInt();verse=readerVerses.keys.filter{bookOf(it)==book&&chapterOf(it)==chapter}.minOf(::verseOf)}
 ReaderSelector("Verse",rows.map{verseOf(it.key).toString()},verse.toString()){verse=it.toInt()}
 }
 Text("$book $chapter:$verse",style=MaterialTheme.typography.titleLarge)
 if(book!="Psalm") Text("Partial chapter preview",style=MaterialTheme.typography.labelSmall)
 LazyColumn(state=state,modifier=Modifier.weight(1f).fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(8.dp)){
 itemsIndexed(rows,key={_,entry->entry.key}){_,entry->
 val active=verseOf(entry.key)==verse
 Row(Modifier.fillMaxWidth().background(if(active) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,RoundedCornerShape(12.dp)).padding(12.dp),horizontalArrangement=Arrangement.spacedBy(12.dp)){
 Text(verseOf(entry.key).toString(),color=if(active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary)
 Text(entry.value,modifier=Modifier.weight(1f),fontFamily=FontFamily.Serif,style=MaterialTheme.typography.titleLarge,color=if(active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface)
 }
 }
 }
 }
}
