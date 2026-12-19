package org.bibleai

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.random.Random

/*
 * Memory verse games: "Fill in" blanks out a few words and offers choices for each blank;
 * "Word order" shuffles the verse into tiles to tap back in order; "First letters" asks for the first
 * letter of each word in turn. A game finished with no mistakes counts as "I knew it"; after mistakes the
 * reader decides "I knew it" or "Not yet" for the review schedule.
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

/** The first letter of a word as the reader would type it ("Loved," → "l", "प्रेम" → "प"), or "" for a word with no letters. */
fun firstLetter(word: String): String = wordKey(word).take(1)

/** The index of the next word to type at or after [from], passing over tokens with no letters (a lone dash). */
fun nextWordToType(words: List<String>, from: Int): Int {
    var i = from
    while (i < words.size && firstLetter(words[i]).isEmpty()) i++
    return i
}

/** The viramas of the Indian scripts, which join the next consonant to the one before. */
private const val viramas = "\u094D\u09CD\u0A4D\u0ACD\u0B4D\u0BCD\u0C4D\u0CCD\u0D4D"

/** The result of typing [typed] in the first-letter game: how many words are now shown, and whether a letter was wrong. */
data class FirstLetterStep(val shown: Int, val mistake: Boolean)

/**
 * Takes the letters typed (often one, several when pasted) against the verse, from [shown] words shown so far. Spaces,
 * punctuation and vowel signs typed on their own are ignored; a wrong letter stops there and counts once. [before] is
 * the last character of the previous keystroke, so a consonant typed after a virama is not taken for a new word.
 */
fun typeFirstLetters(words: List<String>, shown: Int, typed: String, before: Char? = null): FirstLetterStep {
    var at = nextWordToType(words, shown)
    for ((i, c) in typed.withIndex()) {
        if (at >= words.size) break
        val letter = c.toString().lowercase()
        // A consonant after a virama belongs to the same letter cluster (प्र is typed as प, ्, र), so only प counts.
        val previous = if (i > 0) typed[i - 1] else before
        if (!c.isLetterOrDigit() || (previous != null && previous in viramas)) continue
        if (letter == firstLetter(words[at])) at = nextWordToType(words, at + 1) else return FirstLetterStep(at, true)
    }
    return FirstLetterStep(at, false)
}

/**
 * What a keystroke added to the first-letter field: the new characters and the one before them. The field keeps what
 * the reader typed (clearing it after every letter made keyboards restart and drop fast typing); a deletion or a
 * keyboard's correction adds nothing.
 */
fun newlyTyped(before: String, after: String): Pair<String, Char?> =
    if (after.length > before.length && after.startsWith(before)) after.substring(before.length) to before.lastOrNull() else "" to null

/** A game with no mistakes counts as knowing the verse; with mistakes the reader decides. */
fun gameCountsAsKnown(mistakes: Int): Boolean = mistakes == 0

fun gameVerdict(mistakes: Int): String = when (mistakes) {
    0 -> t("Well done, no mistakes.")
    1 -> t("Finished with 1 mistake.")
    else -> t("Finished with {0} mistakes.", mistakes)
}

/** Fill in the missing words. [hero] shows the verse in the card; the choices appear below it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ClozeGame(text: String, languageTag: String, seed: Int, hero: @Composable (String) -> Unit, finished: @Composable (Int) -> Unit) {
    val words = remember(text) { verseWords(text) }
    val blanks = remember(words, seed) { clozeBlanks(words, seed) }
    var solved by remember(words, seed) { mutableIntStateOf(0) }
    var mistakes by remember(words, seed) { mutableIntStateOf(0) }
    var wrong by remember(words, seed, solved) { mutableStateOf(emptySet<String>()) }
    hero(clozeText(words, blanks, solved))
    if (blanks.isEmpty()) { finished(0); return }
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
        finished(mistakes)
    }
}

/** Put the words back in order by tapping the tiles. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WordOrderGame(text: String, languageTag: String, seed: Int, hero: @Composable (String) -> Unit, finished: @Composable (Int) -> Unit) {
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
        finished(mistakes)
    }
}

/** Type the first letter of each word in turn; each right letter shows the word. */
@Composable
fun FirstLetterGame(text: String, languageTag: String, focus: Boolean, hero: @Composable (String) -> Unit, finished: @Composable (Int) -> Unit) {
    val words = remember(text) { verseWords(text) }
    var shown by remember(words) { mutableIntStateOf(nextWordToType(words, 0)) }
    var mistakes by remember(words) { mutableIntStateOf(0) }
    var missed by remember(words) { mutableStateOf(false) }
    var input by remember(words) { mutableStateOf("") }
    // When the reader picks this game (and for each next verse after that), the field takes focus so they can type at once.
    val field = remember { FocusRequester() }
    LaunchedEffect(words, focus) { if (focus) runCatching { field.requestFocus() } }
    hero(if (shown == 0) t("Type the first letter of each word of the verse.")
         else words.take(shown).joinToString(" ") + if (shown < words.size) " …" else "")
    if (shown < words.size) {
        // Each letter is taken as it is typed; the field keeps the letters so far (the last few are enough to see).
        OutlinedTextField(input, { typed ->
            val (added, before) = newlyTyped(input, typed)
            input = typed.takeLast(40)
            if (added.isNotEmpty()) {
                val step = typeFirstLetters(words, shown, added, before)
                shown = step.shown
                if (step.mistake) mistakes++
                missed = step.mistake
            }
        }, Modifier.fillMaxWidth().padding(top = 14.dp).focusRequester(field), singleLine = true,
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
            label = { Text(t("First letter of the next word")) },
            textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = contentFont(languageTag)))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (missed) Text(t("Not that one. Try again."), color = MaterialTheme.colorScheme.error,
                modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite })
            else Spacer(Modifier.weight(1f))
            // For a word the reader cannot recall (or a keyboard without the script): shown, and counted as a mistake.
            TextButton(onClick = { mistakes++; missed = false; input = ""; shown = nextWordToType(words, shown + 1) }) { Text(t("Show the next word")) }
        }
    } else {
        Text(gameVerdict(mistakes), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 14.dp)
            .semantics { liveRegion = LiveRegionMode.Polite })
        finished(mistakes)
    }
}
