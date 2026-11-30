package app.margin.app.settings

import app.margin.app.R
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Test

internal class SyncResultMappingTest {
    @Test
    fun mapsEveryKnownTokenToAResource() {
        val tokens =
            listOf("success", "partial", "network", "retry", "key_rejected", "parse", "db_unreadable", "http_404", "http_500")
        tokens.forEach { token ->
            val resource = resultKey(token)
            assertNotEquals(0, resource) { "no resource for $token" }
        }
    }

    @Test
    fun unknownTokenMapsToZero() {
        assertEquals(0, resultKey("unknown_token"))
    }

    @Test
    fun httpTokensAllMapToHttpErrorResource() {
        assertEquals(R.string.settings_sync_last_result_http_error, resultKey("http_404"))
        assertEquals(R.string.settings_sync_last_result_http_error, resultKey("http_500"))
    }
}
