package `in`.iot.lab.kritique.shared.data.review

import `in`.iot.lab.kritique.shared.data.faculty.DEFAULT_PAGE_SIZE
import `in`.iot.lab.kritique.shared.data.faculty.MAX_PAGE_SIZE
import `in`.iot.lab.kritique.shared.domain.review.NewReview
import `in`.iot.lab.kritique.shared.domain.review.Review
import `in`.iot.lab.kritique.shared.domain.review.ReviewAuthor
import `in`.iot.lab.kritique.shared.domain.review.ReviewCriteria
import `in`.iot.lab.kritique.shared.domain.review.ReviewEdit
import `in`.iot.lab.kritique.shared.domain.review.ReviewMutationError
import `in`.iot.lab.kritique.shared.domain.review.ReviewPage
import `in`.iot.lab.kritique.shared.domain.review.ReviewSort
import `in`.iot.lab.kritique.shared.domain.review.ReviewStatus
import `in`.iot.lab.kritique.shared.network.AppError
import `in`.iot.lab.kritique.shared.network.V2Client
import `in`.iot.lab.kritique.shared.network.V2Result
import `in`.iot.lab.kritique.shared.network.transportJson
import io.ktor.http.HttpMethod
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.encodeToJsonElement

/**
 * Review reads and the caller's own review mutations. Mutations run one at a time, in call order,
 * so an edit can't overtake an earlier edit or a delete. Edits always use PATCH in place: a
 * failed edit leaves the stored review unchanged instead of deleting and re-posting it.
 */
internal class ReviewRepository(private val client: V2Client) {
    private val mutations = Mutex()

    suspend fun listFacultyReviews(
        facultyId: String,
        sort: ReviewSort = ReviewSort.Newest,
        limit: Int = DEFAULT_PAGE_SIZE,
        cursor: String? = null,
    ): V2Result<ReviewPage> {
        requireId(facultyId)
        return readPage(listOf("v2", "faculty", facultyId, "reviews"), limit, cursor, mapOf("sort" to sort.wireValue))
    }

    suspend fun listMyReviews(limit: Int = DEFAULT_PAGE_SIZE, cursor: String? = null): V2Result<ReviewPage> =
        readPage(listOf("v2", "me", "reviews"), limit, cursor)

    /** Not retried automatically: a POST may already have created the review. */
    suspend fun createReview(review: NewReview): V2Result<Review> {
        requireId(review.facultyId)
        requireRating(review.rating)
        require(review.feedback.isNotBlank())
        review.criteria?.let(::requireCriteria)
        requireOptionalText(review.course)
        requireOptionalText(review.semester)
        val body = transportJson.encodeToJsonElement(
            CreateReviewDto(
                review.facultyId,
                review.rating,
                review.feedback,
                review.criteria?.toDto(),
                review.course,
                review.semester,
            ),
        )
        return mutations.withLock { sendReview(HttpMethod.Post, reviewsPath, body) }
    }

    suspend fun updateReview(reviewId: String, edit: ReviewEdit): V2Result<Review> {
        requireId(reviewId)
        require(listOfNotNull(edit.rating, edit.feedback, edit.criteria, edit.course, edit.semester).isNotEmpty()) {
            "An edit must change at least one field"
        }
        edit.rating?.let(::requireRating)
        edit.feedback?.let { require(it.isNotBlank()) }
        edit.criteria?.let(::requireCriteria)
        requireOptionalText(edit.course)
        requireOptionalText(edit.semester)
        val body = transportJson.encodeToJsonElement(
            UpdateReviewDto(edit.rating, edit.feedback, edit.criteria?.toDto(), edit.course, edit.semester),
        )
        return mutations.withLock { sendReview(HttpMethod.Patch, reviewsPath + reviewId, body) }
    }

    suspend fun deleteReview(reviewId: String): V2Result<Unit> {
        requireId(reviewId)
        return mutations.withLock { client.requestNoContent(HttpMethod.Delete, reviewsPath + reviewId) }
    }

    private suspend fun sendReview(method: HttpMethod, path: List<String>, body: JsonElement): V2Result<Review> =
        when (val result = client.requestResource<ReviewDto>(method, path, body = body)) {
            is V2Result.Success -> result.value.toDomain()
            is V2Result.Failure -> result
        }

    private suspend fun readPage(
        path: List<String>,
        limit: Int,
        cursor: String?,
        query: Map<String, String> = emptyMap(),
    ): V2Result<ReviewPage> {
        require(limit in 1..MAX_PAGE_SIZE)
        require(cursor == null || cursor.isNotEmpty())
        val parameters = buildMap {
            putAll(query)
            put("limit", limit.toString())
            cursor?.let { put("cursor", it) }
        }
        return when (val result = client.requestResource<ReviewPageDto>(HttpMethod.Get, path, parameters)) {
            is V2Result.Success -> result.value.toDomain(cursor)
            is V2Result.Failure -> result
        }
    }

