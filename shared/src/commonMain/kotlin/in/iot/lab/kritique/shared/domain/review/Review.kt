package `in`.iot.lab.kritique.shared.domain.review

internal data class Review(
    val id: String,
    val facultyId: String,
    val author: ReviewAuthor,
    val rating: Double,
    val feedback: String?,
    val criteria: ReviewCriteria?,
    val course: String?,
    val semester: String?,
    val createdAt: String,
    val updatedAt: String,
    val status: ReviewStatus,
    val isMine: Boolean,
    val replyCount: Int,
    val upvotes: Int,
    val downvotes: Int,
    val myVote: Int,
)

/** Pseudonymous author. Real names, email and Firebase UIDs never reach the client. */
internal data class ReviewAuthor(val id: String, val anonName: String)

internal data class ReviewCriteria(
    val teaching: Int? = null,
    val grading: Int? = null,
    val attendance: Int? = null,
    val approachability: Int? = null,
)

internal enum class ReviewStatus { Pending, Published, Hidden, Rejected }

internal enum class ReviewSort(val wireValue: String) { Newest("newest"), Helpful("helpful") }

internal data class ReviewPage(val items: List<Review>, val nextCursor: String?)

internal data class NewReview(
    val facultyId: String,
    val rating: Double,
    val feedback: String,
    val criteria: ReviewCriteria? = null,
    val course: String? = null,
    val semester: String? = null,
)

/** Fields to change in place. Null fields keep their current value. */
internal data class ReviewEdit(
    val rating: Double? = null,
    val feedback: String? = null,
    val criteria: ReviewCriteria? = null,
    val course: String? = null,
    val semester: String? = null,
)

/** Review-specific reading of a failed create or edit. */
internal sealed interface ReviewMutationError {
    data object AlreadyReviewed : ReviewMutationError
    data class ContentRejected(val fields: Map<String, String>) : ReviewMutationError
    data class Invalid(val fields: Map<String, String>) : ReviewMutationError
    data object NotFound : ReviewMutationError
    data object Forbidden : ReviewMutationError
    data class Other(val error: `in`.iot.lab.kritique.shared.network.AppError) : ReviewMutationError
}
