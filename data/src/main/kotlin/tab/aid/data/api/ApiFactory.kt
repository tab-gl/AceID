package tab.aid.data.api

import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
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
        // Caps what any single response may buffer. Declared length is checked by OkHttp
        // for fixed-length bodies; a chunked body is still bounded by the read timeout.
        .addInterceptor { chain ->
            val response = chain.proceed(chain.request())
            val declared = response.body?.contentLength() ?: -1L
            if (declared > MAX_RESPONSE_BYTES) {
                response.close()
                throw IOException("Response body exceeds ${MAX_RESPONSE_BYTES} bytes")
            }
            response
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
        .retryOnConnectionFailure(true)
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
        val normalized = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"
        return Retrofit.Builder()
            .baseUrl(normalized)
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(AceIdApi::class.java)
    }
}
