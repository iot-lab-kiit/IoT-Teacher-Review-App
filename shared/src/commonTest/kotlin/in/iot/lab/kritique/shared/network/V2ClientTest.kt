package `in`.iot.lab.kritique.shared.network

import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull

class V2ClientTest {
    @Test
    fun ac0011_1_decodesUniversityAndSendsContractMetadata() = runTest {
        val fixture = universityExample.replace(
            "\"providers\": [\"google\"]",
            "\"providers\": [\"google\", \"future-provider\"], \"futureField\": true",
        )
        val cursor = "opaque / +?=#%"

        withMockV2Client(handler = { request ->
            assertEquals(HttpMethod.Get, request.method)
            assertEquals("https://kritique.example/v2/universities", request.url.toString().substringBefore('?'))
            assertEquals(cursor, request.url.parameters["cursor"])
            assertEquals("20", request.url.parameters["limit"])
            assertEquals("3.0.0", request.headers["X-App-Version"])
            assertEquals("android", request.headers["X-Platform"])
            assertEquals("en-IN", request.headers[HttpHeaders.AcceptLanguage])
            assertEquals(OPENAPI_REQUEST_ID, request.headers["X-Request-Id"])
            respond(fixture, headers = jsonHeaders)
        }) { client ->
            val result = client.requestResource<UniversityPage>(
                HttpMethod.Get,
                listOf("v2", "universities"),
                query = mapOf("cursor" to cursor, "limit" to "20"),
                requestId = OPENAPI_REQUEST_ID,
            )

            val page = assertIs<V2Result.Success<UniversityPage>>(result).value
            val university = page.items.single()
            assertEquals("demo", university.slug)
            assertEquals(listOf(Provider.Google, Provider.Unknown), university.signInProviders)
            assertNull(page.nextCursor)
        }
    }

    @Test
    fun ac0011_1_decodesGetMeAccountExample() = runTest {
        withMockV2Client(handler = { request ->
            assertEquals("https://kritique.example/v2/me", request.url.toString())
            assertNull(request.headers["X-Request-Id"])
            respond(accountExample, headers = jsonHeaders)
        }) { client ->
            val result = client.requestResource<Account>(HttpMethod.Get, listOf("v2", "me"))
            assertEquals(Account("demo-account", "demo", false), assertIs<V2Result.Success<Account>>(result).value)
        }
    }

    @Test
    fun ac0011_1_encodesOpaqueBookmarkIdAndAcceptsEmpty204() = runTest {
        withMockV2Client(handler = { request ->
            assertEquals(HttpMethod.Delete, request.method)
            assertEquals("https://kritique.example/v2/me/bookmarks/faculty%2Fid%3F%23%25", request.url.toString())
            respond("", HttpStatusCode.NoContent)
        }) { client ->
            val result = client.requestNoContent(HttpMethod.Delete, listOf("v2", "me", "bookmarks", "faculty/id?#%"))
            assertEquals(Unit, assertIs<V2Result.Success<Unit>>(result).value)
        }
    }

    @Test
    fun ac0011_1_encodesJsonRequestBody() = runTest {
        val body = Json.parseToJsonElement(
            """
            {
              "facultyId": "demo-faculty",
              "rating": 4.5,
              "feedback": "The practice problems helped me understand the material."
            }
            """.trimIndent(),
        )
        withMockV2Client(handler = { request ->
            assertEquals(HttpMethod.Post, request.method)
            assertEquals("https://kritique.example/v2/reviews", request.url.toString())
            val content = assertIs<TextContent>(request.body)
            assertEquals(ContentType.Application.Json, content.contentType.withoutParameters())
            assertEquals(body, Json.parseToJsonElement(content.text))
            respond("""{"id":"demo-own-review"}""", HttpStatusCode.Created, jsonHeaders)
        }) { client ->
            val result = client.requestResource<CreatedReview>(HttpMethod.Post, listOf("v2", "reviews"), body = body)
            assertEquals(CreatedReview("demo-own-review"), assertIs<V2Result.Success<CreatedReview>>(result).value)
        }
    }

    @Test
    fun ac0011_1_keepsHealthAndReadinessProbesAtOriginRoot() = runTest {
        for (probe in listOf("healthz", "readyz")) {
            withMockV2Client(handler = { request ->
                assertEquals("https://kritique.example/$probe", request.url.toString())
                respond("""{"status":"ok"}""", headers = jsonHeaders)
            }) { client ->
                val result = client.requestResource<Probe>(HttpMethod.Get, listOf(probe))
                assertEquals(Probe("ok"), assertIs<V2Result.Success<Probe>>(result).value)
            }
        }
    }

    @Test
    fun ac0011_2_doesNotFollowRedirects() = runTest {
        var sends = 0
        withMockV2Client(handler = {
            sends += 1
            respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, "https://other.example/v2/me"))
        }) { client ->
            val result = client.requestResource<Account>(HttpMethod.Get, listOf("v2", "me"))
            assertIs<AppError.Unknown>(assertIs<V2Result.Failure>(result).error)
            assertEquals(1, sends)
        }
    }

    @Test
    fun ac0011_2_sanitizesMalformedSuccessBody() = runTest {
        val privateValue = "private-test-feedback"
        withMockV2Client(handler = {
            respond("""{"id":{"feedback":"$privateValue"}}""", headers = jsonHeaders)
        }) { client ->
            val result = client.requestResource<Account>(HttpMethod.Get, listOf("v2", "me"))
            val unknown = assertIs<AppError.Unknown>(assertIs<V2Result.Failure>(result).error)
            assertFalse(unknown.cause.stackTraceToString().contains(privateValue))
        }
    }
}

private val jsonHeaders = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())

@Serializable
private data class UniversityPage(val items: List<University>, val nextCursor: String?)

@Serializable
private data class University(val slug: String, val providers: List<String>) {
    val signInProviders: List<Provider>
        get() = providers.map { provider ->
            when (provider) {
                "google" -> Provider.Google
                "microsoft" -> Provider.Microsoft
                else -> Provider.Unknown
            }
        }
}

private enum class Provider { Google, Microsoft, Unknown }

@Serializable
private data class Account(val id: String, val universitySlug: String, val termsAcceptanceRequired: Boolean)

@Serializable
private data class Probe(val status: String)

@Serializable
private data class CreatedReview(val id: String)
