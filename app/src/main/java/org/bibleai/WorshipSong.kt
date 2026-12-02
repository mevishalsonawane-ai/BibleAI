package org.bibleai

import java.text.Normalizer
import java.util.Locale

data class WorshipSong(val title: String, val alias: String, val original: String,
                      val roman: String?, val credit: String) {
    init {
        require(roman == null || original.lines().size == roman.lines().size)
    }
    fun lyrics(mode: String): String {
        if (roman == null || mode == "Original") return original
        if (mode == "Roman") return roman
        return original.lines().zip(roman.lines()).joinToString("\n") { (a, b) ->
            if (a.isBlank()) "" else "$a\n$b"
        }
    }
    fun matches(query: String): Boolean {
        val normalized = normalizeSongQuery(query)
        return listOfNotNull(title, alias, original, roman).any { normalizeSongQuery(it).contains(normalized) }
    }
}

fun normalizeSongQuery(input: String): String {
    // Remove Latin transliteration accents while retaining Indic vowel marks.
    val lower = input.lowercase(Locale.ROOT)
    return Regex("\\p{IsLatin}+").replace(lower) {
        Normalizer.normalize(it.value, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
    }.replace(Regex("[^\\p{L}\\p{M}\\p{N}]+"), " ").trim()
}

val songs = listOf(
    WorshipSong("Amazing Grace", "Amazing Grace", "Amazing grace! How sweet the sound\nThat saved a wretch like me!\nI once was lost, but now am found,\nWas blind, but now I see.", null,
        "John Newton · Amazing Grace, opening stanza"),
    WorshipSong("प्रभु येशू (sample)", "Prabhu Yeshu", "प्रभु येशू तेरा धन्यवाद", "Prabhu Yeshu tera dhanyavaad",
        "Divine Harmony · Hindi sample line")
).associateBy { it.title }
