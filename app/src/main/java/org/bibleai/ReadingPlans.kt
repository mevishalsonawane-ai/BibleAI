package org.bibleai

import android.content.SharedPreferences
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** A plan is a list of days; each day is one or more chapters ("PSA 23"). */
data class ReadingPlan(val id: String, val title: String, val days: List<List<String>>, val short: String = title, val detail: String = "") {
    val chapters: List<String> get() = days.flatten()
    fun dayDone(index: Int, done: Set<String>) = days[index].all { it in done }
    fun daysDone(done: Set<String>) = days.indices.count { dayDone(it, done) }
    fun nextDay(done: Set<String>) = days.indices.firstOrNull { !dayDone(it, done) }
}

private fun single(vararg refs: String) = refs.map { listOf(it) }

val readingPlans = listOf(
    ReadingPlan("peace", "Seven days of peace", single("PSA 23", "MAT 6", "PHP 4", "PSA 46", "JHN 14", "ISA 40", "ROM 8"), "Peace", "One chapter a day"),
    ReadingPlan("prayer", "A week of prayer", single("MAT 6", "PSA 51", "LUK 11", "PSA 63", "JHN 17", "PSA 103", "1TH 5"), "Prayer", "One chapter a day"),
    ReadingPlan("jesus", "Walk through Mark", (1..16).map { listOf("MRK $it") }, "Mark", "16 days"),
    ReadingPlan("gospels", "The four Gospels in 40 days", spread(chaptersOf(protestantCanon.filter { it.first in setOf("MAT", "MRK", "LUK", "JHN") }), 40), "Gospels", "About 2 chapters a day"),
    ReadingPlan("psalms", "Psalms in a month", spread(chaptersOf(protestantCanon.filter { it.first == "PSA" }), 30), "Psalms", "5 psalms a day"),
    ReadingPlan("proverbs", "Proverbs in a month", (1..31).map { listOf("PRO $it") }, "Proverbs", "One chapter a day"),
    ReadingPlan("nt90", "New Testament in 90 days", spread(chaptersOf(protestantCanon.drop(newTestamentStart)), 90), "New Testament", "About 3 chapters a day"),
    ReadingPlan("year", "The whole Bible in a year", spread(chaptersOf(protestantCanon), 365), "Whole Bible", "About 3 chapters a day"),
)

const val ACTIVE_PLAN = "active-reading-plan"
fun planProgressKey(planId: String) = "plan-completed-$planId"

/** The day (epoch day) a plan's Day 1 was read, or would have been: kept so the plan knows which day is today's. */
fun planStartKey(planId: String) = "plan-started-$planId"

/** A start that makes the day at index [next] today's reading. Progress made before start dates existed is taken as on schedule. */
fun caughtUpStart(next: Int, today: Long): Long = today - next

/** How many days' readings before today are still unread: 0 when today's reading (or a later one) is next. */
fun planDaysBehind(start: Long, next: Int, today: Long): Int = (today - start - next).coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()

/** Catching up is offered from two days behind: one day behind is usually just yesterday's reading done late. */
fun offerCatchUp(behind: Int): Boolean = behind >= 2

/** "You are 3 days behind": a whole phrase, so Hindi and Marathi can word it their own way. */
fun behindLabel(behind: Int): String = if (behind == 1) t("You are 1 day behind this plan.") else t("You are {0} days behind this plan.", behind)

/**
 * Days behind for Today's plan row, read from the start that Plans saves (0 when none is saved yet), and only
 * when Plans would offer to catch up, so the two screens never disagree.
 */
fun todayPlanBehind(start: Long?, next: Int?, today: Long): Int =
    if (start == null || next == null) 0 else planDaysBehind(start, next, today).takeIf(::offerCatchUp) ?: 0

/** Today's second line when a plan is behind; only ever shown from two days, so always plural. */
fun todayBehindLabel(behind: Int): String = t("{0} days behind. Open the plan to catch up.", behind)

/** The plan and the index of the day to read next, or null when the plan is unknown or already finished. */
fun nextPlanReading(planId: String?, done: Set<String>): Pair<ReadingPlan, Int>? {
    val plan = readingPlans.firstOrNull { it.id == planId } ?: return null
    return plan.nextDay(done)?.let { plan to it }
}

fun dayLabel(day: List<String>, edition: Edition): String {
    val first = day.first(); val last = day.last()
    val book = first.substringBefore(" ")
    val name = edition.books[book]?.first ?: book
    return when {
        day.size == 1 -> "$name ${first.substringAfter(" ")}"
        last.substringBefore(" ") == book -> "$name ${first.substringAfter(" ")}–${last.substringAfter(" ")}"
        else -> "$name ${first.substringAfter(" ")} – ${edition.books[last.substringBefore(" ")]?.first ?: last.substringBefore(" ")} ${last.substringAfter(" ")}"
    }
}

