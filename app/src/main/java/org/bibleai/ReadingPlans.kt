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

data class ReadingPlan(val id: String, val title: String, val chapters: List<String>)
val readingPlans = listOf(
    ReadingPlan("peace", "Seven days of peace", listOf("PSA 23", "MAT 6", "PHP 4", "PSA 46", "JHN 14", "ISA 40", "ROM 8")),
    ReadingPlan("jesus", "Walk through Mark", (1..16).map { "MRK $it" }),
    ReadingPlan("prayer", "A week of prayer", listOf("MAT 6", "PSA 51", "LUK 11", "PSA 63", "JHN 17", "PSA 103", "1TH 5"))
)

@Composable
fun ReadingPlans(prefs: SharedPreferences, edition: Edition, open: (String) -> Unit) {
    var active by rememberSaveable { mutableStateOf(prefs.getString("active-reading-plan","peace")) }
    val plan = readingPlans.firstOrNull { it.id == active } ?: readingPlans.first()
    val key = "plan-completed-" + plan.id
    var done by remember(key) { mutableStateOf(prefs.getStringSet(key, emptySet()).orEmpty().intersect(plan.chapters.toSet())) }
    Choice("Plan",readingPlans.map { it.title },plan.title) { index ->
        active = readingPlans[index].id
        prefs.edit().putString("active-reading-plan",active).apply()
    }
    Text("${done.size} of ${plan.chapters.size} chapters completed · ${edition.language}")
    val next = plan.chapters.firstOrNull { it !in done }
    if (next != null) Button(onClick={open("$next:1")}) { Text("Continue reading") }
    else Text("Plan complete", style=MaterialTheme.typography.titleMedium)
    plan.chapters.forEachIndexed { index, ref ->
        val title = edition.books[ref.substringBefore(" ")]?.first ?: ref.substringBefore(" ")
        Row(Modifier.fillMaxWidth(), verticalAlignment=Alignment.CenterVertically) {
            TextButton(onClick={open("$ref:1")}, modifier=Modifier.weight(1f)) { Text("Day ${index+1} · $title ${ref.substringAfter(" ")}") }
            Checkbox(checked=ref in done, onCheckedChange={ checked ->
                done = if(checked) done+ref else done-ref
                prefs.edit().putStringSet(key,done).apply()
            }, modifier=Modifier.semantics { contentDescription="Day ${index+1} completed" })
        }
    }
}
