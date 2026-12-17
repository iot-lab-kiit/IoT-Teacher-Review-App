package `in`.iot.lab.kritique.shared.network

/** Opaque identity for one sign-in. The owner creates a new instance after every session change. */
class TokenSession

sealed interface TokenLookup {
    class Available(val session: TokenSession, val token: String) : TokenLookup
    data object SignedOut : TokenLookup
    data object Offline : TokenLookup
    data object Unavailable : TokenLookup
}

fun interface TokenProvider {
    /**
     * Returns the active session and its token together. The native adapter must obtain both
     * from the same session. If [expectedSession] is set, return SignedOut before refreshing
     * a different session. Also return SignedOut if the session changes during acquisition.
     * The adapter refreshes near-expiry tokens and returns Offline for connectivity failures
     * or Unavailable for other transient failures. Cancellation propagates.
     */
    suspend fun idToken(forceRefresh: Boolean, expectedSession: TokenSession?): TokenLookup
}

fun interface SessionRejectionHandler {
    /** Clear the rejected session only if it remains active when this callback is handled. */
    fun reject(session: TokenSession)
}

class V2Auth(
    val tokenProvider: TokenProvider = TokenProvider { _, _ -> TokenLookup.SignedOut },
    val onSessionRejected: SessionRejectionHandler = SessionRejectionHandler {},
)
