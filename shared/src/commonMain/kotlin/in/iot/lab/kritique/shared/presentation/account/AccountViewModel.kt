package `in`.iot.lab.kritique.shared.presentation.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import `in`.iot.lab.kritique.shared.data.account.AccountRepository
import `in`.iot.lab.kritique.shared.data.account.LocalAccountData
import `in`.iot.lab.kritique.shared.data.account.currentSession
import `in`.iot.lab.kritique.shared.network.TokenProvider
import `in`.iot.lab.kritique.shared.network.V2Result
import `in`.iot.lab.kritique.shared.presentation.ScreenError
import `in`.iot.lab.kritique.shared.presentation.toScreenError
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * The profile screen (spec 0023): the user's own details, sign-out and account deletion. Both
 * actions wipe this device's signed-in data before the native sign-out.
 */
class AccountViewModel internal constructor(
    private val tokenProvider: TokenProvider,
    private val accounts: AccountRepository,
    private val localData: LocalAccountData,
) : ViewModel() {
    private val mutableState = MutableStateFlow(ProfileState())
    val state: StateFlow<ProfileState> = mutableState.asStateFlow()

    private val mutableAction = MutableStateFlow<AccountActionState>(AccountActionState.Idle)
    val action: StateFlow<AccountActionState> = mutableAction.asStateFlow()

    init {
        load()
    }

    fun load() {
        mutableState.value = mutableState.value.copy(isLoading = true, error = null)
        viewModelScope.launch {
            mutableState.value = when (val result = accounts.getMe()) {
                is V2Result.Success -> ProfileState(result.value.toUi(), isLoading = false)
                is V2Result.Failure ->
                    mutableState.value.copy(isLoading = false, error = result.error.toScreenError())
            }
        }
    }

    fun signOut(native: NativeSignOut) = act { leave(native) }

    /** Deletes the account of the current session only, then signs out (spec 0017). */
    fun deleteAccount(native: NativeSignOut) = act {
        val deleted = when (val session = tokenProvider.currentSession()) {
            is V2Result.Failure -> session
            is V2Result.Success -> accounts.deleteMe(session.value)
        }
        when (deleted) {
            is V2Result.Success -> leave(native, afterDeletion = true)
            is V2Result.Failure -> AccountActionState.Failed(deleted.error.toScreenError())
        }
    }

    fun acknowledge() {
        mutableAction.value = AccountActionState.Idle
    }

    /**
     * Wipes local data, then signs out natively. If the wipe fails on sign-out, the user stays
     * signed in so they can retry. After a deletion the account is already gone, so sign-out goes
     * ahead regardless.
     */
    private suspend fun leave(native: NativeSignOut, afterDeletion: Boolean = false): AccountActionState {
        val cleared = localData.clear()
        return if (cleared || afterDeletion) {
            native.signOut()
            AccountActionState.SignedOut
        } else {
            AccountActionState.Failed(ScreenError.Unknown)
        }
    }

    private fun act(action: suspend () -> AccountActionState) {
        if (mutableAction.value == AccountActionState.Working) return
        mutableAction.value = AccountActionState.Working
        viewModelScope.launch { mutableAction.value = action() }
    }
}
