package org.bibleai

import java.text.Normalizer
import java.util.Locale

data class WorshipSong(val title: String, val alias: String, val original: String,
                      val roman: String?, val credit: String, val languageTag: String,
                      /** Stable key. Bundled songs use their title; personal songs get "personal-<uuid>". */
                      val id: String = title) {
    val personal get() = id.startsWith(PERSONAL_PREFIX)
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
        if (query.isBlank()) return true
        val normalized = normalizeSongQuery(query)
        return listOfNotNull(title, alias, original, roman).any { normalizeSongQuery(it).contains(normalized) }
    }
}

// Compiled once: song search runs on every keystroke across every song's lyrics.
private val latinRun = Regex("\\p{IsLatin}+")
private val marks = Regex("\\p{M}+")
private val separators = Regex("[^\\p{L}\\p{M}\\p{N}]+")

fun normalizeSongQuery(input: String): String {
    // Remove Latin transliteration accents while retaining Indic vowel marks.
    val lower = input.lowercase(Locale.ROOT)
    return latinRun.replace(lower) {
        Normalizer.normalize(it.value, Normalizer.Form.NFD).replace(marks, "")
    }.replace(separators, " ").trim()
}

private val originalLanguageSongs = listOf(
    refrain("mr", "तुझी स्तुती", "Tujhi stuti", "प्रभू, तुझी स्तुती गातो\nतुझ्या प्रेमात शांती लाभते", "Prabhu, tujhi stuti gato\nTujhya premat shanti labhate"),
    refrain("ta", "உம்மைத் துதிப்போம்", "Ummaith thuthippom", "இறைவா, உம்மைத் துதிப்போம்\nஉம் அன்பில் அமைதி பெறுவோம்", "Iraivaa, ummaith thuthippom\nUm anbil amaithi peruvom"),
    refrain("te", "నిన్ను స్తుతిస్తాం", "Ninnu stutistaam", "ప్రభువా, నిన్ను స్తుతిస్తాం\nనీ ప్రేమలో శాంతిని పొందుతాం", "Prabhuvaa, ninnu stutistaam\nNee premalo shaanti pondutaam"),
    refrain("ml", "നിന്നെ സ്തുതിക്കുന്നു", "Ninne sthuthikkunnu", "കർത്താവേ, നിന്നെ സ്തുതിക്കുന്നു\nനിൻ സ്നേഹത്തിൽ സമാധാനം കണ്ടെത്തുന്നു", "Karthaave, ninne sthuthikkunnu\nNin snehamil samaadhaanam kandethunnu"),
    refrain("gu", "તારી સ્તુતિ", "Taari stuti", "પ્રભુ, તારી સ્તુતિ કરીએ\nતારા પ્રેમમાં શાંતિ પામીએ", "Prabhu, taari stuti karie\nTaara premma shaanti paamie"),
    refrain("kn", "ನಿನ್ನನ್ನು ಸ್ತುತಿಸುತ್ತೇವೆ", "Ninnannu stutisutteve", "ಕರ್ತನೇ, ನಿನ್ನನ್ನು ಸ್ತುತಿಸುತ್ತೇವೆ\nನಿನ್ನ ಪ್ರೀತಿಯಲ್ಲಿ ಶಾಂತಿಯನ್ನು ಕಾಣುತ್ತೇವೆ", "Kartane, ninnannu stutisutteve\nNinna preetiyalli shaanti kaanutteve"),
)

private fun refrain(tag: String, title: String, alias: String, lyrics: String, roman: String) =
    WorshipSong(title, alias, lyrics, roman, "Divine Harmony · Original sample refrain", tag)

val songs = listOf(
    WorshipSong("Amazing Grace", "Amazing Grace", "Amazing grace! How sweet the sound\nThat saved a wretch like me!\nI once was lost, but now am found,\nWas blind, but now I see.", null,
        "John Newton · Amazing Grace, opening stanza", "en"),
    WorshipSong("प्रभु येशू (sample)", "Prabhu Yeshu", "प्रभु येशू तेरा धन्यवाद", "Prabhu Yeshu tera dhanyavaad",
        "Divine Harmony · Hindi sample line", "hi"),
    *originalLanguageSongs.toTypedArray()
).associateBy { it.title }