@Composable
fun ReadingPlans(prefs: SharedPreferences, edition: Edition, dataVersion: Int = 0, open: (String) -> Unit) {
    var active by rememberSaveable(dataVersion) { mutableStateOf(prefs.getString(ACTIVE_PLAN, "peace")) }
    val plan = readingPlans.firstOrNull { it.id == active } ?: readingPlans.first()
    val key = planProgressKey(plan.id)
    // Keyed on dataVersion too, so restoring a copy shows the restored progress.
    var done by remember(key, dataVersion) { mutableStateOf(prefs.getStringSet(key, emptySet()).orEmpty().intersect(plan.chapters.toSet())) }
    var showAll by rememberSaveable(plan.id) { mutableStateOf(false) }
    val chips = androidx.compose.foundation.lazy.rememberLazyListState(initialFirstVisibleItemIndex = (readingPlans.indexOf(plan) - 1).coerceAtLeast(0))
    androidx.compose.foundation.lazy.LazyRow(state = chips, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(readingPlans.size) { i ->
            val p = readingPlans[i]
            FilterChip(p.id == plan.id, { active = p.id; prefs.edit().putString(ACTIVE_PLAN, p.id).apply() }, label = { Text(t(p.short)) })
        }
    }
    Text(t(plan.title), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 16.dp))
    val daysDone = plan.daysDone(done)
    Text(t("{0} · {1} of {2} days read", t(plan.detail), daysDone, plan.days.size), color = MaterialTheme.colorScheme.onSurfaceVariant)
    LinearProgressIndicator(progress = { daysDone / plan.days.size.toFloat() }, Modifier.fillMaxWidth().padding(vertical = 12.dp),
        color = LocalHarmony.current.lamp, trackColor = MaterialTheme.colorScheme.surfaceVariant)
    val next = plan.nextDay(done)
    // Which day is today's: from the plan's start, written the first time the plan is seen (as on schedule).
    val today = java.time.LocalDate.now().toEpochDay()
    val startKey = planStartKey(plan.id)
    var start by remember(startKey, dataVersion) {
        mutableStateOf(runCatching { if (prefs.contains(startKey)) prefs.getLong(startKey, 0L) else null }.getOrNull())
    }
    LaunchedEffect(startKey, start, next) {
        if (start == null && next != null) caughtUpStart(next, today).let { start = it; prefs.edit().putLong(startKey, it).apply() }
    }
    val behind = if (next == null) 0 else start?.let { planDaysBehind(it, next, today) } ?: 0
    if (next != null && offerCatchUp(behind)) {
        val offerUndo = LocalUndo.current
        Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(behindLabel(behind), style = MaterialTheme.typography.titleMedium)
                Text(t("Move the plan on so the next unread day is today's reading. Days you have ticked stay ticked."),
                    style = MaterialTheme.typography.bodyMedium)
                Button(onClick = {
                    val before = start
                    caughtUpStart(next, today).let { start = it; prefs.edit().putLong(startKey, it).apply() }
                    offerUndo(t("Plan moved to today")) { before?.let { prefs.edit().putLong(startKey, it).apply() } }
                }) { Text(t("Make day {0} today's reading", next + 1)) }
            }
        }
    }
    val window = if (showAll || plan.days.size <= 31) plan.days.indices else {
        val first = ((next ?: plan.days.lastIndex) - 2).coerceAtLeast(0)
        first until (first + 10).coerceAtMost(plan.days.size)
    }
    window.forEach { index ->
        val day = plan.days[index]
        val dayDone = plan.dayDone(index, done)
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), verticalAlignment=Alignment.CenterVertically) {
            if (index == next) LampBar() else Spacer(Modifier.width(3.dp))
            NavRow(dayLabel(day, edition), t("Day {0}", index+1) + if (day.size > 1) t(" · {0} chapters", day.size) else "",
                modifier = Modifier.weight(1f).padding(start = 8.dp),
                titleStyle = MaterialTheme.typography.titleMedium.copy(fontFamily = contentFont(edition.languageTag)),
                trailing = {
                    Checkbox(checked = dayDone, onCheckedChange = { checked ->
                        done = if (checked) done + day else done - day.toSet()
                        prefs.edit().putStringSet(key, done).apply()
                    }, modifier = Modifier.semantics { contentDescription = t("Day {0} read", index+1) })
                }) { open("${day.first()}:1") }
        }
    }
    if (window.last < plan.days.lastIndex || showAll && plan.days.size > 31) TextButton(onClick = { showAll = !showAll }) {
        Text(if (showAll) t("Show fewer days") else t("Show all {0} days", plan.days.size))
    }
    if (next == null) Text(t("Plan complete. Choose another plan above."), modifier = Modifier.padding(top = 12.dp))
}
