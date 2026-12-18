package `in`.iot.lab.kritique.shared.data.bookmark

import `in`.iot.lab.kritique.shared.network.AppError
import `in`.iot.lab.kritique.shared.network.TokenLookup
import `in`.iot.lab.kritique.shared.network.TokenProvider
import `in`.iot.lab.kritique.shared.network.TokenSession
import `in`.iot.lab.kritique.shared.network.V2Auth
import `in`.iot.lab.kritique.shared.network.V2Result
import `in`.iot.lab.kritique.shared.network.withMockV2Client
import `in`.iot.lab.kritique.shared.storage.KritiqueDatabase
import `in`.iot.lab.kritique.shared.storage.withTemporaryStorageDatabase
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertSame

class BookmarkRefreshTest {
    @Test
    fun ac0014_3_refreshTraversesOpaqueCursorsAndCommitsAtomically() = withTemporaryStorageDatabase { open ->
        runTest {
            val session = TokenSession()
            val opaqueCursor = "next+/=?&#"
            val cursorHistory = mutableListOf<String?>()
            val lastStarted = CompletableDeferred<Unit>()
            val finishLast = CompletableDeferred<Unit>()
            withMockV2Client(auth = bookmarkAuth(session), handler = { request ->
                assertEquals(HttpMethod.Get, request.method)
                assertEquals("https://kritique.example/v2/me/bookmarks", request.url.toString().substringBefore('?'))
                assertEquals("50", request.url.parameters["limit"])
                assertEquals("Bearer bookmark-token", request.headers[HttpHeaders.Authorization])
                val cursor = request.url.parameters["cursor"]
                cursorHistory += cursor
                val response = when (cursor) {
                    null -> """{"items":[{"facultyId":"demo-faculty"}],"nextCursor":"$opaqueCursor"}"""
                    opaqueCursor -> """{"items":[],"nextCursor":"last"}"""
                    "last" -> {
                        lastStarted.complete(Unit)
                        finishLast.await()
                        """
                            {
                              "items":[
                                {"facultyId":"demo-faculty"},
                                {"facultyId":"second", "newField":true},
                                {"facultyId":"second"}
                              ],
                              "nextCursor":null
                            }
                        """.trimIndent()
                    }
                    else -> error("Unexpected cursor")
                }
                respond(response, headers = bookmarkJsonHeaders)
            }) { client ->
                withBookmarkDatabase(open) { database ->
                    database.storageQueries.putAccountBookmark(ACCOUNT, "existing", 0)
                    database.storageQueries.putAccountBookmark(OTHER_ACCOUNT, "other-only", 0)
                    database.storageQueries.putBookmark("ownerless")
                    val repository = BookmarkRepository(client, database, ACCOUNT, session)
                    val refresh = async { repository.refresh() }
                    lastStarted.await()
                    assertEquals(listOf("existing"), repository.bookmarkIds.value)
                    assertStored(client, database, session, listOf("existing"))

                    finishLast.complete(Unit)
                    assertIs<V2Result.Success<Unit>>(refresh.await())
                    assertEquals(listOf(null, opaqueCursor, "last"), cursorHistory)
                    val expected = listOf("demo-faculty", "second")
                    assertEquals(expected, repository.bookmarkIds.value)
                    assertStored(client, database, session, expected)
                    val others = BookmarkRepository(client, database, OTHER_ACCOUNT, session)
                    assertEquals(listOf("other-only"), others.bookmarkIds.value)
                    assertEquals("ownerless", database.storageQueries.findBookmark("ownerless").executeAsOne())
                }
            }
        }
    }

