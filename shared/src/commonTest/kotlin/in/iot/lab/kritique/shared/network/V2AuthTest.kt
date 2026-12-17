package `in`.iot.lab.kritique.shared.network

import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertSame

class V2AuthTest {
    @Test
    fun ac0011_3_publicOperationsSkipLookupAndProtectedRequestsFetchFreshTokens() = runTest {
        val provider = RecordingTokenProvider()
        val sentTokens = mutableListOf<String?>()

        withMockV2Client(auth = V2Auth(provider), handler = { request ->
            sentTokens += request.headers[HttpHeaders.Authorization]
            respond("", HttpStatusCode.NoContent)
        }) { client ->
            for (path in listOf(listOf("healthz"), listOf("readyz"), listOf("v2", "universities"))) {
                assertIs<V2Result.Success<Unit>>(client.requestNoContent(HttpMethod.Get, path))
            }
            repeat(2) {
                assertIs<V2Result.Success<Unit>>(client.requestNoContent(HttpMethod.Get, mePath))
            }
            assertEquals(
                listOf(null, null, null, "Bearer token-1", "Bearer token-2"),
                sentTokens,
            )
            assertEquals(listOf(false, false), provider.refreshFlags)
        }
    }

    @Test
    fun ac0011_3_signedOutAndProviderFailuresDoNotSendOrRejectTheSession() = runTest {
        val exceptions = listOf(
            null,
            IOException(PRIVATE_PROVIDER_MESSAGE),
            IllegalStateException(PRIVATE_PROVIDER_MESSAGE),
        )
        for (exception in exceptions) {
            val provider = RecordingTokenProvider { _, _ ->
                exception?.let { throw it }
                TokenLookup.SignedOut
            }
            withMockV2Client(
                auth = V2Auth(provider) { error("Unexpected rejection") },
                handler = { error("Unexpected HTTP send") },
            ) { client ->
                val error = client.requestNoContent(HttpMethod.Get, mePath).failure()
                when (exception) {
                    null -> assertEquals(AppError.Unauthorized, error)
                    is IOException -> assertEquals(AppError.Offline, error)
                    else -> {
                        val cause = assertIs<AppError.Unknown>(error).cause
                        assertFalse(cause.stackTraceToString().contains(PRIVATE_PROVIDER_MESSAGE))
                    }
                }
                assertEquals(listOf(false), provider.refreshFlags)
            }
        }
    }

    @Test
    fun mapsNativeFailureResultsWithoutSendingOrRejectingTheSession() = runTest {
        for (lookup in listOf(TokenLookup.Offline, TokenLookup.Unavailable)) {
            val provider = RecordingTokenProvider { _, _ -> lookup }
            withMockV2Client(
                auth = V2Auth(provider) { error("Unexpected rejection") },
                handler = { error("Unexpected HTTP send") },
            ) { client ->
                val error = client.requestNoContent(HttpMethod.Get, mePath).failure()
                if (lookup == TokenLookup.Offline) {
                    assertEquals(AppError.Offline, error)
                } else {
                    assertEquals("Token acquisition failed", assertIs<AppError.Unknown>(error).cause.message)
                }
                assertEquals(listOf(false), provider.refreshFlags)
            }
        }
    }

    @Test
    fun ac0011_4_replaysOnlyWithTheRefreshedTokenAndRejectsOnlyTheOriginatingSession() = runTest {
        for (replayStatus in listOf(HttpStatusCode.NoContent, HttpStatusCode.Unauthorized)) {
            val provider = RecordingTokenProvider()
            val sentTokens = mutableListOf<String?>()
            val rejected = mutableListOf<TokenSession>()
            val replacement = TokenSession()
            var active: TokenSession? = provider.session

            withMockV2Client(
                auth = V2Auth(provider) {
                    rejected += it
                    if (active === it) active = null
                },
                handler = { request ->
                    sentTokens += request.headers[HttpHeaders.Authorization]
                    if (sentTokens.size == 1) {
                        respond(unauthorizedBody, HttpStatusCode.Unauthorized)
                    } else {
                        active = replacement
                        respond(unauthorizedBody, replayStatus)
                    }
                },
            ) { client ->
                val result = client.requestNoContent(HttpMethod.Get, mePath)
                if (replayStatus == HttpStatusCode.NoContent) {
                    assertIs<V2Result.Success<Unit>>(result)
                    assertEquals(emptyList(), rejected)
                } else {
                    assertEquals(AppError.Unauthorized, result.failure())
                    assertSame(provider.session, rejected.single())
                }
                assertSame(replacement, active)
                assertEquals<List<String?>>(listOf("Bearer token-1", "Bearer token-2"), sentTokens)
                assertEquals(listOf(false, true), provider.refreshFlags)
                assertEquals(listOf(null, provider.session), provider.expectedSessions)
            }
        }
    }

