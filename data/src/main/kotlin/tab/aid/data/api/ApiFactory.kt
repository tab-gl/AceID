package tab.aid.data.api

import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.ResponseBody
import okhttp3.logging.HttpLoggingInterceptor
import okio.Buffer
import okio.BufferedSource
import okio.ForwardingSource
import okio.buffer
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Builds the account-API client.
 *
 * Deliberate choices:
 * - No `HttpLoggingInterceptor` body logging in any build type: responses carry
 *   identity data. Debug builds log method and URL only, and headers are
 *   redacted, so a token can never reach logcat.
 * - Timeouts mirror the SDK's default network policy (10s connect/read) plus a
 *   short write timeout; retries live in the repository layer, not here, so a
 *   single user action maps to a bounded number of requests.
 * - Response bodies are bounded to the same 512 KiB the SDK uses
 *   (`src/core/http.ts`, `DEFAULT_MAX_RESPONSE_BYTES`). Without it, a hostile or
 *   broken proxy could hand the app an arbitrarily large body to buffer, which on
 *   a phone is a memory pressure problem rather than a slow screen.
 */
object ApiFactory {

    val json: Json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        coerceInputValues = true
    }

    /** The SDK's own body limit; see the class comment. */
    const val MAX_RESPONSE_BYTES: Long = 512L * 1024

    fun okHttpClient(debug: Boolean): OkHttpClient = OkHttpClient.Builder()
        // Check declared length before parsing, then enforce the same cap while streaming.
        // Transfer-encoded and otherwise unknown-length bodies cannot rely on Content-Length.
        .addInterceptor { chain ->
            val response = chain.proceed(chain.request())
            val body = response.body ?: return@addInterceptor response
            if (body.contentLength() > MAX_RESPONSE_BYTES) {
                response.close()
                throw ResponseBodyTooLargeException(MAX_RESPONSE_BYTES)
            }
            response.newBuilder()
                .body(LimitedResponseBody(body, MAX_RESPONSE_BYTES))
                .build()
        }
        // Account responses are private data and the guide asks clients to honour
        // `Cache-Control: no-store`. Saying so on every request keeps any intermediary
        // between the app and the service from holding a copy, and matches the SDK's
        // own request headers. `Accept` is set here for the same reason: one place, not
        // one per call site.
        .addInterceptor { chain ->
            val request = chain.request().newBuilder()
                .header("Accept", "application/json")
                .header("Cache-Control", "no-store")
                .build()
            chain.proceed(request)
        }
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        // Connection-failure retries live in the repository layer (the retry budget honours
        // Retry-After and distinguishes status codes), so OkHttp must not retry here too:
        // stacking the two would send up to six connection attempts for one user action.
        .retryOnConnectionFailure(false)
        .apply {
            if (debug) {
                addInterceptor(
                    HttpLoggingInterceptor().apply {
                        level = HttpLoggingInterceptor.Level.BASIC
                        redactHeader("Authorization")
                        redactHeader("Cookie")
                    },
                )
            }
        }
        .build()

    fun create(baseUrl: String, client: OkHttpClient): AceIdApi {
        // Fail fast with a typed, legible message instead of letting Retrofit throw its
        // "Expected URL scheme 'http' or 'https'" IllegalArgumentException deep inside the
        // first API call. A blank or relative issuer is a configuration problem, not a
        // transport one, and must be surfaced as misconfigured before any request is made.
        require(baseUrl.isNotBlank() && (baseUrl.startsWith("https://") || baseUrl.startsWith("http://"))) {
            "Ace ID issuer must be an http(s) URL; was '${if (baseUrl.isBlank()) "<blank>" else baseUrl}'"
        }
        val normalized = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"
        return Retrofit.Builder()
            .baseUrl(normalized)
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(AceIdApi::class.java)
    }
}

/** An HTTP response exceeded the memory-safety limit imposed by the account client. */
internal class ResponseBodyTooLargeException(maxBytes: Long) :
    IOException("Response body exceeds the $maxBytes-byte limit")

/** Enforces a byte cap even when the server streams a response without Content-Length. */
private class LimitedResponseBody(
    private val delegate: ResponseBody,
    private val maxBytes: Long,
) : ResponseBody() {

    private val boundedSource: BufferedSource by lazy {
        object : ForwardingSource(delegate.source()) {
            private var totalRead = 0L

            override fun read(sink: Buffer, byteCount: Long): Long {
                if (byteCount == 0L) return 0L
                if (totalRead == maxBytes) {
                    val probe = Buffer()
                    val extra = super.read(probe, 1L)
                    if (extra == -1L) return -1L
                    delegate.close()
                    throw ResponseBodyTooLargeException(maxBytes)
                }
                val permitted = minOf(byteCount, maxBytes - totalRead)
                val read = super.read(sink, permitted)
                if (read > 0L) totalRead += read
                return read
            }
        }.buffer()
    }

    override fun contentType() = delegate.contentType()

    override fun contentLength() = delegate.contentLength()

    override fun source(): BufferedSource = boundedSource
}
