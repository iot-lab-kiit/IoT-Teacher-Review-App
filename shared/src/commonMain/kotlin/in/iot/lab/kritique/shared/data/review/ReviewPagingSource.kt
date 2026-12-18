package `in`.iot.lab.kritique.shared.data.review

import androidx.paging.PagingSource
import androidx.paging.PagingState
import `in`.iot.lab.kritique.shared.data.faculty.MAX_PAGE_SIZE
import `in`.iot.lab.kritique.shared.domain.review.Review
import `in`.iot.lab.kritique.shared.domain.review.ReviewPage
import `in`.iot.lab.kritique.shared.network.AppError
import `in`.iot.lab.kritique.shared.network.V2Result

internal class ReviewPagingSource(
    private val loadPage: suspend (limit: Int, cursor: String?) -> V2Result<ReviewPage>,
) : PagingSource<String, Review>() {
    override fun getRefreshKey(state: PagingState<String, Review>): String? = null

    override suspend fun load(params: LoadParams<String>): LoadResult<String, Review> {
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
            is V2Result.Failure -> LoadResult.Error(ReviewPagingException(result.error))
        }
    }
}

internal class ReviewPagingException(val error: AppError) : Exception("Review page request failed")
