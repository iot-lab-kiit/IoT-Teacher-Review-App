package `in`.iot.lab.kritique.shared.data.faculty

import androidx.paging.PagingSource
import androidx.paging.PagingState
import `in`.iot.lab.kritique.shared.domain.faculty.Faculty
import `in`.iot.lab.kritique.shared.domain.faculty.FacultyPage
import `in`.iot.lab.kritique.shared.network.AppError
import `in`.iot.lab.kritique.shared.network.V2Result

internal class FacultyPagingSource(
    private val loadPage: suspend (limit: Int, cursor: String?) -> V2Result<FacultyPage>,
) : PagingSource<String, Faculty>() {
    override fun getRefreshKey(state: PagingState<String, Faculty>): String? = null

    override suspend fun load(params: LoadParams<String>): LoadResult<String, Faculty> {
        val cursor = when (params) {
            is LoadParams.Refresh -> null
            is LoadParams.Append -> params.key
            is LoadParams.Prepend -> return LoadResult.Page(emptyList(), prevKey = null, nextKey = null)
        }
        return when (val result = loadPage(params.loadSize.coerceIn(1, MAX_PAGE_SIZE), cursor)) {
            is V2Result.Success -> LoadResult.Page(
                result.value.items,
                prevKey = null,
                nextKey = result.value.nextCursor,
            )
            is V2Result.Failure -> LoadResult.Error(FacultyPagingException(result.error))
        }
    }
}

internal class FacultyPagingException(val error: AppError) : Exception("Faculty page request failed")