    @Test
    fun ac0014_3_failedAndMalformedPagesPreservePriorConfirmedMembership() = withTemporaryStorageDatabase { open ->
        runTest {
            val session = TokenSession()
            val faults = listOf(
                HttpStatusCode.Forbidden to "",
                HttpStatusCode.OK to """{"items":[]}""",
                HttpStatusCode.OK to """{"items":[],"nextCursor":1}""",
                HttpStatusCode.OK to """{"items":[],"nextCursor":""}""",
                HttpStatusCode.OK to """{"items":[],"nextCursor":"opaque-private-cursor"}""",
                HttpStatusCode.OK to """{"items":[{}],"nextCursor":null}""",
            )
            withBookmarkDatabase(open) { database ->
                database.storageQueries.putAccountBookmark(ACCOUNT, "existing", 0)
                for ((status, response) in faults) {
                    var sends = 0
                    withMockV2Client(auth = bookmarkAuth(session), handler = { request ->
                        sends += 1
                        if (request.url.parameters["cursor"] == null) {
                            respond(FIRST_PAGE, headers = bookmarkJsonHeaders)
                        } else {
                            respond(response, status, bookmarkJsonHeaders)
                        }
                    }) { client ->
                        val repository = BookmarkRepository(client, database, ACCOUNT, session)
                        val error = repository.refresh().bookmarkError()
                        if (status == HttpStatusCode.Forbidden) {
                            assertEquals(AppError.Forbidden, error)
                        } else {
                            val unknown = assertIs<AppError.Unknown>(error)
                            assertFalse(unknown.cause.stackTraceToString().contains("opaque-private-cursor"))
                        }
                        assertEquals(listOf("existing"), repository.bookmarkIds.value)
                        assertStored(client, database, session, listOf("existing"))
                        assertEquals(2, sends)
                    }
                }
            }
        }
    }

    @Test
    fun ac0014_3_refreshRejectsNonAdjacentCursorCycle() = withTemporaryStorageDatabase { open ->
        runTest {
            val session = TokenSession()
            val cursors = mutableListOf<String?>()
            withMockV2Client(auth = bookmarkAuth(session), handler = { request ->
                val cursor = request.url.parameters["cursor"]
                cursors += cursor
                val next = when (cursor) {
                    null, "second" -> "first"
                    "first" -> "second"
                    else -> error("Unexpected cursor")
                }
                respond("""{"items":[],"nextCursor":"$next"}""", headers = bookmarkJsonHeaders)
            }) { client ->
                withBookmarkDatabase(open) { database ->
                    database.storageQueries.putAccountBookmark(ACCOUNT, "existing", 0)
                    val repository = BookmarkRepository(client, database, ACCOUNT, session)
                    assertIs<AppError.Unknown>(repository.refresh().bookmarkError())
                    assertEquals(listOf(null, "first", "second"), cursors)
                    assertEquals(listOf("existing"), repository.bookmarkIds.value)
                    assertStored(client, database, session, listOf("existing"))
                }
            }
        }
    }

    @Test
    fun ac0014_3_swappedSessionCannotSendAndClearRevokesRepository() = withTemporaryStorageDatabase { open ->
        runTest {
            val session = TokenSession()
            var activeSession = TokenSession()
            val auth = V2Auth(
                TokenProvider { _, expected ->
                    assertSame(session, expected)
                    TokenLookup.Available(activeSession, "synthetic-session-token")
                },
            )
            withMockV2Client(auth = auth, handler = { error("Unexpected HTTP send") }) { client ->
                withBookmarkDatabase(open) { database ->
                    database.storageQueries.putAccountBookmark(ACCOUNT, "existing", 0)
                    database.storageQueries.putAccountBookmark(OTHER_ACCOUNT, "other-only", 0)
                    database.storageQueries.putBookmark("ownerless")
                    val repository = BookmarkRepository(client, database, ACCOUNT, session)
                    assertEquals(AppError.Unauthorized, repository.saveBookmark("new").bookmarkError())
                    assertEquals(AppError.Unauthorized, repository.deleteBookmark("existing").bookmarkError())
                    assertEquals(AppError.Unauthorized, repository.refresh().bookmarkError())
                    assertEquals(listOf("existing"), repository.bookmarkIds.value)
                    assertStored(client, database, session, listOf("existing"))

                    assertIs<V2Result.Success<Unit>>(repository.clear())
                    assertEquals(emptyList(), repository.bookmarkIds.value)
                    assertStored(client, database, session, emptyList())
                    activeSession = session
                    assertEquals(AppError.Unauthorized, repository.saveBookmark("new").bookmarkError())
                    assertEquals(AppError.Unauthorized, repository.deleteBookmark("existing").bookmarkError())
                    assertEquals(AppError.Unauthorized, repository.refresh().bookmarkError())
                    assertIs<V2Result.Success<Unit>>(repository.clear())
                    val others = BookmarkRepository(client, database, OTHER_ACCOUNT, session)
                    assertEquals(listOf("other-only"), others.bookmarkIds.value)
                    assertEquals("ownerless", database.storageQueries.findBookmark("ownerless").executeAsOne())
                }
            }
        }
    }

