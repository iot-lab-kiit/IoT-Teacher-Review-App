package `in`.iot.lab.kritique.shared.network

import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class V2ErrorTest {
    @Test
    fun ac0011_2_mapsTheContractHttpStatuses() = runTest {
        val invalidPage = openApiErrorExample(
            "VALIDATION_FAILED",
            "Check the query parameters.",
            """, "fields": {"limit": "OUT_OF_RANGE"}""",
        )
        val cases = listOf(
            ErrorCase(HttpStatusCode.BadRequest, invalidPage, AppError.Validation(mapOf("limit" to "OUT_OF_RANGE"))),
            ErrorCase(
                HttpStatusCode.UnprocessableEntity,
                invalidPage,
                AppError.Validation(mapOf("limit" to "OUT_OF_RANGE")),
            ),
            ErrorCase(
                HttpStatusCode.Unauthorized,
                openApiErrorExample("UNAUTHORIZED", "A valid Firebase ID token is required."),
                AppError.Unauthorized,
            ),
            ErrorCase(
                HttpStatusCode.Forbidden,
                openApiErrorExample("APP_CHECK_FAILED", "App attestation could not be verified."),
                AppError.Forbidden,
            ),
            ErrorCase(
                HttpStatusCode.NotFound,
                openApiErrorExample("NOT_FOUND", "Resource not found."),
                AppError.NotFound,
            ),
            ErrorCase(
                HttpStatusCode.Conflict,
                openApiErrorExample("ALREADY_REVIEWED", "You already reviewed this faculty member."),
                AppError.Conflict("ALREADY_REVIEWED"),
            ),
            ErrorCase(HttpStatusCode.UpgradeRequired, "", AppError.UpdateRequired),
            ErrorCase(
                HttpStatusCode.TooManyRequests,
                openApiErrorExample("RATE_LIMITED", "Try again later."),
                AppError.RateLimited(CONTRACT_RETRY_SECONDS),
                retryAfter = CONTRACT_RETRY_SECONDS.toString(),
            ),
            ErrorCase(
                HttpStatusCode.InternalServerError,
                openApiErrorExample("INTERNAL_ERROR", "The request could not be completed."),
                AppError.Server(OPENAPI_REQUEST_ID),
            ),
            ErrorCase(
                HttpStatusCode.ServiceUnavailable,
                openApiErrorExample("SERVICE_UNAVAILABLE", "The service is temporarily unavailable."),
                AppError.Server(OPENAPI_REQUEST_ID),
            ),
        )

        for (case in cases) {
            assertEquals(case.expected, readError(case.status, case.body, case.retryAfter), case.status.toString())
        }
    }

    @Test
    fun ac0011_2_handlesMissingOrMalformedErrorFields() = runTest {
        val malformed = "{ invalid json"
        assertEquals(AppError.Validation(emptyMap()), readError(HttpStatusCode.BadRequest, malformed))
        assertEquals(AppError.Server(null), readError(HttpStatusCode.InternalServerError, malformed))
        assertIs<AppError.Unknown>(readError(HttpStatusCode.Conflict, """{"error":{}}"""))

        for (delay in listOf(null, "-1", "2147483648", "soon")) {
            assertEquals(AppError.RateLimited(null), readError(HttpStatusCode.TooManyRequests, "", delay))
        }
    }
}

private data class ErrorCase(
    val status: HttpStatusCode,
    val body: String,
    val expected: AppError,
    val retryAfter: String? = null,
)

private const val CONTRACT_RETRY_SECONDS = 30

private suspend fun TestScope.readError(status: HttpStatusCode, body: String, retryAfter: String? = null): AppError =
    withMockV2Client(handler = {
        val headers = if (retryAfter == null) {
            headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
        } else {
            headersOf(
                HttpHeaders.ContentType to listOf(ContentType.Application.Json.toString()),
                HttpHeaders.RetryAfter to listOf(retryAfter),
            )
        }
        respond(body, status, headers)
    }) { client ->
        val result = client.requestNoContent(HttpMethod.Get, listOf("v2", "me"))
        assertIs<V2Result.Failure>(result).error
    }
