package `in`.iot.lab.review.view.shared

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import `in`.iot.lab.kritique.domain.models.review.RemoteReviewHistoryResponse
import `in`.iot.lab.kritique.shared.presentation.faculty.FacultyDetailViewModel
import `in`.iot.lab.kritique.shared.presentation.review.EditingReview
import `in`.iot.lab.kritique.shared.presentation.review.ReviewFormViewModel
import `in`.iot.lab.kritique.shared.presentation.review.ReviewSubmitError
import `in`.iot.lab.kritique.shared.presentation.review.ReviewSubmitState
import `in`.iot.lab.network.state.UiState
import `in`.iot.lab.review.view.events.FacultyEvent
import `in`.iot.lab.review.view.screens.EditingValues
import `in`.iot.lab.review.view.screens.PostReviewScreenControl

/** Key the history screen uses to hand a review to the post screen for editing. */
const val EDITING_REVIEW_KEY = "editing_review"

/**
 * Writing and editing a review on shared state (spec 0021). Edits use PATCH in place, so a failed
 * edit keeps the original review.
 */
@Composable
internal fun SharedReviewPost(entry: NavBackStackEntry, navController: NavController) {
    val form = entry.sharedGraphViewModel<ReviewFormViewModel>(navController)
    val detail = entry.sharedGraphViewModel<FacultyDetailViewModel>(navController)
    val state by form.state.collectAsState()

    LaunchedEffect(entry) {
        val handle = navController.previousBackStackEntry?.savedStateHandle
        val editing = handle?.get<RemoteReviewHistoryResponse>(EDITING_REVIEW_KEY)
        if (editing != null) {
            handle.remove<RemoteReviewHistoryResponse>(EDITING_REVIEW_KEY)
            form.startEdit(EditingReview(editing.id, editing.createdFor.id, editing.rating, editing.feedback))
        } else {
            detail.state.value.faculty?.id?.let(form::startCreate)
        }
    }

    // Show the new or edited review and rating on the detail screen.
    LaunchedEffect(state.submit) {
        if (state.submit is ReviewSubmitState.Done) detail.retry()
    }

    PostReviewScreenControl(
        submitState = state.submit.toUiState(),
        goBack = navController::popBackStack,
        setEvent = { event ->
            when (event) {
                is FacultyEvent.SubmitReview -> form.submit(event.rating, event.feedback)
                FacultyEvent.ResetSubmitState -> form.acknowledge()
                else -> Unit
            }
        },
        editingReview = state.editing?.let { EditingValues(it.rating, it.feedback) },
        onClearEditing = form::discard,
        // Drafts survive process death and clear after a successful submit (spec 0022).
        draft = state.draft?.let { EditingValues(it.rating ?: 1.0, it.feedback) },
        onDraftChange = form::updateDraft,
        // Giving up after an error keeps the draft; only the discard button drops it.
        onCancelAfterError = {},
    )
}

private fun ReviewSubmitState.toUiState(): UiState<Unit> = when (this) {
    ReviewSubmitState.Idle -> UiState.Idle
    ReviewSubmitState.Submitting -> UiState.Loading
    is ReviewSubmitState.Done -> UiState.Success(Unit)
    is ReviewSubmitState.Failed ->
        if (error == ReviewSubmitError.Offline) UiState.InternetError else UiState.Failed(error.message())
}

internal fun ReviewSubmitError.message(): String = when (this) {
    ReviewSubmitError.AlreadyReviewed -> "You've already reviewed this faculty member."
    ReviewSubmitError.ContentRejected -> "Your review contains language that isn't allowed."
    ReviewSubmitError.Invalid -> "Add a rating and some feedback."
    ReviewSubmitError.NotFound -> "This review no longer exists."
    ReviewSubmitError.Forbidden -> "You can't change this review."
    ReviewSubmitError.Offline -> "You're offline."
    ReviewSubmitError.SignedOut -> "Sign in again to continue."
    ReviewSubmitError.Unknown -> "Couldn't save your review. Try again."
}
