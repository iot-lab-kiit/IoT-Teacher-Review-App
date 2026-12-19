package `in`.iot.lab.kritique.shared.presentation.account

import app.cash.sqldelight.db.SqlDriver
import `in`.iot.lab.kritique.shared.data.account.AccountRepository
import `in`.iot.lab.kritique.shared.data.account.LocalAccountData
import `in`.iot.lab.kritique.shared.data.bookmark.withBookmarkDatabase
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
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class AccountViewModelsTest {
    private val calls = mutableListOf<String>()
    private var signedIn = true
    private var nativeSignOuts = 0
    private var failStatus: HttpStatusCode? = null
    private val nativeSignIn = NativeSignIn {
        signedIn = true
        true
    }
    private val undo = NativeSignOut {
        nativeSignOuts++
        signedIn = false
    }

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    // AC-0023-1: native sign-in then the v2 account; a failed account step undoes the native sign-in.
    @Test
    fun ac0023_1_signInCreatesTheAccountOrUndoesTheNativeSignIn() = withTemporaryStorageDatabase { open ->
        runTest {
            withViewModels(open) { signIn, _, _ ->
                signedIn = false
                signIn.signIn(native = { false }, undo = undo)
                advanceUntilIdle()
                assertEquals(SignInState.Failed(error = null), signIn.state.value)
                assertTrue(calls.isEmpty())

                signIn.acknowledge()
                signIn.signIn(native = nativeSignIn, undo = undo)
                advanceUntilIdle()
                val done = assertIs<SignInState.SignedIn>(signIn.state.value)
                assertEquals("Quiet Finch", done.account.anonName)
                assertEquals(listOf("PUT /v2/me"), calls)
                assertEquals(0, nativeSignOuts)

                failStatus = HttpStatusCode.Forbidden
                signIn.acknowledge()
                signIn.signIn(native = nativeSignIn, undo = undo)
                advanceUntilIdle()
                assertEquals(SignInState.Failed(ScreenError.Forbidden), signIn.state.value)
                assertEquals(1, nativeSignOuts)
            }
        }
    }

    // AC-0023-2: the profile shows the user's own details, with an error and retry when it can't load.
    @Test
    fun ac0023_2_profileLoadsWithErrorAndRetry() = withTemporaryStorageDatabase { open ->
        runTest {
            failStatus = HttpStatusCode.InternalServerError
            withViewModels(open) { _, profile, _ ->
                advanceUntilIdle()
                assertEquals(ScreenError.Server, profile.state.value.error)
                assertNull(profile.state.value.account)

                failStatus = null
                profile.load()
                advanceUntilIdle()
                val account = assertNotNull(profile.state.value.account)
                assertEquals("Demo Student", account.name)
                assertEquals("student@university.example", account.email)
                assertNull(profile.state.value.error)
            }
        }
    }

    // AC-0023-3: sign-out wipes signed-in data, keeps device bookmarks, then signs out natively.
    @Test
    fun ac0023_3_signOutWipesLocalDataThenSignsOut() = withTemporaryStorageDatabase { open ->
        runTest {
            withViewModels(open) { _, profile, database ->
                seed(database)
                profile.signOut(undo)
                advanceUntilIdle()
                assertEquals(AccountActionState.SignedOut, profile.action.value)
                assertEquals(1, nativeSignOuts)
                assertWiped(database)
                assertTrue(calls.none { it.startsWith("DELETE") })
            }
        }
    }

    // AC-0023-4: deletion deletes the session's account, then wipes and signs out; a failure changes nothing.
    @Test
    fun ac0023_4_deleteAccountThenSignOut() = withTemporaryStorageDatabase { open ->
        runTest {
            withViewModels(open) { _, profile, database ->
                seed(database)
                failStatus = HttpStatusCode.InternalServerError
                profile.deleteAccount(undo)
                advanceUntilIdle()
                assertEquals(AccountActionState.Failed(ScreenError.Server), profile.action.value)
                assertEquals(0, nativeSignOuts)
                val kept = database.storageQueries.listAccountBookmarks("demo-account").executeAsList()
                assertEquals(listOf("faculty-a"), kept)

                failStatus = null
                profile.acknowledge()
                profile.deleteAccount(undo)
                advanceUntilIdle()
                assertEquals(AccountActionState.SignedOut, profile.action.value)
                assertEquals(1, nativeSignOuts)
                assertWiped(database)
                assertEquals("DELETE /v2/me", calls.last())
            }
        }
    }

    private fun seed(database: KritiqueDatabase) {
        val queries = database.storageQueries
        queries.putAccountBookmark("demo-account", "faculty-a", 0L)
        queries.putBookmark("faculty-v1")
        queries.saveDraft("new:faculty-a", "faculty-a", "Half written", 4.0)
        queries.putFaculty("faculty-a", "Demo Faculty")
    }

    private fun assertWiped(database: KritiqueDatabase) {
        val queries = database.storageQueries
        assertTrue(queries.listAccountBookmarks("demo-account").executeAsList().isEmpty())
        assertNull(queries.findDraft("new:faculty-a").executeAsOneOrNull())
        assertNull(queries.findFaculty("faculty-a").executeAsOneOrNull())
        // v1 device bookmarks wait for the next sign-in (spec 0020).
        assertEquals(listOf("faculty-v1"), queries.listAccountBookmarks("").executeAsList())
    }

    private suspend fun TestScope.withViewModels(
        open: () -> SqlDriver,
        block: suspend TestScope.(SignInViewModel, AccountViewModel, KritiqueDatabase) -> Unit,
    ) {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val session = TokenSession()
        val tokens = TokenProvider { _, _ ->
            if (signedIn) TokenLookup.Available(session, "demo-token") else TokenLookup.SignedOut
        }
        withMockV2Client(auth = V2Auth(tokens), handler = { request ->
            calls += "${request.method.value} ${request.url.encodedPath}"
            val status = failStatus
            when {
                status != null -> respond(openApiErrorExample("FAILED", "Failed."), status, facultyJsonHeaders)
                request.method == HttpMethod.Delete -> respond("", HttpStatusCode.NoContent)
                else -> respond(accountExample, headers = facultyJsonHeaders)
            }
        }) { client ->
            withBookmarkDatabase(open) { database ->
                val accounts = AccountRepository(client)
                val signIn = SignInViewModel(tokens, accounts)
                val profile = AccountViewModel(tokens, accounts, LocalAccountData(database))
                // Let the profile's first load finish, so each test sees only its own requests.
                advanceUntilIdle()
                calls.clear()
                block(signIn, profile, database)
            }
        }
    }
}
