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

data class ReadingPlan(val id: String, val title: String, val chapters: List<String>, val short: String = title)
val readingPlans = listOf(
    ReadingPlan("peace", "Seven days of peace", listOf("PSA 23", "MAT 6", "PHP 4", "PSA 46", "JHN 14", "ISA 40", "ROM 8"), "Peace"),
    ReadingPlan("jesus", "Walk through Mark", (1..16).map { "MRK $it" }, "Mark"),
    ReadingPlan("prayer", "A week of prayer", listOf("MAT 6", "PSA 51", "LUK 11", "PSA 63", "JHN 17", "PSA 103", "1TH 5"), "Prayer")
)

@Composable
fun ReadingPlans(prefs: SharedPreferences, edition: Edition, open: (String) -> Unit) {
    var active by rememberSaveable { mutableStateOf(prefs.getString("active-reading-plan","peace")) }
    val plan = readingPlans.firstOrNull { it.id == active } ?: readingPlans.first()
    val key = "plan-completed-" + plan.id
    var done by remember(key) { mutableStateOf(prefs.getStringSet(key, emptySet()).orEmpty().intersect(plan.chapters.toSet())) }
    Segments(readingPlans.map { it.short }, readingPlans.indexOf(plan)) { index ->
        active = readingPlans[index].id
        prefs.edit().putString("active-reading-plan",active).apply()
    }
    Text(plan.title, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 16.dp))
    Text("${done.size} of ${plan.chapters.size} days read", color = MaterialTheme.colorScheme.onSurfaceVariant)
    LinearProgressIndicator(progress = { done.size / plan.chapters.size.toFloat() }, Modifier.fillMaxWidth().padding(vertical = 12.dp),
        color = LocalHarmony.current.lamp, trackColor = MaterialTheme.colorScheme.surfaceVariant)
    val next = plan.chapters.firstOrNull { it !in done }
    plan.chapters.forEachIndexed { index, ref ->
        val title = edition.books[ref.substringBefore(" ")]?.first ?: ref.substringBefore(" ")
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), verticalAlignment=Alignment.CenterVertically) {
            if (ref == next) LampBar() else Spacer(Modifier.width(3.dp))
            NavRow("$title ${ref.substringAfter(" ")}", "Day ${index+1}", modifier = Modifier.weight(1f).padding(start = 8.dp),
                titleStyle = MaterialTheme.typography.titleMedium.copy(fontFamily = contentFont(edition.languageTag)),
                trailing = {
                    Checkbox(checked=ref in done, onCheckedChange={ checked ->
                        done = if(checked) done+ref else done-ref
                        prefs.edit().putStringSet(key,done).apply()
                    }, modifier=Modifier.semantics { contentDescription="Day ${index+1} read" })
                }) { open("$ref:1") }
        }
    }
    if (next == null) Text("Plan complete. Choose another plan above.", modifier = Modifier.padding(top = 12.dp))
}
