package `in`.iot.lab.kritique.shared.data.faculty

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.PagingSource
import `in`.iot.lab.kritique.shared.domain.faculty.Faculty
import `in`.iot.lab.kritique.shared.domain.faculty.FacultyCriteriaAverages
import `in`.iot.lab.kritique.shared.domain.faculty.FacultyPage
import `in`.iot.lab.kritique.shared.network.AppError
import `in`.iot.lab.kritique.shared.network.V2Client
import `in`.iot.lab.kritique.shared.network.V2Result
import io.ktor.http.HttpMethod
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive

internal class FacultyRepository(private val client: V2Client) {
    suspend fun listFaculty(
        limit: Int = DEFAULT_PAGE_SIZE,
        cursor: String? = null,
    ): V2Result<FacultyPage> = readPage(facultyPath, limit, cursor)

    suspend fun searchFaculty(
        query: String,
        limit: Int = DEFAULT_PAGE_SIZE,
        cursor: String? = null,
    ): V2Result<FacultyPage> {
        require(query.isNotBlank())
        return readPage(facultyPath + "search", limit, cursor, mapOf("q" to query))
    }

    suspend fun getFaculty(facultyId: String): V2Result<Faculty> =
        when (val result = client.requestResource<FacultyDto>(HttpMethod.Get, facultyPath + facultyId)) {
            is V2Result.Success -> V2Result.Success(result.value.toDomain())
            is V2Result.Failure -> result
        }

    fun pagingSource(query: String? = null): PagingSource<String, Faculty> =
        FacultyPagingSource { limit, cursor ->
            if (query.isNullOrBlank()) listFaculty(limit, cursor) else searchFaculty(query, limit, cursor)
        }

    fun pagedFaculty(query: String? = null): Flow<PagingData<Faculty>> = Pager(
        config = PagingConfig(
            pageSize = DEFAULT_PAGE_SIZE,
            initialLoadSize = DEFAULT_PAGE_SIZE,
            enablePlaceholders = false,
        ),
        pagingSourceFactory = { pagingSource(query) },
    ).flow

    private suspend fun readPage(
        path: List<String>,
        limit: Int,
        cursor: String?,
        query: Map<String, String> = emptyMap(),
    ): V2Result<FacultyPage> {
        require(limit in 1..MAX_PAGE_SIZE)
        require(cursor == null || cursor.isNotEmpty())
        val parameters = buildMap {
            putAll(query)
            put("limit", limit.toString())
            cursor?.let { put("cursor", it) }
        }
        return when (val result = client.requestResource<FacultyPageDto>(HttpMethod.Get, path, parameters)) {
            is V2Result.Success -> result.value.toDomain(cursor)
            is V2Result.Failure -> result
        }
    }

    private companion object {
        val facultyPath = listOf("v2", "faculty")
    }
}

internal const val DEFAULT_PAGE_SIZE = 20
internal const val MAX_PAGE_SIZE = 50

@Serializable
private data class FacultyDto(
    val id: String,
    val name: String,
    val department: String?,
    val photoUrl: String?,
    val experience: Double? = null,
    val avgRating: Double,
    val totalRatings: Long,
    val criteriaAverages: FacultyCriteriaAveragesDto? = null,
) {
    fun toDomain() = Faculty(
        id,
        name,
        department,
        photoUrl,
        experience,
        avgRating,
        totalRatings,
        criteriaAverages?.toDomain(),
    )
}

@Serializable
private data class FacultyCriteriaAveragesDto(
    val teaching: Double? = null,
    val grading: Double? = null,
    val attendance: Double? = null,
    val approachability: Double? = null,
) {
    fun toDomain() = FacultyCriteriaAverages(teaching, grading, attendance, approachability)
}

@Serializable
private data class FacultyPageDto(
    val items: List<FacultyDto>,
    // A missing cursor is malformed. Only an explicit JSON null ends the list.
    val nextCursor: JsonElement,
) {
    fun toDomain(requestCursor: String?): V2Result<FacultyPage> {
        val next = (nextCursor as? JsonPrimitive)?.takeIf(JsonPrimitive::isString)?.content
        val validNext = next != null && next.isNotEmpty() && next != requestCursor
        return if (nextCursor == JsonNull || validNext) {
            V2Result.Success(FacultyPage(items.map(FacultyDto::toDomain), next))
        } else {
            V2Result.Failure(AppError.Unknown(IllegalStateException("Invalid faculty page cursor")))
        }
    }
}
