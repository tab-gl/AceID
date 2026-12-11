package tab.aid.core

import org.junit.Assert.assertEquals
import org.junit.Test

class AccountTest {

    @Test
    fun primaryLabelFollowsTheDocumentedFallbackOrder() {
        val base = Account("subject-1", null, null, null, null)
        assertEquals("subject-1", base.primaryLabel)
        assertEquals("yash", base.copy(username = "yash").primaryLabel)
        assertEquals("y@example.test", base.copy(email = "y@example.test").primaryLabel)
        assertEquals("Yash", base.copy(displayName = "Yash", username = "yash").primaryLabel)
    }

    @Test
    fun initialsUseTwoWordsWhenAvailable() {
        assertEquals("YS", Account("s", "Yash Sharma", null, null, null).initials)
        assertEquals("YA", Account("s", null, "yash@example.test", null, null).initials)
        assertEquals("AB", Account("s", null, null, "ab", null).initials)
        assertEquals("A", Account("s", null, null, null, null).copy(subject = "s").initials.first().toString())
    }

    @Test
    fun applicationNameFallsBackForUnnamedRecords() {
        assertEquals("(unnamed)", AceApplication("id", "   ", null, null).displayName)
        assertEquals("Northstar", AceApplication("id", "Northstar", null, null).displayName)
    }

    @Test
    fun theClientIdIsTheIdentifierToShowWhenPresent() {
        val withClient = AceApplication("id", "Northstar", null, null, clientId = "client-123")
        assertEquals("client-123", withClient.primaryIdentifier)

        val withoutClient = AceApplication("id", "Northstar", null, null, clientId = "  ")
        assertEquals("id", withoutClient.primaryIdentifier)
    }
}
