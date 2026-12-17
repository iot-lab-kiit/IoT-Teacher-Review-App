package `in`.iot.lab.kritique.shared.network

import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

@OptIn(ExperimentalCoroutinesApi::class)
class V2RetryTest {
    @Test
    fun ac0011_4_combinesTransportRetriesAndAuthReplayWithoutResettingEitherBudget() = runTest {
        val provider = RecordingTokenProvider()
        val sentTokens = mutableListOf<String?>()
        val sentAt = mutableListOf<Long>()
        val requestId = "synthetic-opaque-request-id"

        withMockV2Client(auth = V2Auth(provider), handler = { request ->
            assertEquals(requestId, request.headers["X-Request-Id"])
            sentTokens += request.headers[HttpHeaders.Authorization]
            sentAt += testScheduler.currentTime
            when (sentAt.size) {
                1 -> throw IOException("synthetic-offline")
                2 -> respond(unauthorizedBody, HttpStatusCode.Unauthorized)
                else -> respond(
                    "",
                    HttpStatusCode.ServiceUnavailable,
                    headersOf(HttpHeaders.RetryAfter, "0"),
                )
            }
        }) { client ->
            val result = client.requestNoContent(
                HttpMethod.Put,
                listOf("v2", "me", "bookmarks", "faculty-id"),
                requestId = requestId,
            )
            assertEquals(AppError.Server(null), result.failure())
            assertEquals<List<String?>>(
                listOf("Bearer token-1", "Bearer token-2", "Bearer token-3", "Bearer token-4"),
                sentTokens,
            )
            assertEquals(listOf(false, false, true, false), provider.refreshFlags)
            assertEquals(listOf(0L, FIRST_RETRY, FIRST_RETRY, TOTAL_BACKOFF), sentAt)
        }
    }

    @Test
    fun ac0011_4_neverRetriesRateLimitsOrPostAndPatchTransportFailures() = runTest {
        val calls = listOf(
            Triple(HttpMethod.Get, HttpStatusCode.TooManyRequests, AppError.RateLimited(RETRY_AFTER)),
            Triple(HttpMethod.Post, HttpStatusCode.ServiceUnavailable, AppError.Server(null)),
            Triple(HttpMethod.Patch, HttpStatusCode.ServiceUnavailable, AppError.Server(null)),
        )
        for ((method, status, expected) in calls) {
            val provider = RecordingTokenProvider()
            var sends = 0
            withMockV2Client(auth = V2Auth(provider), handler = {
                sends += 1
                respond("", status, headersOf(HttpHeaders.RetryAfter, RETRY_AFTER.toString()))
            }) { client ->
                assertEquals(expected, client.requestNoContent(method, mePath).failure())
                assertEquals(1, sends)
                assertEquals(listOf(false), provider.refreshFlags)
            }
        }
        assertEquals(0L, testScheduler.currentTime)
    }

    @Test
    fun ac0011_4_attemptTimeoutCanRetryButLogicalDeadlineStopsBackoff() = runTest {
        val config = mockV2Config.copy(attemptTimeoutMillis = ATTEMPT_DEADLINE, requestTimeoutMillis = LOGICAL_DEADLINE)
        val sentAt = mutableListOf<Long>()
        val provider = RecordingTokenProvider()

        withMockV2Client(config, auth = V2Auth(provider), handler = {
            sentAt += testScheduler.currentTime
            awaitCancellation()
        }) { client ->
            assertEquals(AppError.Offline, client.requestNoContent(HttpMethod.Get, mePath).failure())
            assertEquals(listOf(0L, ATTEMPT_DEADLINE + FIRST_RETRY), sentAt)
            assertEquals(listOf(false, false), provider.refreshFlags)
            assertEquals(LOGICAL_DEADLINE, testScheduler.currentTime)
        }
    }

    @Test
    fun ac0011_4_logicalDeadlineIncludesInitialLookupAndForceRefresh() = runTest {
        for (duringRefresh in listOf(false, true)) {
            val config = mockV2Config.copy(requestTimeoutMillis = LOGICAL_DEADLINE)
            val session = TokenSession()
            val provider = RecordingTokenProvider { refresh, _ ->
                if (!duringRefresh || refresh) awaitCancellation()
                TokenLookup.Available(session, "token")
            }
            var sends = 0
            withMockV2Client(
                config,
                auth = V2Auth(provider) { error("Unexpected rejection") },
                handler = {
                    sends += 1
                    respond(unauthorizedBody, HttpStatusCode.Unauthorized)
                },
            ) { client ->
                val start = testScheduler.currentTime
                assertEquals(AppError.Offline, client.requestNoContent(HttpMethod.Get, mePath).failure())
                assertEquals(if (duringRefresh) 1 else 0, sends)
                assertEquals(if (duringRefresh) listOf(false, true) else listOf(false), provider.refreshFlags)
                assertEquals(LOGICAL_DEADLINE, testScheduler.currentTime - start)
            }
        }
    }

    @Test
    fun ac0011_4_cancellationDuringBackoffStopsRetriesImmediately() = runTest {
        val provider = RecordingTokenProvider()
        var sends = 0
        var returned = false

        withMockV2Client(
            auth = V2Auth(provider) { error("Unexpected rejection") },
            handler = {
                sends += 1
                respond("", HttpStatusCode.ServiceUnavailable)
            },
        ) { client ->
            val request = launch {
                client.requestNoContent(HttpMethod.Get, mePath)
                returned = true
            }
            runCurrent()
            assertEquals(1, sends)
            request.cancelAndJoin()
            assertFalse(returned)
            assertEquals(1, sends)
            assertEquals(listOf(false), provider.refreshFlags)
            assertEquals(0L, testScheduler.currentTime)
        }
    }

    @Test
    fun ac0011_4_cancellationDuringTokenLookupPropagates() = runTest {
        val provider = RecordingTokenProvider { _, _ -> awaitCancellation() }
        var returned = false

        withMockV2Client(auth = V2Auth(provider), handler = { error("Unexpected HTTP send") }) { client ->
            val request = launch {
                client.requestNoContent(HttpMethod.Get, mePath)
                returned = true
            }
            runCurrent()
            request.cancelAndJoin()
            assertFalse(returned)
            assertEquals(listOf(false), provider.refreshFlags)
        }
    }
}

private const val RETRY_AFTER = 28
private const val FIRST_RETRY = 500L
private const val TOTAL_BACKOFF = 2_000L
private const val ATTEMPT_DEADLINE = 100L
private const val LOGICAL_DEADLINE = 800L
