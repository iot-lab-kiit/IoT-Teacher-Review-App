package `in`.iot.lab.auth.view.shared

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.viewmodel.compose.viewModel
import `in`.iot.lab.auth.view.events.AuthEvent
import `in`.iot.lab.auth.view.screens.AuthScreenControl
import `in`.iot.lab.kritique.shared.presentation.ScreenError
import `in`.iot.lab.kritique.shared.presentation.account.SignInState
import `in`.iot.lab.kritique.shared.presentation.account.SignInViewModel
import `in`.iot.lab.network.state.UiState
import org.koin.mp.KoinPlatform

/** The existing sign-in screen on shared state: Firebase first, then the v2 account. */
@Composable
internal fun SharedAuth(binding: SharedSignIn, onSignedIn: () -> Unit) {
    val viewModel = viewModel { KoinPlatform.getKoin().get<SignInViewModel>() }
    val state = viewModel.state.collectAsState().value

    AuthScreenControl(
        authApiState = state.toUiState(),
        onSignInSuccess = onSignedIn,
        setEvent = { event ->
            when (event) {
                is AuthEvent.LoginUser ->
                    viewModel.signIn(binding.nativeSignIn(event.authCredential), binding.nativeSignOut)
                is AuthEvent.ExceptionFound -> viewModel.nativeFailed()
                AuthEvent.ResetAuthApiState -> viewModel.acknowledge()
            }
        },
    )
}

private fun SignInState.toUiState(): UiState<Unit> = when (this) {
    SignInState.Idle -> UiState.Idle
    SignInState.Working -> UiState.Loading
    is SignInState.SignedIn -> UiState.Success(Unit)
    is SignInState.Failed -> when (error) {
        ScreenError.Offline -> UiState.InternetError
        ScreenError.Forbidden -> UiState.Failed("This account can't use Kritique. Sign in with your university email.")
        ScreenError.UpdateRequired -> UiState.Failed("Update Kritique to sign in.")
        null -> UiState.Failed("Sign-in didn't finish. Try again.")
        else -> UiState.Failed("Couldn't sign you in. Try again.")
    }
}
