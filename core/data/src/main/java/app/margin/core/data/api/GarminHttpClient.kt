package app.margin.core.data.api

import java.io.IOException
import java.time.Duration
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.KSerializer
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request

internal const val DEFAULT_PER_CALL_DELAY_MILLIS = 500L
internal const val DEFAULT_MAX_ATTEMPTS_ON_429 = 3
internal const val HTTP_UNAUTHORIZED = 401
internal const val HTTP_FORBIDDEN = 403
internal const val HTTP_TOO_MANY_REQUESTS = 429
internal const val HTTP_NO_CONTENT = 204
internal const val BACKOFF_BASE_MILLIS = 1000L

internal sealed interface RetryDecision<out T> {
    data object RetryAfterRefresh : RetryDecision<Nothing>

    data class RetryAfterBackoff(
        val millis: Long,
    ) : RetryDecision<Nothing>

    data class Finish<T>(
        val result: ApiResult<T>,
    ) : RetryDecision<T>
}

internal data class GarminApiConfig(
    val baseUrl: String,
    val allowedHost: String,
    val perCallDelay: Duration = Duration.ofMillis(DEFAULT_PER_CALL_DELAY_MILLIS),
    val maxAttemptsOn429: Int = DEFAULT_MAX_ATTEMPTS_ON_429,
)

interface BearerTokenSource {
    suspend fun bearerToken(): String?

    suspend fun refresh(): String? = null
}

@Singleton
internal class GarminHttpClient
    @Inject
    constructor(
        private val httpClient: OkHttpClient,
        private val tokenSource: BearerTokenSource,
        private val apiConfig: GarminApiConfig,
    ) {
        private val callMutex = Mutex()

        suspend fun <T> get(
            path: String,
            query: Map<String, String> = emptyMap(),
            serializer: KSerializer<T>,
        ): ApiResult<T> =
            callMutex.withLock {
                executeWithRetry(path) { bearer -> getOnce(path, query, bearer, serializer) }
            }

        private suspend fun <T> executeWithRetry(
            path: String,
            block: suspend (bearer: String) -> ApiResult<T>,
        ): ApiResult<T> {
            var attempt = 0
            var refreshed = false
            while (true) {
                delay(apiConfig.perCallDelay.toMillis())
                val bearer =
                    tokenSource.bearerToken()
                        ?: return ApiResult.KeyRejected(HTTP_UNAUTHORIZED, path)
                val result = block(bearer)
                when (val next = nextAction(result, refreshed, attempt)) {
                    is RetryDecision.RetryAfterRefresh -> {
                        tokenSource.refresh()
                        refreshed = true
                    }

                    is RetryDecision.RetryAfterBackoff -> {
                        delay(next.millis)
                        attempt++
                    }

                    is RetryDecision.Finish<T> -> {
                        return next.result
                    }
                }
            }
        }

        private fun <T> nextAction(
            result: ApiResult<T>,
            refreshed: Boolean,
            attempt: Int,
        ): RetryDecision<T> {
            if (result is ApiResult.HttpFailure && result.code == HTTP_UNAUTHORIZED && !refreshed) {
                return RetryDecision.RetryAfterRefresh
            }
            if (result is ApiResult.HttpFailure && result.code == HTTP_UNAUTHORIZED && refreshed) {
                return RetryDecision.Finish(ApiResult.KeyRejected(result.code, result.path))
            }
            if (result is ApiResult.HttpFailure && result.code == HTTP_TOO_MANY_REQUESTS &&
                attempt < apiConfig.maxAttemptsOn429 - 1
            ) {
                return RetryDecision.RetryAfterBackoff(backoffMillis(attempt))
            }
            return RetryDecision.Finish(result)
        }

        private fun <T> getOnce(
            path: String,
            query: Map<String, String>,
            bearer: String,
            serializer: KSerializer<T>,
        ): ApiResult<T> {
            val url =
                (apiConfig.baseUrl + path).toHttpUrlOrNull()
                    ?: return ApiResult.ParseFailure("bad base url", path)
            val urlBuilder = url.newBuilder()
            query.forEach { (key, value) -> urlBuilder.addQueryParameter(key, value) }
            val request =
                Request
                    .Builder()
                    .url(urlBuilder.build())
                    .header("Authorization", "Bearer $bearer")
                    .header("Accept", "application/json")
                    .get()
                    .build()
            return try {
                httpClient.newCall(request).execute().use { response ->
                    when {
                        response.code == HTTP_NO_CONTENT -> ApiResult.NoContent(path)
                        !response.isSuccessful -> ApiResult.HttpFailure(response.code, path)
                        else -> parseBody(response.body.string(), path, serializer)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                ApiResult.NetworkFailure(e.message ?: "io error", path)
            }
        }

        private fun <T> parseBody(
            body: String,
            path: String,
            serializer: KSerializer<T>,
        ): ApiResult<T> =
            when (val outcome = GarminJson.decode(serializer, body)) {
                is DecodeOutcome.Decoded -> ApiResult.Success(outcome.value)
                is DecodeOutcome.Missing -> ApiResult.ParseFailure("empty body", path)
                is DecodeOutcome.Failed -> ApiResult.ParseFailure(outcome.reason, path)
            }

        companion object {
            const val TOKEN_PATH = "/personalapitoken-service/personal-api/personal-api-key/token"

            fun backoffMillis(attempt: Int): Long = BACKOFF_BASE_MILLIS * (1L shl attempt)

            fun hostAllowlistInterceptor(config: GarminApiConfig): Interceptor =
                Interceptor { chain ->
                    val host = chain.request().url.host
                    if (host != config.allowedHost) {
                        throw IOException("host $host not allowed; only ${config.allowedHost} is permitted")
                    }
                    chain.proceed(chain.request())
                }
        }
    }
