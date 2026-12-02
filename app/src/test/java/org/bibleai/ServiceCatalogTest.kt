package org.bibleai

import org.junit.Assert.*
import org.junit.Test

class ServiceCatalogTest {
    @Test fun outlinesReferenceKnownActivities() {
        val known = serviceActivities.values.flatten().toSet()
        assertTrue(serviceOutlines.values.all { it.isNotEmpty() && known.containsAll(it) })
    }
    @Test fun assignmentChoicesIncludeDirectoryPreviousPeopleAndRoles() {
        val options = assignmentChoices(setOf("Mary"), listOf(ServiceItem("Prayer", "Mary"), ServiceItem("Reading", "John")))
        assertEquals(1, options.count { it == "Mary" })
        assertTrue(options.containsAll(listOf("John","Reader")))
    }
    @Test fun reorderPreservesLinksAndAssignments() {
        val reading = ServiceItem("Reading","Mary","Scripture","PSA 23:1","engwebp")
        val draft = listOf(reading, ServiceItem("Offering"))
        assertEquals(listOf(draft[1], reading), moveActivity(draft,0,1))
        assertEquals(draft, moveActivity(draft,0,-1))
    }
}
