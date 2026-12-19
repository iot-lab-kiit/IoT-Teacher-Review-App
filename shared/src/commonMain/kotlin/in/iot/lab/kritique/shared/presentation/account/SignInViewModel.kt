package `in`.iot.lab.kritique.shared.presentation.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import `in`.iot.lab.kritique.shared.data.account.AccountRepository
import `in`.iot.lab.kritique.shared.data.account.currentSession
import `in`.iot.lab.kritique.shared.network.TokenProvider
import `in`.iot.lab.kritique.shared.network.V2Result
import `in`.iot.lab.kritique.shared.presentation.toScreenError
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Sign-in (spec 0023): the platform signs in with its identity provider, then the shared code
 * creates or reads the v2 account with that session. If the account step fails, the native
 * sign-in is undone so the app never stays half signed in.
 */
class SignInViewModel internal constructor(
    private val tokenProvider: TokenProvider,
    private val accounts: AccountRepository,
) : ViewModel() {
    private val mutableState = MutableStateFlow<SignInState>(SignInState.Idle)
    val state: StateFlow<SignInState> = mutableState.asStateFlow()

    fun signIn(native: NativeSignIn, undo: NativeSignOut) {
        if (mutableState.value == SignInState.Working) return
        mutableState.value = SignInState.Working
        viewModelScope.launch {
            mutableState.value = if (native.signIn()) completeSignIn(undo) else SignInState.Failed(error = null)
        }
    }

    /** The platform reports a native failure it caught itself, for example a cancelled picker. */
    fun nativeFailed() {
        mutableState.value = SignInState.Failed(error = null)
    }

    fun acknowledge() {
        mutableState.value = SignInState.Idle
    }

    private suspend fun completeSignIn(undo: NativeSignOut): SignInState {
        val account = when (val session = tokenProvider.currentSession()) {
            is V2Result.Failure -> session
            is V2Result.Success -> accounts.ensureMe(session.value)
        }
        return when (account) {
            is V2Result.Success -> SignInState.SignedIn(account.value.toUi())
            is V2Result.Failure -> {
                undo.signOut()
                SignInState.Failed(account.error.toScreenError())
            }
        }
    }
}
