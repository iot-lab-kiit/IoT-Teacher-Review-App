package `in`.iot.lab.kritique.shared.presentation.faculty

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import androidx.paging.map
import `in`.iot.lab.kritique.shared.data.faculty.DEFAULT_PAGE_SIZE
import `in`.iot.lab.kritique.shared.data.faculty.FacultyDetail
import `in`.iot.lab.kritique.shared.data.faculty.FacultyDetailRepository
import `in`.iot.lab.kritique.shared.data.review.ReviewPagingSource
import `in`.iot.lab.kritique.shared.data.review.ReviewRepository
import `in`.iot.lab.kritique.shared.presentation.toScreenError
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * Faculty detail and its reviews. [select] picks the faculty member and [retry] reloads it. The
 * detail shows a stored copy first and offline (spec 0018).
 */
class FacultyDetailViewModel internal constructor(
    private val detail: FacultyDetailRepository,
    private val reviewRepository: ReviewRepository,
) : ViewModel() {
    private val selection = MutableStateFlow<Selection?>(null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<FacultyDetailState> = selection
        .filterNotNull()
        .flatMapLatest { detail.faculty(it.facultyId).map(FacultyDetail::toState) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), FacultyDetailState())

    @OptIn(ExperimentalCoroutinesApi::class)
    val reviews: Flow<PagingData<ReviewUi>> = selection
        .filterNotNull()
        // A retry, for example after the user posts or edits a review, reloads the reviews too.
        .distinctUntilChanged()
        .flatMapLatest { (facultyId) ->
            Pager(
                config = PagingConfig(pageSize = DEFAULT_PAGE_SIZE, enablePlaceholders = false),
                pagingSourceFactory = {
                    ReviewPagingSource { limit, cursor ->
                        reviewRepository.listFacultyReviews(facultyId, limit = limit, cursor = cursor)
                    }
                },
            ).flow.map { page -> page.map { it.toUi() } }
        }
        .cachedIn(viewModelScope)

    fun select(facultyId: String) {
        require(facultyId.isNotBlank())
        if (selection.value?.facultyId != facultyId) selection.value = Selection(facultyId, attempt = 0)
    }

    fun retry() {
        selection.value?.let { selection.value = it.copy(attempt = it.attempt + 1) }
    }

    private data class Selection(val facultyId: String, val attempt: Int)

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}

private fun FacultyDetail.toState(): FacultyDetailState = when (this) {
    FacultyDetail.Loading -> FacultyDetailState(isLoading = true)
    is FacultyDetail.Content -> FacultyDetailState(
        faculty = faculty.toUi(),
        isLoading = false,
        isRefreshing = refreshing,
        error = refreshError?.toScreenError(),
    )
    is FacultyDetail.Failed -> FacultyDetailState(isLoading = false, error = error.toScreenError())
}
