package org.bibleai

import android.content.SharedPreferences

/*
 * Reader annotations, stored in [PREFS] so they are covered by backups:
 *   marks-<edition>        set of references          (bookmarks)
 *   highlights-<edition>   set of references          (highlights)
 *   hlc-<edition>          set of "reference=colour"  (colour index into highlightNames; absent = 0)
 *   note-<edition>-<ref>   note text
 */
enum class EntryKind { NOTE, HIGHLIGHT, BOOKMARK }

data class LibraryEntry(val edition: String, val ref: String, val kind: EntryKind, val note: String = "", val colour: Int = 0) {
    val book get() = ref.substringBefore(" ")
    val chapter get() = ref.substringAfter(" ").substringBefore(":").toIntOrNull() ?: 0
    val verse get() = ref.substringAfter(":")
}

fun highlightColours(prefs: Map<String, *>, edition: String): Map<String, Int> =
    (prefs["hlc-$edition"] as? Set<*>).orEmpty().filterIsInstance<String>().mapNotNull { e ->
        val ref = e.substringBeforeLast("="); val c = e.substringAfterLast("=").toIntOrNull() ?: return@mapNotNull null
        ref to c.coerceIn(0, highlightNames.lastIndex)
    }.toMap()

/** Sets or clears (colour = null) a highlight. */
fun setHighlight(prefs: SharedPreferences, edition: String, ref: String, colour: Int?) {
    val set = prefs.getStringSet("highlights-$edition", emptySet()).orEmpty()
    val colours = prefs.getStringSet("hlc-$edition", emptySet()).orEmpty().filterNot { it.substringBeforeLast("=") == ref }.toSet()
    prefs.edit()
        .putStringSet("highlights-$edition", if (colour == null) set - ref else set + ref)
        .putStringSet("hlc-$edition", if (colour == null || colour == 0) colours else colours + "$ref=$colour")
        .apply()
}

private val bookOrder = protestantCanon.map { it.first }.withIndex().associate { (i, b) -> b to i }

/** Every annotation across all editions, in Bible order. Pure, so it can be tested without Android. */
fun libraryEntries(all: Map<String, *>): List<LibraryEntry> {
    val out = mutableListOf<LibraryEntry>()
    all.forEach { (key, value) ->
        when {
            key.startsWith("note-") && value is String && value.isNotBlank() -> {
                val rest = key.removePrefix("note-")
                // Edition ids themselves may contain '-', e.g. eng-web-c; the reference starts at the book code.
                val match = Regex("^(.+?)-([1-3]?[A-Z]{2,3} \\d+:[\\d-]+)$").find(rest)
                if (match != null) out += LibraryEntry(match.groupValues[1], match.groupValues[2], EntryKind.NOTE, value)
            }
            key.startsWith("highlights-") && value is Set<*> -> {
                val edition = key.removePrefix("highlights-")
                val colours = highlightColours(all, edition)
                value.filterIsInstance<String>().forEach { out += LibraryEntry(edition, it, EntryKind.HIGHLIGHT, colour = colours[it] ?: 0) }
            }
            key.startsWith("marks-") && value is Set<*> ->
                value.filterIsInstance<String>().forEach { out += LibraryEntry(key.removePrefix("marks-"), it, EntryKind.BOOKMARK) }
        }
    }
    return out.sortedWith(compareBy({ bookOrder[it.book] ?: 999 }, { it.chapter }, { it.verse.substringBefore("-").toIntOrNull() ?: 0 }, { it.kind }, { it.edition }))
}

fun notesAsText(entries: List<LibraryEntry>, name: (LibraryEntry) -> String): String =
    entries.filter { it.kind == EntryKind.NOTE }.joinToString("\n\n") { "${name(it)}\n${it.note.trim()}" }
