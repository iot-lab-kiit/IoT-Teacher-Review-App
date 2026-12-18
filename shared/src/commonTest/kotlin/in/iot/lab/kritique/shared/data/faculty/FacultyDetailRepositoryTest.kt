package `in`.iot.lab.kritique.shared.data.faculty

import `in`.iot.lab.kritique.shared.data.bookmark.withBookmarkDatabase
import `in`.iot.lab.kritique.shared.domain.faculty.Faculty
import `in`.iot.lab.kritique.shared.domain.faculty.FacultyCriteriaAverages
import `in`.iot.lab.kritique.shared.network.AppError
import `in`.iot.lab.kritique.shared.network.V2Client
import `in`.iot.lab.kritique.shared.network.openApiErrorExample
import `in`.iot.lab.kritique.shared.network.withMockV2Client
import `in`.iot.lab.kritique.shared.storage.KritiqueDatabase
import `in`.iot.lab.kritique.shared.storage.withTemporaryStorageDatabase
import io.ktor.client.engine.mock.MockRequestHandler
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FacultyDetailRepositoryTest {
    // AC-0018-1: the first online visit shows Loading, then the fresh detail, and stores it.
    @Test
    fun ac0018_1_firstVisitFetchesAndStoresTheDetail() = withTemporaryStorageDatabase { open ->
        runTest {
            withDetail(open, online(detailJson(NAME, withCriteria = true))) { repository, database ->
                assertEquals(
                    listOf(FacultyDetail.Loading, FacultyDetail.Content(withCriteria, refreshing = false)),
                    repository.faculty(ID).toList(),
                )
                assertEquals(NAME, database.storageQueries.findFacultyDetail(ID).executeAsOne().display_name)
            }
        }
    }

    // AC-0018-2: after one visit, the detail opens offline from the stored copy, even after a reopen.
    @Test
    fun ac0018_2_opensOfflineAfterOneSuccessfulVisit() = withTemporaryStorageDatabase { open ->
        runTest {
            withDetail(open, online(detailJson(NAME, withCriteria = true))) { repository, _ ->
                repository.faculty(ID).toList()
            }
            withDetail(open, offline) { repository, _ ->
                assertEquals(
                    listOf(
                        FacultyDetail.Content(withCriteria, refreshing = true),
                        FacultyDetail.Content(withCriteria, refreshing = false, refreshError = AppError.Offline),
                    ),
                    repository.faculty(ID).toList(),
                )
            }
        }
    }

    // AC-0018-3: back online, the cached copy shows first and is replaced by the fresh detail.
    @Test
    fun ac0018_3_refreshesTheStoredCopyWhenOnline() = withTemporaryStorageDatabase { open ->
        runTest {
            withDetail(open, online(detailJson(NAME, withCriteria = true))) { repository, _ ->
                repository.faculty(ID).toList()
            }
            withDetail(open, online(detailJson("Renamed Faculty", withCriteria = false))) { repository, database ->
                val fresh = withCriteria.copy(name = "Renamed Faculty", criteriaAverages = null)
                assertEquals(
                    listOf(
                        FacultyDetail.Content(withCriteria, refreshing = true),
                        FacultyDetail.Content(fresh, refreshing = false),
                    ),
                    repository.faculty(ID).toList(),
                )
                assertEquals(0L, database.storageQueries.findFacultyDetail(ID).executeAsOne().has_criteria)
            }
        }
    }

    // AC-0018-4: with nothing stored, an offline visit fails instead of showing stale data.
    @Test
    fun ac0018_4_failsOfflineWithoutAStoredCopy() = withTemporaryStorageDatabase { open ->
        runTest {
            withDetail(open, offline) { repository, _ ->
                assertEquals(
                    listOf(FacultyDetail.Loading, FacultyDetail.Failed(AppError.Offline)),
                    repository.faculty(ID).toList(),
                )
            }
        }
    }

    // AC-0018-5: a 404 removes the stored copy, so a deleted faculty member isn't shown offline later.
    @Test
    fun ac0018_5_notFoundEvictsTheStoredCopy() = withTemporaryStorageDatabase { open ->
        runTest {
            withDetail(open, online(detailJson(NAME, withCriteria = true))) { repository, _ ->
                repository.faculty(ID).toList()
            }
            val notFound: MockRequestHandler = {
                respond(openApiErrorExample("NOT_FOUND", "Gone."), HttpStatusCode.NotFound, facultyJsonHeaders)
            }
            withDetail(open, notFound) { repository, database ->
                assertEquals(
                    listOf(
                        FacultyDetail.Content(withCriteria, refreshing = true),
                        FacultyDetail.Failed(AppError.NotFound),
                    ),
                    repository.faculty(ID).toList(),
                )
                assertNull(database.storageQueries.findFacultyDetail(ID).executeAsOneOrNull())
            }
        }
    }

    private suspend fun TestScope.withDetail(
        open: () -> app.cash.sqldelight.db.SqlDriver,
        handler: MockRequestHandler,
        block: suspend (FacultyDetailRepository, KritiqueDatabase) -> Unit,
    ) = withMockV2Client(handler = handler) { client: V2Client ->
        withBookmarkDatabase(open) { database ->
            block(FacultyDetailRepository(FacultyRepository(client), database), database)
        }
    }

    private fun online(body: String): MockRequestHandler = { respond(body, headers = facultyJsonHeaders) }

    private val offline: MockRequestHandler = { throw IOException("offline") }

    private fun detailJson(name: String, withCriteria: Boolean): String {
        val criteria = if (withCriteria) ""","criteriaAverages":{"teaching":4.5,"grading":4.0}""" else ""
        return """
            {"id":"$ID","name":"$name","department":"Mathematics","photoUrl":null,
             "experience":6,"avgRating":4.5,"totalRatings":2$criteria}
        """.trimIndent()
    }

    private val withCriteria = Faculty(
        id = ID,
        name = NAME,
        department = "Mathematics",
        photoUrl = null,
        experience = 6.0,
        avgRating = 4.5,
        totalRatings = 2,
        criteriaAverages = FacultyCriteriaAverages(4.5, 4.0, null, null),
    )

    private companion object {
        const val ID = "demo-faculty"
        const val NAME = "Demo Faculty"
    }
}
