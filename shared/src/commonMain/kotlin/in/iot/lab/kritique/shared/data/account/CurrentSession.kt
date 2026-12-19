package `in`.iot.lab.kritique.shared.data.account

import `in`.iot.lab.kritique.shared.network.AppError
import `in`.iot.lab.kritique.shared.network.TokenLookup
import `in`.iot.lab.kritique.shared.network.TokenProvider
import `in`.iot.lab.kritique.shared.network.TokenSession
import `in`.iot.lab.kritique.shared.network.V2Result

/** The native sign-in's current session, for requests that must stay bound to it. */
internal suspend fun TokenProvider.currentSession(): V2Result<TokenSession> =
    when (val lookup = idToken(forceRefresh = false, expectedSession = null)) {
        is TokenLookup.Available -> V2Result.Success(lookup.session)
        TokenLookup.SignedOut -> V2Result.Failure(AppError.Unauthorized)
        TokenLookup.Offline -> V2Result.Failure(AppError.Offline)
        TokenLookup.Unavailable ->
            V2Result.Failure(AppError.Unknown(IllegalStateException("Sign-in token unavailable")))
    }
