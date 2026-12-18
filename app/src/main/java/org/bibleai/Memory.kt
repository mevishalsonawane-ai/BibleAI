package org.bibleai

import android.content.SharedPreferences
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/**
 * Memory verses with a Leitner schedule: a verse you recall moves up a box and comes back
 * after 1, 2, 4, 8, then 16 days; a verse you miss returns to box 1 and comes back tomorrow.
 */
data class MemoryCard(val edition: String, val ref: String, val box: Int = 1, val due: Long, val reviews: Int = 0)

const val MEMORY = "memory-v1"
private val intervals = listOf(1L, 2L, 4L, 8L, 16L)
const val MASTERED_BOX = 5

fun review(card: MemoryCard, knewIt: Boolean, today: Long): MemoryCard {
    val box = if (knewIt) (card.box + 1).coerceAtMost(MASTERED_BOX) else 1
    return card.copy(box = box, due = today + intervals[box - 1], reviews = card.reviews + 1)
}

/** Due cards whose Bible is installed, in review order. */
fun reviewable(due: List<MemoryCard>, installed: Set<String>) = due.filter { it.edition in installed }

/**
 * How many verses Today offers for review: the ones the memory screen will really show, so a verse whose Bible was
 * removed is not counted. While the Bibles are still loading ([installed] empty) every due verse counts.
 */
fun reviewCount(cards: List<MemoryCard>, today: Long, installed: Set<String>): Int =
    dueCards(cards, today).let { due -> if (installed.isEmpty()) due else reviewable(due, installed) }.size

fun dueCards(cards: List<MemoryCard>, today: Long) = cards.filter { it.due <= today }.sortedWith(compareBy({ it.due }, { it.box }))

/** "For God so loved" → "F___ G__ s_ l____": a hint that keeps the shape of every word. */
fun firstLetters(text: String): String = Regex("[\\p{L}\\p{M}\\p{N}]+").replace(text) { m ->
    val w = m.value
    val first = w.codePointAt(0)
    var end = Character.charCount(first)
    // Keep combining marks attached to the first letter so Indic syllables stay legible.
    while (end < w.length && Character.getType(w[end]).let { it == Character.NON_SPACING_MARK.toInt() || it == Character.COMBINING_SPACING_MARK.toInt() }) end++
    w.substring(0, end) + "_".repeat((w.length - end).coerceAtMost(8))
}

fun encodeCards(cards: List<MemoryCard>) = JSONArray().apply {
    cards.forEach { put(JSONObject().put("e", it.edition).put("r", it.ref).put("b", it.box).put("d", it.due).put("n", it.reviews)) }
}.toString()

fun decodeCards(json: String?): List<MemoryCard> {
    if (json.isNullOrBlank()) return emptyList()
    val a = JSONArray(json)
    return (0 until a.length()).map { a.getJSONObject(it).let { o -> MemoryCard(o.getString("e"), o.getString("r"), o.getInt("b"), o.getLong("d"), o.optInt("n")) } }
}

fun addMemoryCard(prefs: SharedPreferences, edition: String, ref: String) {
    val cards = decodeCards(prefs.getString(MEMORY, null))
    if (cards.any { it.edition == edition && it.ref == ref }) return
    prefs.edit().putString(MEMORY, encodeCards(cards + MemoryCard(edition, ref, 1, LocalDate.now().toEpochDay()))).apply()
}

