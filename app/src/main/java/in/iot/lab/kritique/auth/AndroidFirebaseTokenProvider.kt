package `in`.iot.lab.kritique.auth

import androidx.annotation.MainThread
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import `in`.iot.lab.kritique.shared.network.TokenLookup
import `in`.iot.lab.kritique.shared.network.TokenProvider
import `in`.iot.lab.kritique.shared.network.TokenSession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.IOException
import java.lang.ref.WeakReference
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.coroutineContext

internal class AndroidFirebaseTokenProvider(
    private val currentAccount: () -> FirebaseTokenAccount?,
    private val nowEpochSeconds: () -> Long = { System.currentTimeMillis() / MILLIS_PER_SECOND },
    private val authContext: CoroutineContext = EmptyCoroutineContext,
) : TokenProvider {
    private val sessionLock = Any()
    private var accountIdentity: WeakReference<Any>? = null
    private var activeSession: TokenSession? = null

    override suspend fun idToken(
        forceRefresh: Boolean,
        expectedSession: TokenSession?,
    ): TokenLookup = withContext(authContext) {
        val active = snapshot()?.takeIf { expectedSession == null || it.session === expectedSession }
            ?: return@withContext TokenLookup.SignedOut

        val lookup = try {
            val token = fetchToken(active, forceRefresh)
            if (token.isNullOrBlank()) TokenLookup.Unavailable else TokenLookup.Available(active.session, token)
        } catch (error: CancellationException) {
            throw error
        } catch (_: FirebaseSessionChanged) {
            TokenLookup.SignedOut
        } catch (_: FirebaseAuthInvalidUserException) {
            TokenLookup.SignedOut
        } catch (_: FirebaseNetworkException) {
            TokenLookup.Offline
        } catch (_: IOException) {
            TokenLookup.Offline
        } catch (_: Exception) {
            TokenLookup.Unavailable
        }
        coroutineContext.ensureActive()
        if (snapshot()?.session === active.session) lookup else TokenLookup.SignedOut
    }

    /** Invoke on the session owner's context, serialized with its sign-in and sign-out actions. */
    @MainThread
    fun rejectIfCurrent(session: TokenSession, reject: () -> Unit): Boolean = synchronized(sessionLock) {
        val active = snapshot()?.session === session
        if (active) reject()
        active
    }

    private suspend fun fetchToken(active: ActiveAccount, forceRefresh: Boolean): String? {
        coroutineContext.ensureActive()
        val token = active.account.idToken(forceRefresh)
        if (forceRefresh || token.expirationEpochSeconds - nowEpochSeconds() >= REFRESH_WINDOW_SECONDS) {
            return token.value
        }

        coroutineContext.ensureActive()
        return if (snapshot()?.session === active.session) active.account.idToken(forceRefresh = true).value else null
    }

    private fun snapshot(): ActiveAccount? = synchronized(sessionLock) {
        val account = currentAccount()
        val identity = account?.identity
        if (identity == null || identity !== accountIdentity?.get()) {
            accountIdentity = identity?.let(::WeakReference)
            activeSession = account?.let { TokenSession() }
        }
        account?.let { ActiveAccount(it, checkNotNull(activeSession)) }
    }

    private class ActiveAccount(val account: FirebaseTokenAccount, val session: TokenSession)
}

internal interface FirebaseTokenAccount {
    /** A distinct identity for this sign-in, including when the same UID signs in again. */
    val identity: Any

    suspend fun idToken(forceRefresh: Boolean): FirebaseToken
}

internal class FirebaseToken(val value: String?, val expirationEpochSeconds: Long)

internal class FirebaseSessionChanged : IllegalStateException()

private const val REFRESH_WINDOW_SECONDS = 5 * 60
private const val MILLIS_PER_SECOND = 1_000
