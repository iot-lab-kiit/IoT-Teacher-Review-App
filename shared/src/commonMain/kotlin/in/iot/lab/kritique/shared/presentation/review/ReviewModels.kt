package `in`.iot.lab.kritique.shared.presentation.review

import `in`.iot.lab.kritique.shared.data.review.toReviewMutationError
import `in`.iot.lab.kritique.shared.domain.review.ReviewMutationError
import `in`.iot.lab.kritique.shared.network.AppError
import `in`.iot.lab.kritique.shared.presentation.faculty.ReviewUi

/** Why posting or editing a review failed. Each platform owns the copy. */
enum class ReviewSubmitError {
    /** The user already reviewed this faculty member. */
    AlreadyReviewed,

    /** Moderation rejected the text. */
    ContentRejected,

    /** The rating or text is missing or out of range. */
    Invalid,

    /** The review or faculty member no longer exists. */
    NotFound,
    Forbidden,
    Offline,
    SignedOut,
    Unknown,
}

/** The review being edited, as it was before the edit. A failed edit keeps it unchanged. */
data class EditingReview(val reviewId: String, val facultyId: String, val rating: Double, val feedback: String)

sealed interface ReviewSubmitState {
    data object Idle : ReviewSubmitState
    data object Submitting : ReviewSubmitState
    data class Done(val review: ReviewUi?) : ReviewSubmitState
    data class Failed(val error: ReviewSubmitError) : ReviewSubmitState
}

/** A stored draft to restore into the form. [rating] is null if the user hadn't rated yet. */
data class DraftValues(val rating: Double?, val feedback: String)

data class ReviewFormState(
    val facultyId: String? = null,
    /** Set when editing an existing review. */
    val editing: EditingReview? = null,
    val submit: ReviewSubmitState = ReviewSubmitState.Idle,
    /** The draft found when the form started. It takes precedence over [editing] for prefilling. */
    val draft: DraftValues? = null,
)

/** One of the user's reviews, with the faculty member it's for. Faculty fields are null if unavailable. */
data class HistoryItemUi(
    val review: ReviewUi,
    val facultyId: String,
    val facultyName: String?,
    val facultyPhotoUrl: String?,
)

sealed interface DeleteState {
    data object Idle : DeleteState
    data object Deleting : DeleteState
    data object Done : DeleteState
    data class Failed(val error: ReviewSubmitError) : DeleteState
}

internal fun AppError.toSubmitError(): ReviewSubmitError = when (val error = toReviewMutationError()) {
    ReviewMutationError.AlreadyReviewed -> ReviewSubmitError.AlreadyReviewed
    is ReviewMutationError.ContentRejected -> ReviewSubmitError.ContentRejected
    is ReviewMutationError.Invalid -> ReviewSubmitError.Invalid
    ReviewMutationError.NotFound -> ReviewSubmitError.NotFound
    ReviewMutationError.Forbidden -> ReviewSubmitError.Forbidden
    is ReviewMutationError.Other -> when (error.error) {
        AppError.Offline -> ReviewSubmitError.Offline
        AppError.Unauthorized -> ReviewSubmitError.SignedOut
        else -> ReviewSubmitError.Unknown
    }
}
