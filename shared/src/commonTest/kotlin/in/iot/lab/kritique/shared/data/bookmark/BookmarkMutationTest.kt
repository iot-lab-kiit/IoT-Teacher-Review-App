package `in`.iot.lab.kritique.shared.data.bookmark

import app.cash.sqldelight.db.SqlDriver
import `in`.iot.lab.kritique.shared.network.AppError
import `in`.iot.lab.kritique.shared.network.TokenLookup
import `in`.iot.lab.kritique.shared.network.TokenProvider
import `in`.iot.lab.kritique.shared.network.TokenSession
import `in`.iot.lab.kritique.shared.network.V2Auth
import `in`.iot.lab.kritique.shared.network.V2Client
import `in`.iot.lab.kritique.shared.network.V2Result
import `in`.iot.lab.kritique.shared.network.withMockV2Client
import `in`.iot.lab.kritique.shared.storage.KritiqueDatabase
import `in`.iot.lab.kritique.shared.storage.withTemporaryStorageDatabase
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertSame

class BookmarkMutationTest {
    @Test
    fun ac0014_1_confirmedOrderPersistsAcrossReopenAndAccountRowsStayIsolated() = withTemporaryStorageDatabase { open ->
        runTest {
            val session = TokenSession()
            val methods = mutableListOf<HttpMethod>()
            withMockV2Client(auth = bookmarkAuth(session), handler = { request ->
                methods += request.method
                assertEquals("Bearer bookmark-token", request.headers[HttpHeaders.Authorization])
                respond("", HttpStatusCode.NoContent)
            }) { client ->
                withBookmarkDatabase(open) { database ->
                    database.storageQueries.putBookmark("ownerless")
                    database.storageQueries.putBookmark("old")
                    database.storageQueries.putAccountBookmark(OTHER_ACCOUNT, "other-only", 0)
                    val repository = BookmarkRepository(client, database, ACCOUNT, session)
                    assertEquals(emptyList(), repository.bookmarkIds.value)
                    assertIs<V2Result.Success<Unit>>(repository.saveBookmark("old"))
                    assertIs<V2Result.Success<Unit>>(repository.saveBookmark("new"))
                    assertIs<V2Result.Success<Unit>>(repository.saveBookmark("old"))
                    assertEquals(listOf("new", "old"), repository.bookmarkIds.value)
                    assertIs<V2Result.Success<Unit>>(repository.deleteBookmark("absent"))
                    assertIs<V2Result.Success<Unit>>(repository.deleteBookmark("absent"))
                    assertEquals(listOf("new", "old"), repository.bookmarkIds.value)
                }
                withBookmarkDatabase(open) { database ->
                    val others = BookmarkRepository(client, database, OTHER_ACCOUNT, session)
                    val reopened = BookmarkRepository(client, database, ACCOUNT, session)
                    assertEquals(listOf("new", "old"), reopened.bookmarkIds.value)
                    assertEquals(listOf("other-only"), others.bookmarkIds.value)
                    assertEquals("ownerless", database.storageQueries.findBookmark("ownerless").executeAsOne())
                    assertEquals("old", database.storageQueries.findBookmark("old").executeAsOne())
                }
                assertEquals(
                    listOf(HttpMethod.Put, HttpMethod.Put, HttpMethod.Put, HttpMethod.Delete, HttpMethod.Delete),
                    methods,
                )
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun ac0014_2_optimisticEncodedPutAndDeleteSerializeAndConfirm() = withTemporaryStorageDatabase { open ->
        runTest {
            val session = TokenSession()
            val facultyId = "opaque/faculty?#%"
            val requests = mutableListOf<HttpMethod>()
            val putStarted = CompletableDeferred<Unit>()
            val deleteStarted = CompletableDeferred<Unit>()
            val finishPut = CompletableDeferred<Unit>()
            val finishDelete = CompletableDeferred<Unit>()
            withMockV2Client(auth = bookmarkAuth(session), handler = { request ->
                assertEquals(
                    "https://kritique.example/v2/me/bookmarks/opaque%2Ffaculty%3F%23%25",
                    request.url.toString(),
                )
                assertEquals("Bearer bookmark-token", request.headers[HttpHeaders.Authorization])
                requests += request.method
                if (request.method == HttpMethod.Put) {
                    putStarted.complete(Unit)
                    finishPut.await()
                } else {
                    assertEquals(HttpMethod.Delete, request.method)
                    deleteStarted.complete(Unit)
                    finishDelete.await()
                }
                respond("", HttpStatusCode.NoContent)
            }) { client ->
                withBookmarkDatabase(open) { database ->
                    val repository = BookmarkRepository(client, database, ACCOUNT, session)
                    val saving = async { repository.saveBookmark(facultyId) }
                    putStarted.await()
                    assertEquals(listOf(facultyId), repository.bookmarkIds.value)
                    assertStored(client, database, session, emptyList())

                    val deleting = async { repository.deleteBookmark(facultyId) }
                    runCurrent()
                    assertEquals(listOf(HttpMethod.Put), requests)
                    assertEquals(listOf(facultyId), repository.bookmarkIds.value)
                    finishPut.complete(Unit)
                    assertIs<V2Result.Success<Unit>>(saving.await())
                    deleteStarted.await()
                    assertEquals(emptyList(), repository.bookmarkIds.value)
                    assertStored(client, database, session, listOf(facultyId))

                    finishDelete.complete(Unit)
                    assertIs<V2Result.Success<Unit>>(deleting.await())
                    assertStored(client, database, session, emptyList())
                    assertEquals(listOf(HttpMethod.Put, HttpMethod.Delete), requests)
                }
            }
        }
    }

    @Test
    fun ac0014_2_failureAndUndocumentedSuccessRollBackSaveAndDelete() = withTemporaryStorageDatabase { open ->
        runTest {
            val session = TokenSession()
            withBookmarkDatabase(open) { database ->
                database.storageQueries.putAccountBookmark(ACCOUNT, "existing", 0)
                for (status in listOf(HttpStatusCode.Forbidden, HttpStatusCode.OK)) {
                    withMockV2Client(auth = bookmarkAuth(session), handler = { respond("", status) }) { client ->
                        val repository = BookmarkRepository(client, database, ACCOUNT, session)
                        val saveError = repository.saveBookmark("new").bookmarkError()
                        assertEquals(listOf("existing"), repository.bookmarkIds.value)
                        val deleteError = repository.deleteBookmark("existing").bookmarkError()
                        assertEquals(listOf("existing"), repository.bookmarkIds.value)
                        for (error in listOf(saveError, deleteError)) {
                            if (status == HttpStatusCode.Forbidden) {
                                assertEquals(AppError.Forbidden, error)
                            } else {
                                assertIs<AppError.Unknown>(error)
                            }
                        }
                        assertStored(client, database, session, listOf("existing"))
                    }
                }
            }
        }
    }

    @Test
    fun ac0014_2_failedDiskWriteRollsBackTheDatabaseTransaction() = withTemporaryStorageDatabase { open ->
        runTest {
            val session = TokenSession()
            val driver = open()
            try {
                val database = KritiqueDatabase(driver)
                database.storageQueries.putAccountBookmark(ACCOUNT, "existing", 0)
                driver.execute(
                    identifier = null,
                    sql = """
                        CREATE TRIGGER reject_new_bookmark
                        BEFORE INSERT ON bookmark
                        WHEN NEW.faculty_id = 'new'
                        BEGIN SELECT RAISE(ABORT, 'synthetic-private-disk-error'); END
                    """.trimIndent(),
                    parameters = 0,
                )
                withMockV2Client(auth = bookmarkAuth(session), handler = {
                    respond("", HttpStatusCode.NoContent)
                }) { client ->
                    val repository = BookmarkRepository(client, database, ACCOUNT, session)
                    val error = assertIs<AppError.Unknown>(repository.saveBookmark("new").bookmarkError())
                    assertFalse(error.cause.stackTraceToString().contains("synthetic-private-disk-error"))
                    assertEquals(listOf("existing"), repository.bookmarkIds.value)
                    assertStored(client, database, session, listOf("existing"))
                }
            } finally {
                driver.close()
            }
        }
    }

    @Test
    fun ac0014_2_cancellationRollsBackInFlightSaveAndDelete() = withTemporaryStorageDatabase { open ->
        runTest {
            for (saving in listOf(true, false)) {
                val session = TokenSession()
                val started = CompletableDeferred<Unit>()
                var returned = false
                withMockV2Client(auth = bookmarkAuth(session), handler = {
                    started.complete(Unit)
                    awaitCancellation()
                }) { client ->
                    withBookmarkDatabase(open) { database ->
                        database.storageQueries.deleteAccountBookmarks(ACCOUNT)
                        database.storageQueries.putAccountBookmark(ACCOUNT, "existing", 0)
                        val repository = BookmarkRepository(client, database, ACCOUNT, session)
                        val request = launch {
                            if (saving) repository.saveBookmark("new") else repository.deleteBookmark("existing")
                            returned = true
                        }
                        started.await()
                        val optimistic = if (saving) listOf("new", "existing") else emptyList()
                        assertEquals(optimistic, repository.bookmarkIds.value)
                        request.cancelAndJoin()
                        assertFalse(returned)
                        assertEquals(listOf("existing"), repository.bookmarkIds.value)
                        assertStored(client, database, session, listOf("existing"))
                    }
                }
            }
        }
    }
}

internal const val ACCOUNT = "demo-account"
internal const val OTHER_ACCOUNT = "other-account"

internal fun bookmarkAuth(session: TokenSession) = V2Auth(
    TokenProvider { _, expectedSession ->
        assertSame(session, expectedSession)
        TokenLookup.Available(session, "bookmark-token")
    },
)

internal suspend fun withBookmarkDatabase(
    open: () -> SqlDriver,
    block: suspend (KritiqueDatabase) -> Unit,
) {
    val driver = open()
    try {
        block(KritiqueDatabase(driver))
    } finally {
        driver.close()
    }
}

internal fun assertStored(
    client: V2Client,
    database: KritiqueDatabase,
    session: TokenSession,
    expected: List<String>,
) {
    assertEquals(expected, BookmarkRepository(client, database, ACCOUNT, session).bookmarkIds.value)
}

internal fun V2Result<*>.bookmarkError(): AppError = assertIs<V2Result.Failure>(this).error
