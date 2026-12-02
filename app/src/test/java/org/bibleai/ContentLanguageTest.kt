package org.bibleai

import org.junit.Assert.assertEquals
import org.junit.Test

class ContentLanguageTest {
    private val english = Edition("eng", "en", "English", "Web", "Protestant", "", emptyMap())
    private val catholic = english.copy(id = "eng-c", canon = "Catholic")
    private val marathi = english.copy(id = "mar", languageTag = "mr", language = "मराठी")
    private val editions = listOf(english, catholic, marathi)

    @Test fun explicitLanguageOverridesLegacyEdition() {
        assertEquals(marathi, defaultEdition(editions, "mr", "eng-c"))
    }

    @Test fun legacyEditionSuggestsInitialLanguageAndPreservesCanon() {
        assertEquals(catholic, defaultEdition(editions, null, "eng-c"))
        assertEquals(catholic, defaultEdition(editions, "en", "eng-c"))
    }

    @Test fun songsCoverEveryBundledLanguage() {
        assertEquals(setOf("en", "mr", "hi", "ta", "te", "ml", "gu", "kn"),
            songs.values.map { it.languageTag }.toSet())
    }
}
