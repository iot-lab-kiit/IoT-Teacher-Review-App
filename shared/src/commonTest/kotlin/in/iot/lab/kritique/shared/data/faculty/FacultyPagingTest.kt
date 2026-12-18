package `in`.iot.lab.kritique.shared.data.faculty

import androidx.paging.PagingConfig
import androidx.paging.PagingSource
import androidx.paging.PagingState
import `in`.iot.lab.kritique.shared.domain.faculty.Faculty
import `in`.iot.lab.kritique.shared.network.AppError
import `in`.iot.lab.kritique.shared.network.openApiErrorExample
import `in`.iot.lab.kritique.shared.network.withMockV2Client
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotSame
import kotlin.test.assertNull

class FacultyPagingTest {
    @Test
    fun ac0013_3_refreshIgnoresOldCursorAndAppendUsesNextCursorUntilEnd() = runTest {
        val cursors = mutableListOf<String?>()
        val limits = mutableListOf<String?>()
        withMockV2Client(handler = { request ->
            assertEquals("https://kritique.example/v2/faculty", request.url.toString().substringBefore('?'))
            val cursor = request.url.parameters["cursor"]
            cursors += cursor
            limits += request.url.parameters["limit"]
            val body = if (cursor == null) facultyPageExample else """{"items":[],"nextCursor":null}"""
            respond(body, headers = facultyJsonHeaders)
        }) { client ->
            val repository = FacultyRepository(client)
            val source = repository.pagingSource()
            val page = assertIs<PagingSource.LoadResult.Page<String, Faculty>>(
                source.load(PagingSource.LoadParams.Refresh("stale-cursor", 60, false)),
            )
            assertEquals("demo-faculty", page.data.single().id)
            assertNull(page.prevKey)
            assertEquals("demo-next", page.nextKey)
            val state = PagingState(listOf(page), 0, PagingConfig(pageSize = 20), 0)
            assertNull(source.getRefreshKey(state))

            val last = assertIs<PagingSource.LoadResult.Page<String, Faculty>>(
                source.load(PagingSource.LoadParams.Append(requireNotNull(page.nextKey), 20, false)),
            )
            assertEquals(emptyList(), last.data)
            assertNull(last.prevKey)
            assertNull(last.nextKey)
            val prepend = assertIs<PagingSource.LoadResult.Page<String, Faculty>>(
                source.load(PagingSource.LoadParams.Prepend("ignored", 20, false)),
            )
            assertEquals(emptyList(), prepend.data)
            assertNull(prepend.nextKey)
            assertEquals(listOf(null, "demo-next"), cursors)
            assertEquals<List<String?>>(listOf("50", "20"), limits)
            assertNotSame(source, repository.pagingSource())
        }
    }

    @Test
    fun ac0013_3_eachPagingSourceUsesItsOwnQueryAndEmptyPageCanContinue() = runTest {
        val routes = mutableListOf<Pair<String, String?>>()
        withMockV2Client(handler = { request ->
            routes += request.url.toString().substringBefore('?') to request.url.parameters["q"]
            respond("""{"items":[],"nextCursor":"another-page"}""", headers = facultyJsonHeaders)
        }) { client ->
            val repository = FacultyRepository(client)
            for (query in listOf(" ", "math / +", "history")) {
                val page = assertIs<PagingSource.LoadResult.Page<String, Faculty>>(
                    repository.pagingSource(query).load(PagingSource.LoadParams.Refresh(null, 20, false)),
                )
                assertEquals(emptyList(), page.data)
                assertEquals("another-page", page.nextKey)
            }
            assertEquals(
                listOf(
                    "https://kritique.example/v2/faculty" to null,
                    "https://kritique.example/v2/faculty/search" to "math / +",
                    "https://kritique.example/v2/faculty/search" to "history",
                ),
                routes,
            )
        }
    }

    @Test
    fun ac0013_3_invalidCursorAndHttpFailureKeepTypedPagingErrors() = runTest {
        val cursor = "opaque-private-cursor"
        val faults = listOf(
            HttpStatusCode.OK to """{"items":[]}""",
            HttpStatusCode.OK to """{"items":[],"nextCursor":1}""",
            HttpStatusCode.OK to """{"items":[]}""",
            HttpStatusCode.OK to """{"items":[],"nextCursor":123}""",
            HttpStatusCode.OK to """{"items":[],"nextCursor":""}""",
            HttpStatusCode.OK to """{"items":[],"nextCursor":"$cursor"}""",
            HttpStatusCode.Forbidden to openApiErrorExample("APP_CHECK_FAILED", "Synthetic error"),
        )
        for ((status, response) in faults) {
            withMockV2Client(handler = {
                respond(response, status, facultyJsonHeaders)
            }) { client ->
                val source = FacultyRepository(client).pagingSource()
                val result = assertIs<PagingSource.LoadResult.Error<String, Faculty>>(
                    source.load(PagingSource.LoadParams.Append(cursor, 20, false)),
                )
                val error = assertIs<FacultyPagingException>(result.throwable).error
                if (status == HttpStatusCode.Forbidden) {
                    assertEquals(AppError.Forbidden, error)
                } else {
                    val unknown = assertIs<AppError.Unknown>(error)
                    assertFalse(unknown.cause.stackTraceToString().contains(cursor))
                }
            }
        }
    }

    @Test
    fun ac0013_3_cancellationPropagatesThroughPagingLoad() = runTest {
        val started = CompletableDeferred<Unit>()
        var returned = false
        withMockV2Client(handler = {
            started.complete(Unit)
            awaitCancellation()
        }) { client ->
            val source = FacultyRepository(client).pagingSource()
            val job = launch {
                source.load(PagingSource.LoadParams.Refresh(null, 20, false))
                returned = true
            }
            started.await()
            job.cancelAndJoin()
            assertFalse(returned)
        }
    }
}
