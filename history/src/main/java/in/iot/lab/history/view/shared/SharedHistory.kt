package `in`.iot.lab.history.view.shared

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.map
import `in`.iot.lab.history.view.event.HistoryEvent
import `in`.iot.lab.history.view.screens.HistoryScreenControl
import `in`.iot.lab.kritique.domain.models.faculty.RemoteFaculty
import `in`.iot.lab.kritique.domain.models.review.RemoteReviewHistoryResponse
import `in`.iot.lab.kritique.shared.presentation.review.DeleteState
import `in`.iot.lab.kritique.shared.presentation.review.HistoryItemUi
import `in`.iot.lab.kritique.shared.presentation.review.ReviewHistoryViewModel
import `in`.iot.lab.kritique.shared.presentation.review.ReviewSubmitError
import `in`.iot.lab.network.state.UiState
import kotlinx.coroutines.flow.map
import org.koin.mp.KoinPlatform

/*
 * Feeds shared review history into the existing history screen, so v2 builds reuse the v1 UI
 * (spec 0021). Deleted with the legacy models once the backend cutover lands (#219).
 */

@Composable
internal fun SharedHistory(onEditReview: (RemoteReviewHistoryResponse) -> Unit) {
    val viewModel = viewModel { KoinPlatform.getKoin().get<ReviewHistoryViewModel>() }
    val history = remember(viewModel) {
        viewModel.history.map { page -> page.map(HistoryItemUi::toHistoryResponse) }
    }.collectAsLazyPagingItems()
    val deleteState = viewModel.deleteState.collectAsState().value

    HistoryScreenControl(
        historyList = history,
        deleteState = deleteState.toUiState(),
        setEvent = { event ->
            when (event) {
                // Sent each time the screen opens, so an edit made meanwhile shows up.
                HistoryEvent.FetchHistory -> viewModel.refresh()
                is HistoryEvent.RemoveReview -> viewModel.delete(event.reviewId)
                HistoryEvent.ResetRemoveState -> viewModel.acknowledgeDelete()
            }
        },
        onEditReview = onEditReview,
    )
}

private fun HistoryItemUi.toHistoryResponse() = RemoteReviewHistoryResponse(
    id = review.id,
    createdFor = RemoteFaculty(
        id = facultyId,
        name = facultyName.orEmpty(),
        experience = null,
        photoUrl = facultyPhotoUrl,
        avgRating = null,
        totalRating = null,
    ),
    rating = review.rating,
    feedback = review.feedback.orEmpty(),
    createdAt = review.createdAt,
)

private fun DeleteState.toUiState(): UiState<Unit> = when (this) {
    DeleteState.Idle -> UiState.Idle
    DeleteState.Deleting -> UiState.Loading
    DeleteState.Done -> UiState.Success(Unit)
    is DeleteState.Failed -> when (error) {
        ReviewSubmitError.Offline -> UiState.InternetError
        ReviewSubmitError.NotFound -> UiState.Failed("This review no longer exists.")
        else -> UiState.Failed("Couldn't delete your review. Try again.")
    }
}
