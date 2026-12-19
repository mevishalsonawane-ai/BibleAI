package org.bibleai

/*
 * How the words typed into Bible search are matched. By default a verse matches when it contains every word,
 * in any order. "Exact phrase" asks for the words together and in order; "Whole words" stops "love" from
 * matching "beloved" or "glove". Matching ignores case and works in every script: vowel signs and joiners
 * belong to the word they follow, so a Devanagari word is never cut in the middle.
 */
data class SearchOptions(val phrase: Boolean = false, val wholeWords: Boolean = false)

const val SEARCH_PHRASE = "search-phrase"
const val SEARCH_WHOLE = "search-whole-words"

/** The words of a search, in order. */
fun searchWords(query: String): List<String> = query.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }

/** What the database is asked to contain (a fast first filter): the phrase, or each word. */
fun searchTerms(query: String, options: SearchOptions): List<String> {
    val words = searchWords(query)
    return if (words.isEmpty()) emptyList() else if (options.phrase) listOf(words.joinToString(" ")) else words
}

/** A letter, digit, vowel sign or joiner: part of a word. */
internal fun isSearchWordChar(c: Char): Boolean {
    if (Character.isLetterOrDigit(c) || c == '\u200C' || c == '\u200D') return true
    val type = Character.getType(c)
    return type == Character.NON_SPACING_MARK.toInt() || type == Character.COMBINING_SPACING_MARK.toInt() ||
        type == Character.ENCLOSING_MARK.toInt()
}

/** Where [term] starts in [text], ignoring case; with [whole], only where it is not part of a longer word. */
fun occurrences(text: String, term: String, whole: Boolean): List<Int> {
    if (term.isEmpty()) return emptyList()
    val out = mutableListOf<Int>()
    var i = text.indexOf(term, 0, ignoreCase = true)
    while (i >= 0) {
        val end = i + term.length
        val wordStart = i == 0 || !isSearchWordChar(text[i - 1]) || !isSearchWordChar(term.first())
        val wordEnd = end >= text.length || !isSearchWordChar(text[end]) || !isSearchWordChar(term.last())
        if (!whole || (wordStart && wordEnd)) out += i
        i = text.indexOf(term, i + 1, ignoreCase = true)
    }
    return out
}

/**
 * The parts of [text] to highlight for [query]: the phrase, or the first place each word occurs (in text order,
 * overlaps merged). Empty when the verse does not match.
 */
fun searchMatches(text: String, query: String, options: SearchOptions): List<IntRange> {
    val terms = searchTerms(query, options)
    if (terms.isEmpty()) return emptyList()
    val found = terms.map { term -> occurrences(text, term, options.wholeWords).firstOrNull()?.let { it until it + term.length } ?: return emptyList() }
    return found.sortedBy { it.first }.fold(mutableListOf<IntRange>()) { merged, r ->
        val last = merged.lastOrNull()
        if (last != null && r.first <= last.last + 1) merged[merged.size - 1] = last.first..maxOf(last.last, r.last) else merged += r
        merged
    }
}

/**
 * A window of [text] around the first of [matches], and the matches that fall inside it, shifted to the window
 * (cut where the window ends). With no matches, the start of the verse.
 */
fun searchSnippetRanges(text: String, matches: List<IntRange>, radius: Int = 70): Pair<String, List<IntRange>> {
    val first = matches.firstOrNull() ?: return text.take(radius * 2) to emptyList()
    val i = first.first
    val start = (i - radius).coerceAtLeast(0).let { s -> text.lastIndexOf(' ', s).takeIf { it in 0 until i }?.plus(1) ?: s }
    val end = (first.last + 1 + radius).coerceAtMost(text.length)
    val prefix = if (start > 0) "…" else ""
    val shift = prefix.length - start
    val inside = matches.filter { it.first >= start && it.first < end }.map { (it.first + shift)..(minOf(it.last, end - 1) + shift) }
    return prefix + text.substring(start, end) + (if (end < text.length) "…" else "") to inside
}
