package `in`.iot.lab.kritique.shared.presentation.bookmark

import app.cash.sqldelight.db.SqlDriver
import `in`.iot.lab.kritique.shared.data.account.AccountRepository
import `in`.iot.lab.kritique.shared.data.bookmark.BookmarkSessionOpener
import `in`.iot.lab.kritique.shared.data.bookmark.DeviceBookmarkMerger
import `in`.iot.lab.kritique.shared.data.bookmark.LegacyBookmarkImporter
import `in`.iot.lab.kritique.shared.data.bookmark.LegacyBookmarkSnapshot
import `in`.iot.lab.kritique.shared.data.bookmark.LegacyBookmarkSource
import `in`.iot.lab.kritique.shared.data.bookmark.withBookmarkDatabase
import `in`.iot.lab.kritique.shared.data.faculty.FacultyDetailRepository
import `in`.iot.lab.kritique.shared.data.faculty.FacultyRepository
import `in`.iot.lab.kritique.shared.data.faculty.facultyJsonHeaders
import `in`.iot.lab.kritique.shared.network.TokenLookup
import `in`.iot.lab.kritique.shared.network.TokenProvider
import `in`.iot.lab.kritique.shared.network.TokenSession
import `in`.iot.lab.kritique.shared.network.V2Auth
import `in`.iot.lab.kritique.shared.network.accountExample
import `in`.iot.lab.kritique.shared.network.openApiErrorExample
import `in`.iot.lab.kritique.shared.network.withMockV2Client
import `in`.iot.lab.kritique.shared.presentation.ScreenError
import `in`.iot.lab.kritique.shared.storage.KritiqueDatabase
import `in`.iot.lab.kritique.shared.storage.withTemporaryStorageDatabase
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class BookmarksViewModelTest {
    /** The server's bookmark list for the demo account, newest first. */
    private val server = mutableListOf<String>()
    private val writes = mutableListOf<String>()
    private var failSaves = false
    private var signedIn = true

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    // AC-0020-1: a v1 bookmark is imported, merged into the account and visible on launch.
    @Test
    fun ac0020_1_legacyBookmarkIsVisibleOnLaunch() = withTemporaryStorageDatabase { open ->
        runTest {
            val legacy = FakeLegacySource("""[{"_id":"$KNOWN","name":"Demo Faculty"}]""")
            withViewModel(open, legacy) { viewModel, database ->
                val state = viewModel.state.value
                assertFalse(state.isLoading)
                assertNull(state.error)
                assertEquals(listOf(KNOWN), state.items.map { it.facultyId })
                assertEquals("Demo Faculty", state.items.single().faculty?.name)
                assertEquals(setOf(KNOWN), viewModel.bookmarkIds.value)

                assertEquals(listOf(KNOWN), server)
                assertNull(legacy.value)
                assertTrue(deviceIds(database).isEmpty())
                assertEquals(listOf(KNOWN), database.storageQueries.listAccountBookmarks(ACCOUNT).executeAsList())
            }
        }
    }

    // AC-0020-2: removing a migrated bookmark persists on the server and in storage.
    @Test
    fun ac0020_2_removalPersistsAcrossRestart() = withTemporaryStorageDatabase { open ->
        runTest {
            val legacy = FakeLegacySource("""[{"_id":"$KNOWN"}]""")
            withViewModel(open, legacy) { viewModel, _ ->
                viewModel.remove(KNOWN)
                advanceUntilIdle()
                assertTrue(viewModel.state.value.items.isEmpty())
                assertNull(viewModel.state.value.error)
            }
            assertTrue(server.isEmpty())

            withViewModel(open, FakeLegacySource(null)) { viewModel, database ->
                assertTrue(viewModel.state.value.items.isEmpty())
                assertTrue(database.storageQueries.listAccountBookmarks(ACCOUNT).executeAsList().isEmpty())
                assertTrue(deviceIds(database).isEmpty())
            }
            assertEquals(listOf("PUT $KNOWN", "DELETE $KNOWN"), writes)
        }
    }

    // AC-0020-3: an ID v2 doesn't know stays on the device unshown; a failed save is retried later.
    @Test
    fun ac0020_3_unknownIdsStayAndFailedSavesRetry() = withTemporaryStorageDatabase { open ->
        runTest {
            val legacy = FakeLegacySource("""[{"_id":"$UNKNOWN"},{"_id":"$KNOWN"}]""")
            failSaves = true
            withViewModel(open, legacy) { viewModel, database ->
                assertEquals(ScreenError.Server, viewModel.state.value.error)
                assertTrue(viewModel.state.value.items.isEmpty())
                assertEquals(listOf(UNKNOWN, KNOWN), deviceIds(database))

                failSaves = false
                viewModel.retry()
                advanceUntilIdle()
                assertNull(viewModel.state.value.error)
                assertEquals(listOf(KNOWN), viewModel.state.value.items.map { it.facultyId })
                assertEquals(listOf(UNKNOWN), deviceIds(database))
            }
            assertEquals(listOf(KNOWN), server)
            assertFalse(writes.any { UNKNOWN in it })
        }
    }

    // AC-0020-4: signed out, nothing is merged and device bookmarks stay for the next sign-in.
    @Test
    fun ac0020_4_signedOutMergesNothing() = withTemporaryStorageDatabase { open ->
        runTest {
            signedIn = false
            withViewModel(open, FakeLegacySource("""[{"_id":"$KNOWN"}]""")) { viewModel, database ->
                assertEquals(ScreenError.SignedOut, viewModel.state.value.error)
                assertTrue(viewModel.state.value.items.isEmpty())
                assertEquals(listOf(KNOWN), deviceIds(database))
            }
            assertTrue(writes.isEmpty())
        }
    }

    @Test
    fun toggleSavesThenDeletes() = withTemporaryStorageDatabase { open ->
        runTest {
            withViewModel(open, null) { viewModel, _ ->
                viewModel.toggle(KNOWN)
                advanceUntilIdle()
                assertEquals(setOf(KNOWN), viewModel.bookmarkIds.value)
                viewModel.toggle(KNOWN)
                advanceUntilIdle()
                assertTrue(viewModel.bookmarkIds.value.isEmpty())
            }
            assertEquals(listOf("PUT $KNOWN", "DELETE $KNOWN"), writes)
        }
    }

    private suspend fun TestScope.withViewModel(
        open: () -> SqlDriver,
        legacy: LegacyBookmarkSource?,
        block: suspend TestScope.(BookmarksViewModel, KritiqueDatabase) -> Unit,
    ) {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val session = TokenSession()
        val tokens = TokenProvider { _, _ ->
            if (signedIn) TokenLookup.Available(session, "demo-token") else TokenLookup.SignedOut
        }
        withMockV2Client(auth = V2Auth(tokens), handler = { request ->
            val path = request.url.encodedPath
            val id = path.substringAfterLast('/')
            when {
                path.endsWith("/v2/me") -> respond(accountExample, headers = facultyJsonHeaders)
                path.endsWith("/v2/me/bookmarks") -> {
                    val items = server.joinToString(",") { """{"facultyId":"$it"}""" }
                    respond("""{"items":[$items],"nextCursor":null}""", headers = facultyJsonHeaders)
                }
                "/v2/me/bookmarks/" in path -> {
                    writes += "${request.method.value} $id"
                    when {
                        request.method == HttpMethod.Put && failSaves ->
                            respond(
                                openApiErrorExample("INTERNAL", "Try later."),
                                HttpStatusCode.InternalServerError,
                                facultyJsonHeaders,
                            )
                        request.method == HttpMethod.Put -> {
                            server.remove(id)
                            server.add(0, id)
                            respond("", HttpStatusCode.NoContent)
                        }
                        else -> {
                            server.remove(id)
                            respond("", HttpStatusCode.NoContent)
                        }
                    }
                }
                id == KNOWN -> respond(knownDetail, headers = facultyJsonHeaders)
                else -> respond(openApiErrorExample("NOT_FOUND", "Gone."), HttpStatusCode.NotFound, facultyJsonHeaders)
            }
        }) { client ->
            withBookmarkDatabase(open) { database ->
                val faculty = FacultyRepository(client)
                val viewModel = BookmarksViewModel(
                    sessions = BookmarkSessionOpener(tokens, client, database, AccountRepository(client)),
                    merger = DeviceBookmarkMerger(faculty, database),
                    detail = FacultyDetailRepository(faculty, database),
                    legacyImporter = legacy?.let { LegacyBookmarkImporter(database, it) },
                )
                advanceUntilIdle()
                block(viewModel, database)
            }
        }
    }

    private fun deviceIds(database: KritiqueDatabase) =
        database.storageQueries.listAccountBookmarks("").executeAsList()

    private class FakeLegacySource(var value: String?) : LegacyBookmarkSource {
        override fun read(): LegacyBookmarkSnapshot =
            value?.let(LegacyBookmarkSnapshot::Present) ?: LegacyBookmarkSnapshot.Missing

        override fun remove(): Boolean {
            value = null
            return true
        }
    }

    private companion object {
        const val ACCOUNT = "demo-account"
        const val KNOWN = "demo-faculty"
        const val UNKNOWN = "v1-only-faculty"
        val knownDetail = """
            {"id":"$KNOWN","name":"Demo Faculty","department":"Mathematics","photoUrl":null,
             "experience":6,"avgRating":4.5,"totalRatings":2}
        """.trimIndent()
    }
}
