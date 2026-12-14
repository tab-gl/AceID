package tab.aid.data.api

import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ApiFactoryTest {

    @Test
    fun chunkedResponseCannotBypassTheBodyLimit() {
        val server = MockWebServer()
        server.start()
        try {
            val oversized = "x".repeat((ApiFactory.MAX_RESPONSE_BYTES + 1_024).toInt())
            server.enqueue(
                MockResponse.Builder()
                    .code(200)
                    .chunkedBody(oversized, maxChunkSize = 2_048)
                    .build(),
            )

            val response = ApiFactory.okHttpClient(debug = false)
                .newCall(Request.Builder().url(server.url("/")).build())
                .execute()

            assertEquals(-1L, response.body?.contentLength())
            val failure = runCatching { response.body!!.bytes() }.exceptionOrNull()
            assertTrue("was $failure", failure is ResponseBodyTooLargeException)
        } finally {
            server.close()
        }
    }
}
