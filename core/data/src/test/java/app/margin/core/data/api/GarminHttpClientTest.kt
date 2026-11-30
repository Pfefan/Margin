package app.margin.core.data.api

import java.time.Duration
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.builtins.serializer
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

internal class GarminHttpClientTest {
    private lateinit var server: MockWebServer
    private lateinit var client: GarminHttpClient
    private lateinit var tokenSource: RecordingTokenSource
    private lateinit var config: GarminApiConfig

    @BeforeEach
    fun setUp() {
        server = MockWebServer()
        server.start()
        config =
            GarminApiConfig(
                baseUrl = server.url("/").toString().trimEnd('/'),
                allowedHost = server.hostName,
                perCallDelay = Duration.ZERO,
            )
        tokenSource = RecordingTokenSource()
        client =
            GarminHttpClient(
                httpClient = OkHttpClient(),
                tokenSource = tokenSource,
                apiConfig = config,
            )
    }

    @AfterEach
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `token exchange 401 yields KeyRejected`() =
        runTest {
            server.enqueue(MockResponse().setResponseCode(401))
            val exchange = TokenExchangeClient(OkHttpClient(), config)
            val result = exchange.exchange("key")
            assertTrue(result is ApiResult.KeyRejected)
            assertEquals(401, (result as ApiResult.KeyRejected).code)
        }

    @Test
    fun `token exchange 403 yields KeyRejected`() =
        runTest {
            server.enqueue(MockResponse().setResponseCode(403))
            val exchange = TokenExchangeClient(OkHttpClient(), config)
            val result = exchange.exchange("key")
            assertTrue(result is ApiResult.KeyRejected)
            assertEquals(403, (result as ApiResult.KeyRejected).code)
        }

    @Test
    fun `token exchange 500 yields HttpFailure not KeyRejected`() =
        runTest {
            server.enqueue(MockResponse().setResponseCode(500))
            val exchange = TokenExchangeClient(OkHttpClient(), config)
            val result = exchange.exchange("key")
            assertTrue(result is ApiResult.HttpFailure)
            assertEquals(500, (result as ApiResult.HttpFailure).code)
        }

    @Test
    fun `data call 401 refreshes once then reports KeyRejected`() =
        runTest {
            server.enqueue(MockResponse().setResponseCode(401))
            server.enqueue(MockResponse().setResponseCode(401))
            val result = client.get("/hrv-service/hrv/2026-01-01", serializer = String.serializer())
            assertTrue(result is ApiResult.KeyRejected)
            assertEquals(1, tokenSource.refreshCount)
            assertEquals(2, server.requestCount)
        }

    @Test
    fun `data call 401 then success after refresh`() =
        runTest {
            server.enqueue(MockResponse().setResponseCode(401))
            server.enqueue(MockResponse().setResponseCode(200).setBody("\"value\""))
            val result = client.get("/hrv-service/hrv/2026-01-01", serializer = String.serializer())
            assertTrue(result is ApiResult.Success)
            assertEquals(1, tokenSource.refreshCount)
            assertEquals("value", (result as ApiResult.Success).value)
        }

    @Test
    fun `204 yields NoContent`() =
        runTest {
            server.enqueue(MockResponse().setResponseCode(204))
            val result = client.get("/hrv-service/hrv/2026-01-01", serializer = String.serializer())
            assertTrue(result is ApiResult.NoContent)
        }

    @Test
    fun `429 backs off and retries`() =
        runTest {
            server.enqueue(MockResponse().setResponseCode(429))
            server.enqueue(MockResponse().setResponseCode(200).setBody("\"value\""))
            val result = client.get("/hrv-service/hrv/2026-01-01", serializer = String.serializer())
            assertTrue(result is ApiResult.Success)
            assertEquals(2, server.requestCount)
        }

    @Test
    fun `request to a host outside the allowlist is rejected`() {
        val strictConfig = config.copy(allowedHost = "personal.connectapi.garmin.com")
        val guarded =
            OkHttpClient
                .Builder()
                .addInterceptor(GarminHttpClient.hostAllowlistInterceptor(strictConfig))
                .build()
        val request =
            Request
                .Builder()
                .url(server.url("/hrv-service/hrv/2026-01-01"))
                .build()
        assertThrows<java.io.IOException> { guarded.newCall(request).execute() }
        assertEquals(0, server.requestCount)
    }

    private class RecordingTokenSource : BearerTokenSource {
        var refreshCount = 0

        override suspend fun bearerToken(): String = "stale-token"

        override suspend fun refresh(): String? {
            refreshCount++
            return "stale-token"
        }
    }
}
