package org.bibleai

import android.content.Intent
import android.content.SharedPreferences
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Church
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.VolunteerActivism
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun TodayScreen(prefs: SharedPreferences, store: ScriptureStore, edition: Edition?, dataVersion: Int, show: String,
                openReference: (String, String) -> Unit, openRoute: (String) -> Unit) {
    val context = LocalContext.current
    val today = LocalDate.now()
    val ref = dailyReference(today.toEpochDay())
    val daily = scriptureResult(edition?.id, ref) {
        edition?.let { ed -> store.chapter(ed, ref.substringBefore(" "), ref.substringAfter(" ").substringBefore(":").toInt())
            .firstOrNull { overlaps(it.verse, ref.substringAfter(":")) } }
    }
    val verse = daily?.getOrNull()
    val extras = LocalHarmony.current
    var sharingCard by remember { mutableStateOf(show == "card") }

    // The one bold moment: today's verse, set large in the reader's own script, with the lamp beside it.
    Surface(color = extras.hero, contentColor = extras.onHero, shape = MaterialTheme.shapes.extraLarge,
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Row(Modifier.height(IntrinsicSize.Min).padding(start = 22.dp, end = 20.dp, top = 24.dp, bottom = 12.dp)) {
            LampBar(width = 4.dp)
            Column(Modifier.padding(start = 18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(today.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)), style = MaterialTheme.typography.labelLarge,
                    color = extras.onHero.copy(alpha = 0.72f))
                Text(verse?.text ?: if (daily?.isFailure == true) "Today’s verse could not be opened." else " ",
                    style = readingStyle(edition?.languageTag, 24))
                if (verse != null && edition != null) {
                    Text("${edition.books[verse.book]?.first} ${verse.chapter}:${verse.verse}", style = MaterialTheme.typography.titleMedium,
                        fontFamily = contentFont(edition.languageTag), color = extras.lamp)
                    val marksKey = "marks-${edition.id}"
                    var marked by remember(verse.key, dataVersion) { mutableStateOf(verse.key in prefs.getStringSet(marksKey, emptySet()).orEmpty()) }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { openReference(verse.key, edition.id) },
                            colors = ButtonDefaults.textButtonColors(contentColor = extras.onHero)) { Text("Read the chapter") }
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = {
                            val marks = prefs.getStringSet(marksKey, emptySet()).orEmpty()
                            marked = !marked
                            prefs.edit().putStringSet(marksKey, if (marked) marks + verse.key else marks - verse.key).apply()
                        }) { Icon(if (marked) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder, if (marked) "Remove bookmark" else "Bookmark") }
                        IconButton(onClick = { sharingCard = true }) { Icon(Icons.Outlined.Share, "Share verse as an image") }
                    }
                }
            }
        }
    }

    if (sharingCard && verse != null && edition != null) VerseCardSheet(verse.text,
        "${edition.books[verse.book]?.first} ${verse.chapter}:${verse.verse}", edition.title, edition.languageTag) { sharingCard = false }

    val streak = remember(dataVersion) { readingStreak(prefs.getStringSet("read-days", emptySet()).orEmpty(), today) }
    if (streak > 0) Row(Modifier.padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.LocalFireDepartment, null, tint = extras.lamp)
        Spacer(Modifier.width(8.dp))
        Text(if (streak == 1) "You read today. Come back tomorrow to start a streak." else "$streak days of reading in a row",
            style = MaterialTheme.typography.titleMedium)
    }

    val church = remember { ChurchClient(context) }
    val now = remember { System.currentTimeMillis() }
    var news by remember { mutableStateOf(churchHighlight(church.cachedPosts(), now)) }
    LaunchedEffect(Unit) {
        if (church.signedIn && church.cachedGroup > 0) runCatching { church.posts(church.cachedGroup) }.onSuccess { news = churchHighlight(it, now) }
    }
    news?.let { post ->
        SectionTitle("From your church")
        val event = if (post.kind == "event") decodeEvent(post.body) else null
        NavRow(post.title, if (event != null) java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT)
            .format(java.util.Date(event.startsAt)) + (if (event.place.isNotBlank()) " · ${event.place}" else "") else post.body.take(120),
            if (event != null) Icons.Outlined.Event else Icons.Outlined.Campaign) { openRoute(Route.CHURCH) }
    }

    SectionTitle("Pick up where you left off")
    val last = remember(edition?.id, dataVersion) { edition?.let { prefs.getString("position-${it.id}", null) } }
    val lastName = last?.let { edition?.books?.get(it.substringBefore(" "))?.first }
    NavRow(if (lastName != null) "$lastName ${last.substringAfter(" ").substringBefore(":")}" else "Genesis 1",
        if (lastName != null) "Continue reading in ${edition?.language}" else "Start reading in ${edition?.language ?: "your language"}",
        Icons.Outlined.History, titleStyle = MaterialTheme.typography.titleMedium.copy(fontFamily = contentFont(edition?.languageTag))) {
        if (edition != null) openReference(last ?: "GEN 1:1", edition.id)
    }

    val plan = remember(dataVersion) { readingPlans.firstOrNull { it.id == prefs.getString("active-reading-plan", "peace") } ?: readingPlans.first() }
    val doneSet = remember(plan.id, dataVersion) { prefs.getStringSet("plan-completed-${plan.id}", emptySet()).orEmpty() }
    val done = plan.daysDone(doneSet)
    val next = plan.nextDay(doneSet)
    NavRow(plan.title, if (next == null) "Plan complete" else "Day ${next + 1}: ${edition?.let { dayLabel(plan.days[next], it) } ?: ""}",
        Icons.Outlined.Checklist, trailing = {
            CircularProgressIndicator(progress = { done / plan.days.size.toFloat() }, Modifier.size(28.dp), strokeWidth = 3.dp,
                color = extras.lamp, trackColor = MaterialTheme.colorScheme.surfaceVariant)
        }) { openRoute(Route.PLANS) }

    val published = remember(dataVersion) { prefs.getString("service-published", null) }
    NavRow(if (published != null) "Today’s order of service" else "Plan a service",
        if (published != null) "Follow along step by step" else "Readings, songs and who leads each part",
        Icons.Outlined.Church) { openRoute(Route.CHURCH) }
    val memory = remember(dataVersion) { decodeCards(prefs.getString(MEMORY, null)) }
    val dueNow = dueCards(memory, today.toEpochDay()).size
    NavRow("Memory verses", when { memory.isEmpty() -> "Learn verses by heart with short daily reviews"
        dueNow > 0 -> "$dueNow ${if (dueNow == 1) "verse" else "verses"} to review today"; else -> "All reviewed for today" },
        Icons.Outlined.Psychology, trailing = if (dueNow > 0) ({ Badge(containerColor = extras.lamp) { Text("$dueNow") } }) else null) { openRoute(Route.MEMORY) }
    val praying = remember(dataVersion) { decodePrayers(prefs.getString(PRAYERS, null)).count { !it.isAnswered } }
    NavRow("Prayer journal", if (praying == 0) "Keep a list of prayers and see how they are answered" else "$praying ${if (praying == 1) "request" else "requests"} on your list",
        Icons.Outlined.VolunteerActivism) { openRoute(Route.PRAYER) }
    NavRow("My notes", "Notes, highlights and bookmarks in every Bible", Icons.Outlined.EditNote) { openRoute(Route.NOTES) }
    NavRow("Open the Bible", "${edition?.language ?: ""} ${edition?.title ?: ""}".trim(), Icons.AutoMirrored.Outlined.MenuBook) { openRoute(Route.BIBLE) }
}
