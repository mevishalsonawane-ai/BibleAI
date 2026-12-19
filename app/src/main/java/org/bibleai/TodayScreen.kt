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
fun TodayScreen(prefs: SharedPreferences, store: ScriptureStore, edition: Edition?, installed: Set<String>, dataVersion: Int, show: String,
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
                Text(today.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(Ui.locale)), style = MaterialTheme.typography.labelLarge,
                    color = extras.onHero.copy(alpha = 0.72f))
                // A Bible without today's verse (a missing book or a different verse numbering) says so instead of staying blank.
                val missing = daily?.isFailure == true || (daily != null && edition != null && verse == null)
                Text(verse?.text ?: if (missing) t("Today’s verse could not be opened.") else " ",
                    style = readingStyle(edition?.languageTag, 24))
                if (verse != null && edition != null) {
                    Text("${edition.books[verse.book]?.first} ${verse.chapter}:${verse.verse}", style = MaterialTheme.typography.titleMedium,
                        fontFamily = contentFont(edition.languageTag), color = extras.lamp)
                    val marksKey = "marks-${edition.id}"
                    var marked by remember(verse.key, dataVersion) { mutableStateOf(verse.key in prefs.getStringSet(marksKey, emptySet()).orEmpty()) }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { openReference(verse.key, edition.id) },
                            colors = ButtonDefaults.textButtonColors(contentColor = extras.onHero)) { Text(t("Read the chapter")) }
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = {
                            val marks = prefs.getStringSet(marksKey, emptySet()).orEmpty()
                            marked = !marked
                            prefs.edit().putStringSet(marksKey, if (marked) marks + verse.key else marks - verse.key).apply()
                        }) { Icon(if (marked) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder, if (marked) t("Remove bookmark") else t("Bookmark")) }
                        IconButton(onClick = { sharingCard = true }) { Icon(Icons.Outlined.Share, t("Share verse as an image")) }
                    }
                }
            }
        }
    }

    if (sharingCard && verse != null && edition != null) VerseCardSheet(verse.text,
        "${edition.books[verse.book]?.first} ${verse.chapter}:${verse.verse}", edition.title, edition.languageTag) { sharingCard = false }

    val streak = remember(dataVersion, today) { streakMessage(prefs.getStringSet("read-days", emptySet()).orEmpty(), today) }
    if (streak != null) Row(Modifier.padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.LocalFireDepartment, null, tint = extras.lamp)
        Spacer(Modifier.width(8.dp))
        Text(streak, style = MaterialTheme.typography.titleMedium)
    }

    val church = remember { ChurchClient(context) }
    val now = remember { System.currentTimeMillis() }
    var news by remember { mutableStateOf(churchHighlight(church.cachedPosts(), now)) }
    LaunchedEffect(Unit) {
        if (church.signedIn && church.cachedGroup > 0 && church.newsIsStale(now)) runCatching { church.posts(church.cachedGroup) }.onSuccess { news = churchHighlight(it, now) }
    }
    news?.let { post ->
        SectionTitle(t("From your church"))
        val event = if (post.kind == "event") decodeEvent(post.body) else null
        NavRow(post.title, if (event != null) java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT, Ui.locale)
            .format(java.util.Date(event.startsAt)) + (if (event.place.isNotBlank()) " · ${event.place}" else "") else post.body.take(120),
            if (event != null) Icons.Outlined.Event else Icons.Outlined.Campaign) { openRoute(Route.CHURCH) }
    }

    SectionTitle(t("Pick up where you left off"))
    val last = remember(edition?.id, dataVersion) { edition?.let { prefs.getString("position-${it.id}", null) } }
    val lastName = last?.let { edition?.books?.get(it.substringBefore(" "))?.first }
    NavRow(if (lastName != null) "$lastName ${last.substringAfter(" ").substringBefore(":")}" else t("Genesis 1"),
        if (lastName != null) t("Continue reading in {0}", edition?.language) else t("Start reading in {0}", edition?.language ?: t("your language")),
        Icons.Outlined.History, titleStyle = MaterialTheme.typography.titleMedium.copy(fontFamily = contentFont(edition?.languageTag))) {
        if (edition != null) openReference(last ?: "GEN 1:1", edition.id)
    }

    val plan = remember(dataVersion) { readingPlans.firstOrNull { it.id == prefs.getString("active-reading-plan", "peace") } ?: readingPlans.first() }
    val doneSet = remember(plan.id, dataVersion) { prefs.getStringSet("plan-completed-${plan.id}", emptySet()).orEmpty() }
    val done = plan.daysDone(doneSet)
    val next = plan.nextDay(doneSet)
    // Behind on the plan: said here too, for readers who never open Plans (the catch-up button is there).
    val behind = remember(plan.id, dataVersion, next, today) {
        todayPlanBehind(runCatching { prefs.getLong(planStartKey(plan.id), 0L).takeIf { prefs.contains(planStartKey(plan.id)) } }.getOrNull(), next, today.toEpochDay())
    }
    val dayLine = if (next == null) t("Plan complete") else t("Day {0}: {1}", next + 1, edition?.let { dayLabel(plan.days[next], it) } ?: "")
    NavRow(t(plan.title), if (behind > 0) dayLine + "\n" + todayBehindLabel(behind) else dayLine,
        Icons.Outlined.Checklist, trailing = {
            CircularProgressIndicator(progress = { done / plan.days.size.toFloat() }, Modifier.size(28.dp), strokeWidth = 3.dp,
                color = extras.lamp, trackColor = MaterialTheme.colorScheme.surfaceVariant)
        }) { openRoute(Route.PLANS) }

    val published = remember(dataVersion) { prefs.getString("service-published", null) }
    NavRow(if (published != null) t("Today’s order of service") else t("Plan a service"),
        if (published != null) t("Follow along step by step") else t("Readings, songs and who leads each part"),
        Icons.Outlined.Church) { openRoute(Route.CHURCH) }
    val memory = remember(dataVersion) { decodeCards(prefs.getString(MEMORY, null)) }
    val dueNow = reviewCount(memory, today.toEpochDay(), installed)
    NavRow(t("Memory verses"), when { memory.isEmpty() -> t("Learn verses by heart with short daily reviews")
        dueNow > 0 -> if (dueNow == 1) t("1 verse to review today") else t("{0} verses to review today", dueNow); else -> t("All reviewed for today") },
        Icons.Outlined.Psychology, trailing = if (dueNow > 0) ({ Badge(containerColor = extras.lamp) { Text("$dueNow") } }) else null) { openRoute(Route.MEMORY) }
    val praying = remember(dataVersion) { decodePrayers(prefs.getString(PRAYERS, null)).count { !it.isAnswered } }
    NavRow(t("Prayer journal"), if (praying == 0) t("Keep a list of prayers and see how they are answered") else if (praying == 1) t("1 request on your list") else t("{0} requests on your list", praying),
        Icons.Outlined.VolunteerActivism) { openRoute(Route.PRAYER) }
    NavRow(t("My notes"), t("Notes, highlights and bookmarks in every Bible"), Icons.Outlined.EditNote) { openRoute(Route.NOTES) }
    NavRow(t("Open the Bible"), "${edition?.language ?: ""} ${edition?.title ?: ""}".trim(), Icons.AutoMirrored.Outlined.MenuBook) { openRoute(Route.BIBLE) }
}
