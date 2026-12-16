package org.bibleai

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.random.Random

/*
 * Memory verse games: "Fill in" blanks out a few words and offers choices for each blank;
 * "Word order" shuffles the verse into tiles to tap back in order. Both are practice: the
 * reader still decides "I knew it" or "Not yet" for the review schedule.
 */

private fun isWordChar(c: Char) = c.isLetterOrDigit() ||
    Character.getType(c).let { it == Character.NON_SPACING_MARK.toInt() || it == Character.COMBINING_SPACING_MARK.toInt() }

/** The verse split at spaces; punctuation stays attached to its word. */
fun verseWords(text: String): List<String> = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }

/** A word without the punctuation around it ("loved," → "loved", "है।" → "है"). Indic vowel signs are kept. */
fun bareWord(word: String): String = word.dropWhile { !isWordChar(it) }.dropLastWhile { !isWordChar(it) }

/** How two words are compared: bare and ignoring case. */
fun wordKey(word: String): String = bareWord(word).lowercase()

/** How many words to blank out: about one in six, from one to four. */
fun clozeCount(words: Int): Int = (words / 6).coerceIn(1, 4)

/** Indices of the words to blank out, in reading order. Prefers words of three letters or more; the same seed gives the same blanks. */
fun clozeBlanks(words: List<String>, seed: Int, count: Int = clozeCount(words.size)): List<Int> {
    val real = words.indices.filter { wordKey(words[it]).isNotEmpty() }
    val longer = real.filter { wordKey(words[it]).length >= 3 }
    val pool = if (longer.size >= count) longer else real
    return pool.shuffled(Random(seed)).take(count).sorted()
}

/** Up to [size] choices for the blank at [answer]: the right word and other words of the verse, each once, shuffled. */
fun clozeOptions(words: List<String>, answer: Int, seed: Int, size: Int = 4): List<String> {
    val correct = wordKey(words[answer])
    val others = words.filter { wordKey(it).isNotEmpty() && wordKey(it) != correct }.map(::bareWord)
        .distinctBy { it.lowercase() }.shuffled(Random(seed)).take(size - 1)
    return (others + bareWord(words[answer])).shuffled(Random(seed + answer))
}

/** The verse with the blanks from [solved] onwards hidden; punctuation after a hidden word stays visible. */
fun clozeText(words: List<String>, blanks: List<Int>, solved: Int): String {
    val hidden = blanks.drop(solved).toSet()
    return words.mapIndexed { i, w ->
        if (i !in hidden) w else {
            val bare = bareWord(w); val at = w.indexOf(bare)
            w.substring(0, at.coerceAtLeast(0)) + "_____" + w.substring((at + bare.length).coerceAtMost(w.length))
        }
    }.joinToString(" ")
}

/** The verse as at most [max] tiles of neighbouring words, so long verses stay playable on a phone. */
fun orderTiles(words: List<String>, max: Int = 8): List<String> {
    if (words.isEmpty()) return emptyList()
    val per = (words.size + max - 1) / max
    return words.chunked(per).map { it.joinToString(" ") }
}

/** A shuffled order of the tiles (indices) that is not already the verse's order, when the tiles allow that. */
fun shuffledTiles(tiles: List<String>, seed: Int): List<Int> {
    val order = tiles.indices.toList()
    if (tiles.distinct().size < 2) return order
    val random = Random(seed)
    repeat(20) { val s = order.shuffled(random); if (s.map { tiles[it] } != tiles) return s }
    return order.reversed()
}

/** True when [tile] may come next after [placed] tiles. Repeated phrases are interchangeable, so text is compared. */
fun isNextTile(tiles: List<String>, placed: Int, tile: String): Boolean = tiles.getOrNull(placed) == tile

fun gameVerdict(mistakes: Int): String = when (mistakes) {
    0 -> t("Well done, no mistakes.")
    1 -> t("Finished with 1 mistake.")
    else -> t("Finished with {0} mistakes.", mistakes)
}

/** Fill in the missing words. [hero] shows the verse in the card; the choices appear below it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ClozeGame(text: String, languageTag: String, seed: Int, hero: @Composable (String) -> Unit, finished: @Composable () -> Unit) {
    val words = remember(text) { verseWords(text) }
    val blanks = remember(words, seed) { clozeBlanks(words, seed) }
    var solved by remember(words, seed) { mutableIntStateOf(0) }
    var mistakes by remember(words, seed) { mutableIntStateOf(0) }
    var wrong by remember(words, seed, solved) { mutableStateOf(emptySet<String>()) }
    hero(clozeText(words, blanks, solved))
    if (blanks.isEmpty()) { finished(); return }
    if (solved < blanks.size) {
        val options = remember(words, seed, solved) { clozeOptions(words, blanks[solved], seed + solved) }
        Text(t("Choose the missing word ({0} of {1})", solved + 1, blanks.size), style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(top = 14.dp, bottom = 6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { option ->
                val ruledOut = option in wrong
                OutlinedButton(enabled = !ruledOut, onClick = {
                    if (option.lowercase() == wordKey(words[blanks[solved]])) solved++ else { mistakes++; wrong = wrong + option }
                }) { Text(option, fontFamily = contentFont(languageTag)) }
            }
        }
        if (wrong.isNotEmpty()) Text(t("Not that one. Try again."), color = MaterialTheme.colorScheme.error,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    } else {
        Text(gameVerdict(mistakes), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 14.dp)
            .semantics { liveRegion = LiveRegionMode.Polite })
        finished()
    }
}

/** Put the words back in order by tapping the tiles. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WordOrderGame(text: String, languageTag: String, seed: Int, hero: @Composable (String) -> Unit, finished: @Composable () -> Unit) {
    val tiles = remember(text) { orderTiles(verseWords(text)) }
    val order = remember(tiles, seed) { shuffledTiles(tiles, seed) }
    var used by remember(tiles, seed) { mutableStateOf(emptyList<Int>()) }
    var mistakes by remember(tiles, seed) { mutableIntStateOf(0) }
    var lastWrong by remember(tiles, seed) { mutableIntStateOf(-1) }
    val placed = used.size
    hero(if (placed == 0) t("Tap the words below in the order of the verse.")
         else used.joinToString(" ") { tiles[it] } + if (placed < tiles.size) " …" else "")
    if (placed < tiles.size) {
        Text(t("Next words"), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            order.filter { it !in used }.forEach { i ->
                val miss = i == lastWrong
                OutlinedButton(onClick = {
                    if (isNextTile(tiles, placed, tiles[i])) { used = used + i; lastWrong = -1 } else { mistakes++; lastWrong = i }
                }, colors = if (miss) ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                    else ButtonDefaults.outlinedButtonColors()) { Text(tiles[i], fontFamily = contentFont(languageTag)) }
            }
        }
        if (lastWrong >= 0) Text(t("Not that one. Try again."), color = MaterialTheme.colorScheme.error,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    } else {
        Text(gameVerdict(mistakes), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 14.dp)
            .semantics { liveRegion = LiveRegionMode.Polite })
        finished()
    }
}
