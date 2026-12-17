package `in`.iot.lab.kritique.shared.network

import io.ktor.http.HttpMethod
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class V2DeadlineTest {
    @Test
    fun ac0011_2_reportsOfflineOnAttemptTimeout() = runTest {
        val config = mockV2Config.copy(attemptTimeoutMillis = SHORT_DEADLINE, requestTimeoutMillis = LONG_DEADLINE)
        assertOfflineAtShortDeadline(config)
    }

    @Test
    fun ac0011_2_reportsOfflineOnLogicalTimeout() = runTest {
        val config = mockV2Config.copy(attemptTimeoutMillis = LONG_DEADLINE, requestTimeoutMillis = SHORT_DEADLINE)
        assertOfflineAtShortDeadline(config)
    }

    @Test
    fun ac0011_2_propagatesCallerCancellation() = runTest {
        val started = CompletableDeferred<Unit>()
        var returnedResult = false

        withMockV2Client(handler = {
            started.complete(Unit)
            awaitCancellation()
        }) { client ->
            val request = launch {
                client.requestNoContent(HttpMethod.Get, listOf("v2", "me"))
                returnedResult = true
            }
            started.await()
            request.cancelAndJoin()
            assertFalse(returnedResult)
        }
    }

    private suspend fun TestScope.assertOfflineAtShortDeadline(config: V2ClientConfig) {
        var sent = false
        withMockV2Client(config, handler = {
            sent = true
            awaitCancellation()
        }) { client ->
            val start = testScheduler.currentTime
            val result = client.requestNoContent(HttpMethod.Post, listOf("v2", "me"))
            assertEquals(AppError.Offline, assertIs<V2Result.Failure>(result).error)
            assertEquals(SHORT_DEADLINE, testScheduler.currentTime - start)
        }
        assertTrue(sent)
    }
}

private const val SHORT_DEADLINE = 50L
private const val LONG_DEADLINE = 500L
