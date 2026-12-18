package `in`.iot.lab.kritique.shared.domain.faculty

internal data class Faculty(
    val id: String,
    val name: String,
    val department: String?,
    val photoUrl: String?,
    val experience: Double?,
    val avgRating: Double,
    val totalRatings: Long,
    val criteriaAverages: FacultyCriteriaAverages?,
)

internal data class FacultyCriteriaAverages(
    val teaching: Double?,
    val grading: Double?,
    val attendance: Double?,
    val approachability: Double?,
)

internal data class FacultyPage(
    val items: List<Faculty>,
    val nextCursor: String?,
)
