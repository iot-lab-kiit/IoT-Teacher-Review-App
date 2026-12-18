package `in`.iot.lab.kritique.shared.presentation.faculty

import `in`.iot.lab.kritique.shared.domain.faculty.Faculty
import `in`.iot.lab.kritique.shared.domain.review.Review
import `in`.iot.lab.kritique.shared.presentation.ScreenError

/** A faculty member as the list and detail screens show it. */
data class FacultyUi(
    val id: String,
    val name: String,
    val department: String?,
    val photoUrl: String?,
    val experience: Double?,
    val avgRating: Double,
    val totalRatings: Long,
    val criteria: FacultyCriteriaUi?,
)

data class FacultyCriteriaUi(
    val teaching: Double?,
    val grading: Double?,
    val attendance: Double?,
    val approachability: Double?,
)

/** A review on the faculty detail screen. The author is pseudonymous. */
data class ReviewUi(
    val id: String,
    val authorId: String,
    val authorAnonName: String,
    val rating: Double,
    val feedback: String?,
    val createdAt: String,
    val isMine: Boolean,
    val upvotes: Int,
    val downvotes: Int,
    val myVote: Int,
)

/**
 * Faculty detail screen state. [error] with a [faculty] means the refresh failed and the stored copy
 * is shown, for example [ScreenError.Offline] for the offline banner. [error] without a [faculty]
 * means nothing could be shown.
 */
data class FacultyDetailState(
    val faculty: FacultyUi? = null,
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val error: ScreenError? = null,
)

internal fun Faculty.toUi() = FacultyUi(
    id = id,
    name = name,
    department = department,
    photoUrl = photoUrl,
    experience = experience,
    avgRating = avgRating,
    totalRatings = totalRatings,
    criteria = criteriaAverages?.let {
        FacultyCriteriaUi(it.teaching, it.grading, it.attendance, it.approachability)
    },
)

internal fun Review.toUi() = ReviewUi(
    id = id,
    authorId = author.id,
    authorAnonName = author.anonName,
    rating = rating,
    feedback = feedback,
    createdAt = createdAt,
    isMine = isMine,
    upvotes = upvotes,
    downvotes = downvotes,
    myVote = myVote,
)