    private companion object {
        val reviewsPath = listOf("v2", "reviews")
    }
}

/** Reads a failed create or edit in review terms. Codes come from Kritique-Backend openapi/v2.yaml. */
internal fun AppError.toReviewMutationError(): ReviewMutationError = when {
    this is AppError.Conflict && code == "ALREADY_REVIEWED" -> ReviewMutationError.AlreadyReviewed
    this is AppError.Validation && fields.containsValue(PROHIBITED_LANGUAGE) ->
        ReviewMutationError.ContentRejected(fields)
    this is AppError.Validation -> ReviewMutationError.Invalid(fields)
    this == AppError.NotFound -> ReviewMutationError.NotFound
    this == AppError.Forbidden -> ReviewMutationError.Forbidden
    else -> ReviewMutationError.Other(this)
}

private const val PROHIBITED_LANGUAGE = "PROHIBITED_LANGUAGE"
private const val MIN_SCORE = 1
private const val MAX_SCORE = 5

private fun requireId(id: String) = require(id.isNotBlank())

private fun requireRating(rating: Double) = require(rating in MIN_SCORE.toDouble()..MAX_SCORE.toDouble())

private fun requireOptionalText(value: String?) = require(value == null || value.isNotBlank())

private fun requireCriteria(criteria: ReviewCriteria) {
    val scores = listOfNotNull(criteria.teaching, criteria.grading, criteria.attendance, criteria.approachability)
    require(scores.isNotEmpty() && scores.all { it in MIN_SCORE..MAX_SCORE })
}

private fun ReviewCriteria.toDto() = ReviewCriteriaDto(teaching, grading, attendance, approachability)

@Serializable
private data class CreateReviewDto(
    val facultyId: String,
    val rating: Double,
    val feedback: String,
    val criteria: ReviewCriteriaDto?,
    val course: String?,
    val semester: String?,
)

@Serializable
private data class UpdateReviewDto(
    val rating: Double?,
    val feedback: String?,
    val criteria: ReviewCriteriaDto?,
    val course: String?,
    val semester: String?,
)

@Serializable
private data class ReviewCriteriaDto(
    val teaching: Int? = null,
    val grading: Int? = null,
    val attendance: Int? = null,
    val approachability: Int? = null,
) {
    fun toDomain() = ReviewCriteria(teaching, grading, attendance, approachability)
}

@Serializable
private data class ReviewAuthorDto(val id: String, val anonName: String)

@Serializable
private enum class ReviewStatusDto(val domain: ReviewStatus) {
    @SerialName("pending")
    Pending(ReviewStatus.Pending),

    @SerialName("published")
    Published(ReviewStatus.Published),

    @SerialName("hidden")
    Hidden(ReviewStatus.Hidden),

    @SerialName("rejected")
    Rejected(ReviewStatus.Rejected),
}

@Serializable
private data class ReviewDto(
    val id: String,
    val facultyId: String,
    val author: ReviewAuthorDto,
    val rating: Double,
    val feedback: String? = null,
    val criteria: ReviewCriteriaDto? = null,
    val course: String? = null,
    val semester: String? = null,
    val createdAt: String,
    val updatedAt: String,
    val status: ReviewStatusDto,
    val isMine: Boolean,
    val replyCount: Int,
    val upvotes: Int,
    val downvotes: Int,
    val myVote: Int,
) {
    private val countersValid: Boolean
        get() = myVote in -1..1 && listOf(replyCount, upvotes, downvotes).all { it >= 0 }

    fun toDomain(): V2Result<Review> = if (countersValid) {
        V2Result.Success(
            Review(
                id,
                facultyId,
                ReviewAuthor(author.id, author.anonName),
                rating,
                feedback,
                criteria?.toDomain(),
                course,
                semester,
                createdAt,
                updatedAt,
                status.domain,
                isMine,
                replyCount,
                upvotes,
                downvotes,
                myVote,
            ),
        )
    } else {
        V2Result.Failure(AppError.Unknown(IllegalStateException("Invalid review counters")))
    }
}

@Serializable
private data class ReviewPageDto(
    val items: List<ReviewDto>,
    // A missing cursor is malformed. Only an explicit JSON null ends the list.
    val nextCursor: JsonElement,
) {
    fun toDomain(requestCursor: String?): V2Result<ReviewPage> {
        val next = (nextCursor as? JsonPrimitive)?.takeIf(JsonPrimitive::isString)?.content
        val validNext = next != null && next.isNotEmpty() && next != requestCursor
        val reviews = items.map(ReviewDto::toDomain)
        val invalidReview = reviews.firstOrNull { it is V2Result.Failure } as V2Result.Failure?
        return when {
            nextCursor != JsonNull && !validNext ->
                V2Result.Failure(AppError.Unknown(IllegalStateException("Invalid review page cursor")))
            invalidReview != null -> invalidReview
            else -> V2Result.Success(ReviewPage(reviews.map { (it as V2Result.Success).value }, next))
        }
    }
}
