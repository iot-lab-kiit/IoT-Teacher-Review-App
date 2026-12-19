package `in`.iot.lab.kritique.shared.presentation.review

import androidx.paging.testing.asSnapshot
import app.cash.sqldelight.db.SqlDriver
import `in`.iot.lab.kritique.shared.data.bookmark.withBookmarkDatabase
import `in`.iot.lab.kritique.shared.data.faculty.FacultyDetailRepository
import `in`.iot.lab.kritique.shared.data.faculty.FacultyRepository
import `in`.iot.lab.kritique.shared.data.faculty.facultyJsonHeaders
import `in`.iot.lab.kritique.shared.data.review.ReviewDraftStore
import `in`.iot.lab.kritique.shared.data.review.ReviewRepository
import `in`.iot.lab.kritique.shared.network.openApiErrorExample
import `in`.iot.lab.kritique.shared.network.withMockV2Client
import `in`.iot.lab.kritique.shared.storage.withTemporaryStorageDatabase
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ReviewViewModelsTest {
    /** The server's copy of the user's reviews: id to (rating, feedback), newest first. */
    private val stored = linkedMapOf<String, Pair<Double, String>>()
    private val calls = mutableListOf<String>()
    private val patchBodies = mutableListOf<JsonObject>()
    private var failWrites = false

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    // AC-0021-1: writing posts a new review; invalid input is rejected before any request.
    @Test
    fun ac0021_1_writePostsAReviewAndRejectsBlankFeedback() = withTemporaryStorageDatabase { open ->
        runTest {
            withViewModels(open) { form, _ ->
                form.startCreate(FACULTY)
                form.submit(4.0, "   ")
                assertEquals(ReviewSubmitState.Failed(ReviewSubmitError.Invalid), form.state.value.submit)
                assertTrue(calls.isEmpty())

                form.submit(4.0, " Clear explanations. ")
                advanceUntilIdle()
                val done = assertIs<ReviewSubmitState.Done>(form.state.value.submit)
                assertEquals("Clear explanations.", done.review?.feedback)
                assertEquals(listOf("POST /v2/reviews"), calls)
            }
        }
    }

    // AC-0021-2: editing changes the review in place with PATCH, sending only what changed.
    @Test
    fun ac0021_2_editPatchesInPlace() = withTemporaryStorageDatabase { open ->
        runTest {
            stored[REVIEW] = 3.0 to "Original feedback."
            withViewModels(open) { form, history ->
                form.startEdit(EditingReview(REVIEW, FACULTY, 3.0, "Original feedback."))
                form.submit(3.0, "Original feedback.")
                advanceUntilIdle()
                assertEquals(ReviewSubmitState.Done(review = null), form.state.value.submit)
                assertTrue(calls.isEmpty())

                form.submit(4.5, "Original feedback.")
                advanceUntilIdle()
                assertIs<ReviewSubmitState.Done>(form.state.value.submit)
                assertEquals(listOf("PATCH /v2/reviews/$REVIEW"), calls)
                assertEquals(setOf("rating"), patchBodies.single().keys)

                val item = history.history.asSnapshot().single()
                assertEquals(4.5, item.review.rating)
                assertEquals(REVIEW, item.review.id)
            }
        }
    }

    // AC-0021-3: a failed edit keeps the original review on the server and in the form.
    @Test
    fun ac0021_3_failedEditKeepsTheOriginal() = withTemporaryStorageDatabase { open ->
        runTest {
            stored[REVIEW] = 3.0 to "Original feedback."
            withViewModels(open) { form, history ->
                val original = EditingReview(REVIEW, FACULTY, 3.0, "Original feedback.")
                form.startEdit(original)
                failWrites = true
                form.submit(5.0, "Rewritten feedback.")
                advanceUntilIdle()

                assertEquals(ReviewSubmitState.Failed(ReviewSubmitError.Unknown), form.state.value.submit)
                assertEquals(original, form.state.value.editing)
                assertTrue(calls.none { it.startsWith("DELETE") || it.startsWith("POST") })
                val item = history.history.asSnapshot().single()
                assertEquals(3.0, item.review.rating)
                assertEquals("Original feedback.", item.review.feedback)

                failWrites = false
                form.acknowledge()
                form.submit(5.0, "Rewritten feedback.")
                advanceUntilIdle()
                assertIs<ReviewSubmitState.Done>(form.state.value.submit)
                assertEquals(5.0 to "Rewritten feedback.", stored[REVIEW])
            }
        }
    }

    // AC-0021-4: history lists the user's reviews with faculty names, and delete removes one.
    @Test
    fun ac0021_4_historyListsAndDeletes() = withTemporaryStorageDatabase { open ->
        runTest {
            stored["second-review"] = 4.0 to "Second."
            stored[REVIEW] = 3.0 to "First."
            withViewModels(open) { _, history ->
                val items = history.history.asSnapshot()
                assertEquals(listOf("second-review", REVIEW), items.map { it.review.id })
                assertEquals("Demo Faculty", items.first().facultyName)
                // One faculty lookup serves both reviews.
                assertEquals(1, calls.count { it == "GET /v2/faculty/$FACULTY" })

                failWrites = true
                history.delete(REVIEW)
                advanceUntilIdle()
                assertEquals(DeleteState.Failed(ReviewSubmitError.Unknown), history.deleteState.value)
                assertEquals(2, history.history.asSnapshot().size)

                failWrites = false
                history.acknowledgeDelete()
                history.delete(REVIEW)
                advanceUntilIdle()
                assertEquals(DeleteState.Done, history.deleteState.value)
                assertEquals(listOf("second-review"), history.history.asSnapshot().map { it.review.id })
                assertEquals(listOf("second-review"), stored.keys.toList())
            }
        }
    }

    private suspend fun TestScope.withViewModels(
        open: () -> SqlDriver,
        block: suspend TestScope.(ReviewFormViewModel, ReviewHistoryViewModel) -> Unit,
    ) {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        withMockV2Client(handler = { request ->
            val path = request.url.encodedPath
            val call = "${request.method.value} $path"
            if (!path.endsWith("/v2/me/reviews")) calls += call
            val id = path.substringAfterLast('/')
            when {
                path.endsWith("/v2/me/reviews") -> {
                    val items = stored.entries.joinToString(",") { (key, value) -> reviewJson(key, value) }
                    respond("""{"items":[$items],"nextCursor":null}""", headers = facultyJsonHeaders)
                }
                path.startsWith("/v2/faculty/") -> respond(facultyDetail, headers = facultyJsonHeaders)
                failWrites -> respond(
                    openApiErrorExample("INTERNAL", "Try later."),
                    HttpStatusCode.InternalServerError,
                    facultyJsonHeaders,
                )
                request.method == HttpMethod.Post -> {
                    val body = bodyOf(request)
                    val value = body.getValue("rating").jsonPrimitive.content.toDouble() to
                        body.getValue("feedback").jsonPrimitive.content
                    respond(reviewJson("new-review", value), HttpStatusCode.Created, facultyJsonHeaders)
                }
                request.method == HttpMethod.Patch -> {
                    val body = bodyOf(request).also { patchBodies += it }
                    val (rating, feedback) = stored.getValue(id)
                    val updated = (body["rating"]?.jsonPrimitive?.content?.toDouble() ?: rating) to
                        (body["feedback"]?.jsonPrimitive?.content ?: feedback)
                    stored[id] = updated
                    respond(reviewJson(id, updated), headers = facultyJsonHeaders)
                }
                else -> {
                    stored.remove(id)
                    respond("", HttpStatusCode.NoContent)
                }
            }
        }) { client ->
            withBookmarkDatabase(open) { database ->
                val reviews = ReviewRepository(client)
                val form = ReviewFormViewModel(reviews, ReviewDraftStore(database))
                val faculty = FacultyDetailRepository(FacultyRepository(client), database)
                val history = ReviewHistoryViewModel(reviews, faculty)
                block(form, history)
            }
        }
    }

    private fun bodyOf(request: HttpRequestData): JsonObject {
        val bytes = (request.body as OutgoingContent.ByteArrayContent).bytes()
        return Json.parseToJsonElement(bytes.decodeToString()).jsonObject
    }

    private fun reviewJson(id: String, value: Pair<Double, String>) = """
        {"id":"$id","facultyId":"$FACULTY","author":{"id":"demo-account","anonName":"Quiet Finch"},
         "rating":${value.first},"feedback":"${value.second}","createdAt":"2026-01-15T10:20:30Z",
         "updatedAt":"2026-01-15T10:20:30Z","status":"published","isMine":true,"replyCount":0,
         "upvotes":0,"downvotes":0,"myVote":0}
    """.trimIndent()

    private companion object {
        const val FACULTY = "demo-faculty"
        const val REVIEW = "demo-own-review"
        val facultyDetail = """
            {"id":"$FACULTY","name":"Demo Faculty","department":"Mathematics","photoUrl":null,
             "experience":6,"avgRating":4.5,"totalRatings":2}
        """.trimIndent()
    }
}
