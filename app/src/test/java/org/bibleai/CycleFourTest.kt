package org.bibleai

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class UndoTest {
    @Test fun deletedItemGoesBackWhereItWas() {
        assertEquals(listOf("a", "b", "c"), restoreAt(listOf("a", "c"), "b", 1))
        assertEquals(listOf("b", "a", "c"), restoreAt(listOf("a", "c"), "b", 0))
    }

    @Test fun listThatShrankMeanwhileStillGetsTheItemBack() {
        // "c" was deleted at index 2, then "a" was deleted as well before Undo.
        assertEquals(listOf("b", "c"), restoreAt(listOf("b"), "c", 2))
        assertEquals(listOf("c"), restoreAt(emptyList(), "c", 5))
    }

    @Test fun pressingUndoTwiceDoesNotDuplicate() {
        assertEquals(listOf("a", "b"), restoreAt(listOf("a", "b"), "b", 0))
        data class P(val id: String, val count: Int)
        // The same prayer, prayed for once more on another screen, counts as already there.
        val current = listOf(P("1", 5))
        assertEquals(current, restoreAtBy(current, P("1", 4), 0) { it.id })
        assertEquals(listOf(P("2", 0), P("1", 5)), restoreAtBy(current, P("2", 0), 0) { it.id })
    }

    @Test fun otherChangesMadeWhileTheSnackbarShowedAreKept() {
        val prayer = Prayer("2", "Healing", "", "", 1L)
        val savedNow = listOf(Prayer("1", "Exams", "", "", 0L, prayedCount = 3), Prayer("3", "Job", "", "", 2L))
        val restored = decodePrayers(encodePrayers(restoreAtBy(savedNow, prayer, 1) { it.id }))
        assertEquals(listOf("1", "2", "3"), restored.map { it.id })
        assertEquals(3, restored.first().prayedCount)
    }
}

class ChurchNotificationTest {
    private fun post(id: Long, kind: String = "announcement", author: Long = 7, title: String = "Post $id") =
        ChurchPost(id, kind, title, "", author, "Pastor Thomas", id * 1000)

    @Test fun onlyNewerPostsByOthersOfReadableKinds() {
        val posts = listOf(post(1), post(2, "event"), post(3, "prayer", author = 42), post(4, "service"), post(5, "something-new"), post(6, "prayer"))
        assertEquals(listOf(2L, 4L, 6L), newChurchPosts(posts.shuffled(), seen = 1, me = 42).map { it.id })
    }

    @Test fun firstCheckOnlyNotesWhereTheReaderIs() {
        assertTrue(newChurchPosts(listOf(post(1), post(2)), seen = -1, me = 42).isEmpty())
        assertEquals(2L, latestPostId(listOf(post(1), post(2)), -1))
    }

    @Test fun seenNeverGoesBackwards() {
        // A deleted newest post must not make older posts look new again.
        assertEquals(9L, latestPostId(listOf(post(3)), 9))
        assertEquals(9L, latestPostId(emptyList(), 9))
        assertEquals(-1L, latestPostId(emptyList(), -1))
    }

    @Test fun notificationTextForOneOrSeveralPosts() {
        val one = churchNewsText(listOf(post(5, "prayer", title = "Healing for Uncle Joseph")))
        assertEquals("Healing for Uncle Joseph", one.first)
        assertEquals(listOf("Prayer request from Pastor Thomas"), one.second)

        val many = churchNewsText((1L..7L).map { post(it) })
        assertEquals("7 new posts from your church", many.first)
        assertEquals(listOf("Post 7", "Post 6", "Post 5", "Post 4", "Post 3"), many.second)
        assertEquals("" to emptyList<String>(), churchNewsText(emptyList()))
    }

    @Test fun notificationTextIsTranslated() {
        assertEquals("आपकी कलीसिया से 2 नई सूचनाएँ", translate("hi", "{0} new posts from your church", 2))
        assertEquals("Pastor Thomas यांची घोषणा", translate("mr", "Announcement from {0}", "Pastor Thomas"))
    }
}

class BackupReviewTest {
    private fun backup(prefs: JSONObject) = JSONObject().put("format", "divine-harmony-backup").put("version", 1).put("prefs", prefs).toString()

    @Test fun damagedEntriesGiveAPlainMessage() {
        for (bad in listOf(JSONObject().put("x", JSONObject().put("v", 1)),             // no type
                           JSONObject().put("x", JSONObject().put("t", "i").put("v", "abc")),
                           JSONObject().put("x", "not an entry"),
                           JSONObject().put("x", JSONObject().put("t", "zz").put("v", 1)))) {
            val e = assertThrows(BackupException::class.java) { decodeBackup(backup(bad)) }
            assertEquals("This backup is damaged and could not be restored.", e.message)
        }
        val missing = assertThrows(BackupException::class.java) { decodeBackup(JSONObject().put("format", "divine-harmony-backup").put("version", 1).toString()) }
        assertEquals("This backup is damaged and could not be restored.", missing.message)
    }

    @Test fun oversizedFilesAreRefusedWithoutReadingThemWhole() {
        val big = java.io.ByteArrayInputStream(ByteArray(300_000) { 'a'.code.toByte() })
        assertThrows(BackupException::class.java) { readBackupText(big, limit = 200_000) }
        val ok = encodeBackup(mapOf("dark" to true), 0L, "1.0")
        assertEquals(ok, readBackupText(java.io.ByteArrayInputStream(ok.toByteArray()), limit = 200_000))
        assertEquals("प्रेम", readBackupText(java.io.ByteArrayInputStream("प्रेम".toByteArray())))
    }

    @Test fun systemErrorsAreNotShownToTheReader() {
        assertEquals("General", backupFailure(java.io.FileNotFoundException("/storage/emulated/0: open failed: EACCES"), "General"))
        assertEquals("Plain", backupFailure(BackupException("Plain"), "General"))
    }
}
