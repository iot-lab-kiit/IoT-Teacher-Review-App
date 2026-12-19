package `in`.iot.lab.profile.view.navigation

import androidx.compose.runtime.collectAsState
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import `in`.iot.lab.kritique.shared.presentation.account.NativeSignOut
import `in`.iot.lab.profile.view.screens.ProfileScreenControl
import `in`.iot.lab.profile.view.shared.SharedProfile
import `in`.iot.lab.profile.vm.ProfileViewModel

const val PROFILE_ROUTE = "profile-root-route"


/** With [nativeSignOut], the profile uses the shared ViewModel and v2 (spec 0023). */
fun NavGraphBuilder.profileNavGraph(onSignOutClick: () -> Unit, nativeSignOut: NativeSignOut? = null) {

    composable(PROFILE_ROUTE) {
        if (nativeSignOut != null) {
            SharedProfile(nativeSignOut, onSignedOut = onSignOutClick)
            return@composable
        }

        val viewModel: ProfileViewModel = hiltViewModel()
        val profile = viewModel.profile.collectAsState().value
        val signOutState = viewModel.logOutState.collectAsState().value

        ProfileScreenControl(
            userApiState = profile,
            logOutState = signOutState,
            setEvent = viewModel::uiListener,
            onLogOutClick = onSignOutClick
        )
    }
}