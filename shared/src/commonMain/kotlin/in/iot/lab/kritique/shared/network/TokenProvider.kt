package `in`.iot.lab.kritique.shared.network

/** Opaque identity for one sign-in. The owner creates a new instance after every session change. */
internal class TokenSession

internal sealed interface TokenLookup {
    class Available(val session: TokenSession, val token: String) : TokenLookup
    data object SignedOut : TokenLookup
}

internal fun interface TokenProvider {
    /**
     * Returns the active session and its token together. The native adapter must obtain both
     * from the same session. If [expectedSession] is set, return SignedOut before refreshing
     * a different session. Also return SignedOut if the session changes during acquisition.
     * The adapter refreshes near-expiry tokens and reports connectivity failures as IOException.
     */
    suspend fun idToken(forceRefresh: Boolean, expectedSession: TokenSession?): TokenLookup
}

internal class V2Auth(
    val tokenProvider: TokenProvider = TokenProvider { _, _ -> TokenLookup.SignedOut },
    // The owner must atomically check the session is still active before clearing it.
    val onSessionRejected: (TokenSession) -> Unit = {},
)