@Composable
fun MemoryVerses(prefs: SharedPreferences, store: ScriptureStore, editions: List<Edition>, dataVersion: Int, show: String = "") {
    val today = LocalDate.now().toEpochDay()
    val offerUndo = LocalUndo.current
    var cards by remember(dataVersion) { mutableStateOf(decodeCards(prefs.getString(MEMORY, null))) }
    fun save(next: List<MemoryCard>) { cards = next; prefs.edit().putString(MEMORY, encodeCards(next)).apply() }
    val byId = editions.associateBy { it.id }
    // A verse whose Bible is no longer installed must not block the rest of the queue.
    val due = reviewable(dueCards(cards, today), byId.keys)
    var revealed by rememberSaveable { mutableIntStateOf(0) } // 0 hidden, 1 first letters, 2 full text
    var game by rememberSaveable { mutableIntStateOf(when (show) { "fill" -> 1; "order" -> 2; "letters", "letters-type" -> 3; else -> 0 }) } // 0 recall, 1 fill in, 2 word order, 3 first letters

    if (cards.isEmpty()) {
        EmptyState(t("No memory verses yet"), t("In the Bible, tap a verse and choose Learn by heart. Divine Harmony brings it back for review just before you would forget it."))
        return
    }
    Text(t("{0} to review today · {1} of {2} learned", due.size, cards.count { it.box >= MASTERED_BOX }, cards.size),
        style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 12.dp))

    val card = due.firstOrNull()
    val ed = card?.let { byId[it.edition] }
    if (card != null && ed != null) {
        val book = card.ref.substringBefore(" "); val chapter = card.ref.substringAfter(" ").substringBefore(":").toIntOrNull() ?: 1
        val verse = scriptureResult(ed.id, card.ref) { store.chapter(ed, book, chapter).filter { overlaps(it.verse, card.ref.substringAfter(":")) } }
        val text = verse?.getOrNull()?.joinToString(" ") { it.text }.orEmpty()
        val heading = "${ed.books[book]?.first} ${card.ref.substringAfter(" ")}"
        // Practice: say it from memory, fill in missing words, or put the words in order.
        // Four ways to practise: chips that scroll, so long Hindi and Marathi labels are never cut off.
        // Choosing First letters opens the keyboard at once; opening the screen on it does not.
        var chosen by remember { mutableStateOf(show == "letters-type") }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(t("Recall"), t("Fill in"), t("Word order"), t("First letters")).forEachIndexed { i, label ->
                FilterChip(selected = game == i, onClick = { game = i; chosen = true }, label = { Text(label) })
            }
        }
        val knew: () -> Unit = { save(cards.map { if (it == card) review(it, true, today) else it }); revealed = 0 }
        val missed: () -> Unit = { save(cards.map { if (it == card) review(it, false, today) else it }); revealed = 0 }
        // A game finished without a mistake counts as "I knew it"; after mistakes the reader decides.
        val decide: @Composable (Int) -> Unit = { mistakes ->
            if (gameCountsAsKnown(mistakes)) Column(Modifier.padding(top = 10.dp)) {
                Text(t("Counted as known for your review schedule."), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(onClick = knew, modifier = Modifier.padding(top = 8.dp)) { Text(t("Next verse")) }
            } else Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 10.dp)) {
                Button(onClick = knew) { Text(t("I knew it")) }
                TextButton(onClick = missed) { Text(t("Not yet")) }
            }
        }
        val seed = card.ref.hashCode() * 31 + card.reviews
        when {
            game == 1 && text.isNotBlank() -> ClozeGame(text, ed.languageTag, seed, { MemoryHero(heading, it, ed.languageTag, true) }, decide)
            game == 2 && text.isNotBlank() -> WordOrderGame(text, ed.languageTag, seed, { MemoryHero(heading, it, ed.languageTag, true) }, decide)
            game == 3 && text.isNotBlank() -> FirstLetterGame(text, ed.languageTag, chosen, { MemoryHero(heading, it, ed.languageTag, true) }, decide)
            else -> {
                MemoryHero(heading, when (revealed) { 0 -> t("Say the verse from memory."); 1 -> firstLetters(text); else -> text }, ed.languageTag, revealed > 0)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 14.dp)) {
                    if (revealed < 2) OutlinedButton(onClick = { revealed++ }) { Text(if (revealed == 0) t("Give me a hint") else t("Show the verse")) }
                    Button(onClick = knew) { Text(t("I knew it")) }
                    if (revealed > 0) TextButton(onClick = missed) { Text(t("Not yet")) }
                }
            }
        }
    } else EmptyState(t("All reviewed for today"), t("Come back tomorrow. Verses return just before you are likely to forget them."))

    SectionTitle(t("Your verses"))
    cards.sortedWith(compareBy({ it.due }, { it.ref })).forEach { c ->
        val e = byId[c.edition]
        NavRow("${e?.books?.get(c.ref.substringBefore(" "))?.first ?: c.ref.substringBefore(" ")} ${c.ref.substringAfter(" ")}",
            (if (c.box >= MASTERED_BOX) t("Learned") else t("Step {0} of {1}", c.box, MASTERED_BOX)) + " · " +
                (if (c.due <= today) t("due today") else if (c.due - today == 1L) t("next tomorrow") else t("next in {0} days", c.due - today)),
            titleStyle = MaterialTheme.typography.titleMedium.copy(fontFamily = contentFont(e?.languageTag)),
            trailing = { TextButton(onClick = {
                val index = cards.indexOf(c)
                save(cards - c)
                offerUndo(t("Memory verse removed")) {
                    prefs.edit().putString(MEMORY, encodeCards(restoreAtBy(decodeCards(prefs.getString(MEMORY, null)), c, index) { it.edition + "|" + it.ref })).apply()
                }
            }) { Text(t("Remove")) } }) {}
    }
}

/** The verse card: reference in lamp brass, then the prompt or the verse. */
@Composable
private fun MemoryHero(heading: String, body: String, languageTag: String, scripture: Boolean) {
    Surface(color = LocalHarmony.current.hero, contentColor = LocalHarmony.current.onHero, shape = MaterialTheme.shapes.extraLarge, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.height(IntrinsicSize.Min).padding(22.dp)) {
            LampBar(width = 4.dp)
            Column(Modifier.padding(start = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(heading, style = MaterialTheme.typography.headlineSmall, fontFamily = contentFont(languageTag), color = LocalHarmony.current.lamp)
                Text(body, style = if (scripture) readingStyle(languageTag, 20) else MaterialTheme.typography.bodyLarge)
            }
        }
    }
}
