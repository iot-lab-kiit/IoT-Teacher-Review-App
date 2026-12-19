package `in`.iot.lab.kritique.shared.data.bookmark

import `in`.iot.lab.kritique.shared.data.account.AccountRepository
import `in`.iot.lab.kritique.shared.data.account.currentSession
import `in`.iot.lab.kritique.shared.network.TokenProvider
import `in`.iot.lab.kritique.shared.network.V2Client
import `in`.iot.lab.kritique.shared.network.V2Result
import `in`.iot.lab.kritique.shared.storage.KritiqueDatabase

/**
 * Creates the [BookmarkRepository] for the current sign-in (spec 0014 §2): the native session and
 * the v2 account ID, read with that same session so a sign-in change can't mix accounts.
 */
internal class BookmarkSessionOpener(
    private val tokenProvider: TokenProvider,
    private val client: V2Client,
    private val database: KritiqueDatabase,
    private val accounts: AccountRepository,
) {
    suspend fun open(): V2Result<BookmarkRepository> = when (val session = tokenProvider.currentSession()) {
        is V2Result.Failure -> session
        is V2Result.Success -> when (val account = accounts.ensureMe(session.value)) {
            is V2Result.Failure -> account
            is V2Result.Success ->
                V2Result.Success(BookmarkRepository(client, database, account.value.id, session.value))
        }
    }
}
