package app.margin.core.data.repo

enum class ConnectionTestOutcome {
    CONNECTED,
    KEY_REJECTED,
    NO_CONNECTION,
    UNEXPECTED_ERROR,
}

data class ConnectionTestResult(
    val outcome: ConnectionTestOutcome,
    val message: String?,
)

interface ConnectionTester {
    suspend fun test(apiKey: String): ConnectionTestResult
}
