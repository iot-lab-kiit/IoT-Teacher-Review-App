package `in`.iot.lab.kritique.shared.presentation.review

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import androidx.paging.filter
import androidx.paging.map
import `in`.iot.lab.kritique.shared.data.faculty.DEFAULT_PAGE_SIZE
import `in`.iot.lab.kritique.shared.data.faculty.FacultyDetailRepository
import `in`.iot.lab.kritique.shared.data.review.ReviewPagingSource
import `in`.iot.lab.kritique.shared.data.review.ReviewRepository
import `in`.iot.lab.kritique.shared.domain.faculty.Faculty
import `in`.iot.lab.kritique.shared.network.V2Result
import `in`.iot.lab.kritique.shared.presentation.faculty.toUi
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The signed-in user's reviews, newest first, with the faculty member each is for (spec 0021).
 * Faculty names come from the stored copy, or one fetch per faculty member.
 */
class ReviewHistoryViewModel internal constructor(
    private val repository: ReviewRepository,
    private val faculty: FacultyDetailRepository,
) : ViewModel() {
    private val refreshes = MutableStateFlow(0)
    private val removed = MutableStateFlow<Set<String>>(emptySet())
    private val mutableDeleteState = MutableStateFlow<DeleteState>(DeleteState.Idle)
    val deleteState: StateFlow<DeleteState> = mutableDeleteState.asStateFlow()

    private val facultyLookups = Mutex()
    private val facultyById = mutableMapOf<String, Faculty>()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val pages: Flow<PagingData<HistoryItemUi>> = refreshes
        .flatMapLatest {
            Pager(
                config = PagingConfig(pageSize = DEFAULT_PAGE_SIZE, enablePlaceholders = false),
                pagingSourceFactory = {
                    ReviewPagingSource { limit, cursor -> repository.listMyReviews(limit, cursor) }
                },
            ).flow.map { page ->
                page.map { review ->
                    val owner = facultyFor(review.facultyId)
                    HistoryItemUi(review.toUi(), review.facultyId, owner?.name, owner?.photoUrl)
                }
            }
        }
        .cachedIn(viewModelScope)

    /** Deleted reviews disappear at once, without reloading the list. */
    val history: Flow<PagingData<HistoryItemUi>> = combine(pages, removed) { page, gone ->
        if (gone.isEmpty()) page else page.filter { it.review.id !in gone }
    }

    /** Reload from v2, for example after an edit. */
    fun refresh() {
        removed.value = emptySet()
        refreshes.update { it + 1 }
    }

    fun delete(reviewId: String) {
        require(reviewId.isNotBlank())
        if (mutableDeleteState.value == DeleteState.Deleting) return
        mutableDeleteState.value = DeleteState.Deleting
        viewModelScope.launch {
            mutableDeleteState.value = when (val result = repository.deleteReview(reviewId)) {
                is V2Result.Success -> {
                    removed.update { it + reviewId }
                    DeleteState.Done
                }
                is V2Result.Failure -> DeleteState.Failed(result.error.toSubmitError())
            }
        }
    }

    fun acknowledgeDelete() {
        mutableDeleteState.value = DeleteState.Idle
    }

    // A failed lookup isn't remembered, so a later page or refresh tries again.
    private suspend fun facultyFor(id: String): Faculty? = facultyLookups.withLock {
        facultyById[id] ?: faculty.storedOrFetched(id)?.also { facultyById[id] = it }
    }
}
