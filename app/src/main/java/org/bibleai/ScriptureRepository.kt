package org.bibleai

/** Stable scripture identifiers independent of translated book names. */
enum class BibleCanon(val bookCount: Int) { PROTESTANT(66), CATHOLIC(73) }
enum class BibleLanguage(val code: String, val label: String) {
 ENGLISH("en","English"), MARATHI("mr","मराठी"), HINDI("hi","हिन्दी"),
 TAMIL("ta","தமிழ்"), TELUGU("te","తెలుగు"), MALAYALAM("ml","മലയാളം"),
 GUJARATI("gu","ગુજરાતી"), KANNADA("kn","ಕನ್ನಡ")
}
data class ScriptureAddress(val book: String, val chapter: Int, val verse: Int) {
 init { require(book.matches(Regex("[A-Z0-9]{3}"))); require(chapter > 0 && verse > 0) }
}
data class ScriptureEdition(val id: String, val language: BibleLanguage, val canon: BibleCanon,
 val title: String, val license: String, val attribution: String) {
 init { require(id.isNotBlank() && title.isNotBlank() && license.isNotBlank() && attribution.isNotBlank()) }
}
data class ScriptureVerse(val address: ScriptureAddress, val text: String) {
 init { require(text.isNotBlank()) }
}
interface ScriptureRepository {
 fun editions(): List<ScriptureEdition>
 fun books(editionId: String): List<Pair<String,String>>
 fun chapters(editionId: String, book: String): List<Int>
 fun chapter(editionId: String, book: String, chapter: Int): List<ScriptureVerse>
}
fun availableEditions(editions: List<ScriptureEdition>, language: BibleLanguage, canon: BibleCanon) =
 editions.filter { it.language == language && it.canon == canon }
fun selectedVerseIndex(rows: List<ScriptureVerse>, address: ScriptureAddress): Int? =
 rows.indexOfFirst { it.address == address }.takeIf { it >= 0 }
