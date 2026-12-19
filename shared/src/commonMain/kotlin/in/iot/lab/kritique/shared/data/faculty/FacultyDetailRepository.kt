package `in`.iot.lab.kritique.shared.data.faculty

import `in`.iot.lab.kritique.shared.domain.faculty.Faculty
import `in`.iot.lab.kritique.shared.domain.faculty.FacultyCriteriaAverages
import `in`.iot.lab.kritique.shared.network.AppError
import `in`.iot.lab.kritique.shared.network.V2Result
import `in`.iot.lab.kritique.shared.storage.FindFacultyDetail
import `in`.iot.lab.kritique.shared.storage.KritiqueDatabase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/** What the faculty detail screen can show at each step of a stale-while-revalidate read. */
internal sealed interface FacultyDetail {
    /** Nothing cached yet and the first fetch is running. */
    data object Loading : FacultyDetail

    /**
     * [faculty] is cached or fresh. [refreshing] is true while a fetch is running. [refreshError]
     * is set when the latest fetch failed and the cached copy is shown instead, for example
     * [AppError.Offline] for the offline banner.
     */
    data class Content(
        val faculty: Faculty,
        val refreshing: Boolean,
        val refreshError: AppError? = null,
    ) : FacultyDetail

    /** Nothing cached and the fetch failed. */
    data class Failed(val error: AppError) : FacultyDetail
}

/**
 * Faculty detail with an offline copy. Each collection emits the cached detail (or [FacultyDetail.Loading]),
 * fetches, stores the fresh detail and emits it. A failed fetch keeps the cached copy. A 404 means
 * the faculty is gone, so its cached copy is removed.
 */
internal class FacultyDetailRepository(
    private val faculty: FacultyRepository,
    database: KritiqueDatabase,
) {
    private val queries = database.storageQueries

    fun faculty(facultyId: String): Flow<FacultyDetail> = flow {
        require(facultyId.isNotBlank())
        val cached = queries.findFacultyDetail(facultyId).executeAsOneOrNull()?.toDomain()
        emit(cached?.let { FacultyDetail.Content(it, refreshing = true) } ?: FacultyDetail.Loading)

        when (val result = faculty.getFaculty(facultyId)) {
            is V2Result.Success -> {
                store(result.value)
                emit(FacultyDetail.Content(result.value, refreshing = false))
            }
            is V2Result.Failure -> {
                if (result.error == AppError.NotFound) queries.deleteFaculty(facultyId)
                val keep = cached?.takeIf { result.error != AppError.NotFound }
                emit(
                    keep?.let { FacultyDetail.Content(it, refreshing = false, refreshError = result.error) }
                        ?: FacultyDetail.Failed(result.error),
                )
            }
        }
    }

    /** The stored copy, or one fetch if nothing is stored. Null when neither is available. */
    suspend fun storedOrFetched(facultyId: String): Faculty? {
        require(facultyId.isNotBlank())
        return queries.findFacultyDetail(facultyId).executeAsOneOrNull()?.toDomain()
            ?: (faculty.getFaculty(facultyId) as? V2Result.Success)?.value?.also(::store)
    }

    private fun store(detail: Faculty) {
        val criteria = detail.criteriaAverages
        queries.putFacultyDetail(
            faculty_id = detail.id,
            display_name = detail.name,
            department = detail.department,
            photo_url = detail.photoUrl,
            experience = detail.experience,
            avg_rating = detail.avgRating,
            total_ratings = detail.totalRatings,
            has_criteria = if (criteria != null) 1L else 0L,
            teaching = criteria?.teaching,
            grading = criteria?.grading,
            attendance = criteria?.attendance,
            approachability = criteria?.approachability,
        )
    }
}

private fun FindFacultyDetail.toDomain() = Faculty(
    id = faculty_id,
    name = display_name,
    department = department,
    photoUrl = photo_url,
    experience = experience,
    avgRating = avg_rating,
    totalRatings = total_ratings,
    criteriaAverages = if (has_criteria != 0L) {
        FacultyCriteriaAverages(teaching, grading, attendance, approachability)
    } else {
        null
    },
)
