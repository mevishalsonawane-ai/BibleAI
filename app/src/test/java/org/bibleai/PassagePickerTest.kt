package org.bibleai

import org.junit.Assert.*
import org.junit.Test

class PassagePickerTest {
    private val en = Edition("eng","en","English","WEB","Protestant","",mapOf("JHN" to ("John" to 21), "1JN" to ("1 John" to 5)))
    private val mr = en.copy(languageTag="mr", books=mapOf("JHN" to ("योहान" to 21), "1JN" to ("१ योहान" to 5)))
    @Test fun localNamesEnglishAliasesAndCodes() {
        for (value in listOf("योहान 3:16", "योहान ३:१६", "john 3:16", "JHN 3:16"))
            assertEquals(TypedReference("JHN",3,16), typedReference(value,mr,en))
        assertEquals(TypedReference("1JN",2,3), typedReference("1 John 2:3",mr,en))
    }
    @Test fun invalidReferencesDoNotNavigate() {
        for (value in listOf("John 22:1","John 0:1","John 3:0","Missing 1:1"))
            assertNull(typedReference(value,mr,en))
    }
}
