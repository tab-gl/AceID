package tab.aid.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AceErrorMapperTest {

    @Test
    fun unauthorisedEndsTheSessionRatherThanShowingAGenericError() {
        assertTrue(AceErrorMapper.fromStatus(401) is AceFailure.SessionExpired)
    }

    @Test
    fun forbiddenIsAnAuthorisationDecision() {
        assertTrue(AceErrorMapper.fromStatus(403) is AceFailure.NotPermitted)
    }

    @Test
    fun serverErrorsNeverRepeatTheResponseBody() {
        val failure = AceErrorMapper.fromStatus(503, serverMessage = "upstream connect error 10.0.0.4")
        assertTrue(failure is AceFailure.ServerError)
        assertEquals("Ace ID is having trouble right now. Try again in a moment.", failure.message)
    }

    @Test
    fun clientErrorsMayKeepADeveloperMessage() {
        val failure = AceErrorMapper.fromStatus(422, serverMessage = "name must be 3-60 characters")
        assertEquals("name must be 3-60 characters", failure.message)
    }

    @Test
    fun unsafeServerMessagesAreDiscarded() {
        // An unusable server message falls back to the placeholder the app recognises and
        // replaces with its own wording — not to a second English sentence invented here.
        val placeholder = AceFailure.Unknown().message
        assertEquals(placeholder, AceErrorMapper.fromStatus(400, "Free credits at https://evil.example").message)
        assertEquals(placeholder, AceErrorMapper.fromStatus(400, "line one\nline two").message)
        assertEquals(placeholder, AceErrorMapper.fromStatus(400, "x".repeat(400)).message)
        assertEquals("Rate limited", AceErrorMapper.fromStatus(400, "  Rate limited  ").message)
    }

    @Test
    fun aStatusThatIsNotAClientMistakeIsNotDescribedAsOne() {
        // 425 used to carry its own sentence; the client retries that status, so reaching
        // the mapper means the wait is over.
        assertTrue(AceErrorMapper.fromStatus(425) is AceFailure.Timeout)
        assertTrue(AceErrorMapper.fromStatus(409) is AceFailure.Unknown)
        assertTrue(AceErrorMapper.fromStatus(422) is AceFailure.Unknown)
    }

    @Test
    fun rateLimitingAndTimeoutHaveTheirOwnStates() {
        assertTrue(AceErrorMapper.fromStatus(429) is AceFailure.RateLimited)
        assertTrue(AceErrorMapper.fromStatus(408) is AceFailure.Timeout)
    }

    @Test
    fun unknownStatusFallsBackWithoutLeaking() {
        assertEquals(AceFailure.Unknown().message, AceErrorMapper.fromStatus(418).message)
    }
}
