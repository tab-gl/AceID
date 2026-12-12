package tab.aid.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileProjectorTest {

    @Test
    fun projectsStandardOidcClaims() {
        val account = ProfileProjector.project(
            mapOf(
                "sub" to "user-123",
                "name" to "Yash Sharma",
                "email" to "yash@example.test",
                "preferred_username" to "yash",
                "picture" to "https://cdn.example.test/avatar.png",
                "zoneinfo" to "Asia/Kolkata",
                "email_verified" to true,
            ),
        )

        assertEquals("user-123", account.subject)
        assertEquals("Yash Sharma", account.displayName)
        assertEquals("yash@example.test", account.email)
        assertEquals("yash", account.username)
        assertEquals("https://cdn.example.test/avatar.png", account.pictureUrl)
        assertEquals("Asia/Kolkata", account.claims["zoneinfo"])
        assertEquals("YS", account.initials)
        assertTrue(ProfileProjector.isEmailVerified(mapOf("email_verified" to true)))
    }

    @Test
    fun dropsBlankValuesSoTheUiCanFallBack() {
        val account = ProfileProjector.project(mapOf("sub" to "s", "name" to "  ", "email" to ""))
        assertNull(account.displayName)
        assertNull(account.email)
        assertEquals("s", account.primaryLabel)
    }

    @Test
    fun redactsVerifierClaimsFromDisplayableAttributes() {
        val account = ProfileProjector.project(
            mapOf("sub" to "s", "nonce" to "n-1", "at_hash" to "abc", "sid" to "session"),
        )
        assertFalse(account.claims.containsKey("nonce"))
        assertFalse(account.claims.containsKey("at_hash"))
        assertFalse(account.claims.containsKey("sid"))
    }

    @Test
    fun flattensListClaimsForDisplay() {
        val account = ProfileProjector.project(mapOf("sub" to "s", "groups" to listOf("admins", "beta")))
        assertEquals("admins, beta", account.claims["groups"])
    }

    @Test
    fun treatsStringBooleanEmailVerification() {
        assertTrue(ProfileProjector.isEmailVerified(mapOf("email_verified" to "true")))
        assertFalse(ProfileProjector.isEmailVerified(mapOf("email_verified" to "false")))
        assertFalse(ProfileProjector.isEmailVerified(emptyMap()))
    }

    @Test
    fun theDisplayNameIsComposedFromPartsWhenTheProviderSendsNoName() {
        // The cross-platform SDK composes given + middle + family when "name" is absent
        // (src/core/claims.ts). Without this a Google-style profile would be labelled by
        // its email address while the same account shows a name on the web.
        val account = ProfileProjector.project(
            mapOf(
                "sub" to "user-1",
                "given_name" to "Yash",
                "family_name" to "Sharma",
                "email" to "yash@example.test",
            ),
        )

        assertEquals("Yash Sharma", account.displayName)
        assertEquals("Yash Sharma", account.primaryLabel)
    }

    @Test
    fun theComposedNameKeepsAMiddleNameAndFallsBackToNickname() {
        val full = ProfileProjector.project(
            mapOf("sub" to "u", "given_name" to "A", "middle_name" to "B", "family_name" to "C"),
        )
        val nicknameOnly = ProfileProjector.project(
            mapOf("sub" to "u", "nickname" to "ash", "email" to "a@b.test"),
        )

        assertEquals("A B C", full.displayName)
        assertEquals("ash", nicknameOnly.username)
    }

    @Test
    fun aRealNameWinsOverTheComposedParts() {
        val account = ProfileProjector.project(
            mapOf("sub" to "u", "name" to "Yash S.", "given_name" to "Yash", "family_name" to "Sharma"),
        )

        assertEquals("Yash S.", account.displayName)
    }

    @Test
    fun composedNamePartsAreNotRepeatedAsAttributes() {
        val account = ProfileProjector.project(
            mapOf("sub" to "u", "given_name" to "Yash", "family_name" to "Sharma"),
        )

        assertFalse(account.claims.containsKey("given_name"))
        assertFalse(account.claims.containsKey("family_name"))
    }
}
