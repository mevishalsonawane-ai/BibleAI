package org.bibleai

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import org.json.JSONArray
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.zip.GZIPInputStream

data class Edition(val id: String, val languageTag: String, val language: String, val title: String, val canon: String,
                   val revision: String, val books: Map<String, Pair<String, Int>>)
data class Passage(val book: String, val chapter: Int, val verse: String, val text: String) {
    val key get() = "$book $chapter:$verse"
}

class ScriptureStore(private val context: Context) {
    val editions: List<Edition> by lazy {
        val catalog = JSONArray(context.assets.open("scripture/catalog.json").bufferedReader().use { it.readText() })
        (0 until catalog.length()).map { i ->
            val item = catalog.getJSONObject(i)
            val books = item.getJSONObject("books")
            Edition(item.getString("id"), item.getString("tag"), item.getString("language"), item.getString("title"),
                item.getString("canon"), item.getString("xmlSha256"), books.keys().asSequence().associate { code ->
                    val book = books.getJSONArray(code)
                    code to (book.getString(0) to book.getInt(1))
                })
        }
    }

    private fun databaseFile(edition: Edition) = File(context.noBackupFilesDir, installedDatabaseName(edition))

    /** Deletes expanded databases left behind by earlier text revisions. Returns the bytes freed. */
    @Synchronized fun pruneOutdated(): Long {
        val keep = editions.map(::installedDatabaseName).toSet()
        return context.noBackupFilesDir.listFiles().orEmpty()
            .filter { isOutdatedDatabase(it.name, keep) }
            .sumOf { file -> val size = file.length(); if (file.delete()) size else 0L }
    }

    @Synchronized private fun installed(edition: Edition): File {
        val file = databaseFile(edition)
        if (!file.exists()) {
            val tmp = File.createTempFile("scripture-", ".tmp", file.parentFile)
            try {
                context.assets.open("scripture/${edition.id}.pack").use { asset ->
                    GZIPInputStream(asset).use { input -> tmp.outputStream().use { input.copyTo(it) } }
                }
                Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE)
            } finally { tmp.delete() }
        }
        return file
    }

    // Read-only handles stay open for the life of the store; SQLite allows concurrent readers.
    private val handles = HashMap<String, SQLiteDatabase>()

    @Synchronized private fun database(edition: Edition): SQLiteDatabase =
        handles[edition.id]?.takeIf { it.isOpen } ?: SQLiteDatabase.openDatabase(installed(edition).absolutePath, null,
            SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS).also { handles[edition.id] = it }

    private fun read(edition: Edition, where: String, args: Array<String>): List<Passage> =
        database(edition).rawQuery("SELECT book, chapter, label, text FROM verse $where", args).use { rows ->
            buildList {
                while (rows.moveToNext()) add(Passage(rows.getString(0), rows.getInt(1),
                    rows.getString(2), rows.getString(3).trimEnd()))
            }
        }

    fun chapter(edition: Edition, book: String, chapter: Int) =
        read(edition, "WHERE book=? AND chapter=? ORDER BY rowid", arrayOf(book, chapter.toString()))

    /** Up to 50 verses matching [query] (see [searchMatches]), in Bible order. */
    fun search(edition: Edition, query: String, scope: SearchScope = SearchScope.ALL, options: SearchOptions = SearchOptions()): List<Passage> {
        if (scriptureSearchTerm(query) == null) return emptyList()
        val terms = searchTerms(query, options)
        val nt = protestantCanon.drop(newTestamentStart).map { it.first }
        val inList = nt.joinToString(",") { "?" }
        val (filter, args) = when (scope) {
            SearchScope.ALL -> "" to emptyList()
            SearchScope.NEW -> " AND book IN ($inList)" to nt
            SearchScope.OLD -> " AND book NOT IN ($inList)" to nt
        }
        // SQLite narrows by plain containment (its lower() knows only ASCII); the exact rules run here, ignoring case in every script.
        val contains = terms.joinToString(" AND ") { "instr(lower(text),lower(?))>0" }
        return read(edition, "WHERE $contains$filter ORDER BY rowid LIMIT 5000", (terms + args).toTypedArray())
            .asSequence().filter { searchMatches(it.text, query, options).isNotEmpty() }.take(50).toList()
    }

    fun study(edition: Edition, question: String): List<Passage> {
        val terms = studyTerms(question)
        if (terms.isEmpty()) return emptyList()
        val score = terms.joinToString(" + ") { "(instr(lower(text),lower(?)) > 0)" }
        return read(edition, "WHERE ($score) > 0 ORDER BY ($score) DESC, rowid LIMIT 12",
            (terms + terms).toTypedArray())
    }

    fun notice(edition: Edition): String {
        val html = context.assets.open("scripture/${edition.id}.htm").bufferedReader().use { it.readText() }
        return android.text.Html.fromHtml(html.substringAfter("<hr />"), android.text.Html.FROM_HTML_MODE_COMPACT)
            .toString().trim() + "\nhttps://ebible.org/Scriptures/${edition.id}_vpl.zip" +
            if (edition.id.startsWith("eng")) "" else "\nhttps://creativecommons.org/licenses/by-sa/4.0/"
    }
}

enum class SearchScope { ALL, OLD, NEW }

/** The verses of [secondary] that belong beside each verse of [primary], keyed by the primary verse. Each secondary verse is shown once. */
fun alignVerses(primary: List<Passage>, secondary: List<Passage>): Map<String, String> {
    val out = LinkedHashMap<String, StringBuilder>()
    secondary.forEach { s -> primary.firstOrNull { overlaps(it.verse, s.verse) }?.let { p -> out.getOrPut(p.key) { StringBuilder() }.let { b -> if (b.isNotEmpty()) b.append(' '); b.append(s.text) } } }
    return out.mapValues { it.value.toString() }
}

internal fun installedDatabaseName(edition: Edition) = "v1-${edition.id}-${edition.revision}.db"

/** Expanded databases (and orphaned temp files) that no current edition refers to. */
internal fun isOutdatedDatabase(name: String, keep: Set<String>) =
    (name.startsWith("v1-") && name.endsWith(".db") && name !in keep) ||
        (name.startsWith("scripture-") && name.endsWith(".tmp"))

// Blank queries must not match every verse through SQLite instr(text, '').
internal fun scriptureSearchTerm(query: String): String? = query.trim().takeIf { it.isNotEmpty() }
