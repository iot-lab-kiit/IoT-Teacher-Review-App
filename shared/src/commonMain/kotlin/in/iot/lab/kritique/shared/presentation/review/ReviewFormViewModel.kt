package `in`.iot.lab.kritique.shared.presentation.review

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import `in`.iot.lab.kritique.shared.data.review.ReviewRepository
import `in`.iot.lab.kritique.shared.domain.review.NewReview
import `in`.iot.lab.kritique.shared.domain.review.Review
import `in`.iot.lab.kritique.shared.domain.review.ReviewEdit
import `in`.iot.lab.kritique.shared.network.V2Result
import `in`.iot.lab.kritique.shared.presentation.faculty.toUi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Write or edit one review (spec 0021). Edits use PATCH in place, so a failed edit leaves the
 * stored review as it was; the form keeps [ReviewFormState.editing] for a retry.
 */
class ReviewFormViewModel internal constructor(
    private val repository: ReviewRepository,
) : ViewModel() {
    private val mutableState = MutableStateFlow(ReviewFormState())
    val state: StateFlow<ReviewFormState> = mutableState.asStateFlow()

    fun startCreate(facultyId: String) {
        require(facultyId.isNotBlank())
        mutableState.value = ReviewFormState(facultyId = facultyId)
    }

    fun startEdit(review: EditingReview) {
        require(review.reviewId.isNotBlank() && review.facultyId.isNotBlank())
        mutableState.value = ReviewFormState(facultyId = review.facultyId, editing = review)
    }

    fun submit(rating: Double, feedback: String) {
        val current = mutableState.value
        val facultyId = current.facultyId
        if (current.submit == ReviewSubmitState.Submitting || facultyId == null) return
        val text = feedback.trim()
        if (text.isEmpty() || rating !in MIN_RATING..MAX_RATING) {
            mutableState.update { it.copy(submit = ReviewSubmitState.Failed(ReviewSubmitError.Invalid)) }
        } else {
            mutableState.update { it.copy(submit = ReviewSubmitState.Submitting) }
            viewModelScope.launch {
                val next = send(current.editing, facultyId, rating, text)
                mutableState.update { it.copy(submit = next) }
            }
        }
    }

    /** Back to idle after the platform has shown the result. The form keeps what it's editing. */
    fun acknowledge() {
        mutableState.update { it.copy(submit = ReviewSubmitState.Idle) }
    }

    /** Leave the form; nothing is sent. */
    fun discard() {
        mutableState.value = ReviewFormState()
    }

    private suspend fun send(editing: EditingReview?, facultyId: String, rating: Double, text: String) = when {
        editing == null -> result { repository.createReview(NewReview(facultyId, rating, text)) }
        // Nothing changed, so there's nothing to send.
        editing.rating == rating && editing.feedback == text -> ReviewSubmitState.Done(review = null)
        else -> result { repository.updateReview(editing.reviewId, editing.changesTo(rating, text)) }
    }

    private suspend fun result(request: suspend () -> V2Result<Review>) =
        when (val result = request()) {
            is V2Result.Success -> ReviewSubmitState.Done(result.value.toUi())
            is V2Result.Failure -> ReviewSubmitState.Failed(result.error.toSubmitError())
        }

    private fun EditingReview.changesTo(newRating: Double, newFeedback: String) = ReviewEdit(
        rating = newRating.takeIf { it != rating },
        feedback = newFeedback.takeIf { it != feedback },
    )

    private companion object {
        const val MIN_RATING = 1.0
        const val MAX_RATING = 5.0
    }
}
