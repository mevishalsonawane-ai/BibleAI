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

    @Synchronized private fun installed(edition: Edition): File {
        val file = File(context.noBackupFilesDir, "v1-${edition.id}-${edition.revision}.db")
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

    private fun read(edition: Edition, where: String, args: Array<String>): List<Passage> {
        val path = installed(edition).absolutePath
        return SQLiteDatabase.openDatabase(path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            db.rawQuery("SELECT book, chapter, label, text FROM verse $where", args).use { rows ->
                buildList {
                    while (rows.moveToNext()) add(Passage(rows.getString(0), rows.getInt(1),
                        rows.getString(2), rows.getString(3).trimEnd()))
                }
            }
        }
    }

    fun chapter(edition: Edition, book: String, chapter: Int) =
        read(edition, "WHERE book=? AND chapter=? ORDER BY rowid", arrayOf(book, chapter.toString()))

    fun search(edition: Edition, query: String): List<Passage> {
        val term = scriptureSearchTerm(query) ?: return emptyList()
        return read(edition, "WHERE instr(lower(text),lower(?))>0 ORDER BY rowid LIMIT 50", arrayOf(term))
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

// Blank queries must not match every verse through SQLite instr(text, '').
internal fun scriptureSearchTerm(query: String): String? = query.trim().takeIf { it.isNotEmpty() }
