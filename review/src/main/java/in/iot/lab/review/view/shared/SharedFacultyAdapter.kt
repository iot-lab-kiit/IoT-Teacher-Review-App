package `in`.iot.lab.review.view.shared

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.paging.PagingData
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.map
import `in`.iot.lab.kritique.domain.models.faculty.RemoteFaculty
import `in`.iot.lab.kritique.domain.models.review.RemoteFacultyReview
import `in`.iot.lab.kritique.domain.models.user.RemoteUser
import `in`.iot.lab.kritique.shared.presentation.ScreenError
import `in`.iot.lab.kritique.shared.presentation.faculty.FacultyDetailState
import `in`.iot.lab.kritique.shared.presentation.faculty.FacultyDetailViewModel
import `in`.iot.lab.kritique.shared.presentation.faculty.FacultyListViewModel
import `in`.iot.lab.kritique.shared.presentation.faculty.FacultyUi
import `in`.iot.lab.kritique.shared.presentation.faculty.ReviewUi
import `in`.iot.lab.network.state.UiState
import `in`.iot.lab.review.view.events.FacultyEvent
import `in`.iot.lab.review.view.screens.FacultyListScreenControl
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.koin.mp.KoinPlatform

/*
 * Feeds shared KMP state into the existing faculty composables, so v2 builds reuse the v1 UI
 * unchanged. Deleted with the legacy models once the backend cutover lands (#219).
 */

/** A shared ViewModel from the Koin graph, scoped to the faculty navigation graph like the v1 one. */
@Composable
internal inline fun <reified VM : ViewModel> NavBackStackEntry.sharedGraphViewModel(navController: NavController): VM {
    val graphRoute = checkNotNull(destination.parent?.route)
    val graphEntry = remember(this) { navController.getBackStackEntry(graphRoute) }
    return viewModel(viewModelStoreOwner = graphEntry) { KoinPlatform.getKoin().get<VM>() }
}

/** What the faculty detail screen needs, from either the v1 or the shared ViewModel. */
internal class FacultyDetailInputs(
    val facultyData: UiState<RemoteFaculty>,
    val reviewList: LazyPagingItems<RemoteFacultyReview>,
    val setEvent: (FacultyEvent) -> Unit,
)

/**
 * The faculty list on shared state. [legacySelection] still receives the selection, because the v1
 * post screen needs it until #215.
 */
@Composable
internal fun SharedFacultyList(
    entry: NavBackStackEntry,
    navController: NavController,
    legacySelection: (FacultyEvent) -> Unit,
) {
    val listViewModel = entry.sharedGraphViewModel<FacultyListViewModel>(navController)
    val detailViewModel = entry.sharedGraphViewModel<FacultyDetailViewModel>(navController)
    val facultyList = remember(listViewModel) { listViewModel.faculty.asRemoteFaculty() }.collectAsLazyPagingItems()
    FacultyListScreenControl(
        facultyList = facultyList,
        setEvent = { event ->
            when (event) {
                FacultyEvent.FetchFacultyList -> listViewModel.onQueryChange("")
                is FacultyEvent.FetchFacultyByName -> listViewModel.onQueryChange(event.name)
                is FacultyEvent.FacultySelected -> {
                    detailViewModel.select(event.facultyId)
                    legacySelection(event)
                }
                else -> legacySelection(event)
            }
        },
        navigator = navController::navigate,
    )
}

@Composable
internal fun sharedFacultyDetailInputs(
    entry: NavBackStackEntry,
    navController: NavController,
    legacySelection: (FacultyEvent) -> Unit,
): FacultyDetailInputs {
    val detailViewModel = entry.sharedGraphViewModel<FacultyDetailViewModel>(navController)
    return FacultyDetailInputs(
        facultyData = detailViewModel.state.collectAsState().value.toUiState(),
        reviewList = remember(detailViewModel) { detailViewModel.reviews.asRemoteReviews() }.collectAsLazyPagingItems(),
        setEvent = { event ->
            when (event) {
                FacultyEvent.GetFacultyDetails -> detailViewModel.retry()
                is FacultyEvent.FacultySelected -> {
                    detailViewModel.select(event.facultyId)
                    legacySelection(event)
                }
                else -> legacySelection(event)
            }
        },
    )
}

internal fun Flow<PagingData<FacultyUi>>.asRemoteFaculty(): Flow<PagingData<RemoteFaculty>> =
    map { page -> page.map(FacultyUi::toRemoteFaculty) }

internal fun Flow<PagingData<ReviewUi>>.asRemoteReviews(): Flow<PagingData<RemoteFacultyReview>> =
    map { page -> page.map(ReviewUi::toRemoteReview) }

/** A stored copy wins over a refresh error, so offline after one visit still shows the detail. */
internal fun FacultyDetailState.toUiState(): UiState<RemoteFaculty> {
    val error = error
    return when {
        faculty != null -> UiState.Success(faculty!!.toRemoteFaculty())
        isLoading || error == null -> UiState.Loading
        error == ScreenError.Offline -> UiState.InternetError
        error == ScreenError.NotFound -> UiState.NoDataFound
        error == ScreenError.Server -> UiState.InternalServerError("The server couldn't load this faculty member.")
        else -> UiState.Failed("Couldn't load this faculty member.")
    }
}

internal fun FacultyUi.toRemoteFaculty() = RemoteFaculty(
    id = id,
    name = name,
    experience = experience,
    photoUrl = photoUrl,
    avgRating = avgRating,
    totalRating = totalRatings.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
)

internal fun ReviewUi.toRemoteReview() = RemoteFacultyReview(
    id = id,
    createdBy = RemoteUser(uid = authorId, name = null, anonymousName = authorAnonName, email = null, photoUrl = null),
    rating = rating,
    feedback = feedback,
    createdAt = createdAt,
)
