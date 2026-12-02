package org.bibleai

import org.junit.Assert.*
import org.junit.Test

class ServiceTest {
    private val draft = listOf(ServiceItem("New assignment"))
    private val published = listOf(ServiceItem("Published assignment"))
    @Test fun memberSeesLastPublishedRevisionDuringEditing() {
        assertEquals(published, visibleService(Role.MEMBER, draft, published))
        assertTrue(visibleService(Role.MEMBER, draft, null).isEmpty())
    }
    @Test fun editorsCanPrepareAnUnpublishedDraft() {
        for (role in listOf(Role.ADMIN,Role.CONTRIBUTOR)) assertEquals(draft, visibleService(role, draft, null))
    }
}
