package org.bibleai

import android.content.SharedPreferences
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject
import java.text.DateFormat
import java.time.Instant
import java.time.ZoneId
import java.util.Date
import java.util.UUID

/** A prayer request in the journal. Stored on the phone (and in backups) as JSON under "prayers-v1". */
data class Prayer(val id: String, val title: String, val detail: String, val forWhom: String, val created: Long,
                  val answered: Long? = null, val answerNote: String = "", val prayedCount: Int = 0, val lastPrayed: Long? = null) {
    val isAnswered get() = answered != null
}

const val PRAYERS = "prayers-v1"

fun encodePrayers(list: List<Prayer>): String = JSONArray().apply {
    list.forEach { p -> put(JSONObject().put("id", p.id).put("title", p.title).put("detail", p.detail).put("for", p.forWhom)
        .put("created", p.created).put("answered", p.answered ?: JSONObject.NULL).put("answerNote", p.answerNote)
        .put("prayed", p.prayedCount).put("lastPrayed", p.lastPrayed ?: JSONObject.NULL)) }
}.toString()

/** The journal. Today reads it at every launch, so an unreadable list reads as empty and an unreadable prayer is left out. */
fun decodePrayers(json: String?): List<Prayer> {
    if (json.isNullOrBlank()) return emptyList()
    val a = runCatching { JSONArray(json) }.getOrNull() ?: return emptyList()
    return (0 until a.length()).mapNotNull { i -> runCatching {
        val o = a.getJSONObject(i)
        Prayer(o.getString("id"), o.getString("title"), o.optString("detail"), o.optString("for"), o.getLong("created"),
            if (o.isNull("answered")) null else o.getLong("answered"), o.optString("answerNote"), o.optInt("prayed"),
            if (o.isNull("lastPrayed")) null else o.getLong("lastPrayed"))
    }.getOrNull() }
}

/** True when [lastPrayed] falls on the same calendar day as [now] in [zone], so the button resets each morning. */
fun prayedToday(lastPrayed: Long?, now: Long, zone: ZoneId = ZoneId.systemDefault()): Boolean =
    lastPrayed != null && Instant.ofEpochMilli(lastPrayed).atZone(zone).toLocalDate() == Instant.ofEpochMilli(now).atZone(zone).toLocalDate()

/** [p] with the sheet's fields as typed (trimmed), so a button other than Save does not drop them. */
fun withEdits(p: Prayer, title: String, forWhom: String, detail: String, answer: String): Prayer =
    p.copy(title = title.trim(), forWhom = forWhom.trim(), detail = detail.trim(), answerNote = answer.trim())

/** Open requests first (least recently prayed for at the top), then answered ones, newest first. */
fun prayerOrder(list: List<Prayer>): List<Prayer> =
    list.filter { !it.isAnswered }.sortedWith(compareBy<Prayer> { it.lastPrayed ?: 0L }.thenBy { it.created }) +
        list.filter { it.isAnswered }.sortedByDescending { it.answered }

