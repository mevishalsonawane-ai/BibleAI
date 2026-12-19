package org.bibleai

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Curated passages for life's situations. References only, so each opens in the reader's own language. */
data class Topic(val name: String, val group: String, val refs: List<String>)

val topics = listOf(
    Topic("Anxiety", "When I feel", listOf("PHP 4:6", "1PE 5:7", "MAT 6:34", "PSA 94:19", "JHN 14:27")),
    Topic("Fear", "When I feel", listOf("ISA 41:10", "PSA 23:4", "2TI 1:7", "PSA 27:1", "JOS 1:9")),
    Topic("Loneliness", "When I feel", listOf("DEU 31:6", "PSA 68:6", "MAT 28:20", "HEB 13:5", "PSA 27:10")),
    Topic("Grief and loss", "When I feel", listOf("MAT 5:4", "PSA 34:18", "REV 21:4", "JHN 11:25", "2CO 1:3")),
    Topic("Anger", "When I feel", listOf("JAS 1:19", "EPH 4:26", "PRO 15:1", "PSA 37:8", "PRO 29:11")),
    Topic("Tired", "When I feel", listOf("MAT 11:28", "ISA 40:31", "PSA 4:8", "PSA 127:2", "PSA 23:2")),
    Topic("Suffering", "When I feel", listOf("ROM 8:18", "JAS 1:2", "1PE 5:10", "ROM 5:3", "2CO 4:17")),
    Topic("Joy", "When I feel", listOf("NEH 8:10", "PSA 16:11", "JHN 15:11", "ROM 15:13", "PHP 4:4")),
    Topic("Thankful", "When I feel", listOf("1TH 5:18", "PSA 100:4", "PSA 107:1", "COL 3:17", "PSA 9:1")),

    Topic("Exams and studies", "Life", listOf("PRO 2:6", "JAS 1:5", "COL 3:23", "DAN 1:17", "PRO 16:3")),
    Topic("Work", "Life", listOf("COL 3:23", "PRO 16:3", "ECC 9:10", "PRO 14:23", "PSA 90:17")),
    Topic("Money", "Life", listOf("MAT 6:24", "HEB 13:5", "1TI 6:10", "PRO 3:9", "MAL 3:10")),
    Topic("Marriage", "Life", listOf("GEN 2:24", "EPH 5:25", "1CO 13:7", "MRK 10:9", "COL 3:14")),
    Topic("Family and children", "Life", listOf("PRO 22:6", "EPH 6:1", "EPH 6:4", "PSA 127:3", "DEU 6:7")),
    Topic("Friendship", "Life", listOf("PRO 17:17", "PRO 18:24", "JHN 15:13", "ECC 4:9", "PRO 27:17")),
    Topic("Healing", "Life", listOf("JER 17:14", "PSA 147:3", "JAS 5:14", "ISA 53:5", "3JN 1:2")),
    Topic("Decisions", "Life", listOf("PRO 3:5", "PSA 32:8", "JAS 1:5", "ISA 30:21", "PSA 119:105")),
    Topic("Protection", "Life", listOf("PSA 91:1", "PSA 121:7", "2TH 3:3", "PRO 18:10", "PSA 46:1")),
    Topic("Temptation", "Life", listOf("1CO 10:13", "JAS 4:7", "MAT 26:41", "HEB 4:15", "JAS 1:12")),
    Topic("Purpose", "Life", listOf("JER 29:11", "EPH 2:10", "ROM 8:28", "PRO 19:21", "PHP 1:6")),

    Topic("Salvation", "Faith", listOf("JHN 3:16", "ROM 10:9", "EPH 2:8", "ACT 4:12", "ROM 6:23")),
    Topic("Faith", "Faith", listOf("HEB 11:1", "HEB 11:6", "ROM 10:17", "MRK 11:22", "2CO 5:7")),
    Topic("Hope", "Faith", listOf("ROM 15:13", "JER 29:11", "LAM 3:22", "ROM 5:5", "HEB 6:19")),
    Topic("Love", "Faith", listOf("1CO 13:4", "1JN 4:8", "JHN 15:13", "ROM 5:8", "1JN 4:19")),
    Topic("Forgiveness", "Faith", listOf("1JN 1:9", "EPH 4:32", "COL 3:13", "MAT 6:14", "PSA 103:12")),
    Topic("Peace", "Faith", listOf("JHN 14:27", "ISA 26:3", "PHP 4:7", "ROM 5:1", "COL 3:15")),
    Topic("Prayer", "Faith", listOf("MAT 6:9", "1TH 5:17", "PHP 4:6", "JER 33:3", "MAT 7:7")),
    Topic("The Holy Spirit", "Faith", listOf("ACT 1:8", "GAL 5:22", "JHN 14:26", "ROM 8:26", "1CO 6:19")),
    Topic("Strength", "Faith", listOf("ISA 40:31", "PHP 4:13", "PSA 46:1", "2CO 12:9", "PSA 28:7")),
    Topic("Courage", "Faith", listOf("JOS 1:9", "DEU 31:6", "PSA 31:24", "1CO 16:13", "ISA 41:13")),
    Topic("Patience", "Faith", listOf("ROM 12:12", "GAL 6:9", "PSA 27:14", "JAS 1:3", "PSA 37:7")),
    Topic("Humility", "Faith", listOf("PHP 2:3", "JAS 4:10", "MIC 6:8", "1PE 5:6", "PRO 11:2")),
    Topic("Obedience", "Faith", listOf("JHN 14:15", "JAS 1:22", "DEU 5:33", "1SA 15:22", "LUK 11:28")),
    Topic("Serving others", "Faith", listOf("MRK 10:45", "GAL 5:13", "1PE 4:10", "MAT 25:40", "HEB 6:10")),
    Topic("Generosity", "Faith", listOf("2CO 9:7", "ACT 20:35", "PRO 11:25", "LUK 6:38", "PRO 19:17")),
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TopicBrowser(store: ScriptureStore, edition: Edition, read: (Passage, Edition) -> Unit) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    topics.groupBy { it.group }.forEach { (group, list) ->
        Text(t(group), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            list.forEach { topicItem -> AssistChip(onClick = { open = topicItem.name }, label = { Text(t(topicItem.name)) }) }
        }
    }
    val topic = topics.firstOrNull { it.name == open } ?: return
    Sheet(t(topic.name), { open = null }) {
        topic.refs.forEach { ref ->
            val book = ref.substringBefore(" "); val chapter = ref.substringAfter(" ").substringBefore(":").toInt()
            val rows = scriptureResult(edition.id, ref) { store.chapter(edition, book, chapter).filter { overlaps(it.verse, ref.substringAfter(":")) } }
            val passage = rows?.getOrNull()?.firstOrNull()
            Surface(onClick = { passage?.let { open = null; read(it, edition) } }, color = androidx.compose.ui.graphics.Color.Transparent, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(vertical = 10.dp)) {
                    Text("${edition.books[book]?.first ?: book} ${ref.substringAfter(" ")}", style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.tertiary, fontFamily = contentFont(edition.languageTag))
                    Text(rows?.getOrNull()?.joinToString(" ") { it.text } ?: " ", style = readingStyle(edition.languageTag, 17))
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}
