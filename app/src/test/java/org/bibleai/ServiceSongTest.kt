package org.bibleai

import org.junit.Assert.*
import org.junit.Test

class ServiceSongTest {
    @Test fun existingServiceSongResolves() {
        assertTrue(songs.getValue("Amazing Grace").original.isNotBlank())
    }
}
