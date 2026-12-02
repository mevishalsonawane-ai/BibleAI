package org.bibleai

import org.junit.Assert.*
import org.junit.Test

class PermissionsTest {
    @Test fun onlyAdminsCanAddMembers() {
        assertTrue(canAddMember(Role.ADMIN))
        assertFalse(canAddMember(Role.CONTRIBUTOR))
        assertFalse(canAddMember(Role.MEMBER))
    }

    @Test fun authorizedRolesCanPublish() {
        assertTrue(canPublish(Role.ADMIN))
        assertTrue(canPublish(Role.CONTRIBUTOR))
        assertFalse(canPublish(Role.MEMBER))
    }

    @Test fun existingServiceSongResolves() {
        assertTrue(songs.getValue("Amazing Grace").original.isNotBlank())
    }
}
