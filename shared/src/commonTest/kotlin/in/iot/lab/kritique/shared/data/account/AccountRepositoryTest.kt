package `in`.iot.lab.kritique.shared.data.account

import `in`.iot.lab.kritique.shared.domain.account.Account
import `in`.iot.lab.kritique.shared.network.AppError
import `in`.iot.lab.kritique.shared.network.TokenLookup
import `in`.iot.lab.kritique.shared.network.TokenProvider
import `in`.iot.lab.kritique.shared.network.TokenSession
import `in`.iot.lab.kritique.shared.network.V2Auth
import `in`.iot.lab.kritique.shared.network.V2Result
import `in`.iot.lab.kritique.shared.network.accountExample
import `in`.iot.lab.kritique.shared.network.openApiErrorExample
import `in`.iot.lab.kritique.shared.network.withMockV2Client
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.fail

class AccountRepositoryTest {
    // AC-0017-1: getMe and ensureMe decode the published Account example.
    @Test
    fun ac0017_1_getMeDecodesTheAccount() = runTest {
        withMockV2Client(handler = { request ->
            assertEquals(HttpMethod.Get, request.method)
            assertEquals("https://kritique.example/v2/me", request.url.toString())
            assertEquals("Bearer fixture-token", request.headers[HttpHeaders.Authorization])
            respond(accountExample, headers = json)
        }) { client ->
            val account = assertIs<V2Result.Success<Account>>(AccountRepository(client).getMe()).value
            assertEquals("demo-account", account.id)
            assertEquals("Quiet Finch", account.anonName)
            assertEquals("demo", account.universitySlug)
            assertNull(account.photoUrl)
            assertEquals("demo-terms-1", account.termsVersion)
            assertFalse(account.termsAcceptanceRequired)
        }
    }

    @Test
    fun ac0017_1_ensureMeAcceptsCreatedAndExisting() = runTest {
        for (status in listOf(HttpStatusCode.Created, HttpStatusCode.OK)) {
            withMockV2Client(handler = { request ->
                assertEquals(HttpMethod.Put, request.method)
                assertEquals("https://kritique.example/v2/me", request.url.toString())
                respond(accountExample, status, json)
            }) { client ->
                val account = assertIs<V2Result.Success<Account>>(AccountRepository(client).ensureMe()).value
                assertEquals("demo-account", account.id)
            }
        }
    }

    @Test
    fun ac0017_1_getMeMapsMissingAccount() = runTest {
        withMockV2Client(handler = {
            respond(openApiErrorExample("NOT_FOUND", "Not found."), HttpStatusCode.NotFound, json)
        }) { client ->
            assertEquals(V2Result.Failure(AppError.NotFound), AccountRepository(client).getMe())
        }
    }

    // AC-0017-2: deleteMe only deletes the account of the confirmed session.
    @Test
    fun ac0017_2_deleteMeTargetsTheConfirmedSession() = runTest {
        val session = TokenSession()
        val auth = V2Auth(TokenProvider { _, _ -> TokenLookup.Available(session, "delete-token") })
        withMockV2Client(auth = auth, handler = { request ->
            assertEquals(HttpMethod.Delete, request.method)
            assertEquals("https://kritique.example/v2/me", request.url.toString())
            assertEquals("Bearer delete-token", request.headers[HttpHeaders.Authorization])
            respond("", HttpStatusCode.NoContent)
        }) { client ->
            assertEquals(V2Result.Success(Unit), AccountRepository(client).deleteMe(session))
        }
    }

    @Test
    fun ac0017_2_deleteMeSendsNothingAfterTheSessionChanged() = runTest {
        val confirmed = TokenSession()
        val replacement = TokenSession()
        val auth = V2Auth(TokenProvider { _, _ -> TokenLookup.Available(replacement, "new-token") })
        withMockV2Client(auth = auth, handler = { fail("A changed session must not send a delete") }) { client ->
            assertEquals(V2Result.Failure(AppError.Unauthorized), AccountRepository(client).deleteMe(confirmed))
        }
    }

    private val json = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
}
