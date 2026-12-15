package org.bibleai

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class StudyAnswerTest {
    private val passages = listOf(Passage("JHN", 3, "16", "For God so loved the world"), Passage("1JN", 4, "7-8", "Beloved, let us love one another"))

    @Test fun indicQuestionWordsAreDropped() {
        assertEquals(listOf("प्रेम"), studyTerms("बाइबल प्रेम के बारे में क्या कहती है?"))
        assertEquals(listOf("அன்பு"), studyTerms("அன்பு பற்றி பைபிள் என்ன சொல்கிறது"))
        assertEquals(listOf("forgiveness"), studyTerms("What does the Bible teach about forgiveness?"))
    }

    @Test fun promptListsOnlyRetrievedPassagesAndAsksForTheReadersLanguage() {
        val prompt = studyPrompt("What is love?", "हिन्दी", passages) { if (it == "JHN") "यूहन्ना" else it }
        assertTrue("[JHN 3:16] यूहन्ना 3:16 — For God so loved the world" in prompt)
        assertTrue("Answer in हिन्दी" in prompt)
        assertTrue(prompt.trimEnd().endsWith("Question: What is love?"))
    }

    @Test fun citationsOutsideTheRetrievedPassagesAreFlagged() {
        val cites = citationsIn("God loves [JHN 3:16]. Love one another [1JN 4:8]. Also [ROM 8:28].", passages)
        assertEquals(listOf(Citation("JHN 3:16", true), Citation("1JN 4:8", true), Citation("ROM 8:28", false)), cites)
    }
}

class BackupTest {
    @Test fun everyPreferenceTypeRoundTrips() {
        val values = mapOf("note-mar-JHN 3:16" to "प्रेम", "dark" to true, "reader-size" to 22, "reminder-at" to 9L,
            "ratio" to 1.5f, "marks-engwebp" to setOf("PSA 23:1", "JHN 3:16"))
        assertEquals(values, decodeBackup(encodeBackup(values, 0L, "1.0")))
    }

    @Test fun foreignFilesAreRejectedWithAPlainMessage() {
        val error = assertThrows(BackupException::class.java) { decodeBackup("{\"hello\":1}") }
        assertEquals("This file is not a Divine Harmony backup.", error.message)
        assertThrows(BackupException::class.java) { decodeBackup("not json") }
        assertThrows(BackupException::class.java) { decodeBackup(JSONObject().put("format", "divine-harmony-backup").put("version", 9).toString()) }
    }
}

class PersonalSongMigrationTest {
    @Test fun legacySongsKeyedByTitleKeepEverySongWithNewIds() {
        val legacy = JSONObject().put("Yeshu", JSONObject().put("lyrics", "ये").put("credit", "").put("language", "hi")).toString()
        var n = 0
        val migrated = JSONObject(migratePersonalSongs(legacy, null) { "id${n++}" }!!)
        assertEquals(setOf("personal-id0"), migrated.keys().asSequence().toSet())
        assertEquals("Yeshu", migrated.getJSONObject("personal-id0").getString("title"))
        assertNull(migratePersonalSongs(null, "{}") { "x" })
    }

    @Test fun bundledSongsAreNotPersonal() {
        assertTrue(songs.values.none { it.personal })
        assertTrue(songs.getValue("Amazing Grace").copy(id = "personal-1").personal)
    }
}

class ChurchAddressTest {
    @Test fun httpsIsRequiredExceptForALocalDevelopmentServer() {
        assertEquals("https://church.example.org", normalizeServerUrl(" church.example.org/ "))
        assertEquals("https://church.example.org:8443/api", normalizeServerUrl("https://church.example.org:8443/api"))
        assertEquals("http://10.0.2.2:8080", normalizeServerUrl("http://10.0.2.2:8080"))
        assertNull(normalizeServerUrl("http://church.example.org"))
        assertNull(normalizeServerUrl("ftp://church.example.org"))
    }

    @Test fun sharedServicesDecodeBackToTheSameOrder() {
        val items = listOf(ServiceItem("Psalm 23", "Mary", "Scripture", "PSA 23:1-6", "mar"), ServiceItem("Offering"))
        assertEquals(items, decodeService(encode(items)))
    }
}

class StorageCleanupTest {
    @Test fun onlyStaleScriptureDatabasesAreRemoved() {
        val keep = setOf("v1-mar-abc.db")
        assertFalse(isOutdatedDatabase("v1-mar-abc.db", keep))
        assertTrue(isOutdatedDatabase("v1-mar-old.db", keep))
        assertTrue(isOutdatedDatabase("scripture-123.tmp", keep))
        assertFalse(isOutdatedDatabase("study.litertlm", keep))
    }
}
