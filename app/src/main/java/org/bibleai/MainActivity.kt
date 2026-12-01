package org.bibleai
import android.os.Bundle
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
class MainActivity: ComponentActivity(){
 override fun onCreate(savedInstanceState:Bundle?){ super.onCreate(savedInstanceState); setContent { BibleApp() } }
}
val verses=linkedMapOf("Psalm 23:1" to "The LORD is my shepherd; I shall not want.", "Philippians 4:13" to "I can do all things through Christ which strengtheneth me.", "Luke 1:37" to "For with God nothing shall be impossible.")
val songs=mapOf("Amazing Grace" to "Amazing grace! How sweet the sound\nThat saved a wretch like me!\nI once was lost, but now am found,\nWas blind, but now I see.", "प्रभु येशू (sample)" to "प्रभु येशू तेरा धन्यवाद\n\nPrabhu Yeshu tera dhanyavaad")
enum class Role { ADMIN, CONTRIBUTOR, MEMBER }
fun canAddMember(role:Role)=role==Role.ADMIN
fun canPublish(role:Role)=role!=Role.MEMBER
@Composable fun BibleApp(){
 var page by remember { mutableStateOf("Home") }; var previous by remember { mutableStateOf("Home") }; var query by remember { mutableStateOf("") }; var selected by remember { mutableStateOf("") }; var dark by remember { mutableStateOf(false) }; var published by remember { mutableStateOf(false) }; var role by remember { mutableStateOf(Role.ADMIN) }; var member by remember { mutableStateOf("") }; val members=remember { mutableStateListOf<String>() }; var person by remember { mutableStateOf("") }; var activity by remember { mutableStateOf("") }; val items=remember { mutableStateListOf<Pair<String,String>>() }; val daily=verses.entries.elementAt(Math.floorMod(LocalDate.now().toEpochDay(),verses.size.toLong()).toInt())
 fun open(target:String,key:String=""){previous=page;page=target;selected=key;query=""}
 MaterialTheme(colorScheme=if(dark) darkColorScheme() else lightColorScheme()) { Surface(modifier=Modifier.fillMaxSize()){ Column(Modifier.padding(20.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)){
 Text("Bible AI",style=MaterialTheme.typography.headlineLarge); if(page!="Home") TextButton(onClick={page=previous;previous="Home"}){Text("Back")}; Text(page,style=MaterialTheme.typography.headlineSmall)
 when(page){
 "Home"->{ Card { Column(Modifier.padding(20.dp)){Text("VERSE OF THE DAY");Text(daily.value,style=MaterialTheme.typography.titleLarge);TextButton(onClick={open("Scripture",daily.key)}){Text(daily.key)}} }; listOf("Bible","Songs","Church Service","Groups","AI Study","Settings").forEach { Button(onClick={open(it)},modifier=Modifier.fillMaxWidth()){Text(it)} } }
 "Bible","Songs"->{ OutlinedTextField(query,{query=it},label={Text("Search")}); val data=if(page=="Bible") verses else songs; data.filter{it.key.contains(query,true)||it.value.contains(query,true)}.forEach{(k,v)-> TextButton(onClick={open(if(page=="Bible") "Scripture" else "Lyrics",k)}){Text(k)} } }
 "Scripture"->{Text(selected);Text(verses[selected].orEmpty(),style=MaterialTheme.typography.headlineSmall);Text("KJV sample")}
 "Lyrics"->{Text(selected);Text(songs[selected].orEmpty(),style=MaterialTheme.typography.titleLarge)}
 "Church Service"->{Text("Sunday worship • local demo"); if(published||canPublish(role)){Text("Opening prayer");TextButton(onClick={open("Scripture","Psalm 23:1")}){Text("Reading: Psalm 23:1")};TextButton(onClick={open("Lyrics","Amazing Grace")}){Text("Hymn: Amazing Grace")};items.forEach{Text("${it.first} — ${it.second}")}} else Text("No published service"); if(canPublish(role)){OutlinedTextField(activity,{activity=it},label={Text("Activity")});OutlinedTextField(person,{person=it},label={Text("Assigned person")});Button(onClick={items.add(activity to person);activity="";person="";published=false},enabled=activity.isNotBlank()){Text("Add activity")};Button(onClick={published=true}){Text("Publish locally")}};Text(if(published) "Published (device only)" else "Draft")}
 "Groups"->{Text("Private group prototype • local only");Text("Preview role: $role");Role.entries.forEach{TextButton(onClick={role=it}){Text(it.name)}};members.forEach{Text(it)};if(canAddMember(role)){OutlinedTextField(member,{member=it},label={Text("Member name")});Button(onClick={members.add(member);member=""},enabled=member.isNotBlank()){Text("Add local member")}}}
 "AI Study"->{Text("Optional offline AI engine");Text("No model is bundled or automatically downloaded. Model integration is pending.")}
 "Settings"->{Row{Text("Dark theme");Switch(dark,{dark=it})};Text("Planned languages: English, Marathi, Hindi, Tamil, Telugu, Malayalam, Gujarati, Kannada")}
 }
 } } }
}
