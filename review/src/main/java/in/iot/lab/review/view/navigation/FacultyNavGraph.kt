package `in`.iot.lab.review.view.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.navigation
import androidx.paging.compose.collectAsLazyPagingItems
import `in`.iot.lab.design.transitions.CyberpunkTransitions
import `in`.iot.lab.kritique.domain.models.faculty.RemoteFaculty
import `in`.iot.lab.kritique.domain.models.review.RemoteReviewHistoryResponse
import `in`.iot.lab.review.view.events.FacultyEvent
import `in`.iot.lab.review.view.screens.EditingValues
import `in`.iot.lab.review.view.screens.FacultyListScreenControl
import `in`.iot.lab.review.view.screens.PostReviewScreenControl
import `in`.iot.lab.review.view.screens.ReviewDetailScreenControl
import `in`.iot.lab.review.view.shared.EDITING_REVIEW_KEY
import `in`.iot.lab.review.view.shared.FacultyDetailInputs
import `in`.iot.lab.review.view.shared.SharedFacultyList
import `in`.iot.lab.review.view.shared.SharedReviewPost
import `in`.iot.lab.review.view.shared.sharedFacultyDetailInputs
import `in`.iot.lab.review.vm.FacultyViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

const val FACULTY_ROOT_ROUTE   = "review-root-route"
internal const val FACULTY_LIST_ROUTE   = "teacher-list-route"
internal const val FACULTY_DETAIL_ROUTE = "teacher-detail-route"
const val REVIEW_POST_ROUTE    = "review-post-route"

fun NavController.navigateToFacultyDetail() {
    navigate(FACULTY_DETAIL_ROUTE) { launchSingleTop = true }
}

/**
 * With [useSharedV2], the list and detail read v2 through the shared KMP ViewModels (spec 0019).
 * Posting and editing reviews use the shared form ViewModel (spec 0021).
 */
fun NavGraphBuilder.facultyNavGraph(
    navController: NavHostController,
    useSharedV2: Boolean = false,
    bookmarkedIds: StateFlow<Set<String>> = MutableStateFlow(emptySet()),
    onBookmarkClick: (RemoteFaculty) -> Unit = {}
) {
    navigation(
        route = FACULTY_ROOT_ROUTE,
        startDestination = FACULTY_LIST_ROUTE
    ) {
        composable(
            route = FACULTY_LIST_ROUTE,
            enterTransition     = { CyberpunkTransitions.tabEnter },
            exitTransition      = { CyberpunkTransitions.tabExit },
            popEnterTransition  = { CyberpunkTransitions.tabEnter },
            popExitTransition   = { CyberpunkTransitions.tabExit }
        ) {
            FacultyListDestination(it, navController, useSharedV2)
        }

        composable(
            route = FACULTY_DETAIL_ROUTE,
            enterTransition     = { CyberpunkTransitions.facultyDetailEnter },
            exitTransition      = { CyberpunkTransitions.facultyDetailExit },
            popEnterTransition  = { CyberpunkTransitions.facultyDetailPopEnter },
            popExitTransition   = { CyberpunkTransitions.facultyDetailPopExit }
        ) {
            FacultyDetailDestination(it, navController, useSharedV2, bookmarkedIds, onBookmarkClick)
        }

        composable(
            route = REVIEW_POST_ROUTE,
            enterTransition     = { CyberpunkTransitions.sheetEnter },
            exitTransition      = { CyberpunkTransitions.sheetExit },
            popEnterTransition  = { CyberpunkTransitions.facultyDetailPopEnter },
            popExitTransition   = { CyberpunkTransitions.sheetExit }
        ) {
            if (useSharedV2) SharedReviewPost(it, navController) else ReviewPostDestination(it, navController)
        }
    }
}

@Composable
private fun FacultyListDestination(entry: NavBackStackEntry, navController: NavHostController, useSharedV2: Boolean) {
    if (useSharedV2) {
        SharedFacultyList(entry, navController)
    } else {
        val viewModel = entry.getViewModel<FacultyViewModel>(navController)
        FacultyListScreenControl(
            facultyList = viewModel.facultyList.collectAsLazyPagingItems(),
            setEvent    = viewModel::uiListener,
            navigator   = navController::navigate
        )
    }
}

@Composable
private fun FacultyDetailDestination(
    entry: NavBackStackEntry,
    navController: NavHostController,
    useSharedV2: Boolean,
    bookmarkedIds: StateFlow<Set<String>>,
    onBookmarkClick: (RemoteFaculty) -> Unit,
) {
    val inputs = if (useSharedV2) {
        sharedFacultyDetailInputs(entry, navController)
    } else {
        val viewModel = entry.getViewModel<FacultyViewModel>(navController)
        FacultyDetailInputs(
            facultyData = viewModel.facultyData.collectAsState().value,
            reviewList  = viewModel.reviewList.collectAsLazyPagingItems(),
            setEvent    = viewModel::uiListener,
        )
    }

    // ✅ Wrapped in remember — fixes "getBackStackEntry during composition" warning
    val rootEntry = remember(entry) {
        navController.getBackStackEntry(FACULTY_ROOT_ROUTE)
    }
    val savedFacultyId = rootEntry.savedStateHandle.get<String>("selected_faculty_id")

    LaunchedEffect(savedFacultyId) {
        savedFacultyId?.let { id ->
            inputs.setEvent(FacultyEvent.FacultySelected(id))
            rootEntry.savedStateHandle.remove<String>("selected_faculty_id")
        }
    }

    // Collect bookmark state HERE, inside the destination's own composition,
    // so the icon updates live on toggle. Passing a snapshot from the NavHost
    // builder would capture a stale value that never changes.
    val currentBookmarkedIds by bookmarkedIds.collectAsState()

    ReviewDetailScreenControl(
        facultyData     = inputs.facultyData,
        reviewList      = inputs.reviewList,
        onFabClick      = { navController.navigate(REVIEW_POST_ROUTE) },
        onBackClick     = navController::popBackStack,
        setEvent        = inputs.setEvent,
        bookmarkedIds   = currentBookmarkedIds,
        onBookmarkClick = onBookmarkClick
    )
}

@Composable
private fun ReviewPostDestination(entry: NavBackStackEntry, navController: NavHostController) {
    val viewModel     = entry.getViewModel<FacultyViewModel>(navController)
    val submitState   = viewModel.reviewSubmitState.collectAsState().value
    val editingReview = navController.previousBackStackEntry
        ?.savedStateHandle
        ?.get<RemoteReviewHistoryResponse>(EDITING_REVIEW_KEY)

    LaunchedEffect(editingReview) {
        editingReview?.let { review ->
            viewModel.startEditingReview(review)
            navController.previousBackStackEntry
                ?.savedStateHandle
                ?.remove<RemoteReviewHistoryResponse>(EDITING_REVIEW_KEY)
        }
    }

    val editing by viewModel.editingReview.collectAsState()
    PostReviewScreenControl(
        submitState    = submitState,
        setEvent       = viewModel::uiListener,
        goBack         = navController::popBackStack,
        editingReview  = editing?.let { EditingValues(it.rating, it.feedback) },
        onClearEditing = viewModel::clearEditingReview
    )
}

@Composable
inline fun <reified VM : ViewModel> NavBackStackEntry.getViewModel(
    navController: NavController
): VM {
    val navGraphRoute = destination.parent?.route ?: return hiltViewModel()
    val parentEntry   = remember(this) { navController.getBackStackEntry(navGraphRoute) }
    return hiltViewModel(parentEntry)
}