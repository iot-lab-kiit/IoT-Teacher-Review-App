package `in`.iot.lab.kritique.shared.presentation.faculty

import androidx.paging.testing.asSnapshot
import `in`.iot.lab.kritique.shared.data.bookmark.withBookmarkDatabase
import `in`.iot.lab.kritique.shared.data.faculty.FacultyDetailRepository
import `in`.iot.lab.kritique.shared.data.faculty.FacultyRepository
import `in`.iot.lab.kritique.shared.data.faculty.facultyJsonHeaders
import `in`.iot.lab.kritique.shared.data.review.ReviewRepository
import `in`.iot.lab.kritique.shared.network.V2Client
import `in`.iot.lab.kritique.shared.network.withMockV2Client
import `in`.iot.lab.kritique.shared.presentation.ScreenError
import `in`.iot.lab.kritique.shared.storage.withTemporaryStorageDatabase
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.io.IOException
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class FacultyDetailViewModelTest {
    private var online = true

    // Detail responses actually served (offline attempts throw before reaching the server).
    private var detailRequests = 0

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    // AC-0019-2: selecting a faculty member loads the detail and its reviews.
    @Test
    fun ac0019_2_loadsTheSelectedDetailAndReviews() = withTemporaryStorageDatabase { open ->
        runTest {
            withViewModel(open) { viewModel ->
                assertTrue(viewModel.state.value.isLoading)
                viewModel.select(ID)
                val state = settledState(viewModel)
                assertEquals("Demo Faculty", state.faculty?.name)
                assertNull(state.error)

                val reviews = viewModel.reviews.asSnapshot()
                assertEquals(listOf("Curious Finch"), reviews.map { it.authorAnonName })
                assertEquals(4.5, reviews.single().rating)
            }
        }
    }

    // AC-0019-3: offline after one visit shows the stored copy with the Offline error for the banner.
    @Test
    fun ac0019_3_offlineShowsTheStoredCopyWithAnError() = withTemporaryStorageDatabase { open ->
        runTest {
            withViewModel(open) { viewModel ->
                viewModel.select(ID)
                settledState(viewModel)
            }
            online = false
            withViewModel(open) { viewModel ->
                viewModel.select(ID)
                val state = settledState(viewModel)
                assertEquals("Demo Faculty", state.faculty?.name)
                assertEquals(ScreenError.Offline, state.error)
            }
        }
    }

    // AC-0019-4: with nothing stored, offline is an error state, and retry reloads once back online.
    @Test
    fun ac0019_4_errorWithoutContentThenRetryRecovers() = withTemporaryStorageDatabase { open ->
        runTest {
            online = false
            withViewModel(open) { viewModel ->
                viewModel.select(ID)
                val failed = settledState(viewModel)
                assertNull(failed.faculty)
                assertEquals(ScreenError.Offline, failed.error)

                online = true
                viewModel.retry()
                val recovered = settledState(viewModel)
                assertEquals("Demo Faculty", recovered.faculty?.name)
                assertNull(recovered.error)
                // Only the retry reached the server; the offline attempt never did.
                assertEquals(1, detailRequests)
            }
        }
    }

    private suspend fun TestScope.withViewModel(
        open: () -> app.cash.sqldelight.db.SqlDriver,
        block: suspend TestScope.(FacultyDetailViewModel) -> Unit,
    ) {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        withMockV2Client(handler = { request ->
            when {
                request.url.encodedPath.endsWith("/reviews") -> respond(reviewPage, headers = facultyJsonHeaders)
                !online -> throw IOException("offline")
                else -> {
                    detailRequests++
                    respond(detail, HttpStatusCode.OK, facultyJsonHeaders)
                }
            }
        }) { client: V2Client ->
            withBookmarkDatabase(open) { database ->
                val viewModel = FacultyDetailViewModel(
                    FacultyDetailRepository(FacultyRepository(client), database),
                    ReviewRepository(client),
                )
                block(viewModel)
            }
        }
    }

    private suspend fun TestScope.settledState(viewModel: FacultyDetailViewModel): FacultyDetailState {
        val collector = backgroundScope.launch { viewModel.state.collect {} }
        advanceUntilIdle()
        val state = viewModel.state.first { !it.isLoading && !it.isRefreshing }
        collector.cancel()
        return state
    }

    private companion object {
        const val ID = "demo-faculty"
        val detail = """
            {"id":"$ID","name":"Demo Faculty","department":"Mathematics","photoUrl":null,
             "experience":6,"avgRating":4.5,"totalRatings":2}
        """.trimIndent()
        val reviewPage = """
            {"items":[{"id":"demo-review","facultyId":"$ID",
              "author":{"id":"demo-reviewer","anonName":"Curious Finch"},"rating":4.5,
              "feedback":"The practice problems helped me understand the material.",
              "createdAt":"2026-01-15T10:20:30Z","updatedAt":"2026-01-15T10:20:30Z","status":"published",
              "isMine":false,"replyCount":1,"upvotes":2,"downvotes":0,"myVote":0}],"nextCursor":null}
        """.trimIndent()
    }
}
