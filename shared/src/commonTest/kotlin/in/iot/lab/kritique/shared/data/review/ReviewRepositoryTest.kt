package `in`.iot.lab.kritique.shared.data.review

import `in`.iot.lab.kritique.shared.domain.review.NewReview
import `in`.iot.lab.kritique.shared.domain.review.Review
import `in`.iot.lab.kritique.shared.domain.review.ReviewCriteria
import `in`.iot.lab.kritique.shared.domain.review.ReviewEdit
import `in`.iot.lab.kritique.shared.domain.review.ReviewMutationError
import `in`.iot.lab.kritique.shared.domain.review.ReviewPage
import `in`.iot.lab.kritique.shared.domain.review.ReviewSort
import `in`.iot.lab.kritique.shared.domain.review.ReviewStatus
import `in`.iot.lab.kritique.shared.network.AppError
import `in`.iot.lab.kritique.shared.network.V2Result
import `in`.iot.lab.kritique.shared.network.openApiErrorExample
import `in`.iot.lab.kritique.shared.network.withMockV2Client
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReviewRepositoryTest {
    // AC-0017-3: faculty reviews and history decode the published ReviewPage examples.
    @Test
    fun ac0017_3_listsFacultyReviewsWithSortAndCursor() = runTest {
        withMockV2Client(handler = { request ->
            assertEquals(HttpMethod.Get, request.method)
            assertEquals(
                "https://kritique.example/v2/faculty/demo-faculty/reviews",
                request.url.toString().substringBefore('?'),
            )
            assertEquals("helpful", request.url.parameters["sort"])
            assertEquals("cursor+/=", request.url.parameters["cursor"])
            assertEquals("10", request.url.parameters["limit"])
            respond(page(publishedReview), headers = json)
        }) { client ->
            val result = ReviewRepository(client).listFacultyReviews(
                "demo-faculty",
                ReviewSort.Helpful,
                limit = 10,
                cursor = "cursor+/=",
            )
            val review = assertIs<V2Result.Success<ReviewPage>>(result).value.items.single()
            assertEquals("demo-review", review.id)
            assertEquals("Curious Finch", review.author.anonName)
            assertEquals(4.5, review.rating)
            assertEquals(ReviewStatus.Published, review.status)
            assertEquals(1, review.replyCount)
            assertEquals(2, review.upvotes)
            assertNull(review.criteria)
        }
    }

    @Test
    fun ac0017_3_listsMyReviewsIncludingPending() = runTest {
        withMockV2Client(handler = { request ->
            assertEquals("https://kritique.example/v2/me/reviews?limit=20", request.url.toString())
            respond(page(ownReview), headers = json)
        }) { client ->
            val page = assertIs<V2Result.Success<ReviewPage>>(ReviewRepository(client).listMyReviews()).value
            val review = page.items.single()
            assertEquals(ReviewStatus.Pending, review.status)
            assertTrue(review.isMine)
            assertNull(page.nextCursor)
        }
    }

    @Test
    fun ac0017_3_rejectsMalformedPagesAndCounters() = runTest {
        val bodies = listOf(
            """{"items":[]}""",
            """{"items":[],"nextCursor":""}""",
            """{"items":[],"nextCursor":"same"}""",
            page(ownReview.replace("\"myVote\": 0", "\"myVote\": 2")),
        )
        for (body in bodies) {
            withMockV2Client(handler = { respond(body, headers = json) }) { client ->
                val result = ReviewRepository(client).listMyReviews(cursor = "same")
                assertIs<AppError.Unknown>(assertIs<V2Result.Failure>(result).error)
            }
        }
    }

    // AC-0017-4: create sends the CreateReview body once and maps review errors.
    @Test
    fun ac0017_4_createSendsTheContractBody() = runTest {
        withMockV2Client(handler = { request ->
            assertEquals(HttpMethod.Post, request.method)
            assertEquals("https://kritique.example/v2/reviews", request.url.toString())
            assertEquals(
                Json.parseToJsonElement(
                    """{"facultyId":"demo-faculty","rating":4.5,"feedback":"Helpful","criteria":{"teaching":5}}""",
                ),
                request.jsonBody(),
            )
            respond(ownReview, HttpStatusCode.Created, json)
        }) { client ->
            val result = ReviewRepository(client).createReview(
                NewReview("demo-faculty", 4.5, "Helpful", criteria = ReviewCriteria(teaching = 5)),
            )
            assertEquals("demo-own-review", assertIs<V2Result.Success<Review>>(result).value.id)
        }
    }

    @Test
    fun ac0017_4_createIsNotRetriedAfterAServerError() = runTest {
        var sends = 0
        withMockV2Client(handler = {
            sends++
            respond(openApiErrorExample("SERVICE_UNAVAILABLE", "Try later."), HttpStatusCode.ServiceUnavailable, json)
        }) { client ->
            val result = ReviewRepository(client).createReview(NewReview("demo-faculty", 4.0, "Helpful"))
            assertIs<AppError.Server>(assertIs<V2Result.Failure>(result).error)
            assertEquals(1, sends)
        }
    }

    @Test
    fun ac0017_4_mapsReviewMutationErrors() = runTest {
        val cases = listOf(
            Triple(
                HttpStatusCode.Conflict,
                openApiErrorExample("ALREADY_REVIEWED", "Already."),
                ReviewMutationError.AlreadyReviewed,
            ),
            Triple(
                HttpStatusCode.UnprocessableEntity,
                openApiErrorExample("CONTENT_REJECTED", "No.", ""","fields":{"feedback":"PROHIBITED_LANGUAGE"}"""),
                ReviewMutationError.ContentRejected(mapOf("feedback" to "PROHIBITED_LANGUAGE")),
            ),
            Triple(
                HttpStatusCode.BadRequest,
                openApiErrorExample("VALIDATION_FAILED", "Check.", ""","fields":{"feedback":"REQUIRED"}"""),
                ReviewMutationError.Invalid(mapOf("feedback" to "REQUIRED")),
            ),
            Triple(HttpStatusCode.NotFound, openApiErrorExample("NOT_FOUND", "Gone."), ReviewMutationError.NotFound),
            Triple(HttpStatusCode.Forbidden, openApiErrorExample("FORBIDDEN", "No."), ReviewMutationError.Forbidden),
        )
        for ((status, body, expected) in cases) {
            withMockV2Client(handler = { respond(body, status, json) }) { client ->
                val result = ReviewRepository(client).createReview(NewReview("demo-faculty", 4.0, "Helpful"))
                assertEquals(expected, assertIs<V2Result.Failure>(result).error.toReviewMutationError())
            }
        }
    }

    // AC-0017-5: edits use PATCH in place with only the changed fields and run in call order.
    @Test
    fun ac0017_5_editPatchesOnlyChangedFields() = runTest {
        withMockV2Client(handler = { request ->
            assertEquals(HttpMethod.Patch, request.method)
            assertEquals("https://kritique.example/v2/reviews/demo-own-review", request.url.toString())
            assertEquals(Json.parseToJsonElement("""{"rating":5.0}"""), request.jsonBody())
            respond(ownReview.replace("\"rating\": 4.5", "\"rating\": 5"), headers = json)
        }) { client ->
            val result = ReviewRepository(client).updateReview("demo-own-review", ReviewEdit(rating = 5.0))
            assertEquals(5.0, assertIs<V2Result.Success<Review>>(result).value.rating)
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun ac0017_5_editsAndDeleteRunInCallOrder() = runTest {
        val firstEntered = CompletableDeferred<Unit>()
        val releaseFirst = CompletableDeferred<Unit>()
        val order = mutableListOf<String>()
        withMockV2Client(handler = { request ->
            val label = "${request.method.value} ${request.jsonBody() ?: ""}"
            order += "start $label"
            if (order.size == 1) {
                firstEntered.complete(Unit)
                releaseFirst.await()
            }
            order += "end $label"
            if (request.method == HttpMethod.Delete) {
                respond("", HttpStatusCode.NoContent)
            } else {
                respond(ownReview, headers = json)
            }
        }) { client ->
            val repository = ReviewRepository(client)
            val first = async { repository.updateReview("demo-own-review", ReviewEdit(feedback = "First")) }
            firstEntered.await()
            val second = async { repository.updateReview("demo-own-review", ReviewEdit(feedback = "Second")) }
            val delete = async { repository.deleteReview("demo-own-review") }
            runCurrent()
            assertEquals(1, order.size, "later mutations must wait for the first to finish")
            releaseFirst.complete(Unit)
            first.await()
            second.await()
            assertEquals(V2Result.Success(Unit), delete.await())
            assertEquals(
                listOf(
                    "start PATCH {\"feedback\":\"First\"}",
                    "end PATCH {\"feedback\":\"First\"}",
                    "start PATCH {\"feedback\":\"Second\"}",
                    "end PATCH {\"feedback\":\"Second\"}",
                    "start DELETE ",
                    "end DELETE ",
                ),
                order,
            )
        }
    }

    @Test
    fun ac0017_5_rejectsEmptyOrOutOfRangeInputBeforeSending() = runTest {
        withMockV2Client(handler = { error("Invalid input must not be sent") }) { client ->
            val repository = ReviewRepository(client)
            assertFailsWith<IllegalArgumentException> { repository.updateReview("demo-own-review", ReviewEdit()) }
            assertFailsWith<IllegalArgumentException> {
                repository.updateReview("demo-own-review", ReviewEdit(rating = 6.0))
            }
            assertFailsWith<IllegalArgumentException> {
                repository.createReview(NewReview("demo-faculty", 4.0, "Helpful", criteria = ReviewCriteria()))
            }
            assertFailsWith<IllegalArgumentException> { repository.createReview(NewReview("demo-faculty", 4.0, " ")) }
        }
    }

    @Test
    fun ac0017_5_deleteMapsMissingReview() = runTest {
        withMockV2Client(handler = { request ->
            assertEquals(HttpMethod.Delete, request.method)
            assertEquals("https://kritique.example/v2/reviews/gone", request.url.toString())
            respond(openApiErrorExample("NOT_FOUND", "Gone."), HttpStatusCode.NotFound, json)
        }) { client ->
            assertEquals(V2Result.Failure(AppError.NotFound), ReviewRepository(client).deleteReview("gone"))
        }
    }

    private val json = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())

    private fun HttpRequestData.jsonBody(): JsonElement? =
        (body as? OutgoingContent.ByteArrayContent)?.bytes()?.decodeToString()?.let(Json::parseToJsonElement)

    private fun page(item: String) = """{"items":[$item],"nextCursor":null}"""

    // Examples from Kritique-Backend openapi/v2.yaml: listFacultyReviews and listMyReviews.
    private val publishedReview = """
        {"id": "demo-review", "facultyId": "demo-faculty",
         "author": {"id": "demo-reviewer", "anonName": "Curious Finch"},
         "rating": 4.5, "feedback": "The practice problems helped me understand the material.",
         "createdAt": "2026-01-15T10:20:30Z", "updatedAt": "2026-01-15T10:20:30Z",
         "status": "published", "isMine": false, "replyCount": 1, "upvotes": 2, "downvotes": 0, "myVote": 0}
    """.trimIndent()

    private val ownReview = """
        {"id": "demo-own-review", "facultyId": "demo-faculty",
         "author": {"id": "demo-account", "anonName": "Quiet Finch"},
         "rating": 4.5, "feedback": "The practice problems helped me understand the material.",
         "createdAt": "2026-01-15T10:20:30Z", "updatedAt": "2026-01-15T10:20:30Z",
         "status": "pending", "isMine": true, "replyCount": 0, "upvotes": 0, "downvotes": 0, "myVote": 0}
    """.trimIndent()
}
