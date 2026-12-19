package `in`.iot.lab.kritique.view.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navOptions
import `in`.iot.lab.auth.view.navigation.AUTH_ROUTE
import `in`.iot.lab.auth.view.navigation.authNavGraph
import `in`.iot.lab.auth.view.navigation.navigateToAuth
import `in`.iot.lab.kritique.BuildConfig
import `in`.iot.lab.kritique.auth.FirebaseNativeAuth


@Composable
fun MainNavGraph(
    navHostController: NavHostController = rememberNavController(),
    isUserLoggedIn: Boolean,
) {

    // Initial Route according to the user login status.
    val initialRoute = when (isUserLoggedIn) {
        true -> HOME_ROOT_ROUTE
        else -> AUTH_ROUTE
    }


    NavHost(
        navController = navHostController,
        startDestination = initialRoute,
    ) {

        authNavGraph(sharedSignIn = if (BuildConfig.USE_SHARED_V2) FirebaseNativeAuth.sharedSignIn() else null) {
            navHostController.navigateToHome(
                navOptions = navOptions {
                    popUpTo(HOME_ROOT_ROUTE) {
                        inclusive = true
                    }
                }
            )
        }

        composable(HOME_ROOT_ROUTE) {
            HomeNavGraph {
                navHostController.navigateToAuth(
                    navOptions = navOptions {
                        popUpTo(AUTH_ROUTE) {
                            inclusive = false
                        }
                    }
                )
            }
        }
    }
}