@Composable
fun PrayerJournal(prefs: SharedPreferences, dataVersion: Int) {
    val offerUndo = LocalUndo.current
    var prayers by remember(dataVersion) { mutableStateOf(readKeepingDamaged(prefs, PRAYERS, ::decodePrayers)) }
    fun save(next: List<Prayer>) { prayers = next; prefs.edit().putString(PRAYERS, encodePrayers(next)).apply() }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val open = prayers.count { !it.isAnswered }; val answered = prayers.size - open
    Segments(listOf(t("Praying {0}", open), t("Answered {0}", answered)), tab) { tab = it }
    val shown = prayerOrder(prayers).filter { it.isAnswered == (tab == 1) }
    if (shown.isEmpty()) EmptyState(if (tab == 0) t("Nothing on your list") else t("No answered prayers yet"),
        if (tab == 0) t("Write down what you are praying about, and for whom. Mark a request answered when it is, and keep a record of God’s faithfulness.")
        else t("When you mark a prayer answered it moves here, with a note on how it was answered."))
    val now = System.currentTimeMillis()
    shown.forEach { p ->
        val prayedToday = prayedToday(p.lastPrayed, now)
        NavRow(p.title, listOfNotNull(p.forWhom.takeIf { it.isNotBlank() }?.let { t("For {0}", it) },
            if (p.isAnswered) t("Answered {0}", DateFormat.getDateInstance(DateFormat.MEDIUM, Ui.locale).format(Date(p.answered!!)))
            else if (p.prayedCount > 0) if (p.prayedCount == 1) t("Prayed once") else t("Prayed {0} times", p.prayedCount) else t("Added {0}", DateFormat.getDateInstance(DateFormat.MEDIUM, Ui.locale).format(Date(p.created)))
        ).joinToString(" · "), trailing = if (!p.isAnswered) ({
            FilledTonalButton(enabled = !prayedToday, onClick = {
                save(prayers.map { if (it.id == p.id) it.copy(prayedCount = it.prayedCount + 1, lastPrayed = now) else it })
            }) { Text(if (prayedToday) t("Prayed") else t("I prayed")) }
        }) else null) { editing = p.id }
    }
    Button(onClick = { editing = "" }, modifier = Modifier.padding(top = 12.dp)) {
        Icon(Icons.Outlined.Add, null); Spacer(Modifier.width(6.dp)); Text(t("Add a prayer"))
    }

    editing?.let { id ->
        val existing = prayers.firstOrNull { it.id == id }
        var title by rememberSaveable(id) { mutableStateOf(existing?.title.orEmpty()) }
        var forWhom by rememberSaveable(id) { mutableStateOf(existing?.forWhom.orEmpty()) }
        var detail by rememberSaveable(id) { mutableStateOf(existing?.detail.orEmpty()) }
        var answer by rememberSaveable(id) { mutableStateOf(existing?.answerNote.orEmpty()) }
        Sheet(if (existing == null) t("Add a prayer") else t("Prayer"), { editing = null }) {
            OutlinedTextField(title, { title = it.take(120) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(t("What are you praying for?")) })
            OutlinedTextField(forWhom, { forWhom = it.take(80) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(t("For whom (optional)")) })
            OutlinedTextField(detail, { detail = it.take(2000) }, Modifier.fillMaxWidth().heightIn(min = 100.dp), label = { Text(t("Details (optional)")) })
            if (existing != null)
                OutlinedTextField(answer, { answer = it.take(2000) }, Modifier.fillMaxWidth(), label = { Text(t("How it was answered (optional)")) })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                Button(enabled = title.isNotBlank(), onClick = {
                    val updated = (existing ?: Prayer(UUID.randomUUID().toString(), "", "", "", System.currentTimeMillis()))
                        .copy(title = title.trim(), forWhom = forWhom.trim(), detail = detail.trim(), answerNote = answer.trim())
                    save(if (existing == null) prayers + updated else prayers.map { if (it.id == id) updated else it }); editing = null
                }) { Text(t("Save")) }
                // Marking answered or praying again also keeps what was just typed in the sheet.
                if (existing != null && !existing.isAnswered) OutlinedButton(enabled = title.isNotBlank(), onClick = {
                    save(prayers.map { if (it.id == id) withEdits(it, title, forWhom, detail, answer).copy(answered = System.currentTimeMillis()) else it }); editing = null
                }) { Text(t("Mark answered")) }
                if (existing?.isAnswered == true) OutlinedButton(enabled = title.isNotBlank(), onClick = {
                    save(prayers.map { if (it.id == id) withEdits(it, title, forWhom, detail, answer).copy(answered = null) else it }); editing = null
                }) { Text(t("Pray again")) }
            }
            // Deleting asks once more, and can still be undone for a few seconds afterwards.
            var confirming by remember(id) { mutableStateOf(false) }
            if (existing != null && !confirming) TextButton(onClick = { confirming = true }) { Text(t("Delete")) }
            if (existing != null && confirming) Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text(t("Delete this prayer?"), modifier = Modifier.weight(1f))
                TextButton(onClick = { confirming = false }) { Text(t("Cancel")) }
                TextButton(onClick = {
                    val index = prayers.indexOfFirst { it.id == id }
                    save(prayers.filter { it.id != id }); editing = null
                    offerUndo(t("Prayer deleted")) {
                        val current = decodePrayers(prefs.getString(PRAYERS, null))
                        prefs.edit().putString(PRAYERS, encodePrayers(restoreAtBy(current, existing, index) { it.id })).apply()
                    }
                },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) { Text(t("Delete")) }
            }
        }
    }
}
