package `in`.iot.lab.kritique.shared.network

import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals

class V2LoggingTest {
    @Test
    fun ac0011_5_debugLogsOnlySafeRouteMethodAndStatusAndReleaseLogsNothing() = runTest {
        val sentinels = mapOf(
            "token" to "sentinel-credential",
            "rawId" to "sentinel-identifier/#?",
            "query" to "sentinel-search-query",
            "body" to "sentinel-private-review",
            "message" to "sentinel-backend-prose",
            "exception" to "sentinel-exception-text",
            "requestId" to "sentinel-request-id",
        )
        val session = TokenSession()
        val provider = TokenProvider { _, _ -> TokenLookup.Available(session, sentinels.getValue("token")) }

        for (debug in listOf(true, false)) {
            val logs = mutableListOf<String>()
            var sends = 0
            withMockV2Client(
                mockV2Config.copy(debug = debug),
                auth = V2Auth(provider),
                log = { logs += it },
                handler = { request ->
                    sends += 1
                    assertEquals("Bearer " + sentinels.getValue("token"), request.headers[HttpHeaders.Authorization])
                    if (sends == 2) throw IOException(sentinels.getValue("exception"))
                    respond(
                        openApiErrorExample("APP_CHECK_FAILED", sentinels.getValue("message")),
                        HttpStatusCode.Forbidden,
                        headersOf("X-Request-Id", sentinels.getValue("requestId")),
                    )
                },
            ) { client ->
                val path = listOf("v2", "reviews", sentinels.getValue("rawId"))
                repeat(2) {
                    client.requestNoContent(
                        HttpMethod.Patch,
                        path,
                        query = mapOf("q" to sentinels.getValue("query")),
                        body = JsonPrimitive(sentinels.getValue("body")),
                        requestId = sentinels.getValue("requestId"),
                    )
                }
                assertEquals(2, sends)
                assertEquals(if (debug) listOf("PATCH /v2/reviews/{reviewId} 403") else emptyList(), logs)
            }
        }
    }
}
