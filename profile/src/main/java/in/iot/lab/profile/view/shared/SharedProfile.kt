package `in`.iot.lab.profile.view.shared

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.viewmodel.compose.viewModel
import `in`.iot.lab.kritique.domain.models.user.RemoteUser
import `in`.iot.lab.kritique.shared.presentation.ScreenError
import `in`.iot.lab.kritique.shared.presentation.account.AccountActionState
import `in`.iot.lab.kritique.shared.presentation.account.AccountViewModel
import `in`.iot.lab.kritique.shared.presentation.account.NativeSignOut
import `in`.iot.lab.kritique.shared.presentation.account.ProfileState
import `in`.iot.lab.network.state.UiState
import `in`.iot.lab.profile.view.event.ProfileEvents
import `in`.iot.lab.profile.view.screens.ProfileScreenControl
import org.koin.mp.KoinPlatform

/*
 * Feeds shared profile state into the existing profile screen, so v2 builds reuse the v1 UI
 * (spec 0023). Deleted with the legacy models once the backend cutover lands (#219).
 */

@RequiresApi(Build.VERSION_CODES.O)
@Composable
internal fun SharedProfile(nativeSignOut: NativeSignOut, onSignedOut: () -> Unit) {
    val viewModel = viewModel { KoinPlatform.getKoin().get<AccountViewModel>() }
    val profile = viewModel.state.collectAsState().value
    val action = viewModel.action.collectAsState().value

    ProfileScreenControl(
        userApiState = profile.toUiState(),
        logOutState = action.toUiState(),
        setEvent = { event ->
            when (event) {
                ProfileEvents.FetchUserData -> if (profile.account == null) viewModel.load()
                ProfileEvents.SignOutEvent -> viewModel.signOut(nativeSignOut)
                ProfileEvents.DeleteAccountEvent -> viewModel.deleteAccount(nativeSignOut)
                ProfileEvents.ResetLogOutState -> viewModel.acknowledge()
            }
        },
        onLogOutClick = onSignedOut,
    )
}

private fun ProfileState.toUiState(): UiState<RemoteUser> {
    val current = account
    return when {
        current != null -> UiState.Success(
            RemoteUser(
                uid = current.id,
                name = current.name,
                anonymousName = current.anonName,
                email = current.email,
                photoUrl = current.photoUrl,
            ),
        )
        isLoading -> UiState.Loading
        error == ScreenError.Offline -> UiState.InternetError
        else -> UiState.Failed("Couldn't load your profile.")
    }
}

private fun AccountActionState.toUiState(): UiState<Unit> = when (this) {
    AccountActionState.Idle -> UiState.Idle
    AccountActionState.Working -> UiState.Loading
    AccountActionState.SignedOut -> UiState.Success(Unit)
    is AccountActionState.Failed ->
        if (error == ScreenError.Offline) UiState.InternetError else UiState.Failed("Couldn't finish that. Try again.")
}
