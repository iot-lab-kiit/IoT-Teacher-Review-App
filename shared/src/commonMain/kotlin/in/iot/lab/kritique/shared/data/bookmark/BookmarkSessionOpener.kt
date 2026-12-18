package `in`.iot.lab.kritique.shared.data.bookmark

import `in`.iot.lab.kritique.shared.data.account.AccountRepository
import `in`.iot.lab.kritique.shared.network.AppError
import `in`.iot.lab.kritique.shared.network.TokenLookup
import `in`.iot.lab.kritique.shared.network.TokenProvider
import `in`.iot.lab.kritique.shared.network.TokenSession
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
    suspend fun open(): V2Result<BookmarkRepository> = when (val session = currentSession()) {
        is V2Result.Failure -> session
        is V2Result.Success -> when (val account = accounts.ensureMe(session.value)) {
            is V2Result.Failure -> account
            is V2Result.Success ->
                V2Result.Success(BookmarkRepository(client, database, account.value.id, session.value))
        }
    }

    private suspend fun currentSession(): V2Result<TokenSession> =
        when (val lookup = tokenProvider.idToken(forceRefresh = false, expectedSession = null)) {
            is TokenLookup.Available -> V2Result.Success(lookup.session)
            TokenLookup.SignedOut -> V2Result.Failure(AppError.Unauthorized)
            TokenLookup.Offline -> V2Result.Failure(AppError.Offline)
            TokenLookup.Unavailable ->
                V2Result.Failure(AppError.Unknown(IllegalStateException("Sign-in token unavailable")))
        }
}