    @Test
    fun ac0014_3_refreshCannotSendNextPageForADifferentSession() = withTemporaryStorageDatabase { open ->
        runTest {
            val session = TokenSession()
            var activeSession = session
            var sends = 0
            val auth = V2Auth(
                TokenProvider { _, expected ->
                    assertSame(session, expected)
                    TokenLookup.Available(activeSession, "synthetic-session-token")
                },
            )
            withMockV2Client(auth = auth, handler = { request ->
                sends += 1
                assertNull(request.url.parameters["cursor"])
                activeSession = TokenSession()
                respond(FIRST_PAGE, headers = bookmarkJsonHeaders)
            }) { client ->
                withBookmarkDatabase(open) { database ->
                    database.storageQueries.putAccountBookmark(ACCOUNT, "existing", 0)
                    val repository = BookmarkRepository(client, database, ACCOUNT, session)
                    assertEquals(AppError.Unauthorized, repository.refresh().bookmarkError())
                    assertEquals(1, sends)
                    assertEquals(listOf("existing"), repository.bookmarkIds.value)
                    assertStored(client, database, session, listOf("existing"))
                }
            }
        }
    }

    @Test
    fun ac0014_3_oldRepositoryClearDoesNotEraseReauthenticatedAccount() = withTemporaryStorageDatabase { open ->
        runTest {
            val oldSession = TokenSession()
            val newSession = TokenSession()
            withMockV2Client(auth = bookmarkAuth(newSession), handler = {
                assertEquals(HttpMethod.Put, it.method)
                respond("", HttpStatusCode.NoContent)
            }) { client ->
                withBookmarkDatabase(open) { database ->
                    database.storageQueries.putAccountBookmark(ACCOUNT, "existing", 0)
                    val oldRepository = BookmarkRepository(client, database, ACCOUNT, oldSession)
                    assertIs<V2Result.Success<Unit>>(oldRepository.clear())
                    val newRepository = BookmarkRepository(client, database, ACCOUNT, newSession)
                    assertIs<V2Result.Success<Unit>>(newRepository.saveBookmark("new-session-bookmark"))
                    assertIs<V2Result.Success<Unit>>(oldRepository.clear())
                    assertEquals(emptyList(), oldRepository.bookmarkIds.value)
                    assertEquals(listOf("new-session-bookmark"), newRepository.bookmarkIds.value)
                    assertStored(client, database, newSession, listOf("new-session-bookmark"))
                }
            }
        }
    }

    @Test
    fun ac0014_3_failedClearRevokesRepositoryAndCanRetryStorageCleanup() = withTemporaryStorageDatabase { open ->
        runTest {
            val session = TokenSession()
            val driver = open()
            try {
                val database = KritiqueDatabase(driver)
                database.storageQueries.putAccountBookmark(ACCOUNT, "existing", 0)
                driver.execute(
                    identifier = null,
                    sql = """
                        CREATE TRIGGER reject_bookmark_delete
                        BEFORE DELETE ON bookmark
                        BEGIN SELECT RAISE(ABORT, 'synthetic-private-disk-error'); END
                    """.trimIndent(),
                    parameters = 0,
                )
                withMockV2Client(auth = bookmarkAuth(session), handler = { error("Unexpected HTTP send") }) { client ->
                    val repository = BookmarkRepository(client, database, ACCOUNT, session)
                    assertIs<AppError.Unknown>(repository.clear().bookmarkError())
                    assertEquals(emptyList(), repository.bookmarkIds.value)
                    assertStored(client, database, session, listOf("existing"))
                    assertEquals(AppError.Unauthorized, repository.saveBookmark("new").bookmarkError())
                    assertEquals(AppError.Unauthorized, repository.deleteBookmark("existing").bookmarkError())
                    assertEquals(AppError.Unauthorized, repository.refresh().bookmarkError())

                    driver.execute(null, "DROP TRIGGER reject_bookmark_delete", 0)
                    assertIs<V2Result.Success<Unit>>(repository.clear())
                    assertStored(client, database, session, emptyList())
                    assertEquals(AppError.Unauthorized, repository.refresh().bookmarkError())
                }
            } finally {
                driver.close()
            }
        }
    }
}

private val bookmarkJsonHeaders = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())

// Based on the listBookmarks example in Kritique-Backend/openapi/v2.yaml.
private const val FIRST_PAGE = """{"items":[{"facultyId":"demo-faculty"}],"nextCursor":"opaque-private-cursor"}"""
