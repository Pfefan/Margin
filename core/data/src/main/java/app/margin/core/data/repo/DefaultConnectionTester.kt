package app.margin.core.data.repo

import app.margin.core.data.api.ApiResult
import app.margin.core.data.api.TokenExchangeClient
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
internal class DefaultConnectionTester
    @Inject
    constructor(
        private val tokenExchangeClient: TokenExchangeClient,
    ) : ConnectionTester {
        override suspend fun test(apiKey: String): ConnectionTestResult =
            when (val result = tokenExchangeClient.exchange(apiKey)) {
                is ApiResult.Success -> {
                    ConnectionTestResult(ConnectionTestOutcome.CONNECTED, null)
                }

                is ApiResult.KeyRejected -> {
                    ConnectionTestResult(ConnectionTestOutcome.KEY_REJECTED, "HTTP ${result.code}")
                }

                is ApiResult.NetworkFailure -> {
                    ConnectionTestResult(ConnectionTestOutcome.NO_CONNECTION, result.cause)
                }

                is ApiResult.NoContent -> {
                    ConnectionTestResult(ConnectionTestOutcome.UNEXPECTED_ERROR, "empty response at ${result.path}")
                }

                is ApiResult.HttpFailure -> {
                    ConnectionTestResult(ConnectionTestOutcome.UNEXPECTED_ERROR, "HTTP ${result.code} at ${result.path}")
                }

                is ApiResult.ParseFailure -> {
                    ConnectionTestResult(ConnectionTestOutcome.UNEXPECTED_ERROR, result.cause)
                }
            }
    }
