package `in`.iot.lab.kritique.shared.presentation.faculty

import androidx.paging.testing.asSnapshot
import `in`.iot.lab.kritique.shared.data.faculty.FacultyRepository
import `in`.iot.lab.kritique.shared.data.faculty.facultyJsonHeaders
import `in`.iot.lab.kritique.shared.data.faculty.facultyPageExample
import `in`.iot.lab.kritique.shared.network.withMockV2Client
import io.ktor.client.engine.mock.respond
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class FacultyListViewModelTest {
    @BeforeTest
    fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    // AC-0019-1: a blank query lists the directory and a query searches it, mapped to FacultyUi.
    @Test
    fun ac0019_1_listsThenSearchesAndMapsTheFaculty() = runTest {
        val requested = mutableListOf<String>()
        withMockV2Client(handler = { request ->
            requested += request.url.encodedPath + "?" + request.url.encodedQuery
            respond(facultyPageExample.replace("\"demo-next\"", "null"), headers = facultyJsonHeaders)
        }) { client ->
            val viewModel = FacultyListViewModel(FacultyRepository(client))
            val directory = viewModel.faculty.asSnapshot()
            assertEquals(
                listOf(FacultyUi("demo-faculty", "Demo Faculty", "Mathematics", null, 6.0, 4.5, 2, null)),
                directory,
            )

            viewModel.onQueryChange("  Demo  ")
            viewModel.faculty.asSnapshot()
            viewModel.onQueryChange("")
            viewModel.faculty.asSnapshot()

            assertEquals(
                listOf("/v2/faculty?limit=20", "/v2/faculty/search?q=Demo&limit=20", "/v2/faculty?limit=20"),
                requested,
            )
            assertEquals("", viewModel.query.value)
        }
    }
}