    @Test
    fun ac0011_4_abortsIfAnAccountSwitchesBetweenSends() = runTest {
        for (firstStatus in listOf(HttpStatusCode.Unauthorized, HttpStatusCode.ServiceUnavailable)) {
            val original = TokenSession()
            val replacement = TokenSession()
            val provider = RecordingTokenProvider { _, lookup ->
                val session = if (lookup == 1) original else replacement
                TokenLookup.Available(session, "token-$lookup")
            }
            var sends = 0
            withMockV2Client(
                auth = V2Auth(provider) { error("Unexpected rejection") },
                handler = {
                    sends += 1
                    assertEquals("Bearer token-1", it.headers[HttpHeaders.Authorization])
                    respond(unauthorizedBody, firstStatus)
                },
            ) { client ->
                assertEquals(AppError.Unauthorized, client.requestNoContent(HttpMethod.Get, mePath).failure())
                assertEquals(1, sends)
                assertEquals(listOf(false, firstStatus == HttpStatusCode.Unauthorized), provider.refreshFlags)
            }
        }
    }

    @Test
    fun ac0011_4_refreshNetworkFailureEndsWithoutReplayOrRejection() = runTest {
        val original = TokenSession()
        val provider = RecordingTokenProvider { refresh, _ ->
            if (refresh) throw IOException(PRIVATE_PROVIDER_MESSAGE)
            TokenLookup.Available(original, "original-token")
        }
        var sends = 0
        withMockV2Client(
            auth = V2Auth(provider) { error("Unexpected rejection") },
            handler = {
                sends += 1
                respond(unauthorizedBody, HttpStatusCode.Unauthorized)
            },
        ) { client ->
            assertEquals(AppError.Offline, client.requestNoContent(HttpMethod.Get, mePath).failure())
            assertEquals(1, sends)
            assertEquals(listOf(false, true), provider.refreshFlags)
        }
    }

    @Test
    fun ac0011_4_unreplayedAuthResponsesDoNotRejectTheSession() = runTest {
        val unauthorized = HttpStatusCode.Unauthorized
        val forbidden = HttpStatusCode.Forbidden
        val cases = listOf(
            AuthCase(
                HttpMethod.Get,
                listOf("v2", "universities"),
                unauthorized,
                unauthorizedBody,
                AppError.Unauthorized,
                isPublic = true,
            ),
            AuthCase(HttpMethod.Post, mePath, unauthorized, unauthorizedBody, AppError.Unauthorized),
            AuthCase(
                HttpMethod.Patch,
                listOf("v2", "reviews", "review-id"),
                unauthorized,
                unauthorizedBody,
                AppError.Unauthorized,
            ),
            AuthCase(HttpMethod.Get, mePath, unauthorized, "{ malformed", AppError.Unauthorized),
            AuthCase(
                HttpMethod.Get,
                mePath,
                forbidden,
                openApiErrorExample("APP_CHECK_FAILED", "Synthetic App Check failure"),
                AppError.Forbidden,
            ),
        )

        for (case in cases) {
            val provider = RecordingTokenProvider()
            var sends = 0
            withMockV2Client(
                auth = V2Auth(provider) { error("Unexpected rejection") },
                handler = {
                    sends += 1
                    respond(case.body, case.status)
                },
            ) { client ->
                assertEquals(case.error, client.requestNoContent(case.method, case.path).failure())
                assertEquals(1, sends)
                val lookupFlags = if (case.isPublic) emptyList() else listOf(false)
                assertEquals(lookupFlags, provider.refreshFlags)
            }
        }
    }
}

internal class RecordingTokenProvider(
    private val lookup: (suspend (forceRefresh: Boolean, call: Int) -> TokenLookup)? = null,
) : TokenProvider {
    val session = TokenSession()
    val refreshFlags = mutableListOf<Boolean>()

    val expectedSessions = mutableListOf<TokenSession?>()

    override suspend fun idToken(forceRefresh: Boolean, expectedSession: TokenSession?): TokenLookup {
        expectedSessions += expectedSession
        refreshFlags += forceRefresh
        val call = refreshFlags.size
        return lookup?.invoke(forceRefresh, call) ?: TokenLookup.Available(session, "token-$call")
    }
}

internal fun V2Result<*>.failure(): AppError = assertIs<V2Result.Failure>(this).error

internal val mePath = listOf("v2", "me")
internal val unauthorizedBody = openApiErrorExample("UNAUTHORIZED", "Synthetic unauthorized response")

private const val PRIVATE_PROVIDER_MESSAGE = "synthetic-private-provider-exception"

private data class AuthCase(
    val method: HttpMethod,
    val path: List<String>,
    val status: HttpStatusCode,
    val body: String,
    val error: AppError,
    val isPublic: Boolean = false,
)
