package `in`.iot.lab.kritique.view.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import androidx.navigation.NavOptions
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import dev.chrisbanes.haze.HazeState
import `in`.iot.lab.design.components.AppScaffold
import `in`.iot.lab.design.components.LocalHazeState
import `in`.iot.lab.design.transitions.CyberpunkTransitions
import `in`.iot.lab.history.view.navigation.historyNavGraph
import `in`.iot.lab.kritique.BuildConfig
import `in`.iot.lab.kritique.auth.FirebaseNativeAuth
import `in`.iot.lab.kritique.domain.models.faculty.RemoteFaculty
import `in`.iot.lab.kritique.shared.presentation.bookmark.BookmarksViewModel
import `in`.iot.lab.kritique.view.screens.sharedBookmarksViewModel
import `in`.iot.lab.kritique.view.vm.BookmarkViewModel
import `in`.iot.lab.profile.view.navigation.profileNavGraph
import `in`.iot.lab.review.view.navigation.FACULTY_ROOT_ROUTE
import `in`.iot.lab.review.view.navigation.REVIEW_POST_ROUTE
import `in`.iot.lab.review.view.navigation.facultyNavGraph
import `in`.iot.lab.review.view.navigation.navigateToFacultyDetail
import `in`.iot.lab.review.view.shared.EDITING_REVIEW_KEY
import kotlinx.coroutines.flow.StateFlow

const val HOME_ROOT_ROUTE = "home-root-route"

fun NavController.navigateToHome(navOptions: NavOptions? = null) {
    this.navigate(HOME_ROOT_ROUTE, navOptions)
}

@Composable
fun HomeNavGraph(onLogOut: () -> Unit) {

    val navController = rememberNavController()
    val bookmarks = rememberBookmarkBinding(BuildConfig.USE_SHARED_V2)

    AppScaffold(
        contentAlignment = Alignment.TopStart,
        bottomBar = {
            val hazeState = LocalHazeState.current ?: remember { HazeState() }
            CustomBottomNavigation(navController = navController, hazeState = hazeState)
        }
    ) {
        NavHost(
            navController      = navController,
            startDestination   = FACULTY_ROOT_ROUTE,
            enterTransition    = { CyberpunkTransitions.defaultEnter },
            exitTransition     = { CyberpunkTransitions.defaultExit },
            popEnterTransition = { CyberpunkTransitions.defaultPopEnter },
            popExitTransition  = { CyberpunkTransitions.defaultPopExit }
        ) {
            facultyNavGraph(
                navController   = navController,
                useSharedV2     = BuildConfig.USE_SHARED_V2,
                bookmarkedIds   = bookmarks.ids,
                onBookmarkClick = bookmarks.toggle
            )

            historyNavGraph(
                useSharedV2 = BuildConfig.USE_SHARED_V2,
                onEditReview = { review ->
                    navController.currentBackStackEntry
                        ?.savedStateHandle
                        ?.set(EDITING_REVIEW_KEY, review)
                    navController.navigate(REVIEW_POST_ROUTE)
                }
            )

            bookmarkNavGraph(
                sharedViewModel = bookmarks.shared,
                onExploreClick = {
                    navController.navigate(FACULTY_ROOT_ROUTE) {
                        popUpTo(navController.graph.startDestinationId)
                        launchSingleTop = true
                    }
                },
                onFacultyClick = { facultyId ->
                    // ✅ Navigate to FACULTY_ROOT_ROUTE first so it's on the back stack,
                    // THEN set savedStateHandle + navigate to detail
                    navController.navigate(FACULTY_ROOT_ROUTE) {
                        popUpTo(navController.graph.startDestinationId)
                        launchSingleTop = true
                    }
                    // Now FACULTY_ROOT_ROUTE is on stack — safe to getBackStackEntry
                    navController
                        .getBackStackEntry(FACULTY_ROOT_ROUTE)
                        .savedStateHandle["selected_faculty_id"] = facultyId
                    navController.navigateToFacultyDetail()
                }
            )

            profileNavGraph(
                onSignOutClick = onLogOut,
                nativeSignOut = if (BuildConfig.USE_SHARED_V2) FirebaseNativeAuth.signOut else null,
            )
        }
    }
}

/** Which bookmark store the home screens use. Only one is created, so v1 stops writing under v2. */
private class BookmarkBinding(
    val ids: StateFlow<Set<String>>,
    val toggle: (RemoteFaculty) -> Unit,
    val shared: BookmarksViewModel?,
)

@Composable
private fun rememberBookmarkBinding(useSharedV2: Boolean): BookmarkBinding = if (useSharedV2) {
    // Owned by the home destination, so it ends with the sign-in.
    val viewModel = sharedBookmarksViewModel()
    remember(viewModel) { BookmarkBinding(viewModel.bookmarkIds, { viewModel.toggle(it.id) }, viewModel) }
} else {
    val viewModel: BookmarkViewModel = hiltViewModel()
    remember(viewModel) { BookmarkBinding(viewModel.bookmarkedIds, viewModel::toggleBookmark, null) }
}
