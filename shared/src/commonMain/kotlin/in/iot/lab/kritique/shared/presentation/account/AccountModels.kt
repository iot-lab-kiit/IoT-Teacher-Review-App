package `in`.iot.lab.kritique.shared.presentation.account

import `in`.iot.lab.kritique.shared.domain.account.Account
import `in`.iot.lab.kritique.shared.presentation.ScreenError

/** The platform's identity-provider sign-in (Firebase on Android). Returns false if it failed. */
fun interface NativeSignIn {
    suspend fun signIn(): Boolean
}

/** The platform's identity-provider sign-out. Shared code never calls an auth SDK directly. */
fun interface NativeSignOut {
    suspend fun signOut()
}

/** The signed-in user's own details. Only they ever see these (constitution §1). */
data class AccountUi(
    val id: String,
    val name: String,
    val anonName: String,
    val email: String,
    val photoUrl: String?,
)

sealed interface SignInState {
    data object Idle : SignInState
    data object Working : SignInState
    data class SignedIn(val account: AccountUi) : SignInState

    /** [error] is null when the native sign-in itself failed or was cancelled. */
    data class Failed(val error: ScreenError?) : SignInState
}

data class ProfileState(
    val account: AccountUi? = null,
    val isLoading: Boolean = true,
    val error: ScreenError? = null,
)

/** Sign-out and account deletion. [SignedOut] tells the platform to leave the signed-in screens. */
sealed interface AccountActionState {
    data object Idle : AccountActionState
    data object Working : AccountActionState
    data object SignedOut : AccountActionState
    data class Failed(val error: ScreenError) : AccountActionState
}

internal fun Account.toUi() = AccountUi(id, name, anonName, email, photoUrl)
