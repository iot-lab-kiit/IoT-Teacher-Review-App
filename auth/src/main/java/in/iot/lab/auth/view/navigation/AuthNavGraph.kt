package `in`.iot.lab.auth.view.navigation


import androidx.compose.runtime.collectAsState
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavOptions
import androidx.navigation.compose.composable
import `in`.iot.lab.auth.view.screens.AuthScreenControl
import `in`.iot.lab.auth.view.shared.SharedAuth
import `in`.iot.lab.auth.view.shared.SharedSignIn
import `in`.iot.lab.auth.vm.AuthViewModel


// Auth Route
const val AUTH_ROUTE = "auth-base-route"


fun NavController.navigateToAuth(navOptions: NavOptions? = null) {
    this.navigate(AUTH_ROUTE, navOptions)
}


/** With [sharedSignIn], sign-in creates the v2 account through the shared ViewModel (spec 0023). */
fun NavGraphBuilder.authNavGraph(sharedSignIn: SharedSignIn? = null, onSignedIn: () -> Unit) {


    // Auth Screen
    composable(AUTH_ROUTE) {
        if (sharedSignIn != null) {
            SharedAuth(sharedSignIn, onSignedIn)
            return@composable
        }

        // Auth View Model Instance
        val authViewModel: AuthViewModel = hiltViewModel()
        val authApiState = authViewModel.authApiState.collectAsState().value

        AuthScreenControl(
            authApiState = authApiState,
            onSignInSuccess = onSignedIn,
            setEvent = authViewModel::uiListener
        )
    }
}