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
        // An email is split on '@' and '.', so the initials are the local part and the
        // domain: yash@example.test -> YE (the old "YA" assumed the address had no
        // separators at all).
        assertEquals("YE", Account("s", null, "yash@example.test", null, null).initials)
        assertEquals("AB", Account("s", null, null, "ab", null).initials)
        // A subject-only account still yields an initial: the label is the subject, so a
        // one-word label takes its first two letters ("s" -> "S"). The "A" fallback is for
        // a label with no letters at all, which the subject cannot be.
        assertEquals("S", Account("s", null, null, null, null).initials)
    }

    // The type is ConnectedApp now — these are grants, not registrations — and the
    // fallback chain is clientName -> clientId -> grantId. The old assertion expected the
    // literal "(unnamed)", which the type never produced: it fell back to the identifier
    // instead, which is more useful than a placeholder and is what the UI relies on.
    private fun app(
        clientName: String = "Northstar",
        clientId: String = "client-123",
        grantId: String = "grant-1",
    ) = ConnectedApp(
        grantId = grantId,
        clientId = clientId,
        clientName = clientName,
        clientUri = null,
        scopes = emptyList(),
        expiresAt = null,
    )

    @Test
    fun aBlankNameFallsBackToTheIdentifierRatherThanAPlaceholder() {
        assertEquals("client-123", app(clientName = "   ").displayName)
        assertEquals("grant-1", app(clientName = "   ", clientId = "  ").displayName)
        assertEquals("Northstar", app().displayName)
    }

    @Test
    fun theClientIdIsTheIdentifierToShowWhenPresent() {
        assertEquals("client-123", app().primaryIdentifier)
        assertEquals("grant-1", app(clientId = "  ").primaryIdentifier)
    }
}
